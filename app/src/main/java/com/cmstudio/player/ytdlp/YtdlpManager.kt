package com.cmstudio.player.ytdlp

import android.content.Context
import android.os.Build
import android.os.Looper
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

data class YtdlpFormatOption(
    val formatId: String,
    val label: String,
    val ext: String,
    val height: Int,
    val fps: Int,
    val vcodec: String,
    val acodec: String,
    val tbrKbps: Double,
    val filesizeBytes: Long,
    val streamUrl: String,
    val pairedAudioUrl: String? = null,
    val isAudioOnly: Boolean = false,
    val isMuxed: Boolean = false,
    val httpHeaders: Map<String, String> = emptyMap()
)

data class YtdlpResolvedMedia(
    val originalUrl: String,
    val title: String,
    val uploader: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val defaultVideoUrl: String,
    val defaultAudioUrl: String?,
    val httpHeaders: Map<String, String>,
    val formats: List<YtdlpFormatOption>
)

data class YtdlpPlaylistEntry(
    val index: Int,
    val id: String,
    val title: String,
    val webpageUrl: String,
    val durationSec: Long,
    val uploader: String
)

data class YtdlpPlaylistResult(
    val originalUrl: String,
    val playlistTitle: String,
    val entries: List<YtdlpPlaylistEntry>
)

object YtdlpManager {
    private const val TAG = "YtdlpManager"
    private const val YTDL_DIR = "ytdl"

    // Skip yt-dlp subprocess overhead for direct media/manifest URLs.
    internal const val DIRECT_MEDIA_EXCLUDE =
        "%.m3u8|%.m3u|%.mpd|%.mp4|%.m4v|%.mkv|%.webm|%.ts|%.m2ts|%.mov|%.avi|" +
            "%.flv|%.wmv|%.mp3|%.m4a|%.aac|%.flac|%.wav|%.ogg|%.opus"

    private val directMediaExtensions = setOf(
        "m3u8", "m3u", "mpd", "mp4", "m4v", "mkv", "webm", "ts", "m2ts",
        "mov", "avi", "flv", "wmv", "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus"
    )

    private val portalHostTokens = listOf(
        "youtube.com", "youtu.be", "youtube-nocookie.com", "vimeo.com",
        "twitch.tv", "dailymotion.com", "dai.ly", "bilibili.com", "b23.tv",
        "twitter.com", "x.com", "reddit.com", "redd.it", "tiktok.com",
        "instagram.com", "facebook.com", "fb.watch", "soundcloud.com",
        "rumble.com", "odysee.com", "streamable.com", "Bandcamp.com".lowercase(Locale.ROOT)
    )

    @Volatile
    private var compatLoaded = false
    private val assetLock = Any()
    private const val MAX_PROCESS_STREAM_BYTES = 8 * 1024 * 1024

    data class ProcessStreamOutput(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val completed: Boolean
    )

    fun loadCompatIfNeeded() {
        if (compatLoaded || Build.VERSION.SDK_INT < 36) return
        compatLoaded = true
        runCatching { System.loadLibrary("android_compat") }
    }

    fun getYtdlDir(context: Context): File =
        File(context.filesDir, YTDL_DIR).apply { if (!exists()) mkdirs() }

    fun getExecutablePath(context: Context): String =
        File(context.applicationInfo.nativeLibraryDir, "libytdl.so").absolutePath

    fun isRuntimeInstalled(context: Context): Boolean {
        val ytdlFile = File(getYtdlDir(context), "yt-dlp")
        val pyZip = File(getYtdlDir(context), "python313.zip")
        val nativeBridge = File(getExecutablePath(context))
        return ytdlFile.isFile && pyZip.isFile && nativeBridge.isFile
    }

