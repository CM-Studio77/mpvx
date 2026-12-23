package com.cmstudio.player.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.cmstudio.player.BuildConfig
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.settings.DeepSettingsSearchIndex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PlaybackDiagnosticEntry(
    val timestampMs: Long,
    val level: String, // INFO, WARN, ERROR, VERBOSE
    val engine: String,
    val category: String,
    val message: String
)

data class AppStabilitySnapshot(
    val javaCrashCount: Int = 0,
    val nativeCrashCount: Int = 0,
    val anrCount: Int = 0,
    val lowMemCount: Int = 0,
    val sessionErrorCount: Int = 0,
    val sessionWarnCount: Int = 0,
    val latestExitSummary: String? = null,
    val lastCrashPreview: String? = null,
    val hasLastCrashFile: Boolean = false
)

/**
 * Thread-safe bounded ring buffer capturing runtime diagnostics, verbose trace logs,
 * engine/stream lifecycle events, crash reports, and developer log dumps (`mpvx_logs.txt`).
 */
object PlaybackDiagnosticsLog {

    private const val MAX_ENTRIES_NORMAL = 250
    private const val MAX_ENTRIES_VERBOSE = 1500
    private const val LOG_DIR_NAME = "logs"
    private const val LOG_EXPORT_FILE = "mpvx_logs.txt"
    private const val CRASH_FILE = "crash_last.txt"
    private const val UI_PUBLISH_THROTTLE_MS = 100L

    private val lock = Any()
    private val buffer = ArrayDeque<PlaybackDiagnosticEntry>(MAX_ENTRIES_NORMAL)
    private var lastUiPublishMs: Long = 0L

    private val urlCredsRegex = Regex("""([a-zA-Z][a-zA-Z0-9+.-]*://)([^/\s:@]+):([^/\s@]+)@""")
    private val sensitiveParamRegex = Regex("""(?i)([?&](?:token|apikey|api_key|api-key|key|password|pass|pwd|auth|authkey|passkey|pass_key|signature|sig|secret|cookie|session|access_token|refresh_token|client_secret|subdl_key|jwt|bearer|tok|t|s|x-amz-signature|x-amz-security-token)=)([^&\s]+)""")
    private val sensitiveHeaderRegex = Regex("""(?i)\b((?:proxy-authorization|authorization|cookie|set-cookie|x-api-key|x-emby-token|x-mediabrowser-token|x-auth-token|x-jellyfin-token|x-plex-token)\s*:\s*)([^\r\n;]+)""")
    private val standaloneBearerRegex = Regex("""(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{12,}""")
    private val apiKeyPatternRegex = Regex("""\b(?:sk-[A-Za-z0-9_-]{16,}|AIza[A-Za-z0-9_-]{20,}|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val sensitiveJsonFieldRegex = Regex("""(?i)("(?:AccessToken|Password|Pw|token|apiKey|api_key|secret|subdlApiKey|aiApiKey|torrServerAuth|refresh_token|client_secret|passkey|email|privateKey|signingKey|storePassword|keyPassword|Authorization)"\s*:\s*")([^"]+)(")""")

    private val threadTimeRegex = Regex("""^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+(.+?)\s*:\s?(.*)$""")
    private val slashTimeRegex = Regex("""^(\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)/(\d+)\s+([VDIWEF])/([^:]+):\s?(.*)$""")
    private val classicTimeRegex = Regex("""^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+([VDIWEF])/([^\(]+)\(\s*(\d+)\):\s?(.*)$""")

    @Volatile
    var verboseEnabled: Boolean = false
        private set

    private val _entries = MutableStateFlow<List<PlaybackDiagnosticEntry>>(emptyList())
    val entries: StateFlow<List<PlaybackDiagnosticEntry>> = _entries.asStateFlow()

