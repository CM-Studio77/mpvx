package com.cmstudio.player.diagnostics

import android.content.Context
import android.os.Bundle
import com.cmstudio.player.BuildConfig
import java.lang.reflect.Method
import java.util.Locale

/**
 * Zero-crash, reflection-backed telemetry bridge for Firebase Analytics, Crashlytics,
 * and Performance Monitoring.
 *
 * When `app/google-services.json` is absent, `BuildConfig.FIREBASE_ENABLED` is `false`
 * and every call becomes an instant no-op (preserving Play Store "No data collected" status).
 * The moment a real `app/google-services.json` is dropped into `app/` and rebuilt,
 * Firebase auto-activates with no source changes required.
 *
 * Privacy contract: never pass filenames, URIs, magnet links, subtitle text, or personal IDs.
 */
object MpvxTelemetry {

    @Volatile
    private var analyticsInstance: Any? = null
    @Volatile
    private var analyticsLogEvent: Method? = null
    @Volatile
    private var crashlyticsInstance: Any? = null
    @Volatile
    private var crashlyticsLog: Method? = null
    @Volatile
    private var crashlyticsRecordException: Method? = null
    @Volatile
    private var crashlyticsSetCustomKeyStr: Method? = null
    @Volatile
    private var perfInstance: Any? = null
    @Volatile
    private var perfNewTrace: Method? = null
    @Volatile
    private var initialized = false

    val isEnabled: Boolean
        get() = BuildConfig.FIREBASE_ENABLED && initialized &&
            (analyticsInstance != null || crashlyticsInstance != null || perfInstance != null)

    @JvmStatic
    fun init(context: Context) {
        if (!BuildConfig.FIREBASE_ENABLED || initialized) return
        val appCtx = context.applicationContext ?: context
        synchronized(this) {
            if (initialized) return
            runCatching {
                val cls = Class.forName("com.google.firebase.analytics.FirebaseAnalytics")
                val inst = cls.getMethod("getInstance", Context::class.java).invoke(null, appCtx)
                analyticsInstance = inst
                analyticsLogEvent = cls.getMethod("logEvent", String::class.java, Bundle::class.java)
            }
            runCatching {
                val cls = Class.forName("com.google.firebase.crashlytics.FirebaseCrashlytics")
                val inst = cls.getMethod("getInstance").invoke(null)
                crashlyticsInstance = inst
                crashlyticsLog = cls.getMethod("log", String::class.java)
                crashlyticsRecordException = cls.getMethod("recordException", Throwable::class.java)
                crashlyticsSetCustomKeyStr = cls.getMethod("setCustomKey", String::class.java, String::class.java)
                crashlyticsSetCustomKeyStr?.invoke(inst, "app_version", BuildConfig.VERSION_NAME)
                crashlyticsSetCustomKeyStr?.invoke(inst, "build_type", BuildConfig.BUILD_TYPE)
            }
            runCatching {
                val cls = Class.forName("com.google.firebase.perf.FirebasePerformance")
                val inst = cls.getMethod("getInstance").invoke(null)
                perfInstance = inst
                perfNewTrace = cls.getMethod("newTrace", String::class.java)
            }
            initialized = true
        }
    }

    @JvmStatic
    @JvmOverloads
    fun logEvent(name: String, params: Map<String, Any?> = emptyMap()) {
        if (!BuildConfig.FIREBASE_ENABLED) return
        val instance = analyticsInstance ?: return
        val method = analyticsLogEvent ?: return
        val safeName = sanitizeKey(name, maxLen = 40)
        if (safeName.isEmpty()) return
        runCatching {
            val bundle = Bundle()
            for ((k, v) in params) {
                val safeKey = sanitizeKey(k, maxLen = 40)
                if (safeKey.isEmpty() || v == null) continue
                when (v) {
                    is Int -> bundle.putLong(safeKey, v.toLong())
                    is Long -> bundle.putLong(safeKey, v)
                    is Float -> bundle.putDouble(safeKey, v.toDouble())
                    is Double -> bundle.putDouble(safeKey, v)
                    is Boolean -> bundle.putLong(safeKey, if (v) 1L else 0L)
                    else -> bundle.putString(safeKey, v.toString().take(100))
                }
            }
            method.invoke(instance, safeName, bundle)
        }
    }

    @JvmStatic
    fun logScreen(screenName: String) {
        val safe = screenName.trim().take(100)
        if (safe.isEmpty()) return
        logEvent("screen_view", mapOf("screen_name" to safe))
    }

    @JvmStatic
    fun recordNonFatal(tag: String, error: Throwable) {
        if (!BuildConfig.FIREBASE_ENABLED) return
        val instance = crashlyticsInstance ?: return
        runCatching {
            crashlyticsSetCustomKeyStr?.invoke(instance, "last_error_tag", sanitizeKey(tag, 40))
            crashlyticsRecordException?.invoke(instance, error)
        }
    }

    @JvmStatic
    fun recordCrashBreadcrumb(message: String) {
        if (!BuildConfig.FIREBASE_ENABLED) return
        val instance = crashlyticsInstance ?: return
        val safe = message.trim().take(240)
        if (safe.isEmpty()) return
        runCatching { crashlyticsLog?.invoke(instance, safe) }
    }

    @JvmStatic
    fun setCustomKey(key: String, value: String) {
        if (!BuildConfig.FIREBASE_ENABLED) return
        val instance = crashlyticsInstance ?: return
        val safeKey = sanitizeKey(key, 40)
        if (safeKey.isEmpty()) return
        runCatching { crashlyticsSetCustomKeyStr?.invoke(instance, safeKey, value.take(100)) }
    }

    @JvmStatic
    fun startTrace(name: String): Any? {
        if (!BuildConfig.FIREBASE_ENABLED) return null
        val instance = perfInstance ?: return null
        val method = perfNewTrace ?: return null
        val safeName = sanitizeKey(name, 100)
        if (safeName.isEmpty()) return null
        return runCatching {
            val trace = method.invoke(instance, safeName) ?: return@runCatching null
            trace.javaClass.getMethod("start").invoke(trace)
            trace
        }.getOrNull()
    }

    @JvmStatic
    fun stopTrace(trace: Any?) {
        if (!BuildConfig.FIREBASE_ENABLED || trace == null) return
        runCatching { trace.javaClass.getMethod("stop").invoke(trace) }
    }

    internal fun sanitizeKey(raw: String, maxLen: Int): String {
        val cleaned = raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        if (cleaned.isEmpty()) return ""
        val prefixed = if (cleaned.first().isDigit()) "e_$cleaned" else cleaned
        return prefixed.take(maxLen)
    }
}
