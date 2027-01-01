package com.cmstudio.player.download

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.cmstudio.player.net.MpvxOkHttpDataSource
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.network.NetworkPlaybackHeaders
import com.cmstudio.player.ytdlp.YtdlpManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class StreamDownloadEngine {
    DIRECT_HTTP,
    YTDLP
}

enum class StreamDownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class StreamDownloadItem(
    val id: String,
    val url: String,
    val title: String,
    val fileName: String,
    val engine: StreamDownloadEngine,
    val status: StreamDownloadStatus = StreamDownloadStatus.QUEUED,
    val formatSelector: String = "",
    val qualityHeight: Int = -1,
    val audioOnly: Boolean = false,
    val artworkUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val progressPercent: Float = 0f,
    val speedText: String = "",
    val detailText: String = "",
    val errorMessage: String = "",
    val outputUriString: String = "",
    val stagingPath: String = "",
    val eTag: String = "",
    val lastModified: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val isActive: Boolean
        get() = status == StreamDownloadStatus.QUEUED || status == StreamDownloadStatus.RUNNING

    val isTerminal: Boolean
        get() = status == StreamDownloadStatus.COMPLETED ||
            status == StreamDownloadStatus.FAILED ||
            status == StreamDownloadStatus.CANCELLED
}

/**
 * Persistent background stream downloader supporting direct HTTP/LAN/Jellyfin/TorrServer transfers
 * (with Range resume) as well as YouTube / extractor / HLS (.m3u8) / DASH (.mpd) downloads via yt-dlp.
 * Completed files are published cleanly to the public `Downloads/MPVX/` collection via MediaStore.
 */
object StreamDownloadManager {

    private const val TAG = "StreamDownloadManager"
    private const val PREFS_NAME = "mpvx_stream_downloads_v1"
    private const val KEY_QUEUE_JSON = "downloads_json"
    private const val PUBLIC_SUBFOLDER = "MPVX"
    private const val MAX_PERSISTED_ITEMS = 120

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Any()
    private val activeProcesses = ConcurrentHashMap<String, Process>()
    private val activeCalls = ConcurrentHashMap<String, okhttp3.Call>()
    private val controlFlags = ConcurrentHashMap<String, String>() // "PAUSE" | "CANCEL"
    @Volatile
    private var lastPersistMs = 0L

    fun hasPendingDownloads(): Boolean = synchronized(queueLock) {
        _downloads.value.any { it.status == StreamDownloadStatus.QUEUED }
    }

    fun pauseActive(context: Context) {
        val activeId = _activeTransferId.value
            ?: _downloads.value.firstOrNull { it.status == StreamDownloadStatus.RUNNING || it.status == StreamDownloadStatus.QUEUED }?.id
            ?: return
        pause(context, activeId)
    }

    @Volatile
    private var loadedFromDisk = false

    private val _downloads = MutableStateFlow<List<StreamDownloadItem>>(emptyList())
    val downloads: StateFlow<List<StreamDownloadItem>> = _downloads.asStateFlow()

    private val _activeTransferId = MutableStateFlow<String?>(null)
    val activeTransferId: StateFlow<String?> = _activeTransferId.asStateFlow()

    private val progressRegex = Regex("""(?i)\[download]\s+([0-9]+(?:\.[0-9]+)?)%(.*)""")
    private val destinationRegex = Regex("""(?i)\[download]\s+(?:Destination:\s+(.+)|(.+)\s+has already been downloaded)""")

    fun ensureInitialized(context: Context) {
        if (loadedFromDisk) return
        synchronized(queueLock) {
            if (loadedFromDisk) return
            val restored = loadFromPrefs(prefs(context)).map { item ->
                // Recover interrupted transfers safely on cold start
                if (item.status == StreamDownloadStatus.RUNNING) {
                    item.copy(status = StreamDownloadStatus.PAUSED, detailText = "Paused", speedText = "")
                } else {
                    item
                }
            }
            _downloads.value = restored
            loadedFromDisk = true
        }
    }

    fun decideEngine(
        url: String,
        explicitFormatSelector: String? = null,
        forceYtdlp: Boolean = false
    ): StreamDownloadEngine {
        if (forceYtdlp || !explicitFormatSelector.isNullOrBlank()) {
            return StreamDownloadEngine.YTDLP
        }
        val clean = url.trim().lowercase(Locale.ROOT)
        if (YtdlpManager.isYtdlCandidateUrl(url)) {
            return StreamDownloadEngine.YTDLP
        }
        val pathLower = clean.substringBefore('?').substringBefore('#')
        if (pathLower.endsWith(".m3u8") || pathLower.endsWith(".mpd") || ".m3u8?" in clean || ".mpd?" in clean) {
            return StreamDownloadEngine.YTDLP
        }
        return StreamDownloadEngine.DIRECT_HTTP
    }