    fun isYtdlCandidateUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val rawHost = lower.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        val host = if (rawHost.startsWith("[")) rawHost.substringBefore("]") + "]" else rawHost.substringBefore(':')
        if (host == "127.0.0.1" || host == "localhost" || host == "[::1]") {
            return false
        }
        val withoutQuery = lower.substringBefore('?').substringBefore('#')
        val ext = withoutQuery.substringAfterLast('/', "").substringAfterLast('.', "")
        if (ext in directMediaExtensions) return false
        // Direct CDN playback endpoints (e.g. resolved googlevideo/videoplayback, direct /dl/ or /stream/ file IDs)
        // must play natively instead of spawning a blocking yt-dlp extraction.
        if (host == "googlevideo.com" || host.endsWith(".googlevideo.com") || withoutQuery.endsWith("/videoplayback")) return false
        if (portalHostTokens.any { tok -> host == tok || host.endsWith(".$tok") }) return true
        return ext in setOf("html", "htm", "php", "aspx") ||
            "/watch" in withoutQuery ||
            "/embed/" in withoutQuery
    }

    @JvmOverloads
    fun buildYtdlFormatSelector(
        maxHeight: Int,
        codecPreference: String = "AUTO",
        preferHdr: Boolean = false
    ): String {
        if (maxHeight == 0) {
            return "bestaudio/best"
        }
        val codecFilter = when (codecPreference.trim().uppercase(Locale.ROOT)) {
            "H264", "AVC" -> "[vcodec^=avc1]"
            "HEVC", "H265" -> "[vcodec^=hev1]"
            "VP9" -> "[vcodec^=vp9]"
            "AV1" -> "[vcodec^=av01]"
            else -> ""
        }
        val hdrFilter = if (preferHdr) "[dynamic_range!=SDR]" else ""
        return when {
            maxHeight > 0 && hdrFilter.isNotEmpty() ->
                "bestvideo${codecFilter}${hdrFilter}[height<=${maxHeight}]+bestaudio/bestvideo${codecFilter}[height<=${maxHeight}]+bestaudio/best[height<=${maxHeight}]/best"
            maxHeight > 0 ->
                "bestvideo${codecFilter}[height<=${maxHeight}]+bestaudio/best[height<=${maxHeight}]/bestvideo[height<=${maxHeight}]+bestaudio/best"
            hdrFilter.isNotEmpty() ->
                "bestvideo${codecFilter}${hdrFilter}+bestaudio/bestvideo${codecFilter}+bestaudio/best"
            codecFilter.isNotEmpty() ->
                "bestvideo${codecFilter}+bestaudio/bestvideo+bestaudio/best"
            else ->
                "bestvideo+bestaudio/best"
        }
    }

    suspend fun ensureAssetsCopied(context: Context) = withContext(Dispatchers.IO) {
        val ytdlDir = getYtdlDir(context)
        val appFiles = context.filesDir
        val assetsList = arrayOf("yt-dlp", "setup.py", "wrapper", "python313.zip")
        for (name in assetsList) {
            copyAssetFile(context, "ytdl/$name", File(ytdlDir, name))
        }
        copyAssetFile(context, "cacert.pem", File(appFiles, "cacert.pem"))
        runCatching { File(ytdlDir, "wrapper").setExecutable(true) }
    }

    private fun copyAssetFile(context: Context, assetPath: String, outFile: File): Boolean {
        return synchronized(assetLock) {
            try {
                val expectedLen = runCatching { context.assets.openFd(assetPath).use { it.length } }.getOrDefault(-1L)
                if (outFile.isFile && ((expectedLen > 0L && outFile.length() == expectedLen) || (expectedLen <= 0L && outFile.length() > 0L))) {
                    return@synchronized true
                }
                context.assets.open(assetPath).use { input ->
                    outFile.parentFile?.mkdirs()
                    val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                    if (!tmpFile.renameTo(outFile)) {
                        tmpFile.copyTo(outFile, overwrite = true)
                        tmpFile.delete()
                    }
                    true
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Asset copy skipped for $assetPath: ${t.message}")
                false
            }
        }
    }

    fun prepareEnvironment(context: Context, includeScriptTarget: Boolean = true): Map<String, String> {
        val appCtx = context.applicationContext
        loadCompatIfNeeded()
        val nativeLibDir = appCtx.applicationInfo.nativeLibraryDir
        val ytdlDir = getYtdlDir(appCtx).absolutePath
        val ytDlpScriptPath = File(ytdlDir, "yt-dlp").absolutePath
        val pythonPath = File(nativeLibDir, "libpython.so").absolutePath
        val cacertPath = File(appCtx.filesDir, "cacert.pem").absolutePath

        if (!File(ytDlpScriptPath).isFile || !File(ytdlDir, "python313.zip").isFile) {
            arrayOf("yt-dlp", "setup.py", "wrapper", "python313.zip").forEach { name ->
                copyAssetFile(appCtx, "ytdl/$name", File(ytdlDir, name))
            }
            copyAssetFile(appCtx, "cacert.pem", File(cacertPath))
        }

        val currentPath = runCatching { Os.getenv("PATH") }.getOrNull().orEmpty()
        val currentLd = runCatching { Os.getenv("LD_LIBRARY_PATH") }.getOrNull().orEmpty()
        val envMap = linkedMapOf(
            "YTDL_PYTHON" to pythonPath,
            "PYTHONHOME" to ytdlDir,
            "PYTHONPATH" to "$ytdlDir/python313.zip:$ytdlDir:$nativeLibDir",
            "SSL_CERT_FILE" to cacertPath,
            "PATH" to if (currentPath.isBlank()) nativeLibDir else "$nativeLibDir:$currentPath",
            "LD_LIBRARY_PATH" to if (currentLd.isBlank()) nativeLibDir else "$nativeLibDir:$currentLd"
        )
        if (includeScriptTarget) {
            envMap["YTDL_SCRIPT"] = ytDlpScriptPath
        }
        // Return env map strictly for ProcessBuilder.environment(); never mutate live process env via Os.setenv().
        return envMap
    }

    /**
     * Generates environment + libmpv options dictionary so libmpv's ytdl_hook delegates
     * extraction cleanly through our native libytdl.so -> libpython.so bridge.
     */
    fun isPlaylistUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return false
        return ("youtube.com" in lower || "youtu.be" in lower) && ("list=" in lower || "/playlist" in lower) ||
            "/sets/" in lower ||
            "/playlist" in lower
    }

    internal fun sanitizeHeaderParam(raw: String): String =
        raw.replace(Regex("[\\r\\n]+"), " ").trim()

    private fun MutableList<String>.appendAuthCliArgs(
        cookiesPath: String,
        userAgent: String,
        referer: String
    ) {
        val cleanCookies = sanitizeHeaderParam(cookiesPath)
        if (cleanCookies.isNotEmpty() && File(cleanCookies).isFile) {
            add("--cookies"); add(cleanCookies)
        }
        val cleanUa = sanitizeHeaderParam(userAgent)
        if (cleanUa.isNotEmpty()) {
            add("--user-agent"); add(cleanUa)
        }
        val cleanRef = sanitizeHeaderParam(referer)
        if (cleanRef.isNotEmpty()) {
            add("--referer"); add(cleanRef)
        }
    }

    private fun escapeMpvYtdlValue(raw: String): String =
        raw.replace("\\", "\\\\").replace(",", "\\,")

    private fun isSafeHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("-")) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    @JvmOverloads
    fun buildMpvRawYtdlOptions(
        cookiesPath: String = "",
        userAgent: String = "",
        referer: String = "",
        allowPlaylist: Boolean = false,
        writeSubs: Boolean = true,
        writeAutoSubs: Boolean = false,
        geoBypass: Boolean = false,
        proxyUrl: String = ""
    ): String {
        val parts = mutableListOf<String>()
        if (!allowPlaylist) {
            parts += "no-playlist="
        }
        if (writeSubs) {
            parts += "write-subs="
        }
        if (writeAutoSubs) {
            parts += "write-auto-subs="
        }
        if (geoBypass) {
            parts += "geo-bypass="
        }
        val cleanProxy = sanitizeHeaderParam(proxyUrl)
        if (cleanProxy.isNotEmpty()) {
            parts += "proxy=${escapeMpvYtdlValue(cleanProxy)}"
        }
        val cleanCookies = sanitizeHeaderParam(cookiesPath)
        if (cleanCookies.isNotEmpty() && File(cleanCookies).isFile) {
            parts += "cookies=${escapeMpvYtdlValue(cleanCookies)}"
        }
        val cleanUa = sanitizeHeaderParam(userAgent)
        if (cleanUa.isNotEmpty()) {
            parts += "user-agent=${escapeMpvYtdlValue(cleanUa)}"
        }
        val cleanRef = sanitizeHeaderParam(referer)
        if (cleanRef.isNotEmpty()) {
            parts += "referer=${escapeMpvYtdlValue(cleanRef)}"
        }
        return parts.joinToString(",")
    }

    @JvmOverloads
    fun buildMpvYtdlOptions(
        context: Context,
        maxHeight: Int = -1,
        codecPreference: String = "AUTO",
        cookiesPath: String = "",
        userAgent: String = "",
        referer: String = "",
        preferHdr: Boolean = false,
        writeSubs: Boolean = true,
        writeAutoSubs: Boolean = false,
        geoBypass: Boolean = false,
        allowPlaylist: Boolean = false,
        proxyUrl: String = ""
    ): Map<String, String> {
        val appCtx = context.applicationContext
        prepareEnvironment(appCtx, includeScriptTarget = true)
        val ytdlBinaryPath = getExecutablePath(appCtx)
        val ytdlScriptExists = File(getYtdlDir(appCtx), "yt-dlp").isFile
        val bridgeExists = File(ytdlBinaryPath).isFile
        if (!ytdlScriptExists || !bridgeExists) {
            return mapOf("ytdl" to "no")
        }
        val expectedConf = "ytdl_path=$ytdlBinaryPath\nall_formats=yes\nexclude=$DIRECT_MEDIA_EXCLUDE\n"
        runCatching {
            val scriptOptsDir = File(appCtx.filesDir, "mpv/script-opts").apply { mkdirs() }
            val confFile = File(scriptOptsDir, "ytdl_hook.conf")
            if (!confFile.isFile || confFile.readText() != expectedConf) {
                confFile.writeText(expectedConf)
            }
            val legacyScriptOpts = File(appCtx.filesDir, "script-opts").apply { mkdirs() }
            val legacyConf = File(legacyScriptOpts, "ytdl_hook.conf")
            if (!legacyConf.isFile || legacyConf.readText() != expectedConf) {
                legacyConf.writeText(expectedConf)
            }
        }
        val rawOpts = buildMpvRawYtdlOptions(
            cookiesPath = cookiesPath,
            userAgent = userAgent,
            referer = referer,
            allowPlaylist = allowPlaylist,
            writeSubs = writeSubs,
            writeAutoSubs = writeAutoSubs,
            geoBypass = geoBypass,
            proxyUrl = proxyUrl
        )
        return linkedMapOf(
            "ytdl" to "yes",
            "ytdl-path" to ytdlBinaryPath,
            "script-opts-append" to "ytdl_hook-ytdl_path=$ytdlBinaryPath,ytdl_hook-exclude=$DIRECT_MEDIA_EXCLUDE",
            "ytdl-format" to buildYtdlFormatSelector(maxHeight, codecPreference, preferHdr),
            "ytdl-raw-options" to rawOpts
        )
    }

    private fun readStreamBounded(input: InputStream, maxBytes: Int = MAX_PROCESS_STREAM_BYTES): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            val toWrite = minOf(read, maxBytes - total)
            if (toWrite > 0) {
                out.write(buf, 0, toWrite)
                total += toWrite
            }
            if (total >= maxBytes) {
                // Keep draining remaining pipe bytes so child never blocks in write()
                while (input.read(buf) > 0) { /* discard excess */ }
                break
            }
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    private fun destroyProcessQuietly(process: Process?) {
        if (process == null) return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (process.isAlive) process.destroyForcibly()
            } else {
                process.destroy()
            }
        }
    }

    private fun waitForProcessBounded(process: Process, timeoutSec: Long): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            return process.waitFor(timeoutSec, TimeUnit.SECONDS)
        }
        val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec)
        while (true) {
            val exited = runCatching {
                process.exitValue()
                true
            }.getOrDefault(false)
            if (exited) return true
            if (System.nanoTime() >= deadlineNs) return false
            Thread.sleep(100L)
        }
    }

    /**
     * Drains stdout and stderr concurrently before waiting for exit up to [timeoutSec],
     * eliminating 64 KB OS pipe deadlocks and destroying timed-out/cancelled processes.
     */
    suspend fun readProcessStreams(
        process: Process,
        timeoutSec: Long = 35L
    ): ProcessStreamOutput = coroutineScope {
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) destroyProcessQuietly(process)
        }
        try {
            val stdoutJob = async(Dispatchers.IO) { readStreamBounded(process.inputStream) }
            val stderrJob = async(Dispatchers.IO) { readStreamBounded(process.errorStream) }
            val completed = runInterruptible(Dispatchers.IO) {
                waitForProcessBounded(process, timeoutSec)
            }
            if (!completed) {
                destroyProcessQuietly(process)
                runCatching { process.inputStream.close() }
                runCatching { process.errorStream.close() }
                val outText = runCatching { stdoutJob.await() }.getOrDefault("")
                val errText = runCatching { stderrJob.await() }.getOrDefault("")
                return@coroutineScope ProcessStreamOutput(
                    exitCode = -1,
                    stdout = outText,
                    stderr = errText,
                    completed = false
                )
            }
            val outText = stdoutJob.await()
            val errText = stderrJob.await()
            ProcessStreamOutput(
                exitCode = runCatching { process.exitValue() }.getOrDefault(-1),
                stdout = outText,
                stderr = errText,
                completed = true
            )
        } finally {
            completionHandle?.dispose()
            destroyProcessQuietly(process)
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
            runCatching { process.outputStream.close() }
        }
    }

    suspend fun extractMediaFormats(
        context: Context,
        url: String,
        cookiesPath: String = "",
        userAgent: String = "",
        referer: String = ""
    ): Result<YtdlpResolvedMedia> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty URL"))
        }
        ensureAssetsCopied(appCtx)
        val env = prepareEnvironment(appCtx, includeScriptTarget = true)
        val ytdlBinary = getExecutablePath(appCtx)
        if (!File(ytdlBinary).isFile) {
            return@withContext Result.failure(IllegalStateException("yt-dlp native runner unavailable on this device"))
        }
        if (!isSafeHttpUrl(cleanUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Only http:// or https:// URLs are supported"))
        }
        try {
            val cmd = buildList {
                add(ytdlBinary)
                add("--ignore-config")
                add("--dump-single-json")
                add("--no-warnings")
                add("--no-playlist")
                add("--skip-download")
                appendAuthCliArgs(cookiesPath, userAgent, referer)
                add("--")
                add(cleanUrl)
            }
            val pb = ProcessBuilder(cmd)
                .directory(getYtdlDir(appCtx))
                .redirectErrorStream(false)
            pb.environment().putAll(env)
            val process = pb.start()

            val result = readProcessStreams(process, timeoutSec = 35L)
            if (!result.completed) {
                return@withContext Result.failure(IllegalStateException("yt-dlp timed out while resolving URL"))
            }
            if (result.exitCode != 0 || result.stdout.isBlank()) {
                val msg = result.stderr.lineSequence().lastOrNull { it.isNotBlank() } ?: "Exit code ${result.exitCode}"
                return@withContext Result.failure(IllegalStateException(msg))
            }
            val parsed = parseDumpJson(result.stdout, cleanUrl)
                ?: return@withContext Result.failure(IllegalStateException("No playable video streams found for URL"))
            val extraHeaders = linkedMapOf<String, String>().apply {
                putAll(parsed.httpHeaders)
                if (sanitizeHeaderParam(userAgent).isNotEmpty() && keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    put("User-Agent", sanitizeHeaderParam(userAgent))
                }
                if (sanitizeHeaderParam(referer).isNotEmpty() && keys.none { it.equals("Referer", ignoreCase = true) }) {
                    put("Referer", sanitizeHeaderParam(referer))
                }
            }
            Result.success(if (extraHeaders != parsed.httpHeaders) parsed.copy(httpHeaders = extraHeaders) else parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun extractPlaylistEntries(
        context: Context,
        url: String,
        cookiesPath: String = "",
        userAgent: String = "",
        referer: String = ""
    ): Result<YtdlpPlaylistResult> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty URL"))
        }
        ensureAssetsCopied(appCtx)
        val env = prepareEnvironment(appCtx, includeScriptTarget = true)
        val ytdlBinary = getExecutablePath(appCtx)
        if (!File(ytdlBinary).isFile) {
            return@withContext Result.failure(IllegalStateException("yt-dlp native runner unavailable on this device"))
        }
        if (!isSafeHttpUrl(cleanUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Only http:// or https:// URLs are supported"))
        }
        try {
            val cmd = buildList {
                add(ytdlBinary)
                add("--ignore-config")
                add("--flat-playlist")
                add("--dump-json")
                add("--no-warnings")
                add("--skip-download")
                appendAuthCliArgs(cookiesPath, userAgent, referer)
                add("--")
                add(cleanUrl)
            }
            val pb = ProcessBuilder(cmd)
                .directory(getYtdlDir(appCtx))
                .redirectErrorStream(false)
            pb.environment().putAll(env)
            val process = pb.start()
            val result = readProcessStreams(process, timeoutSec = 35L)
            if (!result.completed) {
                return@withContext Result.failure(IllegalStateException("yt-dlp playlist extraction timed out"))
            }
            if (result.exitCode != 0 && result.stdout.isBlank()) {
                val msg = result.stderr.lineSequence().lastOrNull { it.isNotBlank() } ?: "Exit code ${result.exitCode}"
                return@withContext Result.failure(IllegalStateException(msg))
            }
            val parsed = parsePlaylistNdjson(result.stdout, cleanUrl)
            if (parsed.entries.isEmpty()) {
                Result.failure(IllegalStateException("No playlist entries found"))
            } else {
                Result.success(parsed)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun parsePlaylistNdjson(
        rawNdjson: String,
        originalUrl: String,
        defaultPlaylistTitle: String = "Playlist"
    ): YtdlpPlaylistResult {
        val entries = mutableListOf<YtdlpPlaylistEntry>()
        var detectedTitle = defaultPlaylistTitle
        rawNdjson.lineSequence().forEachIndexed { rawIdx, rawLine ->
            val trimmed = rawLine.trim()
            if (!trimmed.startsWith("{")) return@forEachIndexed
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return@forEachIndexed
            obj.optString("playlist_title").trim().takeIf { it.isNotEmpty() }?.let {
                detectedTitle = it
            }
            val id = obj.optString("id").trim()
            val ieKey = obj.optString("ie_key").trim().lowercase(Locale.ROOT)
            val rawUrl = obj.optString("webpage_url").trim()
                .ifBlank { obj.optString("url").trim() }
            val resolvedUrl = when {
                rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
                id.isNotEmpty() && ("youtube" in ieKey || "youtube" in originalUrl.lowercase(Locale.ROOT) || "youtu.be" in originalUrl.lowercase(Locale.ROOT)) ->
                    "https://www.youtube.com/watch?v=$id"
                rawUrl.isNotEmpty() -> rawUrl
                else -> ""
            }
            if (resolvedUrl.isBlank()) return@forEachIndexed
            val entryTitle = obj.optString("title").trim().ifBlank { "Item ${entries.size + 1}" }
            val durationSec = obj.optLong("duration", 0L).coerceAtLeast(0L)
            val uploader = obj.optString("uploader").ifBlank { obj.optString("channel") }.trim()
            entries += YtdlpPlaylistEntry(
                index = entries.size,
                id = id.ifBlank { resolvedUrl.hashCode().toString() },
                title = entryTitle,
                webpageUrl = resolvedUrl,
                durationSec = durationSec,
                uploader = uploader
            )
        }
        return YtdlpPlaylistResult(
            originalUrl = originalUrl,
            playlistTitle = detectedTitle,
            entries = entries
        )
    }

    fun parseDumpJson(jsonRaw: String, originalUrl: String): YtdlpResolvedMedia? {
        return runCatching {
            val trimmed = jsonRaw.trim()
            val startIdx = trimmed.indexOf('{')
            if (startIdx < 0) return null
            val root = JSONObject(trimmed.substring(startIdx))

            // Handle playlist-wrapped single entry cleanly
            val mediaObj = if (root.has("entries") && !root.has("formats") && !root.has("url")) {
                val entries = root.optJSONArray("entries")
                if (entries != null && entries.length() > 0) entries.optJSONObject(0) ?: root else root
            } else {
                root
            }

            val title = mediaObj.optString("title").ifBlank {
                com.cmstudio.player.net.StreamTitleResolver.resolveBestTitle(null, originalUrl, null, fallback = "Video")
            }
            val uploader = mediaObj.optString("uploader").ifBlank { mediaObj.optString("channel") }
            val durationSec = mediaObj.optLong("duration", 0L).coerceAtLeast(0L)
            val thumb = mediaObj.optString("thumbnail")
            val topHeaders = parseHeadersJson(mediaObj.optJSONObject("http_headers"))

            val formatsArr = mediaObj.optJSONArray("formats") ?: JSONArray()
            val parsedRaw = mutableListOf<YtdlpFormatOption>()
            for (i in 0 until formatsArr.length()) {
                val f = formatsArr.optJSONObject(i) ?: continue
                val streamUrl = f.optString("url").trim()
                if (streamUrl.isEmpty()) continue
                val proto = f.optString("protocol").lowercase(Locale.ROOT)
                if (proto.contains("mhtml") || proto == "storyboard") continue

                val ext = f.optString("ext").ifBlank { "mp4" }
                val vcodec = f.optString("vcodec").ifBlank { "none" }
                val acodec = f.optString("acodec").ifBlank { "none" }
                if (vcodec == "none" && acodec == "none" && ext == "mhtml") continue

                val height = f.optInt("height", 0).coerceAtLeast(0)
                val fps = f.optDouble("fps", 0.0).toInt().coerceAtLeast(0)
                val tbr = f.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0
                val sizeBytes = f.optLong("filesize", f.optLong("filesize_approx", 0L)).coerceAtLeast(0L)
                val isAudioOnly = vcodec.equals("none", ignoreCase = true) && !acodec.equals("none", ignoreCase = true)
                val isMuxed = !vcodec.equals("none", ignoreCase = true) && !acodec.equals("none", ignoreCase = true)
                val headers = parseHeadersJson(f.optJSONObject("http_headers")).ifEmpty { topHeaders }

                val label = when {
                    isAudioOnly -> {
                        val abr = f.optDouble("abr", tbr).toInt()
                        if (abr > 0) "Audio • ${abr}kbps ($ext)" else "Audio Only ($ext)"
                    }
                    height > 0 && fps > 35 -> "${height}p${fps} ($ext)"
                    height > 0 -> "${height}p ($ext)"
                    else -> f.optString("format_note").ifBlank { ext.uppercase(Locale.ROOT) }
                }
                parsedRaw += YtdlpFormatOption(
                    formatId = f.optString("format_id"),
                    label = label,
                    ext = ext,
                    height = height,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = acodec,
                    tbrKbps = tbr,
                    filesizeBytes = sizeBytes,
                    streamUrl = streamUrl,
                    isAudioOnly = isAudioOnly,
                    isMuxed = isMuxed,
                    httpHeaders = headers
                )
            }

            val bestAudio = parsedRaw
                .filter { it.isAudioOnly }
                .maxWithOrNull(compareBy<YtdlpFormatOption> { if (it.ext == "m4a" || it.ext == "aac") 1 else 0 }.thenBy { it.tbrKbps })

            val pairedVideoList = parsedRaw
                .filter { !it.isAudioOnly }
                .sortedWith(
                    compareByDescending<YtdlpFormatOption> { it.height }
                        .thenByDescending { if (it.isMuxed) 1 else 0 }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.tbrKbps }
                )
                .distinctBy { "${it.height}_${it.fps}_${it.ext}" }
                .map { opt ->
                    if (!opt.isMuxed && bestAudio != null) {
                        opt.copy(pairedAudioUrl = bestAudio.streamUrl)
                    } else {
                        opt
                    }
                }

            val finalFormats = buildList {
                addAll(pairedVideoList)
                if (bestAudio != null) add(bestAudio)
            }

            val topDirectUrl = mediaObj.optString("url").trim()
            val primaryFormat = pairedVideoList.firstOrNull { it.isMuxed && it.height >= 720 }
                ?: pairedVideoList.firstOrNull()
                ?: finalFormats.firstOrNull()

            val fallbackUrl = primaryFormat?.streamUrl ?: topDirectUrl
            if (fallbackUrl.isBlank()) return null

            YtdlpResolvedMedia(
                originalUrl = originalUrl,
                title = title,
                uploader = uploader,
                durationSec = durationSec,
                thumbnailUrl = thumb,
                defaultVideoUrl = fallbackUrl,
                defaultAudioUrl = primaryFormat?.pairedAudioUrl,
                httpHeaders = primaryFormat?.httpHeaders ?: topHeaders,
                formats = finalFormats
            )
        }.getOrNull()
    }

    private fun parseHeadersJson(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k)
            if (k.isNotBlank() && v.isNotBlank()) out[k] = v
        }
        return out
    }

    suspend fun runUpdate(context: Context, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (!com.cmstudio.player.BuildConfig.ENABLE_YTDLP_SELF_UPDATE) {
            onLog("Runtime self-updates are disabled in this Play-safe build. Update the app via Google Play.\n")
            return@withContext false
        }
        val appCtx = context.applicationContext
        ensureAssetsCopied(appCtx)
        val env = prepareEnvironment(appCtx, includeScriptTarget = false)
        val bridge = getExecutablePath(appCtx)
        val ytDlp = File(getYtdlDir(appCtx), "yt-dlp").absolutePath
        if (!File(bridge).isFile) {
            onLog("Native yt-dlp runner is not present.\n")
            return@withContext false
        }
        onLog("Updating yt-dlp...\n")
        var process: Process? = null
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) destroyProcessQuietly(process)
        }
        return@withContext try {
            val pb = ProcessBuilder(bridge, ytDlp, "--update")
                .directory(getYtdlDir(appCtx))
                .redirectErrorStream(true)
            pb.environment().apply {
                remove("YTDL_SCRIPT")
                putAll(env)
            }
            val started = pb.start().also { process = it }
            val readerJob = coroutineScope {
                val logReader = async(Dispatchers.IO) {
                    BufferedReader(InputStreamReader(started.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            onLog("$line\n")
                        }
                    }
                }
                val finished = runInterruptible(Dispatchers.IO) {
                    waitForProcessBounded(started, 120L)
                }
                if (!finished) {
                    destroyProcessQuietly(started)
                    runCatching { started.inputStream.close() }
                    onLog("Update timed out after 120s.\n")
                    return@coroutineScope false
                }
                logReader.await()
                started.exitValue() == 0
            }
            readerJob
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            onLog("Update error: ${t.message}\n")
            false
        } finally {
            completionHandle?.dispose()
            destroyProcessQuietly(process)
            runCatching { process?.inputStream?.close() }
        }
    }
}
