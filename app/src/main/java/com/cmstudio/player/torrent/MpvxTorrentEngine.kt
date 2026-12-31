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
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Built-in on-device BitTorrent protocol streamer bridging magnet URIs and local/remote .torrent files
 * to localhost byte-range playback with no external server required.
 */
object MpvxTorrentEngine {

    private const val METADATA_TIMEOUT_MS = 120_000L
    private const val MAX_TORRENT_BYTES = 16L * 1024L * 1024L
    private const val MAX_TORRENT_FILES = 50_000
    private const val MIN_FREE_CACHE_BYTES = 256L * 1024L * 1024L
    private const val PROXY_SOCKET_TIMEOUT_MS = 150_000
    private const val STREAM_PATH_TOKEN = "/mpvx-torrent/"
    private const val HEATMAP_BUCKETS = 96
    private const val HEAVY_TORRENT_PIECE_THRESHOLD = 4_000
    private const val PREFETCH_HEAD_BUDGET_BYTES = 24L * 1024L * 1024L
    private const val PREFETCH_TAIL_BUDGET_BYTES = 6L * 1024L * 1024L
    private const val BYTES_PER_GB = 1024L * 1024L * 1024L
    private const val MS_PER_HOUR = 3_600_000L

    private data class PreparedSession(
        val id: String,
        val session: SessionManager,
        val handle: TorrentHandle,
        val info: TorrentInfo,
        val cacheDir: File,
        val source: String,
        val infoHash: String,
        val title: String,
        val files: List<BuiltInTorrentFile>,
        val isResumeCache: Boolean
    )

    private data class RunningStream(
        val session: SessionManager,
        val handle: TorrentHandle,
        val proxy: MpvxTorrentProxy,
        val cacheDir: File,
        val statsJob: Job,
        val info: TorrentInfo,
        val infoHash: String,
        val firstPiece: Int,
        val lastPiece: Int,
        val isResumeCache: Boolean,
        @Volatile var prefetchedPieces: List<Int> = emptyList(),
        @Volatile var prefetchActive: Boolean = false
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()
    private val prefetchLock = Any()
    private val sessionLifecycleLock = Any()
    private val stoppedSessions: MutableSet<SessionManager> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val generation = AtomicLong(0L)
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(25L, TimeUnit.SECONDS)
            .build()
    }

    private val _status = MutableStateFlow<BuiltInTorrentStatus>(BuiltInTorrentStatus.Idle)
    val status: StateFlow<BuiltInTorrentStatus> = _status.asStateFlow()

    @Volatile private var appContext: Context? = null
    @Volatile private var preparedSession: PreparedSession? = null
    @Volatile private var runningStream: RunningStream? = null
    @Volatile private var activeCatalog: BuiltInTorrentCatalog? = null
    @Volatile private var activeFileIndex: Int = -1
    @Volatile private var prefetchedNextIndex: Int? = null

    fun isBuiltInStreamUrl(url: String?): Boolean =
        url?.contains(STREAM_PATH_TOKEN) == true && url.contains("127.0.0.1")