    fun sanitizeDownloadFileName(rawTitle: String?, sourceUrl: String, fallbackExt: String = "mp4"): String {
        val cleanedTitle = StreamTitleResolver.resolveBestTitle(
            explicitTitle = rawTitle?.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
            uriString = sourceUrl,
            contentDisposition = null,
            fallback = "video_${System.currentTimeMillis() / 1000L}"
        )
        val safeBase = cleanedTitle
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '_')
            .take(120)
            .ifEmpty { "video_${System.currentTimeMillis() / 1000L}" }
        val existingExt = safeBase.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val known = setOf(
            "mp4", "mkv", "webm", "mov", "m4v", "ts", "m2ts", "mts", "avi", "divx", "xvid",
            "mpg", "mpeg", "vob", "wmv", "asf", "flv", "f4v", "3gp", "3g2", "rmvb", "ogv", "mxf",
            "mp3", "m4a", "m4b", "opus", "flac", "aac", "ogg", "oga", "wav", "wma", "alac", "aiff", "ape", "wv", "mka"
        )
        return if (existingExt in known && safeBase.contains('.')) {
            safeBase
        } else {
            val cleanExt = fallbackExt.trim('.').lowercase(Locale.ROOT).ifEmpty { "mp4" }
            "$safeBase.$cleanExt"
        }
    }

    fun enqueueDownload(
        context: Context,
        url: String,
        title: String? = null,
        artworkUrl: String? = null,
        headers: Map<String, String> = emptyMap(),
        formatSelector: String = "",
        qualityHeight: Int = -1,
        audioOnly: Boolean = false,
        preferredExt: String = "",
        forceYtdlp: Boolean = false
    ): StreamDownloadItem? {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || cleanUrl.startsWith("magnet:", ignoreCase = true)) return null
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)

        val engine = decideEngine(cleanUrl, formatSelector, forceYtdlp)
        val mergedHeaders = buildMergedHeaders(cleanUrl, headers)
        val resolvedTitle = StreamTitleResolver.resolveBestTitle(
            explicitTitle = title?.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
            uriString = cleanUrl,
            contentDisposition = null,
            fallback = StreamTitleResolver.safeSourceLabel(cleanUrl, "Stream Download")
        )
        val defaultExt = preferredExt.trim('.').ifEmpty {
            val pathExt = cleanUrl.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
            when {
                audioOnly -> "m4a"
                engine == StreamDownloadEngine.YTDLP -> "mp4"
                pathExt in setOf(
                    "mp4", "mkv", "webm", "mov", "m4v", "ts", "m2ts", "mts", "avi",
                    "mpg", "mpeg", "wmv", "flv", "3gp", "vob", "divx", "xvid", "ogv",
                    "mp3", "m4a", "m4b", "flac", "opus", "ogg", "wav", "wma", "alac", "aiff"
                ) -> pathExt
                else -> "mp4"
            }
        }
        val fileName = sanitizeDownloadFileName(resolvedTitle, cleanUrl, defaultExt)
        artworkUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { art ->
            StreamThumbnailStore.registerArtwork(appCtx, cleanUrl, art)
        }

        val item = StreamDownloadItem(
            id = "dl_${UUID.randomUUID().toString().take(12)}",
            url = cleanUrl,
            title = resolvedTitle,
            fileName = fileName,
            engine = engine,
            status = StreamDownloadStatus.QUEUED,
            formatSelector = formatSelector.trim(),
            qualityHeight = qualityHeight,
            audioOnly = audioOnly,
            artworkUrl = artworkUrl?.trim().orEmpty(),
            headers = mergedHeaders,
            detailText = "Queued"
        )
        synchronized(queueLock) {
            _downloads.value = (listOf(item) + _downloads.value).take(MAX_PERSISTED_ITEMS)
            persistLocked(appCtx)
        }
        StreamDownloadService.start(appCtx)
        return item
    }

    fun pause(context: Context, id: String) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        controlFlags[id] = "PAUSE"
        activeCalls.remove(id)?.cancel()
        activeProcesses[id]?.let { destroyProcessCompat(it) }
        updateItem(appCtx, id) { cur ->
            if (cur.status == StreamDownloadStatus.QUEUED || cur.status == StreamDownloadStatus.RUNNING) {
                cur.copy(status = StreamDownloadStatus.PAUSED, speedText = "", detailText = "Paused")
            } else {
                cur
            }
        }
    }

    fun resume(context: Context, id: String) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        controlFlags.remove(id)
        var shouldStart = false
        updateItem(appCtx, id) { cur ->
            if (cur.status == StreamDownloadStatus.PAUSED || cur.status == StreamDownloadStatus.FAILED || cur.status == StreamDownloadStatus.CANCELLED) {
                shouldStart = true
                cur.copy(
                    status = StreamDownloadStatus.QUEUED,
                    errorMessage = "",
                    speedText = "",
                    detailText = "Queued"
                )
            } else {
                cur
            }
        }
        if (shouldStart) {
            StreamDownloadService.start(appCtx)
        }
    }

    fun cancel(context: Context, id: String) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        controlFlags[id] = "CANCEL"
        activeCalls.remove(id)?.cancel()
        activeProcesses[id]?.let { destroyProcessCompat(it) }
        val target = _downloads.value.firstOrNull { it.id == id }
        target?.let { cleanupStagingForItem(appCtx, it) }
        updateItem(appCtx, id) { cur ->
            cur.copy(
                status = StreamDownloadStatus.CANCELLED,
                speedText = "",
                detailText = "Cancelled"
            )
        }
    }

    fun cancelActive(context: Context) {
        val activeId = _activeTransferId.value
            ?: _downloads.value.firstOrNull { it.status == StreamDownloadStatus.RUNNING || it.status == StreamDownloadStatus.QUEUED }?.id
            ?: return
        cancel(context, activeId)
    }

    fun remove(context: Context, id: String) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        controlFlags[id] = "CANCEL"
        activeCalls.remove(id)?.cancel()
        activeProcesses[id]?.let { destroyProcessCompat(it) }
        val target = _downloads.value.firstOrNull { it.id == id }
        target?.let { cleanupStagingForItem(appCtx, it) }
        synchronized(queueLock) {
            _downloads.value = _downloads.value.filterNot { it.id == id }
            persistLocked(appCtx)
        }
    }

    fun clearFinished(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        synchronized(queueLock) {
            _downloads.value = _downloads.value.filterNot { it.isTerminal }
            persistLocked(appCtx)
        }
    }

    /**
     * Drains all QUEUED items sequentially. Called from [StreamDownloadService].
     */
    suspend fun drainQueue(context: Context, onProgress: (StreamDownloadItem?) -> Unit) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        while (true) {
            val next = _downloads.value
                .filter { it.status == StreamDownloadStatus.QUEUED }
                .minByOrNull { it.createdAtMs }
                ?: break
            _activeTransferId.value = next.id
            executeItem(appCtx, next, onProgress)
            _activeTransferId.value = null
            delay(150L)
        }
        onProgress(null)
    }

    private suspend fun executeItem(
        appCtx: Context,
        initialItem: StreamDownloadItem,
        onProgress: (StreamDownloadItem?) -> Unit
    ) {
        controlFlags.remove(initialItem.id)
        val running = initialItem.copy(
            status = StreamDownloadStatus.RUNNING,
            errorMessage = "",
            detailText = "Starting..."
        )
        updateItem(appCtx, running.id) { running }
        onProgress(running)

        val result = runCatching {
            when (running.engine) {
                StreamDownloadEngine.YTDLP -> runYtdlpDownload(appCtx, running, onProgress)
                StreamDownloadEngine.DIRECT_HTTP -> runDirectHttpDownload(appCtx, running, onProgress)
            }
        }

        val flag = controlFlags.remove(running.id)
        if (flag == "CANCEL") {
            cleanupStagingForItem(appCtx, running)
            updateItem(appCtx, running.id) {
                it.copy(status = StreamDownloadStatus.CANCELLED, speedText = "", detailText = "Cancelled")
            }
            return
        }
        if (flag == "PAUSE") {
            updateItem(appCtx, running.id) {
                it.copy(status = StreamDownloadStatus.PAUSED, speedText = "", detailText = "Paused")
            }
            return
        }

        result.onSuccess { completedUri ->
            val finished = updateItem(appCtx, running.id) { cur ->
                cur.copy(
                    status = StreamDownloadStatus.COMPLETED,
                    progressPercent = 100f,
                    speedText = "",
                    detailText = "Saved to Downloads/$PUBLIC_SUBFOLDER",
                    outputUriString = completedUri.toString(),
                    errorMessage = ""
                )
            }
            finished?.let {
                if (it.artworkUrl.isNotBlank()) {
                    StreamThumbnailStore.registerArtwork(appCtx, it.outputUriString, it.artworkUrl)
                }
                onProgress(it)
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "Download failed for ${running.url}", err)
            updateItem(appCtx, running.id) { cur ->
                cur.copy(
                    status = StreamDownloadStatus.FAILED,
                    speedText = "",
                    detailText = "",
                    errorMessage = err.message ?: err.javaClass.simpleName
                )
            }?.let(onProgress)
        }
    }

    private suspend fun runDirectHttpDownload(
        appCtx: Context,
        item: StreamDownloadItem,
        onProgress: (StreamDownloadItem?) -> Unit
    ): Uri {
        val dir = stagingDir(appCtx)
        val partFile = File(dir, "${item.id}.part")
        var resumeFrom = if (partFile.isFile) partFile.length() else 0L
        if (resumeFrom > 0L && item.eTag.isBlank() && item.lastModified.isBlank()) {
            partFile.delete()
            resumeFrom = 0L
        }

        val client = MpvxOkHttpDataSource.sharedStreamingClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        var attemptRestart = false
        while (true) {
            val reqBuilder = Request.Builder().url(item.url).get()
            item.headers.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
            }
            reqBuilder.header("Accept-Encoding", "identity")
            if (resumeFrom > 0L) {
                reqBuilder.header("Range", "bytes=$resumeFrom-")
                val validator = item.eTag.ifBlank { item.lastModified }
                if (validator.isNotBlank()) reqBuilder.header("If-Range", validator)
            }

            val call = client.newCall(reqBuilder.build())
            activeCalls[item.id] = call
            try {
                call.execute().use { resp ->
                if (resumeFrom > 0L && resp.code == 416 && !attemptRestart) {
                    attemptRestart = true
                    partFile.delete()
                    resumeFrom = 0L
                    return@use
                }
                if (resp.code == 200 && resumeFrom > 0L) {
                    // Server ignored Range or content changed; start cleanly
                    partFile.delete()
                    resumeFrom = 0L
                }
                if (!resp.isSuccessful && resp.code != 206) {
                    error("HTTP ${resp.code} ${resp.message}")
                }

                val eTag = resp.header("ETag")?.trim().orEmpty()
                val lastMod = resp.header("Last-Modified")?.trim().orEmpty()
                val dispFile = StreamTitleResolver.parseContentDispositionFilename(resp.header("Content-Disposition"))
                val finalFileName = if (!dispFile.isNullOrBlank()) {
                    sanitizeDownloadFileName(dispFile, item.url)
                } else {
                    item.fileName
                }

                val body = resp.body ?: error("Empty response body")
                val contentLength = body.contentLength()
                val totalBytes = if (contentLength > 0L) {
                    if (resp.code == 206) resumeFrom + contentLength else contentLength
                } else {
                    item.totalBytes
                }

                updateItem(appCtx, item.id) { cur ->
                    cur.copy(
                        fileName = finalFileName,
                        totalBytes = totalBytes,
                        eTag = eTag,
                        lastModified = lastMod,
                        stagingPath = partFile.absolutePath
                    )
                }

                var downloaded = resumeFrom
                val buf = ByteArray(64 * 1024)
                var lastEmitMs = 0L
                var lastSampleMs = System.currentTimeMillis()
                var lastSampleBytes = downloaded

                FileOutputStream(partFile, resumeFrom > 0L).use { fos ->
                    body.byteStream().use { input ->
                        while (true) {
                            val flag = controlFlags[item.id]
                            if (flag == "CANCEL" || flag == "PAUSE") {
                                fos.flush()
                                return Uri.EMPTY
                            }
                            val read = input.read(buf)
                            if (read < 0) break
                            fos.write(buf, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 500L) {
                                val dtMs = (now - lastSampleMs).coerceAtLeast(1L)
                                val deltaBytes = (downloaded - lastSampleBytes).coerceAtLeast(0L)
                                val speedBps = (deltaBytes * 1000L) / dtMs
                                val pct = if (totalBytes > 0L) ((downloaded * 100f) / totalBytes).coerceIn(0f, 100f) else 0f
                                val snap = updateItem(appCtx, item.id, forcePersist = false) { cur ->
                                    cur.copy(
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                        progressPercent = pct,
                                        speedText = formatSpeed(speedBps),
                                        detailText = if (totalBytes > 0L) {
                                            "${formatBytes(downloaded)} / ${formatBytes(totalBytes)}"
                                        } else {
                                            formatBytes(downloaded)
                                        }
                                    )
                                }
                                onProgress(snap)
                                lastEmitMs = now
                                if (dtMs >= 1500L) {
                                    lastSampleMs = now
                                    lastSampleBytes = downloaded
                                }
                            }
                        }
                        fos.flush()
                    }
                }

                val finalUri = publishToPublicDownloads(
                    context = appCtx,
                    sourceFile = partFile,
                    displayFileName = finalFileName,
                    mimeType = guessMimeType(finalFileName)
                )
                runCatching { partFile.delete() }
                return finalUri
            }
            } finally {
                activeCalls.remove(item.id, call)
            }
        }
    }

    private suspend fun runYtdlpDownload(
        appCtx: Context,
        item: StreamDownloadItem,
        onProgress: (StreamDownloadItem?) -> Unit
    ): Uri {
        YtdlpManager.ensureAssetsCopied(appCtx)
        val env = YtdlpManager.prepareEnvironment(appCtx, includeScriptTarget = true)
        val ytdlBinary = YtdlpManager.getExecutablePath(appCtx)
        if (!File(ytdlBinary).isFile) {
            error("yt-dlp runner is unavailable on this device")
        }

        val workDir = File(stagingDir(appCtx), "job_${item.id}").apply { mkdirs() }
        val safeStem = item.fileName.substringBeforeLast('.').take(70).ifEmpty { item.id }
        val outputTemplate = File(workDir, "${safeStem}.%(ext)s").absolutePath

        val selector = when {
            item.formatSelector.isNotBlank() -> item.formatSelector
            item.audioOnly -> "bestaudio[ext=m4a]/bestaudio/best"
            else -> {
                val h = item.qualityHeight
                val cap = if (h > 0) "[height<=?$h]" else ""
                "b[ext=mp4][vcodec!=none][acodec!=none]$cap/bv*[ext=mp4][vcodec!=none]$cap+ba[ext=m4a][acodec!=none]/b[vcodec!=none][acodec!=none]$cap/bv*[vcodec!=none]$cap+ba[acodec!=none]/best$cap"
            }
        }

        val cmd = buildList {
            add(ytdlBinary)
            add("--ignore-config")
            add("--no-playlist")
            add("--newline")
            add("--no-warnings")
            add("--retries")
            add("5")
            add("--fragment-retries")
            add("5")
            add("--concurrent-fragments")
            add("4")
            add("--continue")
            add("--part")
            add("-f")
            add(selector)
            add("-o")
            add(outputTemplate)

            val ua = item.headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?.takeIf { it.isNotBlank() }
                ?: AppSettings.ytdlCustomUserAgent.value.trim()
            if (ua.isNotBlank()) {
                add("--user-agent")
                add(YtdlpManager.sanitizeHeaderParam(ua))
            }
            val ref = item.headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                ?.takeIf { it.isNotBlank() }
                ?: AppSettings.ytdlCustomReferer.value.trim()
            if (ref.isNotBlank()) {
                add("--referer")
                add(YtdlpManager.sanitizeHeaderParam(ref))
            }
            item.headers.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true) &&
                    !k.equals("Referer", ignoreCase = true) &&
                    k.isNotBlank() && v.isNotBlank()
                ) {
                    add("--add-header")
                    add("${YtdlpManager.sanitizeHeaderParam(k)}:${YtdlpManager.sanitizeHeaderParam(v)}")
                }
            }
            val cookiesPath = AppSettings.ytdlCookiesPath.value.trim()
            if (cookiesPath.isNotBlank() && File(cookiesPath).isFile) {
                add("--cookies")
                add(cookiesPath)
            }
            File(appCtx.applicationInfo.nativeLibraryDir, "libqjs.so")
                .takeIf { it.isFile }
                ?.let { qjs ->
                    add("--js-runtimes")
                    add("quickjs:${qjs.absolutePath}")
                }
            add("--")
            add(item.url)
        }

        updateItem(appCtx, item.id) { cur ->
            cur.copy(stagingPath = workDir.absolutePath, detailText = "Resolving stream...")
        }

        val pb = ProcessBuilder(cmd)
            .directory(YtdlpManager.getYtdlDir(appCtx))
            .redirectErrorStream(true)
        pb.environment().putAll(env)
        val process = pb.start()
        activeProcesses[item.id] = process

        var lastLine = ""
        var destPath: String? = null
        var lastEmitMs = 0L

        try {
            process.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val flag = controlFlags[item.id]
                    if (flag == "CANCEL" || flag == "PAUSE") {
                        destroyProcessCompat(process)
                        return Uri.EMPTY
                    }
                    val line = reader.readLine() ?: break
                    val cleanLine = line.trim()
                    if (cleanLine.isEmpty()) continue
                    lastLine = cleanLine

                    destinationRegex.find(cleanLine)?.let { m ->
                        val parsedDest = m.groupValues[1].ifBlank { m.groupValues[2] }.trim()
                        if (parsedDest.isNotBlank()) destPath = parsedDest
                    }

                    progressRegex.find(cleanLine)?.let { m ->
                        val pct = m.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: return@let
                        val detail = m.groupValues[2].trim()
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 500L) {
                            lastEmitMs = now
                            val snap = updateItem(appCtx, item.id, forcePersist = false) { cur ->
                                cur.copy(
                                    progressPercent = pct,
                                    speedText = extractSpeedFromYtdlpDetail(detail),
                                    detailText = detail.take(70)
                                )
                            }
                            onProgress(snap)
                        }
                    }
                }
            }
            val exitCode = waitForProcessCompat(process)
            val flag = controlFlags[item.id]
            if (flag == "CANCEL" || flag == "PAUSE") {
                return Uri.EMPTY
            }

            // Collect completed non-.part/.ytdl files from workDir
            val readyFiles = workDir.listFiles()
                ?.filter { f ->
                    f.isFile && f.length() > 0L &&
                        !f.name.endsWith(".part", ignoreCase = true) &&
                        !f.name.endsWith(".ytdl", ignoreCase = true) &&
                        !f.name.endsWith(".tmp", ignoreCase = true)
                }
                ?.sortedByDescending { it.length() }
                .orEmpty()

            if (exitCode != 0) {
                error(lastLine.ifBlank { "yt-dlp failed (exit code $exitCode)" })
            }

            // If split video + audio tracks exist (no ffmpeg binary bundled), mux them locally
            val mergedOrSingle = tryMuxIfSplitTracks(workDir, readyFiles, safeStem)
                ?: destPath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
                ?: readyFiles.firstOrNull()
                ?: error("Download finished without output file")

            val finalFileName = sanitizeDownloadFileName(
                rawTitle = item.title,
                sourceUrl = item.url,
                fallbackExt = mergedOrSingle.extension.ifBlank { if (item.audioOnly) "m4a" else "mp4" }
            )
            val finalUri = publishToPublicDownloads(
                context = appCtx,
                sourceFile = mergedOrSingle,
                displayFileName = finalFileName,
                mimeType = guessMimeType(finalFileName)
            )
            updateItem(appCtx, item.id) { cur ->
                cur.copy(fileName = finalFileName, totalBytes = mergedOrSingle.length(), bytesDownloaded = mergedOrSingle.length())
            }
            runCatching { workDir.deleteRecursively() }
            return finalUri
        } finally {
            activeProcesses.remove(item.id)
            runCatching {
                if (controlFlags[item.id] != "PAUSE") {
                    // Only destroy if still lingering
                    destroyProcessCompat(process)
                }
            }
        }
    }

    private fun tryMuxIfSplitTracks(workDir: File, readyFiles: List<File>, baseStem: String): File? {
        if (readyFiles.size < 2) return null
        var videoFile: File? = null
        var videoMime = ""
        var audioFile: File? = null
        var audioMime = ""

        for (file in readyFiles) {
            val ex = MediaExtractor()
            var hasVideo = false
            var hasAudio = false
            var firstVideoMime = ""
            var firstAudioMime = ""
            try {
                ex.setDataSource(file.absolutePath)
                for (i in 0 until ex.trackCount) {
                    val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") && !hasVideo) {
                        hasVideo = true
                        firstVideoMime = mime
                    } else if (mime.startsWith("audio/") && !hasAudio) {
                        hasAudio = true
                        firstAudioMime = mime
                    }
                }
            } catch (_: Throwable) {
                // Ignore unprobeable fragment
            } finally {
                runCatching { ex.release() }
            }
            if (hasVideo && hasAudio) {
                return file
            }
            if (hasVideo && videoFile == null) {
                videoFile = file
                videoMime = firstVideoMime
            } else if (hasAudio && audioFile == null) {
                audioFile = file
                audioMime = firstAudioMime
            }
        }

        val vFile = videoFile ?: return null
        val aFile = audioFile ?: return null
        if (vFile == aFile) return null

        val useWebm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (videoMime.contains("vp8", ignoreCase = true) || videoMime.contains("vp9", ignoreCase = true)) &&
            (audioMime.contains("opus", ignoreCase = true) || audioMime.contains("vorbis", ignoreCase = true))
        val outExt = if (useWebm) "webm" else "mp4"
        val outFile = File(workDir, "${baseStem}_muxed.$outExt")
        outFile.delete()

        var muxer: MediaMuxer? = null
        val extractors = mutableListOf<MediaExtractor>()
        return try {
            val muxFmt = if (useWebm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            muxer = MediaMuxer(outFile.absolutePath, muxFmt)
            var maxInputBytes = 1024 * 1024
            val tracks = listOf(vFile to "video/", aFile to "audio/").map { (src, prefix) ->
                val ex = MediaExtractor()
                extractors += ex
                ex.setDataSource(src.absolutePath)
                val idx = (0 until ex.trackCount).first { i ->
                    ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty().startsWith(prefix)
                }
                ex.selectTrack(idx)
                val fmt = ex.getTrackFormat(idx)
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    val hint = fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    if (hint > maxInputBytes) maxInputBytes = hint.coerceAtMost(16 * 1024 * 1024)
                }
                muxer.addTrack(fmt)
            }
            muxer.start()
            val buf = ByteBuffer.allocate(maxInputBytes)
            val info = MediaCodec.BufferInfo()
            extractors.forEachIndexed { idx, ex ->
                var lastPts = 0L
                while (true) {
                    val sampleSize = ex.readSampleData(buf, 0)
                    if (sampleSize < 0) break
                    info.offset = 0
                    info.size = sampleSize
                    val rawPts = ex.sampleTime.coerceAtLeast(0L)
                    info.presentationTimeUs = if (rawPts < lastPts) lastPts else rawPts
                    lastPts = info.presentationTimeUs
                    var mappedFlags = 0
                    val sampleFlags = ex.sampleFlags
                    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        mappedFlags = mappedFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                        mappedFlags = mappedFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                    }
                    info.flags = mappedFlags
                    muxer.writeSampleData(tracks[idx], buf, info)
                    ex.advance()
                    buf.clear()
                }
            }
            muxer.stop()
            muxer.release()
            muxer = null
            outFile.takeIf { it.isFile && it.length() > 0L }
        } catch (t: Throwable) {
            Log.w(TAG, "MediaMuxer merge failed: ${t.message}", t)
            runCatching { outFile.delete() }
            throw IllegalStateException("Failed to merge video and audio tracks: ${t.message}", t)
        } finally {
            extractors.forEach { runCatching { it.release() } }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    private fun publishToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayFileName: String,
        mimeType: String
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_SUBFOLDER")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to allocate MediaStore download entry")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                        out.flush()
                    }
                } ?: error("Failed to open download output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                return itemUri
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = File(downloadsRoot, PUBLIC_SUBFOLDER).apply { mkdirs() }
            var candidate = File(targetDir, displayFileName)
            if (candidate.exists()) {
                val base = displayFileName.substringBeforeLast('.')
                val ext = displayFileName.substringAfterLast('.', "")
                candidate = File(
                    targetDir,
                    if (ext.isNotEmpty()) "${base}_${System.currentTimeMillis() / 1000L}.$ext"
                    else "${base}_${System.currentTimeMillis() / 1000L}"
                )
            }
            if (targetDir.canWrite()) {
                sourceFile.copyTo(candidate, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(candidate.absolutePath), arrayOf(mimeType), null)
                return Uri.fromFile(candidate)
            }
            // Fallback to app-specific external Downloads if legacy storage permission wasn't granted
            val appFallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val fallbackFile = File(appFallbackDir, displayFileName)
            sourceFile.copyTo(fallbackFile, overwrite = true)
            return Uri.fromFile(fallbackFile)
        }
    }

    private fun extractSpeedFromYtdlpDetail(detail: String): String {
        val m = Regex("""at\s+([0-9.]+\s*[A-Za-z]+/s)""").find(detail) ?: return ""
        return m.groupValues[1].replace(" ", "")
    }

    private fun buildMergedHeaders(url: String, explicit: Map<String, String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        NetworkPlaybackHeaders.getHeadersForUrl(url).forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) out[k] = v
        }
        explicit.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) out[k] = v
        }
        if (out.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            out["User-Agent"] = "MPVX/1.0 (Android)"
        }
        return out
    }

    private fun guessMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "ts" -> "video/mp2t"
            "avi" -> "video/x-msvideo"
            "m4a", "aac" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "opus", "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "video/*"
        }
    }

    private fun stagingDir(context: Context): File =
        File(context.filesDir, "download_staging").apply { if (!exists()) mkdirs() }

    private fun cleanupStagingForItem(context: Context, item: StreamDownloadItem) {
        runCatching {
            val sp = item.stagingPath.trim()
            if (sp.isNotBlank()) {
                val f = File(sp)
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            }
            File(stagingDir(context), "${item.id}.part").delete()
            File(stagingDir(context), "job_${item.id}").deleteRecursively()
        }
    }

    private fun waitForProcessCompat(process: Process): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!process.waitFor(4, TimeUnit.HOURS)) {
                process.destroyForcibly()
                return -1
            }
            return process.exitValue()
        }
        return process.waitFor()
    }

    private fun destroyProcessCompat(process: Process) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (process.isAlive) process.destroyForcibly()
            } else {
                process.destroy()
            }
        }
    }

    private fun updateItem(
        appCtx: Context,
        id: String,
        forcePersist: Boolean = true,
        transform: (StreamDownloadItem) -> StreamDownloadItem
    ): StreamDownloadItem? {
        var result: StreamDownloadItem? = null
        synchronized(queueLock) {
            var changed = false
            var statusChanged = false
            val updated = _downloads.value.map { cur ->
                if (cur.id == id) {
                    val next = transform(cur).copy(updatedAtMs = System.currentTimeMillis())
                    if (next.status != cur.status) statusChanged = true
                    result = next
                    changed = true
                    next
                } else {
                    cur
                }
            }
            if (changed) {
                _downloads.value = updated
                val now = System.currentTimeMillis()
                if (forcePersist || statusChanged || now - lastPersistMs >= 5_000L) {
                    lastPersistMs = now
                    persistLocked(appCtx)
                }
            }
        }
        return result
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun persistLocked(context: Context) {
        val arr = JSONArray()
        _downloads.value.take(MAX_PERSISTED_ITEMS).forEach { item ->
            val hdr = JSONObject()
            if (!item.isTerminal) {
                item.headers.forEach { (k, v) -> hdr.put(k, v) }
            }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("url", item.url)
                    put("title", item.title)
                    put("fileName", item.fileName)
                    put("engine", item.engine.name)
                    put("status", item.status.name)
                    put("formatSelector", item.formatSelector)
                    put("qualityHeight", item.qualityHeight)
                    put("audioOnly", item.audioOnly)
                    put("artworkUrl", item.artworkUrl)
                    put("headers", hdr)
                    put("bytesDownloaded", item.bytesDownloaded)
                    put("totalBytes", item.totalBytes)
                    put("progressPercent", item.progressPercent.toDouble())
                    put("speedText", item.speedText)
                    put("detailText", item.detailText)
                    put("errorMessage", item.errorMessage)
                    put("outputUriString", item.outputUriString)
                    put("stagingPath", item.stagingPath)
                    put("eTag", item.eTag)
                    put("lastModified", item.lastModified)
                    put("createdAtMs", item.createdAtMs)
                    put("updatedAtMs", item.updatedAtMs)
                }
            )
        }
        prefs(context).edit().putString(KEY_QUEUE_JSON, arr.toString()).apply()
    }

    private fun loadFromPrefs(prefs: SharedPreferences): List<StreamDownloadItem> {
        val raw = prefs.getString(KEY_QUEUE_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val url = o.optString("url").trim()
                    if (id.isEmpty() || url.isEmpty()) continue
                    val hdrMap = linkedMapOf<String, String>()
                    o.optJSONObject("headers")?.let { ho ->
                        val keys = ho.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = ho.optString(k)
                            if (k.isNotBlank() && v.isNotBlank()) hdrMap[k] = v
                        }
                    }
                    val eng = runCatching {
                        StreamDownloadEngine.valueOf(o.optString("engine", StreamDownloadEngine.DIRECT_HTTP.name))
                    }.getOrDefault(StreamDownloadEngine.DIRECT_HTTP)
                    val st = runCatching {
                        StreamDownloadStatus.valueOf(o.optString("status", StreamDownloadStatus.PAUSED.name))
                    }.getOrDefault(StreamDownloadStatus.PAUSED)
                    add(
                        StreamDownloadItem(
                            id = id,
                            url = url,
                            title = o.optString("title"),
                            fileName = o.optString("fileName"),
                            engine = eng,
                            status = st,
                            formatSelector = o.optString("formatSelector"),
                            qualityHeight = o.optInt("qualityHeight", -1),
                            audioOnly = o.optBoolean("audioOnly", false),
                            artworkUrl = o.optString("artworkUrl"),
                            headers = hdrMap,
                            bytesDownloaded = o.optLong("bytesDownloaded", 0L),
                            totalBytes = o.optLong("totalBytes", -1L),
                            progressPercent = o.optDouble("progressPercent", 0.0).toFloat(),
                            speedText = o.optString("speedText"),
                            detailText = o.optString("detailText"),
                            errorMessage = o.optString("errorMessage"),
                            outputUriString = o.optString("outputUriString"),
                            stagingPath = o.optString("stagingPath"),
                            eTag = o.optString("eTag"),
                            lastModified = o.optString("lastModified"),
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return ""
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun formatSpeed(bps: Long): String {
        if (bps <= 0L) return ""
        return "${formatBytes(bps)}/s"
    }
}