    fun setVerboseEnabled(enabled: Boolean) {
        val prev = verboseEnabled
        verboseEnabled = enabled
        if (enabled && !prev) {
            info("LOG", "CONFIG", "Verbose logging enabled (buffer capacity=$MAX_ENTRIES_VERBOSE)")
        } else if (!enabled && prev) {
            info("LOG", "CONFIG", "Verbose logging disabled")
        }
    }

    fun redactSensitiveInfo(raw: String): String {
        if (raw.isEmpty()) return raw
        return raw
            .replace(urlCredsRegex, "$1***:***@")
            .replace(sensitiveParamRegex, "$1***")
            .replace(sensitiveHeaderRegex, "$1***")
            .replace(standaloneBearerRegex, "$1 ***")
            .replace(apiKeyPatternRegex, "***")
            .replace(sensitiveJsonFieldRegex, "$1***$3")
            .replace(emailRegex, "***@***")
    }

    fun collectAppStabilitySnapshot(context: Context): AppStabilitySnapshot {
        val appCtx = context.applicationContext
        var javaCrashes = 0
        var nativeCrashes = 0
        var anrs = 0
        var lowMem = 0
        var latestSummary: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val exits = am?.getHistoricalProcessExitReasons(appCtx.packageName, 0, 20).orEmpty()
                val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)
                exits.forEach { info ->
                    when (info.reason) {
                        ApplicationExitInfo.REASON_CRASH -> {
                            javaCrashes++
                            if (latestSummary == null) {
                                latestSummary = "App crash • ${fmt.format(Date(info.timestamp))}"
                            }
                        }
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> {
                            nativeCrashes++
                            if (latestSummary == null) {
                                latestSummary = "Native crash • ${fmt.format(Date(info.timestamp))}"
                            }
                        }
                        ApplicationExitInfo.REASON_ANR -> {
                            anrs++
                            if (latestSummary == null) {
                                latestSummary = "ANR • ${fmt.format(Date(info.timestamp))}"
                            }
                        }
                        ApplicationExitInfo.REASON_LOW_MEMORY -> {
                            lowMem++
                            if (latestSummary == null) {
                                latestSummary = "Low-memory exit • ${fmt.format(Date(info.timestamp))}"
                            }
                        }
                    }
                }
            }
        }

        val snapshot = snapshotEntries()
        val errCount = snapshot.count { it.level == "ERROR" }
        val warnCount = snapshot.count { it.level == "WARN" }
        val crashRaw = readLastCrashReport(appCtx)?.let { redactSensitiveInfo(it) }
        val preview = crashRaw?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.take(3)
            ?.joinToString(" • ")

        return AppStabilitySnapshot(
            javaCrashCount = javaCrashes,
            nativeCrashCount = nativeCrashes,
            anrCount = anrs,
            lowMemCount = lowMem,
            sessionErrorCount = errCount,
            sessionWarnCount = warnCount,
            latestExitSummary = latestSummary,
            lastCrashPreview = preview,
            hasLastCrashFile = !crashRaw.isNullOrBlank()
        )
    }

    fun snapshotEntries(): List<PlaybackDiagnosticEntry> = synchronized(lock) {
        buffer.toList().asReversed()
    }

    fun syncSubscribers() {
        _entries.value = snapshotEntries()
    }

    fun record(
        level: String,
        engine: String,
        category: String,
        message: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cap = if (verboseEnabled) MAX_ENTRIES_VERBOSE else MAX_ENTRIES_NORMAL
        val normalizedLevel = level.uppercase(Locale.ROOT)
        val entry = PlaybackDiagnosticEntry(
            timestampMs = timestampMs,
            level = normalizedLevel,
            engine = engine,
            category = category,
            message = redactSensitiveInfo(message.trim())
        )
        var publishedSnapshot: List<PlaybackDiagnosticEntry>? = null
        synchronized(lock) {
            while (buffer.size >= cap) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            val nowMono = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)
            // Throttle UI StateFlow snapshot copies across ALL levels so error/warn bursts from
            // corrupt media or libmpv cannot starve the Main thread or trigger GC ANRs.
            val allowImmediate = _entries.subscriptionCount.value == 0 ||
                nowMono == 0L ||
                (nowMono - lastUiPublishMs) >= UI_PUBLISH_THROTTLE_MS
            if (allowImmediate) {
                lastUiPublishMs = nowMono
                publishedSnapshot = buffer.toList().asReversed()
            }
        }
        publishedSnapshot?.let { _entries.value = it }
    }

    fun verbose(engine: String, category: String, message: String) {
        if (!verboseEnabled) return
        record("VERBOSE", engine, category, message)
    }

    fun info(engine: String, category: String, message: String) =
        record("INFO", engine, category, message)

    fun warn(engine: String, category: String, message: String) =
        record("WARN", engine, category, message)

    fun error(engine: String, category: String, message: String) =
        record("ERROR", engine, category, message)

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    @JvmStatic
    fun recordCrashSync(context: Context?, threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stack = redactSensitiveInfo(sw.toString()).take(128 * 1024)
        val msg = "Uncaught exception on thread '$threadName': ${throwable.javaClass.simpleName}: ${throwable.message ?: ""}"
        record("ERROR", "CRASH", "UNCAUGHT", msg)
        if (context == null) return
        runCatching {
            val dir = File(context.applicationContext.cacheDir, LOG_DIR_NAME).apply { mkdirs() }
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
            val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
            File(dir, CRASH_FILE).writeText(
                buildString {
                    appendLine("Timestamp: $ts")
                    appendLine("Thread: $threadName")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}, ABI=$abi)")
                    appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine()
                    appendLine(stack)
                }
            )
        }
    }

    fun readLastCrashReport(context: Context): String? {
        return runCatching {
            val file = File(File(context.applicationContext.cacheDir, LOG_DIR_NAME), CRASH_FILE)
            if (file.isFile && file.length() > 0L) {
                com.cmstudio.player.Utils.readFileTextBounded(file, 512 * 1024)
            } else {
                null
            }
        }.getOrNull()
    }

    fun clearLastCrashReport(context: Context): Boolean {
        return runCatching {
            val file = File(File(context.applicationContext.cacheDir, LOG_DIR_NAME), CRASH_FILE)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }

    fun formatReport(): String {
        val snapshot = snapshotEntries()
        if (snapshot.isEmpty()) return "No playback diagnostic events recorded in this session."
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return buildString {
            appendLine("MPVX Playback Diagnostics (${snapshot.size} events, verbose=$verboseEnabled)")
            appendLine("==========================================")
            snapshot.forEach { e ->
                appendLine("[${fmt.format(Date(e.timestampMs))}] ${e.level} [${e.engine}/${e.category}] ${e.message}")
            }
        }
    }

    fun parseProcessLogLines(raw: String): List<PlaybackDiagnosticEntry> {
        if (raw.isBlank()) return emptyList()
        val now = System.currentTimeMillis()
        val out = ArrayList<PlaybackDiagnosticEntry>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trimEnd()
            if (trimmed.isEmpty() || trimmed.startsWith("---")) return@forEach
            val clean = redactSensitiveInfo(trimmed)
            val m1 = threadTimeRegex.matchEntire(clean)
            if (m1 != null) {
                out += PlaybackDiagnosticEntry(
                    timestampMs = now,
                    level = mapLogcatLevel(m1.groupValues[4]),
                    engine = "LOGCAT",
                    category = m1.groupValues[5].trim(),
                    message = "${m1.groupValues[1]} | ${m1.groupValues[6]}"
                )
                return@forEach
            }
            val m2 = slashTimeRegex.matchEntire(clean)
            if (m2 != null) {
                out += PlaybackDiagnosticEntry(
                    timestampMs = now,
                    level = mapLogcatLevel(m2.groupValues[4]),
                    engine = "LOGCAT",
                    category = m2.groupValues[5].trim(),
                    message = "${m2.groupValues[1]} | ${m2.groupValues[6]}"
                )
                return@forEach
            }
            val m3 = classicTimeRegex.matchEntire(clean)
            if (m3 != null) {
                out += PlaybackDiagnosticEntry(
                    timestampMs = now,
                    level = mapLogcatLevel(m3.groupValues[2]),
                    engine = "LOGCAT",
                    category = m3.groupValues[3].trim(),
                    message = "${m3.groupValues[1]} | ${m3.groupValues[5]}"
                )
                return@forEach
            }
            out += PlaybackDiagnosticEntry(
                timestampMs = now,
                level = "INFO",
                engine = "LOGCAT",
                category = "SYSTEM",
                message = clean
            )
        }
        return out
    }

    private fun mapLogcatLevel(code: String): String = when (code.uppercase(Locale.ROOT)) {
        "E", "F" -> "ERROR"
        "W" -> "WARN"
        "V", "D" -> "VERBOSE"
        else -> "INFO"
    }

    fun buildDumpFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "mpvx_logs_$stamp.txt"
    }

    fun saveDumpToUri(context: Context, uri: Uri, content: String): Boolean {
        return runCatching {
            context.applicationContext.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(redactSensitiveInfo(content).toByteArray(Charsets.UTF_8))
                os.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun buildFullDiagnosticDump(context: Context): String {
        val appCtx = context.applicationContext
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val sysReport = runCatching { DeepSettingsSearchIndex.collectSystemStats(appCtx).formatReport() }
            .getOrDefault("System stats unavailable")
        val stability = runCatching { collectAppStabilitySnapshot(appCtx) }.getOrNull()
        val crash = readLastCrashReport(appCtx)
        val processLogs = runCatching {
            DeepSettingsSearchIndex.collectOwnProcessLogs(if (verboseEnabled) 500 else 150)
        }.getOrDefault("Process logs unavailable")

        return redactSensitiveInfo(buildString {
            appendLine("MPVX Player Diagnostic Log Dump")
            appendLine("===============================")
            appendLine("Generated: $now")
            appendLine("Verbose Logging: ${if (AppSettings.verboseLogging.value || verboseEnabled) "ENABLED" else "DISABLED"}")
            appendLine("Active Engine Setting: ${AppSettings.defaultEngine.value} (HW priority=${AppSettings.decoderPriority.value})")
            appendLine("Seekbar Style: ${AppSettings.seekbarStyle.value} | HUD Theme: ${AppSettings.playerControlsTheme.value}")
            appendLine("Auto-Fetch Stream Subtitles: ${AppSettings.autoFetchStreamSubtitles.value} | Auto-Download Online: ${AppSettings.autoDownloadOnlineSubtitles.value}")
            if (stability != null) {
                appendLine()
                appendLine("Stability Summary (On-Device)")
                appendLine("-----------------------------")
                appendLine("Java Crashes: ${stability.javaCrashCount} | Native Crashes: ${stability.nativeCrashCount} | ANRs: ${stability.anrCount} | OOM Exits: ${stability.lowMemCount}")
                appendLine("Session Errors: ${stability.sessionErrorCount} | Session Warnings: ${stability.sessionWarnCount}")
                stability.latestExitSummary?.let { appendLine("Latest OS Exit: $it") }
            }
            appendLine()
            appendLine(sysReport)
            if (!crash.isNullOrBlank()) {
                appendLine()
                appendLine("Last Captured Uncaught Crash")
                appendLine("----------------------------")
                appendLine(crash.trimEnd())
            }
            appendLine()
            appendLine(formatReport().trimEnd())
            appendLine()
            appendLine("Process Logcat Snapshot")
            appendLine("-----------------------")
            appendLine(processLogs)
        })
    }

    fun exportDumpFile(context: Context): File {
        val appCtx = context.applicationContext
        val dir = File(appCtx.cacheDir, LOG_DIR_NAME).apply { mkdirs() }
        val file = File(dir, LOG_EXPORT_FILE)
        file.writeText(buildFullDiagnosticDump(appCtx))
        return file
    }
}
