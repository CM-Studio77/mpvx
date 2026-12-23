package com.cmstudio.player.torrent

import android.content.Context
import android.net.Uri
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.TorrentErrorAlert
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Built-in on-device BitTorrent protocol streamer bridging magnet URIs and local/remote .torrent files
 * to localhost byte-range playback with no external server required.
 */
object MpvxTorrentEngine {

    private const val METADATA_TIMEOUT_MS = 90_000L
    private const val MAX_TORRENT_BYTES = 16L * 1024L * 1024L
    private const val MAX_TORRENT_FILES = 50_000
    private const val STREAM_PATH_TOKEN = "/mpvx-torrent/"

    private data class PreparedSession(
        val id: String,
        val session: SessionManager,
        val handle: TorrentHandle,
        val info: TorrentInfo,
        val cacheDir: File,
        val source: String,
        val infoHash: String,
        val title: String,
        val files: List<BuiltInTorrentFile>
    )

    private data class RunningStream(
        val session: SessionManager,
        val handle: TorrentHandle,
        val proxy: MpvxTorrentProxy,
        val cacheDir: File,
        val statsJob: Job
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()
    private val generation = AtomicLong(0L)
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(25L, TimeUnit.SECONDS)
            .build()
    }

    private val _status = MutableStateFlow<BuiltInTorrentStatus>(BuiltInTorrentStatus.Idle)
    val status: StateFlow<BuiltInTorrentStatus> = _status.asStateFlow()

    @Volatile private var preparedSession: PreparedSession? = null
    @Volatile private var runningStream: RunningStream? = null

    fun isBuiltInStreamUrl(url: String?): Boolean =
        url?.contains(STREAM_PATH_TOKEN) == true && url.contains("127.0.0.1")