    suspend fun prepareTorrent(context: Context, rawSource: String): BuiltInTorrentCatalog =
        withContext(Dispatchers.IO) {
            val gen = generation.incrementAndGet()
            val appCtx = context.applicationContext ?: context
            appContext = appCtx
            TorrentPrefs.init(appCtx)
            engineMutex.withLock {
                stopRunningLocked()
                discardPreparedLocked()
                val source = MpvxTorrentRangeMath.stripTorrentFileIndexFragment(
                    TorrentMagnetParser.normalizeSource(rawSource) ?: rawSource.trim()
                )
                if (source.isEmpty()) throw BuiltInTorrentException("Torrent link or file is empty.")

                // Reclaim stale ephemeral streaming directories from previous crashed/killed streams.
                pruneStaleCacheRoots(appCtx)
                val keepCache = TorrentPrefs.keepCacheEnabled.value
                val isMagnet = source.startsWith("magnet:", ignoreCase = true)
                val preloadedTorrent = if (keepCache && !isMagnet) {
                    try {
                        val payload = readTorrentPayload(appCtx, source)
                        val info = TorrentInfo(payload)
                        payload to info
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                } else null
                ensureGeneration(gen)
                val knownHash = if (keepCache) {
                    if (isMagnet) {
                        TorrentMagnetParser.parse(source).infoHash
                            ?.let(TorrentCacheManager::sanitizeInfoHash)
                            ?.takeIf { it.isNotEmpty() }
                    } else {
                        preloadedTorrent?.second
                            ?.takeIf { it.isValid && it.hasV1() }
                            ?.infoHash()?.toHex()
                            ?.let(TorrentCacheManager::sanitizeInfoHash)
                            ?.takeIf { it.isNotEmpty() }
                    }
                } else null

                if (keepCache) {
                    TorrentCacheManager.pruneCache(
                        context = appCtx,
                        maxBytes = TorrentPrefs.cacheLimitGb.value.toLong() * BYTES_PER_GB,
                        maxAgeMs = TorrentPrefs.cacheRetentionHours.value.toLong() * MS_PER_HOUR,
                        protectedHash = knownHash
                    )
                }

                val isResumeCache = keepCache && knownHash != null
                val (rootCache, freeBytes) = allocateCacheRoot(appCtx, knownHash.takeIf { isResumeCache })
                if (freeBytes in 1L until MIN_FREE_CACHE_BYTES) {
                    throw BuiltInTorrentException("Low storage space (${TorrentGroupStorage.formatBytes(freeBytes)} free) for torrent streaming.")
                }
                if (!rootCache.mkdirs() && !rootCache.isDirectory) {
                    throw BuiltInTorrentException("Unable to allocate temporary torrent cache.")
                }
                if (isResumeCache) {
                    runCatching { rootCache.setLastModified(System.currentTimeMillis()) }
                }

                var session: SessionManager? = null
                var handle: TorrentHandle? = null
                var resolvedHashForCleanup = knownHash.orEmpty()
                try {
                    _status.value = BuiltInTorrentStatus.Connecting(
                        phase = "Starting built-in torrent engine...",
                        freeSpaceBytes = freeBytes
                    )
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
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_outgoing_utp.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_incoming_utp.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_outgoing_tcp.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.enable_incoming_tcp.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.announce_to_all_trackers.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.announce_to_all_tiers.swigValue(),
                            true
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.strict_end_game_mode.swigValue(),
                            false
                        )
                        setBoolean(
                            org.libtorrent4j.swig.settings_pack.bool_types.close_redundant_connections.swigValue(),
                            true
                        )
                        applyNetworkPolicyToPack(this)
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.active_downloads.swigValue(),
                            4
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.max_out_request_queue.swigValue(),
                            1500
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.request_queue_time.swigValue(),
                            5
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.request_timeout.swigValue(),
                            15
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.peer_connect_timeout.swigValue(),
                            8
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.aio_threads.swigValue(),
                            4
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.max_peerlist_size.swigValue(),
                            3000
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.dht_announce_interval.swigValue(),
                            60
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.download_rate_limit.swigValue(),
                            0
                        )
                        setInteger(
                            org.libtorrent4j.swig.settings_pack.int_types.checking_mem_usage.swigValue(),
                            64
                        )
                        setString(
                            org.libtorrent4j.swig.settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                            "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.aelitis.com:6881"
                        )
                    }
                    sm.start(SessionParams(pack))
                    ensureGeneration(gen)

                    val (resolvedHandle, resolvedInfo, resolvedHash) = if (isMagnet) {
                        resolveMagnetMetadata(sm, rootCache, source, gen)
                    } else {
                        resolveTorrentFileMetadata(appCtx, sm, rootCache, source, gen, preloadedTorrent)
                    }
                    handle = resolvedHandle
                    resolvedHashForCleanup = resolvedHash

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
                        files = mediaFiles,
                        isResumeCache = isResumeCache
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
                    cleanupSession(session, handle, rootCache, preserveCache = isResumeCache, infoHash = resolvedHashForCleanup)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Idle
                    throw e
                } catch (t: Throwable) {
                    cleanupSession(session, handle, rootCache, preserveCache = isResumeCache, infoHash = resolvedHashForCleanup)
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
                    val pieceLengthLong = pieceLength.toLong().coerceAtLeast(16L * 1024L)
                    val firstPiece = (fileOffset / pieceLengthLong).toInt()
                    val lastPiece = if (selected.sizeBytes > 0L) {
                        ((fileOffset + selected.sizeBytes - 1L) / pieceLengthLong).toInt()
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
                    ).also { it.start(PROXY_SOCKET_TIMEOUT_MS, false) }
                    proxy = startedProxy

                    val url = startedProxy.streamUrl
                    val catalog = BuiltInTorrentCatalog(
                        preparationId = prep.id,
                        source = prep.source,
                        infoHash = prep.infoHash,
                        title = prep.title,
                        files = prep.files
                    )
                    val nextEpisode = MpvxTorrentRangeMath.findNextPlayableEpisode(prep.files, selected.index)
                    synchronized(prefetchLock) {
                        activeCatalog = catalog
                        activeFileIndex = selected.index
                        prefetchedNextIndex = null
                    }
                    val monitor = launchTelemetryJob(
                        gen = gen,
                        handle = prep.handle,
                        selected = selected,
                        localUrl = url,
                        firstPiece = firstPiece,
                        lastPiece = lastPiece,
                        infoHash = prep.infoHash,
                        nextEpisode = nextEpisode
                    )
                    runningStream = RunningStream(
                        session = prep.session,
                        handle = prep.handle,
                        proxy = startedProxy,
                        cacheDir = prep.cacheDir,
                        statsJob = monitor,
                        info = prep.info,
                        infoHash = prep.infoHash,
                        firstPiece = firstPiece,
                        lastPiece = lastPiece,
                        isResumeCache = prep.isResumeCache
                    )
                    url
                } catch (e: CancellationException) {
                    clearPrefetchTracking()
                    proxy?.close()
                    cleanupSession(prep.session, prep.handle, prep.cacheDir, preserveCache = prep.isResumeCache, infoHash = prep.infoHash)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Idle
                    throw e
                } catch (t: Throwable) {
                    clearPrefetchTracking()
                    proxy?.close()
                    cleanupSession(prep.session, prep.handle, prep.cacheDir, preserveCache = prep.isResumeCache, infoHash = prep.infoHash)
                    val err = (t as? BuiltInTorrentException)
                        ?: BuiltInTorrentException(t.message ?: "Failed to start torrent playback.", t)
                    if (generation.get() == gen) _status.value = BuiltInTorrentStatus.Failed(err.message.orEmpty())
                    throw err
                }
            }
        }

    /** Applies live upload cap and battery-friendly peer limits to active sessions without restarting playback. */
    fun applyLiveNetworkPolicy() {
        val pack = SettingsPack().apply(::applyNetworkPolicyToPack)
        runningStream?.session?.let { sm ->
            runCatching { sm.applySettings(pack) }
        }
        preparedSession?.session?.let { sm ->
            runCatching { sm.applySettings(pack) }
        }
    }

    /**
     * Gently prefetches the next episode's head (24 MiB) and tail (6 MiB) pieces at LOW priority
     * once playback crosses 85%, without starving or altering the current episode's playhead.
     */
    fun prefetchNextEpisodeIfReady(playbackProgress: Float) {
        val r = runningStream ?: return
        val catalog = activeCatalog ?: return
        val nextEp = MpvxTorrentRangeMath.findNextPlayableEpisode(catalog.files, activeFileIndex) ?: return
        if (!MpvxTorrentRangeMath.shouldTriggerNextPrefetch(
                playbackProgress = playbackProgress,
                autoPrefetchEnabled = TorrentPrefs.autoPrefetchNextEpisode.value,
                alreadyPrefetched = prefetchedNextIndex != null,
                hasNextEpisode = true
            )
        ) return

        val shouldLaunch = synchronized(prefetchLock) {
            if (runningStream !== r || prefetchedNextIndex != null) {
                false
            } else {
                prefetchedNextIndex = nextEp.index
                r.prefetchActive = true
                true
            }
        }
        if (!shouldLaunch) return

        scope.launch {
            if (runningStream !== r) return@launch
            val valid = runCatching { r.handle.isValid && r.info.isValid }.getOrDefault(false)
            if (!valid) {
                synchronized(prefetchLock) {
                    if (runningStream === r) {
                        r.prefetchActive = false
                        prefetchedNextIndex = null
                    }
                }
                return@launch
            }
            val targeted = ArrayList<Int>(20)
            runCatching {
                if (nextEp.sizeBytes <= 0L) return@runCatching
                val storage = r.info.files()
                val pieceLen = r.info.pieceLength().toLong().coerceAtLeast(16L * 1024L)
                val nextOffset = storage.fileOffset(nextEp.index)
                val nextFirstPiece = (nextOffset / pieceLen).toInt()
                val nextLastPiece = ((nextOffset + nextEp.sizeBytes - 1L) / pieceLen).toInt()

                val headCount = ((PREFETCH_HEAD_BUDGET_BYTES + pieceLen - 1L) / pieceLen).toInt().coerceIn(1, 16)
                val headEnd = (nextFirstPiece + headCount - 1).coerceAtMost(nextLastPiece)
                var deadlineStep = 0
                for (p in nextFirstPiece..headEnd) {
                    if (p in r.firstPiece..r.lastPiece) continue
                    if (runCatching { r.handle.havePiece(p) }.getOrDefault(false)) continue
                    runCatching {
                        r.handle.piecePriority(p, Priority.LOW)
                        r.handle.setPieceDeadline(p, 8_000 + deadlineStep * 200)
                    }
                    targeted.add(p)
                    deadlineStep++
                }

                val tailCount = ((PREFETCH_TAIL_BUDGET_BYTES + pieceLen - 1L) / pieceLen).toInt().coerceIn(1, 4)
                val tailStart = (nextLastPiece - tailCount + 1).coerceAtLeast(headEnd + 1)
                for (p in tailStart..nextLastPiece) {
                    if (p in r.firstPiece..r.lastPiece) continue
                    if (runCatching { r.handle.havePiece(p) }.getOrDefault(false)) continue
                    runCatching {
                        r.handle.piecePriority(p, Priority.LOW)
                    }
                    targeted.add(p)
                }
            }
            if (runningStream === r) {
                r.prefetchedPieces = targeted
                if (targeted.isEmpty()) r.prefetchActive = false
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
            // Use DEFAULT_DONT_DOWNLOAD instead of UPLOAD_MODE so peers exchange metadata normally
            // without prematurely downloading unwanted files before selection.
            session.download(magnetUri, cacheDir, TorrentFlags.DEFAULT_DONT_DOWNLOAD)
            val handle = awaitHandle(session, shaHash, gen, failure)
            val fallbackTrackers = MpvxTorrentRangeMath.selectFallbackTrackers(
                explicitTrackers = parsed.trackers,
                fallbackTrackers = TorrentGroupStorage.DEFAULT_PUBLIC_TRACKERS
            )
            fallbackTrackers.forEach { tracker ->
                runCatching { handle.addTracker(AnnounceEntry(tracker)) }
            }
            if (fallbackTrackers.isNotEmpty() || parsed.trackers.isNotEmpty()) {
                runCatching { handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL) }
            }
            val startMs = System.currentTimeMillis()
            val deadline = startMs + METADATA_TIMEOUT_MS
            var lastReannounceMs = startMs
            var injectedRescueTrackers = fallbackTrackers.isNotEmpty()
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
                val now = System.currentTimeMillis()
                runCatching {
                    val st = handle.status()
                    val peers = st.numPeers()
                    // Rescue stalled public magnets whose explicit tracker(s) returned <= 2 peers
                    // (common on mobile carriers that throttle UDP trackers).
                    if (!injectedRescueTrackers && peers <= 2 && now - startMs >= 10_000L) {
                        injectedRescueTrackers = true
                        TorrentGroupStorage.DEFAULT_PUBLIC_TRACKERS.forEach { tracker ->
                            runCatching { handle.addTracker(AnnounceEntry(tracker)) }
                        }
                        handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL)
                        lastReannounceMs = now
                    } else if (peers < 5 && now - lastReannounceMs >= 10_000L) {
                        lastReannounceMs = now
                        handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL)
                    }
                    _status.value = BuiltInTorrentStatus.Connecting(
                        phase = if (peers > 0) "Fetching torrent metadata..." else "Discovering peers...",
                        peers = peers,
                        seeds = st.numSeeds(),
                        downloadRateBytes = st.downloadPayloadRate().toLong(),
                        downloadedBytes = st.totalPayloadDownload().coerceAtLeast(0L),
                        freeSpaceBytes = runCatching { cacheDir.usableSpace }.getOrDefault(0L)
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
        gen: Long,
        preloaded: Pair<ByteArray, TorrentInfo>? = null
    ): Triple<TorrentHandle, TorrentInfo, String> {
        _status.value = BuiltInTorrentStatus.Connecting("Loading .torrent metadata...")
        val (payload, info) = preloaded ?: run {
            val bytes = readTorrentPayload(appCtx, source)
            val parsed = runCatching { TorrentInfo(bytes) }.getOrElse {
                throw BuiltInTorrentException("Invalid .torrent file.")
            }
            bytes to parsed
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
            if (metaTrackers.isNotEmpty()) runCatching { handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL) }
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
        // Masked setFlags preserves AUTO_MANAGED and other libtorrent defaults.
        handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD, TorrentFlags.SEQUENTIAL_DOWNLOAD)
        handle.clearPieceDeadlines()
        val storage = info.files()
        val priorities = Array(storage.numFiles()) { Priority.IGNORE }
        // Keep the selected file base priority at DEFAULT so TOP_PRIORITY + deadlines strictly
        // focus peer bandwidth on the active playhead and metadata probes instead of random middle pieces.
        priorities[selected.index] = Priority.DEFAULT
        handle.prioritizeFiles(priorities)

        val pieceLength = info.pieceLength().toLong().coerceAtLeast(16L * 1024L)
        val fileOffset = storage.fileOffset(selected.index)
        val firstPiece = (fileOffset / pieceLength).toInt()
        val lastPiece = if (selected.sizeBytes > 0L) {
            ((fileOffset + selected.sizeBytes - 1L) / pieceLength).toInt()
        } else firstPiece
        handle.setSequentialRange(firstPiece, lastPiece)

        val headCount = MpvxTorrentRangeMath.calculateInitialHeadPieceCount(info.pieceLength())
        val headEnd = (firstPiece + headCount - 1).coerceAtMost(lastPiece)
        for (p in firstPiece..headEnd) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(p, (p - firstPiece) * 100)
        }
        val tailCount = MpvxTorrentRangeMath.calculateInitialTailPieceCount(info.pieceLength())
        val tailStart = (lastPiece - tailCount + 1).coerceAtLeast(headEnd + 1)
        for (p in tailStart..lastPiece) {
            handle.piecePriority(p, Priority.SIX)
            handle.setPieceDeadline(p, 1_500 + (p - tailStart) * 150)
        }
        handle.unsetFlags(TorrentFlags.DEFAULT_DONT_DOWNLOAD)
        handle.unsetFlags(TorrentFlags.UPLOAD_MODE)
        handle.resume()
    }

    private fun launchTelemetryJob(
        gen: Long,
        handle: TorrentHandle,
        selected: BuiltInTorrentFile,
        localUrl: String,
        firstPiece: Int,
        lastPiece: Int,
        infoHash: String,
        nextEpisode: BuiltInTorrentFile?
    ): Job = scope.launch {
        var zeroPeerTicks = 0
        var tick = 0
        val pieceCount = (lastPiece - firstPiece + 1).coerceAtLeast(0)
        var cachedBuckets: List<Float> = emptyList()
        while (isActive && generation.get() == gen) {
            val valid = runCatching { handle.isValid }.getOrDefault(false)
            if (!valid) break
            runCatching {
                val st = handle.status()
                val peers = st.numPeers()
                if (peers < 3) {
                    zeroPeerTicks++
                    if (zeroPeerTicks % 12 == 0) {
                        runCatching { handle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL) }
                    }
                } else {
                    zeroPeerTicks = 0
                }
                val done = runCatching {
                    handle.fileProgress(TorrentHandle.PIECE_GRANULARITY).getOrNull(selected.index)
                }.getOrNull()?.coerceAtLeast(0L) ?: 0L
                val frac = if (selected.sizeBytes > 0L) (done.toDouble() / selected.sizeBytes).toFloat().coerceIn(0f, 1f) else 0f

                val shouldSampleHeatmap = lastPiece >= firstPiece &&
                    (tick == 0 || pieceCount <= HEAVY_TORRENT_PIECE_THRESHOLD || tick % 2 == 0)
                if (shouldSampleHeatmap) {
                    cachedBuckets = runCatching {
                        MpvxTorrentRangeMath.quantizePieceMap(firstPiece, lastPiece, HEATMAP_BUCKETS) { p ->
                            runCatching { handle.havePiece(p) }.getOrDefault(false)
                        }
                    }.getOrDefault(cachedBuckets)
                }

                val activeRun = runningStream
                val isPrefetching = if (activeRun != null && activeRun.prefetchActive) {
                    val tracked = activeRun.prefetchedPieces
                    if (tracked.isEmpty()) {
                        true
                    } else {
                        val pending = tracked.any { p -> !runCatching { handle.havePiece(p) }.getOrDefault(false) }
                        if (!pending) activeRun.prefetchActive = false
                        pending
                    }
                } else {
                    false
                }

                if (generation.get() == gen) {
                    _status.value = BuiltInTorrentStatus.Streaming(
                        localUrl = localUrl,
                        fileName = selected.name,
                        fileSizeBytes = selected.sizeBytes,
                        peers = peers,
                        seeds = st.numSeeds(),
                        downloadRateBytes = st.downloadPayloadRate().toLong(),
                        bufferProgress = frac,
                        uploadRateBytes = st.uploadPayloadRate().toLong(),
                        downloadedBytes = done,
                        pieceBuckets = cachedBuckets,
                        nextEpisodeIndex = nextEpisode?.index,
                        nextEpisodeName = nextEpisode?.name,
                        isPrefetchingNext = isPrefetching,
                        infoHash = infoHash
                    )
                }
            }
            tick++
            delay(1_000L)
        }
    }

    private fun applyNetworkPolicyToPack(pack: SettingsPack) {
        pack.setInteger(
            org.libtorrent4j.swig.settings_pack.int_types.upload_rate_limit.swigValue(),
            TorrentPrefs.uploadCapBytesPerSec.value.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        )
        pack.setInteger(
            org.libtorrent4j.swig.settings_pack.int_types.connections_limit.swigValue(),
            MpvxTorrentRangeMath.effectiveConnectionLimit(TorrentPrefs.batteryFriendlyPeers.value)
        )
    }

    private fun allocateCacheRoot(appCtx: Context, resumeHash: String?): Pair<File, Long> {
        val internalBase = appCtx.cacheDir
        val externalBase = runCatching { appCtx.externalCacheDir }.getOrNull()
        val intFree = runCatching { internalBase.usableSpace }.getOrDefault(0L)
        val extFree = externalBase?.let { runCatching { it.usableSpace }.getOrDefault(0L) } ?: 0L
        val preferExternalBySpace = externalBase != null && MpvxTorrentRangeMath.shouldPreferExternalCache(intFree, extFree)

        if (resumeHash != null) {
            val intDir = TorrentCacheManager.resolveResumeDir(appCtx, resumeHash, preferExternal = false)
            val extDir = if (externalBase != null) {
                TorrentCacheManager.resolveResumeDir(appCtx, resumeHash, preferExternal = true)
            } else null
            return when {
                extDir != null && extDir.isDirectory -> extDir to extFree
                intDir.isDirectory -> intDir to intFree
                preferExternalBySpace && extDir != null -> extDir to extFree
                else -> intDir to intFree
            }
        }

        val parent = selectBestCacheParent(appCtx)
        val freeBytes = if (externalBase != null && preferExternalBySpace) extFree else intFree
        return File(parent, UUID.randomUUID().toString()) to freeBytes
    }

    private fun clearPrefetchTracking() {
        synchronized(prefetchLock) {
            activeCatalog = null
            activeFileIndex = -1
            prefetchedNextIndex = null
        }
    }

    private fun selectBestCacheParent(appCtx: Context): File {
        val internalRoot = File(appCtx.cacheDir, TorrentCacheManager.STREAMING_ROOT_NAME)
        val externalCache = runCatching { appCtx.externalCacheDir }.getOrNull()
        val externalRoot = externalCache?.let { File(it, TorrentCacheManager.STREAMING_ROOT_NAME) }
        val intFree = runCatching { appCtx.cacheDir.usableSpace }.getOrDefault(0L)
        val extFree = externalCache?.let { runCatching { it.usableSpace }.getOrDefault(0L) } ?: 0L
        return if (externalRoot != null && MpvxTorrentRangeMath.shouldPreferExternalCache(intFree, extFree)) {
            externalRoot
        } else {
            internalRoot
        }
    }

    private fun pruneStaleCacheRoots(appCtx: Context) {
        val candidates = listOfNotNull(
            File(appCtx.cacheDir, TorrentCacheManager.STREAMING_ROOT_NAME),
            runCatching { appCtx.externalCacheDir }.getOrNull()?.let { File(it, TorrentCacheManager.STREAMING_ROOT_NAME) }
        )
        candidates.forEach { root ->
            runCatching {
                if (root.isDirectory) {
                    root.listFiles()?.forEach { child ->
                        runCatching { child.deleteRecursively() }
                    }
                }
            }
        }
    }

    private suspend fun stopRunningLocked() {
        val r = runningStream ?: return
        runningStream = null
        clearPrefetchTracking()
        r.statsJob.cancel()
        runCatching { r.proxy.close() }
        // Suspend instead of blocking the mutex thread while in-flight stats poll finishes.
        runCatching { withTimeoutOrNull(800L) { r.statsJob.join() } }
        cleanupSession(r.session, r.handle, r.cacheDir, preserveCache = r.isResumeCache, infoHash = r.infoHash)
    }

    private fun discardPreparedLocked() {
        val p = preparedSession ?: return
        preparedSession = null
        cleanupSession(p.session, p.handle, p.cacheDir, preserveCache = p.isResumeCache, infoHash = p.infoHash)
    }

    private fun cleanupSession(
        session: SessionManager?,
        handle: TorrentHandle?,
        cacheDir: File,
        preserveCache: Boolean = false,
        infoHash: String = ""
    ) {
        if (session != null) {
            synchronized(sessionLifecycleLock) {
                if (stoppedSessions.add(session)) {
                    // Drain network/piece activity and wait for torrent removal before delete_session()
                    // to prevent native libtorrent4j/Scudo double-free SIGABRT on Android 16+.
                    runCatching { session.pause() }
                    val expectedHash = infoHash.takeIf { it.length == 40 }
                        ?.let { runCatching { Sha1Hash.parseHex(it) }.getOrNull() }
                    if (handle != null) {
                        runCatching {
                            if (handle.isValid) {
                                runCatching { handle.clearPieceDeadlines() }
                                if (preserveCache) {
                                    session.remove(handle)
                                } else {
                                    session.remove(handle, SessionHandle.DELETE_FILES)
                                }
                            }
                        }
                        val removeDeadline = System.currentTimeMillis() + 1_200L
                        while (System.currentTimeMillis() < removeDeadline) {
                            val stillPresent = if (expectedHash != null) {
                                runCatching { session.find(expectedHash) != null }.getOrDefault(false)
                            } else {
                                runCatching { handle.isValid }.getOrDefault(false)
                            }
                            if (!stillPresent) break
                            runCatching { Thread.sleep(30L) }
                        }
                    }
                    // Allow libtorrent async disk/alert threads to settle before destroying lt::session.
                    runCatching { Thread.sleep(200L) }
                    runCatching {
                        if (session.isRunning) {
                            session.stop()
                        }
                    }
                }
            }
        }
        if (preserveCache) {
            runCatching { cacheDir.setLastModified(System.currentTimeMillis()) }
            appContext?.let { ctx ->
                runCatching {
                    TorrentCacheManager.pruneCache(
                        context = ctx,
                        maxBytes = TorrentPrefs.cacheLimitGb.value.toLong() * BYTES_PER_GB,
                        maxAgeMs = TorrentPrefs.cacheRetentionHours.value.toLong() * MS_PER_HOUR,
                        protectedHash = infoHash.ifBlank { null }
                    )
                }
            }
        } else {
            runCatching { cacheDir.deleteRecursively() }
            runCatching {
                cacheDir.parentFile?.takeIf { it.isDirectory && it.list().isNullOrEmpty() }?.delete()
            }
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
