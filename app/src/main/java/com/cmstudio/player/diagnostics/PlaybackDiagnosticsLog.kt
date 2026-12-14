package com.cmstudio.player.diagnostics

import android.content.Context
import android.os.Build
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

    private val lock = Any()
    private val buffer = ArrayDeque<PlaybackDiagnosticEntry>(MAX_ENTRIES_NORMAL)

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

    fun record(
        level: String,
        engine: String,
        category: String,
        message: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cap = if (verboseEnabled) MAX_ENTRIES_VERBOSE else MAX_ENTRIES_NORMAL
        val entry = PlaybackDiagnosticEntry(
            timestampMs = timestampMs,
            level = level.uppercase(Locale.ROOT),
            engine = engine,
            category = category,
            message = message.trim()
        )
        synchronized(lock) {
            while (buffer.size >= cap) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _entries.value = buffer.toList().asReversed()
        }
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
        val stack = sw.toString()
        val msg = "Uncaught exception on thread '$threadName': ${throwable.javaClass.simpleName}: ${throwable.message ?: ""}"
        record("ERROR", "CRASH", "UNCAUGHT", msg)
        if (context == null) return
        runCatching {
            val dir = File(context.applicationContext.cacheDir, LOG_DIR_NAME).apply { mkdirs() }
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
            File(dir, CRASH_FILE).writeText(
                buildString {
                    appendLine("Timestamp: $ts")
                    appendLine("Thread: $threadName")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})")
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

    fun formatReport(): String {
        val snapshot = _entries.value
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

    fun buildFullDiagnosticDump(context: Context): String {
        val appCtx = context.applicationContext
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val sysReport = runCatching { DeepSettingsSearchIndex.collectSystemStats(appCtx).formatReport() }
            .getOrDefault("System stats unavailable")
        val crash = readLastCrashReport(appCtx)
        val processLogs = runCatching {
            DeepSettingsSearchIndex.collectOwnProcessLogs(if (verboseEnabled) 500 else 150)
        }.getOrDefault("Process logs unavailable")

        return buildString {
            appendLine("MPVX Player Diagnostic Log Dump")
            appendLine("===============================")
            appendLine("Generated: $now")
            appendLine("Verbose Logging: ${if (AppSettings.verboseLogging.value || verboseEnabled) "ENABLED" else "DISABLED"}")
            appendLine("Active Engine Setting: ${AppSettings.defaultEngine.value} (HW priority=${AppSettings.decoderPriority.value})")
            appendLine("Seekbar Style: ${AppSettings.seekbarStyle.value} | HUD Theme: ${AppSettings.playerControlsTheme.value}")
            appendLine("Auto-Fetch Stream Subtitles: ${AppSettings.autoFetchStreamSubtitles.value} | Auto-Download Online: ${AppSettings.autoDownloadOnlineSubtitles.value}")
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
        }
    }

    fun exportDumpFile(context: Context): File {
        val appCtx = context.applicationContext
        val dir = File(appCtx.cacheDir, LOG_DIR_NAME).apply { mkdirs() }
        val file = File(dir, LOG_EXPORT_FILE)
        file.writeText(buildFullDiagnosticDump(appCtx))
        return file
    }
}