    suspend fun prepareTorrent(context: Context, rawSource: String): BuiltInTorrentCatalog =
        withContext(Dispatchers.IO) {
            val gen = generation.incrementAndGet()
            val appCtx = context.applicationContext
            engineMutex.withLock {
                stopRunningLocked()
                discardPreparedLocked()
                val source = TorrentMagnetParser.normalizeSource(rawSource) ?: rawSource.trim()
                if (source.isEmpty()) throw BuiltInTorrentException("Torrent link or file is empty.")

                val rootCache = File(appCtx.cacheDir, "mpvx_torrent_streaming/${UUID.randomUUID()}")
                if (!rootCache.mkdirs() && !rootCache.isDirectory) {
                    throw BuiltInTorrentException("Unable to allocate temporary torrent cache.")
                }

                var session: SessionManager? = null
                var handle: TorrentHandle? = null
                try {
                    _status.value = BuiltInTorrentStatus.Connecting("Starting built-in torrent engine...")
                    val sm = SessionManager()
                    session = sm
                    val pack = SettingsPack().apply {
                        setMaxMetadataSize(MAX_TORRENT_BYTES.toInt())
                        setEnableDht(true)
                        setEnableLsd(true)
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_upnp.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_natpmp.swigValue(),
                            true
                        )
                        setString(
                            org.libtorrent4j.swig.settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                            "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.aelitis.com:6881"
                        )
                    }
                    sm.start(SessionParams(pack))
                    ensureGeneration(gen)

                    val (resolvedHandle, resolvedInfo, resolvedHash) = if (source.startsWith("magnet:", ignoreCase = true)) {
                        resolveMagnetMetadata(sm, rootCache, source, gen)
                    } else {
                        resolveTorrentFileMetadata(appCtx, sm, rootCache, source, gen)
                    }
                    handle = resolvedHandle

                    val allFiles = enumerateValidatedFiles(resolvedInfo)
                    val mediaFiles = allFiles.filter { it.mimeType.isNotEmpty() }
                    if (mediaFiles.isEmpty()) {
                        throw BuiltInTorrentException("No playable audio or video files found in this torrent.")
                    }

                    val title = resolvedInfo.name().orEmpty().trim().ifEmpty {
                        mediaFiles.first().name
                    }
                    val prep = PreparedSession(
                        id = UUID.randomUUID().toString(),
                        session = sm,
                        handle = resolvedHandle,
                        info = resolvedInfo,
                        cacheDir = rootCache,
                        source = source,
                        infoHash = resolvedHash,
                        title = title,
                        files = mediaFiles
                    )
                    preparedSession = prep
                    _status.value = BuiltInTorrentStatus.Idle
                    BuiltInTorrentCatalog(
                        preparationId = prep.id,
                        source = prep.source,
                        infoHash = prep.infoHash,
                        title = prep.title,
                        files = prep.files
                    )
                } catch (e: CancellationException) {
                    cleanupSession(session, handle, rootCache)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Idle
                    throw e
                } catch (t: Throwable) {
                    cleanupSession(session, handle, rootCache)
                    val err = (t as? BuiltInTorrentException) ?: BuiltInTorrentException(
                        t.message?.takeIf { it.isNotBlank() } ?: "Unable to resolve torrent metadata.",
                        t
                    )
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Failed(err.message.orEmpty())
                    throw err
                }
            }
        }

    suspend fun startStream(preparationId: String, fileIndex: Int): String =
        withContext(Dispatchers.IO) {
            val gen = generation.incrementAndGet()
            engineMutex.withLock {
                stopRunningLocked()
                val prep = preparedSession?.takeIf { it.id == preparationId }
                    ?: throw BuiltInTorrentException("Torrent session expired. Please open the link again.")
                preparedSession = null

                var proxy: MpvxTorrentProxy? = null
                try {
                    val selected = prep.files.firstOrNull { it.index == fileIndex }
                        ?: throw BuiltInTorrentException("Selected file is not playable.")

                    configureSequentialFile(prep.handle, prep.info, selected)
                    ensureGeneration(gen)

                    val storage = prep.info.files()
                    val fileOffset = storage.fileOffset(selected.index)
                    val pieceLength = prep.info.pieceLength()
                    val firstPiece = (fileOffset / pieceLength).toInt()
                    val lastPiece = if (selected.sizeBytes > 0L) {
                        ((fileOffset + selected.sizeBytes - 1L) / pieceLength).toInt()
                    } else firstPiece
                    val safeBacking = safeTargetFile(prep.cacheDir, selected.path)

                    val startedProxy = MpvxTorrentProxy(
                        target = MpvxTorrentProxy.Target(
                            handle = prep.handle,
                            file = safeBacking,
                            fileOffset = fileOffset,
                            fileSize = selected.sizeBytes,
                            pieceLength = pieceLength,
                            firstPiece = firstPiece,
                            lastPiece = lastPiece,
                            mimeType = selected.mimeType
                        )
                    ).also { it.start(30_000, false) }
                    proxy = startedProxy

                    val url = startedProxy.streamUrl
                    val monitor = launchTelemetryJob(gen, prep.handle, selected, url)
                    runningStream = RunningStream(prep.session, prep.handle, startedProxy, prep.cacheDir, monitor)
                    url
                } catch (e: CancellationException) {
                    proxy?.close()
                    cleanupSession(prep.session, prep.handle, prep.cacheDir)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Idle
                    throw e
                } catch (t: Throwable) {
                    proxy?.close()
                    cleanupSession(prep.session, prep.handle, prep.cacheDir)
                    val err = (t as? BuiltInTorrentException)
                        ?: BuiltInTorrentException(t.message ?: "Failed to start torrent playback.", t)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Failed(err.message.orEmpty())
                    throw err
                }
            }
        }

    fun discardPreparation(preparationId: String) {
        if (preparationId.isBlank()) return
        scope.launch {
            engineMutex.withLock {
                if (preparedSession?.id == preparationId) {
                    discardPreparedLocked()
                    if (runningStream == null) _status.value = BuiltInTorrentStatus.Idle
                }
            }
        }
    }

    fun stopActiveStream() {
        val gen = generation.incrementAndGet()
        runningStream?.statsJob?.cancel()
        _status.value = BuiltInTorrentStatus.Idle
        scope.launch {
            engineMutex.withLock {
                if (generation.get() == gen) {
                    stopRunningLocked()
                }
            }
        }
    }

    private suspend fun resolveMagnetMetadata(
        session: SessionManager,
        cacheDir: File,
        magnetUri: String,
        gen: Long
    ): Triple<TorrentHandle, TorrentInfo, String> {
        val parsed = TorrentMagnetParser.parse(magnetUri)
        val hexHash = parsed.infoHash ?: throw BuiltInTorrentException("Magnet link does not contain a valid v1 info hash.")
        val shaHash = runCatching { Sha1Hash.parseHex(hexHash) }.getOrNull()
            ?: throw BuiltInTorrentException("Invalid magnet info hash.")

        _status.value = BuiltInTorrentStatus.Connecting("Searching peers for magnet metadata...")
        val failure = AtomicReference<BuiltInTorrentException?>()
        val listener = createErrorListener(failure)
        session.addListener(listener)
        return try {
            session.download(magnetUri, cacheDir, TorrentFlags.UPLOAD_MODE)
            val handle = awaitHandle(session, shaHash, gen, failure)
            val fallbackTrackers = MpvxTorrentRangeMath.selectFallbackTrackers(
                explicitTrackers = parsed.trackers,
                fallbackTrackers = TorrentGroupStorage.DEFAULT_PUBLIC_TRACKERS
            )
            fallbackTrackers.forEach { tracker ->
                runCatching { handle.addTracker(AnnounceEntry(tracker)) }
            }
            if (fallbackTrackers.isNotEmpty() || parsed.trackers.isNotEmpty()) {
                runCatching { handle.forceReannounce() }
            }
            val deadline = System.currentTimeMillis() + METADATA_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                ensureGeneration(gen)
                failure.get()?.let { throw it }
                if (!handle.isValid) throw BuiltInTorrentException("Torrent handle became invalid.")
                val info = handle.torrentFile()?.takeIf { it.isValid }
                if (info != null) {
                    if (!info.hasV1()) throw BuiltInTorrentException("BitTorrent v2-only torrents are unsupported.")
                    if (!info.infoHash().toHex().equals(hexHash, ignoreCase = true)) {
                        throw BuiltInTorrentException("Torrent metadata does not match the magnet info hash.")
                    }
                    return Triple(handle, info, info.infoHash().toHex().lowercase(Locale.ROOT))
                }
                runCatching {
                    val st = handle.status()
                    _status.value = BuiltInTorrentStatus.Connecting(
                        phase = if (st.numPeers() > 0) "Fetching torrent metadata..." else "Discovering peers...",
                        peers = st.numPeers(),
                        seeds = st.numSeeds(),
                        downloadRateBytes = st.downloadPayloadRate().toLong()
                    )
                }
                delay(250L)
            }
            throw BuiltInTorrentException("Timed out waiting for magnet metadata (no active peers found).")
        } finally {
            session.removeListener(listener)
        }
    }

    private suspend fun resolveTorrentFileMetadata(
        appCtx: Context,
        session: SessionManager,
        cacheDir: File,
        source: String,
        gen: Long
    ): Triple<TorrentHandle, TorrentInfo, String> {
        _status.value = BuiltInTorrentStatus.Connecting("Loading .torrent metadata...")
        val payload = readTorrentPayload(appCtx, source)
        val info = runCatching { TorrentInfo(payload) }.getOrElse {
            throw BuiltInTorrentException("Invalid .torrent file.")
        }
        if (!info.isValid) throw BuiltInTorrentException("Corrupt .torrent metadata.")
        if (!info.hasV1()) throw BuiltInTorrentException("BitTorrent v2-only torrents are unsupported.")
        val (metaTrackers, metaWebSeeds) = extractTorrentEndpoints(payload)
        if (info.isPrivate && metaTrackers.isEmpty()) {
            throw BuiltInTorrentException("Private torrent metadata does not contain a tracker.")
        }
        enumerateValidatedFiles(info)

        val priorities = Array(info.files().numFiles()) { Priority.IGNORE }
        val failure = AtomicReference<BuiltInTorrentException?>()
        val listener = createErrorListener(failure)
        session.addListener(listener)
        return try {
            session.download(info, cacheDir, null, priorities, null, TorrentFlags.SEQUENTIAL_DOWNLOAD)
            val handle = awaitHandle(session, info.infoHash(), gen, failure)
            metaTrackers.forEach { tracker ->
                runCatching { handle.addTracker(AnnounceEntry(tracker)) }
            }
            metaWebSeeds.forEach { wsUrl ->
                runCatching { handle.addUrlSeed(wsUrl) }
            }
            if (metaTrackers.isNotEmpty()) runCatching { handle.forceReannounce() }
            Triple(handle, info, info.infoHash().toHex().lowercase(Locale.ROOT))
        } finally {
            session.removeListener(listener)
        }
    }

    private fun readTorrentPayload(appCtx: Context, source: String): ByteArray {
        val uri = runCatching { Uri.parse(source) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.ROOT).orEmpty()
        return when (scheme) {
            "content" -> appCtx.contentResolver.openInputStream(uri!!)?.use(::readBounded)
                ?: throw BuiltInTorrentException("Could not read selected .torrent file.")
            "file" -> FileInputStream(File(uri?.path.orEmpty())).use(::readBounded)
            "http", "https" -> {
                val req = Request.Builder().url(source).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw BuiltInTorrentException("Failed to fetch .torrent (HTTP ${resp.code}).")
                    if (resp.body.contentLength() > MAX_TORRENT_BYTES) {
                        throw BuiltInTorrentException(".torrent file exceeds 16 MB limit.")
                    }
                    resp.body.byteStream().use(::readBounded)
                }
            }
            else -> if (File(source).isFile) {
                FileInputStream(File(source)).use(::readBounded)
            } else {
                throw BuiltInTorrentException("Unsupported torrent link or file path.")
            }
        }
    }

    private fun readBounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_TORRENT_BYTES) throw BuiltInTorrentException(".torrent file exceeds 16 MB limit.")
            out.write(buf, 0, n)
        }
        if (total == 0L) throw BuiltInTorrentException(".torrent file is empty.")
        return out.toByteArray()
    }

    private suspend fun awaitHandle(
        session: SessionManager,
        hash: Sha1Hash,
        gen: Long,
        failure: AtomicReference<BuiltInTorrentException?>
    ): TorrentHandle {
        val deadline = System.currentTimeMillis() + METADATA_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            ensureGeneration(gen)
            failure.get()?.let { throw it }
            session.find(hash)?.takeIf { it.isValid }?.let { return it }
            delay(100L)
        }
        throw BuiltInTorrentException("Timed out initializing torrent session.")
    }

    private fun createErrorListener(failure: AtomicReference<BuiltInTorrentException?>) =
        object : AlertListener {
            override fun types(): IntArray = intArrayOf(
                AlertType.ADD_TORRENT.swig(),
                AlertType.TORRENT_ERROR.swig()
            )
            override fun alert(alert: Alert<*>) {
                val err = when (alert) {
                    is AddTorrentAlert -> alert.error().takeIf { it.isError }
                    is TorrentErrorAlert -> alert.error().takeIf { it.isError }
                    else -> null
                } ?: return
                failure.compareAndSet(null, BuiltInTorrentException("Torrent engine error (${err.value}: ${err.message})."))
            }
        }

    private fun enumerateValidatedFiles(info: TorrentInfo): List<BuiltInTorrentFile> {
        val storage = info.files()
        val count = storage.numFiles()
        if (count <= 0) throw BuiltInTorrentException("Torrent contains no files.")
        if (count > MAX_TORRENT_FILES) throw BuiltInTorrentException("Torrent contains too many files.")
        if (info.pieceLength() <= 0) throw BuiltInTorrentException("Invalid torrent piece size.")

        return buildList(count) {
            for (i in 0 until count) {
                val relPath = storage.filePath(i)
                if (!MpvxTorrentRangeMath.isSafeRelativeTorrentPath(relPath)) {
                    throw BuiltInTorrentException("Torrent contains unsafe file path.")
                }
                val size = storage.fileSize(i)
                val offset = storage.fileOffset(i)
                if (size < 0L || offset < 0L || (size > 0L && offset > Long.MAX_VALUE - size)) {
                    throw BuiltInTorrentException("Torrent metadata contains invalid file offset.")
                }
                val mime = if (storage.padFileAt(i) || size <= 0L) "" else {
                    MpvxTorrentRangeMath.inferMimeType(relPath).orEmpty()
                }
                add(
                    BuiltInTorrentFile(
                        index = i,
                        path = relPath,
                        name = relPath.substringAfterLast('/').substringAfterLast('\\'),
                        sizeBytes = size,
                        mimeType = mime
                    )
                )
            }
        }
    }

    private fun safeTargetFile(cacheDir: File, relPath: String): File {
        val candidate = File(cacheDir, relPath)
        val rootCanonical = cacheDir.canonicalFile
        val fileCanonical = candidate.canonicalFile
        val ok = fileCanonical.path.startsWith(rootCanonical.path + File.separator) || fileCanonical == rootCanonical
        if (!ok) throw BuiltInTorrentException("Invalid torrent target file path.")
        return candidate
    }

    private fun configureSequentialFile(handle: TorrentHandle, info: TorrentInfo, selected: BuiltInTorrentFile) {
        handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
        val storage = info.files()
        val priorities = Array(storage.numFiles()) { Priority.IGNORE }
        priorities[selected.index] = Priority.TOP_PRIORITY
        handle.prioritizeFiles(priorities)

        val pieceLength = info.pieceLength().toLong()
        val fileOffset = storage.fileOffset(selected.index)
        val firstPiece = (fileOffset / pieceLength).toInt()
        val lastPiece = if (selected.sizeBytes > 0L) {
            ((fileOffset + selected.sizeBytes - 1L) / pieceLength).toInt()
        } else firstPiece
        handle.setSequentialRange(firstPiece, lastPiece)

        val headEnd = (firstPiece + 15).coerceAtMost(lastPiece)
        for (p in firstPiece..headEnd) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(p, (p - firstPiece) * 100)
        }
        val tailStart = (lastPiece - 7).coerceAtLeast(firstPiece)
        for (p in tailStart..lastPiece) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
        }
        handle.unsetFlags(TorrentFlags.UPLOAD_MODE)
        handle.resume()
    }

    private fun launchTelemetryJob(
        gen: Long,
        handle: TorrentHandle,
        selected: BuiltInTorrentFile,
        localUrl: String
    ): Job = scope.launch {
        while (isActive && generation.get() == gen) {
            val valid = runCatching { handle.isValid }.getOrDefault(false)
            if (!valid) break
            runCatching {
                val st = handle.status()
                val done = handle.fileProgress().getOrNull(selected.index)?.coerceAtLeast(0L) ?: 0L
                val frac = if (selected.sizeBytes > 0L) (done.toDouble() / selected.sizeBytes).toFloat().coerceIn(0f, 1f) else 0f
                _status.value = BuiltInTorrentStatus.Streaming(
                    localUrl = localUrl,
                    fileName = selected.name,
                    fileSizeBytes = selected.sizeBytes,
                    peers = st.numPeers(),
                    seeds = st.numSeeds(),
                    downloadRateBytes = st.downloadPayloadRate().toLong(),
                    bufferProgress = frac,
                    uploadRateBytes = st.uploadPayloadRate().toLong(),
                    downloadedBytes = done
                )
            }
            delay(1_000L)
        }
    }

    private suspend fun stopRunningLocked() {
        val r = runningStream ?: return
        runningStream = null
        r.statsJob.cancel()
        runCatching { r.proxy.close() }
        // Suspend instead of blocking the mutex thread while in-flight stats poll finishes.
        runCatching { withTimeoutOrNull(800L) { r.statsJob.join() } }
        cleanupSession(r.session, r.handle, r.cacheDir)
    }

    private fun discardPreparedLocked() {
        val p = preparedSession ?: return
        preparedSession = null
        cleanupSession(p.session, p.handle, p.cacheDir)
    }

    private fun cleanupSession(session: SessionManager?, handle: TorrentHandle?, cacheDir: File) {
        if (session != null && handle != null) {
            runCatching {
                if (handle.isValid) session.remove(handle, SessionHandle.DELETE_FILES)
            }
        }
        runCatching { session?.stop() }
        runCatching { cacheDir.deleteRecursively() }
        runCatching {
            cacheDir.parentFile?.takeIf { it.isDirectory && it.list().isNullOrEmpty() }?.delete()
        }
    }

    private fun ensureGeneration(expected: Long) {
        if (generation.get() != expected) throw CancellationException("Superseded by newer torrent request")
    }

    /**
     * Parses top-level bencoded `announce`, `announce-list`, and BEP-19 `url-list` entries
     * without depending on libtorrent4j wrapper overloads across versions.
     */
    internal fun extractTorrentEndpoints(payload: ByteArray): Pair<List<String>, List<String>> {
        val trackers = linkedSetOf<String>()
        val webSeeds = linkedSetOf<String>()
        var idx = 0

        fun readByteString(): String? {
            if (idx >= payload.size || !payload[idx].toInt().toChar().isDigit()) return null
            val startLen = idx
            while (idx < payload.size && payload[idx].toInt().toChar().isDigit()) idx++
            if (idx >= payload.size || payload[idx].toInt().toChar() != ':') return null
            val len = String(payload, startLen, idx - startLen, Charsets.US_ASCII).toIntOrNull() ?: return null
            idx++
            if (len < 0 || idx + len > payload.size) return null
            val str = String(payload, idx, len, Charsets.UTF_8).trim()
            idx += len
            return str
        }

        fun skipValue(depth: Int = 0): Boolean {
            if (depth > 32 || idx >= payload.size) return false
            return when (payload[idx].toInt().toChar()) {
                'i' -> {
                    idx++
                    while (idx < payload.size && payload[idx].toInt().toChar() != 'e') idx++
                    if (idx >= payload.size) false else { idx++; true }
                }
                'l', 'd' -> {
                    idx++
                    while (idx < payload.size && payload[idx].toInt().toChar() != 'e') {
                        if (!skipValue(depth + 1)) return false
                    }
                    if (idx >= payload.size) false else { idx++; true }
                }
                in '0'..'9' -> readByteString() != null
                else -> false
            }
        }

        fun readNestedStrings(out: MutableSet<String>, depth: Int = 0) {
            if (depth > 8 || idx >= payload.size) return
            when (payload[idx].toInt().toChar()) {
                'l' -> {
                    idx++
                    while (idx < payload.size && payload[idx].toInt().toChar() != 'e') {
                        readNestedStrings(out, depth + 1)
                    }
                    if (idx < payload.size) idx++
                }
                in '0'..'9' -> readByteString()?.takeIf { it.isNotBlank() }?.let { out += it }
                else -> skipValue(depth + 1)
            }
        }

        runCatching {
            if (payload.isEmpty() || payload[idx].toInt().toChar() != 'd') return@runCatching
            idx++
            while (idx < payload.size && payload[idx].toInt().toChar() != 'e') {
                val key = readByteString() ?: break
                when (key) {
                    "announce" -> readByteString()?.takeIf { it.isNotBlank() }?.let { trackers += it }
                    "announce-list" -> readNestedStrings(trackers)
                    "url-list" -> {
                        val rawSeeds = linkedSetOf<String>()
                        readNestedStrings(rawSeeds)
                        rawSeeds.forEach { u ->
                            if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
                                webSeeds += u
                            }
                        }
                    }
                    else -> if (!skipValue()) break
                }
            }
        }
        return trackers.toList() to webSeeds.toList()
    }
}
