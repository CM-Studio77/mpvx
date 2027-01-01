package com.cmstudio.player.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.cmstudio.player.Utils
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ytdlp.YtdlpManager
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class MpvAudioTrackMeta(
    val id: Int,
    val title: String = "",
    val language: String = "",
    val codec: String = "",
    val channelCount: Int = 0,
    val channelLayout: String = "",
    val sampleRateHz: Int = 0,
    val bitrateBps: Long = 0L,
    val isDefault: Boolean = false,
    val isSelected: Boolean = false
)

data class MpvLiveStatsSnapshot(
    val displayFps: Float = 0f,
    val estimatedVfFps: Float = 0f,
    val avSyncMs: Float = 0f,
    val voDroppedFrames: Long = 0L,
    val decoderDroppedFrames: Long = 0L,
    val mistimedFrames: Long = 0L,
    val delayedFrames: Long = 0L,
    val vsyncJitter: Double = 0.0,
    val freshPassAvgUs: Long = 0L,
    val freshPassPeakUs: Long = 0L,
    val redrawPassAvgUs: Long = 0L,
    val redrawPassPeakUs: Long = 0L,
    val passNames: List<String> = emptyList(),
    val cacheBytes: Long = 0L,
    val cacheSeconds: Float = 0f,
    val pixelFormat: String = "",
    val bitDepth: Int = 0,
    val aoName: String = "",
    val audioSampleRateHz: Int = 0,
    val audioFormatName: String = ""
)

data class VoPassesParseResult(
    val freshAvgUs: Long = 0L,
    val freshPeakUs: Long = 0L,
    val redrawAvgUs: Long = 0L,
    val redrawPeakUs: Long = 0L,
    val passNames: List<String> = emptyList()
)

data class MpvRuntimeSnapshot(
    val initialized: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isFileLoaded: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoRotate: Int = 0,
    val detectedFps: Float = 24f,
    val bitrateBps: Long = 0L,
    val codecName: String = "MPV",
    val hwdecCurrent: String = "",
    val voName: String = "gpu",
    val hdrLabel: String = "SDR",
    val channelLayout: String = "Stereo",
    val chapters: List<VideoChapterItem> = emptyList(),
    val currentChapterIndex: Int = -1,
    val videoTracks: List<PlayerTrackOption> = emptyList(),
    val audioTracks: List<PlayerTrackOption> = emptyList(),
    val subtitleTracks: List<PlayerTrackOption> = emptyList(),
    val currentSubText: String = "",
    val activeSecondarySid: Int = 0,
    val videoAspect: Double = 0.0,
    val mediaTitle: String = "",
    val lastError: String? = null,
    val audioTrackDetails: List<MpvAudioTrackMeta> = emptyList(),
    val stats: MpvLiveStatsSnapshot = MpvLiveStatsSnapshot()
)

/**
 * Clean-room process-safe `libmpv` playback engine controller backed by `is.xyz.mpv.MPVLib`.
 * Manages native initialization, Vulkan -> OpenGL fallback, surface attach/detach without tearing down
 * playback on rotation, FD URI resolution (`fd://`), track selection, dual subtitles, shaders, and audio DSP.
 */
object MpvEngineController : MPVLib.EventObserver, MPVLib.LogObserver {

    private const val TAG = "MpvEngineController"
    private val nativeLock = ReentrantLock(true)
    private val assetPrepLock = Any()
    private val engineExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mpv-engine").apply { isDaemon = true }
    }
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "mpv-scheduler").apply { isDaemon = true }
    }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun isMainThread(): Boolean =
        runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)

    private fun postToMain(r: Runnable) {
        runCatching { mainHandler.post(r) }
    }

    internal fun enqueueEngineCommand(action: () -> Unit) {
        engineExecutor.execute(action)
    }

    private fun runEngineLockedOrEnqueue(block: () -> Unit) {
        if (isMainThread()) {
            engineExecutor.execute { nativeLock.withLock { block() } }
        } else {
            nativeLock.withLock { block() }
        }
    }

    private val _snapshot = MutableStateFlow(MpvRuntimeSnapshot())
    val snapshot: StateFlow<MpvRuntimeSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var observerRegistered = false
    @Volatile
    private var logObserverRegistered = false
    @Volatile
    private var activeSurface: Surface? = null
    @Volatile
    private var desiredSurface: Surface? = null
    @Volatile
    private var attachedNativeSurface: Surface? = null
    @Volatile
    private var nativeSurfaceAttached = false
    @Volatile
    private var lastNativeLogError: String? = null
    @Volatile
    private var suspendedVideoTrackId: Int = -1
    @Volatile
    private var activeRenderConfig = EngineRenderConfig()
    @Volatile
    private var activeVoInUse = "gpu"
    @Volatile
    private var debandCpuFilterActive: Boolean = false
    private data class CachedVideoGeometry(
        val aspectMode: String,
        val zoomScale: Float,
        val panNormX: Float,
        val panNormY: Float,
        val mirrored: Boolean,
        val flippedVertical: Boolean
    )

    @Volatile
    private var lastSubtitleStyle: CachedSubtitleStyle? = null
    @Volatile
    private var lastVideoGeometry: CachedVideoGeometry? = null
    @Volatile
    private var controlsVisibleForSubMargin: Boolean = false

    private data class CachedSubtitleStyle(
        val fontSizeSp: Float,
        val colorArgb: Long,
        val bgArgb: Long,
        val bgOpacity: Float,
        val bottomPaddingDp: Int,
        val bold: Boolean,
        val italic: Boolean,
        val alignment: String,
        val overrideAssMode: String,
        val scaleByWindow: Boolean,
        val edgeType: String
    )
    @Volatile
    private var pendingPlayableUri: String? = null
    @Volatile
    private var pendingStartSeconds: Double? = null
    @Volatile
    private var pendingAutoPlay: Boolean = true
    @Volatile
    private var pendingInitialSubtitles: List<String> = emptyList()
    @Volatile
    private var pendingSubtitlesEnabled: Boolean = true
    @Volatile
    private var pendingInitialAudioUris: List<String> = emptyList()
    private val loadGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var pendingMediaLoad: Runnable? = null
    @Volatile
    private var currentSourceUri: Uri? = null
    @Volatile
    private var currentLoadAutoPlay: Boolean = true
    @Volatile
    private var currentLoadStartSec: Double = 0.0
    @Volatile
    private var swRetryAttemptedForGen: Long = -1L
    @Volatile
    private var lastLoadedWasHwdecNo: Boolean = false
    @Volatile
    private var pendingRedrawFuture: ScheduledFuture<*>? = null
    @Volatile
    private var surfaceDetachInProgress: Boolean = false
    @Volatile
    private var endCallback: (() -> Unit)? = null
    @Volatile
    private var currentMediaIsRemote: Boolean = false
    @Volatile
    private var statsCollectionEnabled: Boolean = false
    @Volatile
    private var lastPausedForCache: Boolean = false
    private const val IDLE_MPV_CORE_GRACE_MS = 3L * 60L * 1000L
    @Volatile
    private var idleReapFuture: java.util.concurrent.ScheduledFuture<*>? = null
    @Volatile
    private var lastSeeking: Boolean = false
    @Volatile
    private var statsPollingFuture: ScheduledFuture<*>? = null

    private data class PreparedInitEnv(
        val configDir: File,
        val cacheDir: File,
        val shaderDir: File,
        val ytdlOpts: Map<String, String>
    )

    fun setOnPlaybackEndedListener(listener: (() -> Unit)?) {
        endCallback = listener
    }

    private fun prepareInitEnv(ctx: Context): PreparedInitEnv {
        val (configDir, cacheDir, shaderDir) = prepareMpvDirectories(ctx)
        val ytdlOpts = YtdlpManager.buildMpvYtdlOptions(
            ctx,
            maxHeight = AppSettings.ytdlMaxHeight.value,
            codecPreference = AppSettings.ytdlCodecPreference.value,
            cookiesPath = AppSettings.ytdlCookiesPath.value,
            userAgent = AppSettings.ytdlCustomUserAgent.value,
            referer = AppSettings.ytdlCustomReferer.value,
            preferHdr = AppSettings.ytdlPreferHdr.value,
            writeSubs = AppSettings.ytdlWriteSubs.value,
            writeAutoSubs = AppSettings.ytdlWriteAutoSubs.value,
            geoBypass = AppSettings.ytdlGeoBypass.value,
            allowPlaylist = AppSettings.ytdlAllowPlaylist.value,
            proxyUrl = AppSettings.ytdlProxyUrl.value
        )
        return PreparedInitEnv(configDir, cacheDir, shaderDir, ytdlOpts)
    }

    fun ensureInitialized(context: Context, renderConfig: EngineRenderConfig): Boolean {
        val ctx = context.applicationContext
        appContext = ctx
        activeRenderConfig = renderConfig
        if (isInitialized) return true
        // Heavy asset extraction and yt-dlp env prep stay outside nativeLock
        val env = prepareInitEnv(ctx)
        return nativeLock.withLock {
            if (isInitialized) {
                true
            } else {
                initLocked(ctx, renderConfig, env)
            }
        }
    }

    suspend fun ensureInitializedAsync(context: Context, renderConfig: EngineRenderConfig): Boolean =
        withContext(Dispatchers.IO) { ensureInitialized(context, renderConfig) }

    private fun initLocked(ctx: Context, config: EngineRenderConfig, env: PreparedInitEnv): Boolean {
        val (configDir, cacheDir, shaderDir, ytdlOpts) = env
        val deviceVulkanOk = VulkanCapabilities.isDeviceSupported(ctx)
        val effectiveConfig = if (config.useVulkan && !deviceVulkanOk) {
            config.copy(useVulkan = false, forceOpenGlFallback = true)
        } else {
            config
        }
        val legacyAndroid10 = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
        val (vo, gpuApi, gpuContext) = MpvBackendOptions.resolveVideoBackend(effectiveConfig, avoidGpuNext = legacyAndroid10)
        activeVoInUse = vo

        return try {
            MPVLib.create(ctx)
            MPVLib.setOptionString("config", "yes")
            MPVLib.setOptionString("config-dir", configDir.absolutePath)
            MPVLib.setOptionString("gpu-shader-cache-dir", cacheDir.absolutePath)
            MPVLib.setOptionString("icc-cache-dir", cacheDir.absolutePath)
            MPVLib.setOptionString("keep-open", "yes")
            MPVLib.setOptionString("osd-level", "0")
            MPVLib.setOptionString("osd-bar", "no")
            MPVLib.setOptionString("osd-on-seek", "no")
            MPVLib.setOptionString("input-default-bindings", "no")
            MPVLib.setOptionString("osc", "no")
            ytdlOpts.forEach { (k, v) ->
                runCatching { MPVLib.setOptionString(k, v) }
            }
            MPVLib.setOptionString("profile", config.mpvProfile.ifBlank { "fast" })
            // Defer VO window creation until attachSurfaceLocked() supplies a valid Android Surface
            // to avoid Missing surface pointer / Failed GPU context / hevc_mediacodec NULL-window errors.
            MPVLib.setOptionString("vo", "null")
            MPVLib.setOptionString("gpu-api", gpuApi)
            MPVLib.setOptionString("gpu-context", gpuContext)
            MPVLib.setOptionString("hwdec", MpvBackendOptions.preferredHwdecMode(config.decoderPriority, avoidZeroCopy = legacyAndroid10))
            MPVLib.setOptionString("hwdec-codecs", MpvBackendOptions.safeHwdecCodecs())
            if (config.useYuv420p) {
                MPVLib.setOptionString("vf", "format=yuv420p")
            }
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val memInfo = android.app.ActivityManager.MemoryInfo()
            runCatching { am?.getMemoryInfo(memInfo) }
            val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
            val isLowRam = am?.isLowRamDevice == true || (totalRamMb in 1L..4096L)
            val cores = Runtime.getRuntime().availableProcessors()
            // Cap decoder threads on low/4GB RAM devices (even 8-core budget SoCs) to prevent avcodec_open2 aborts
            val decodeThreads = if (isLowRam || cores <= 4) 2 else 4
            MPVLib.setOptionString("vd-lavc-threads", decodeThreads.toString())
            // Disable direct-rendering plane writes into GPU memory to prevent libavcodec
            // avcodec_send_packet -> __memcpy_aarch64_simd SIGSEGV on ARM64 buffer reallocations.
            MPVLib.setOptionString("vd-lavc-dr", "no")
            MPVLib.setOptionString("vd-lavc-queue", "no")
            MPVLib.setOptionString("vd-lavc-film-grain", "auto")
            MPVLib.setOptionString("hls-bitrate", "no")
            MPVLib.setOptionString("http-allow-redirect", "yes")
            MPVLib.setOptionString("framedrop", "decoder")
            MPVLib.setOptionString("video-sync", "audio")
            MPVLib.setOptionString("ao", "audiotrack")
            MPVLib.setOptionString("audio-channels", "auto-safe")
            // Start muted before MPVLib.init() so no audio pop escapes before loadMedia applies real mute state.
            MPVLib.setOptionString("mute", "yes")
            val preferredAlang = MpvBackendOptions.mapPreferredLanguageToMpvCodes(AppSettings.audioLanguage.value)
            if (preferredAlang.isNotEmpty()) {
                MPVLib.setOptionString("alang", preferredAlang)
            }
            MPVLib.setOptionString("volume-max", "200")
            MPVLib.setOptionString("sub-auto", "fuzzy")
            MPVLib.setOptionString("sub-fix-timing", "yes")
            MPVLib.setOptionString("sub-ass-override", "scale")
            MPVLib.setOptionString("embeddedfonts", "yes")
            MPVLib.setOptionString("sub-fonts-dir", File(ctx.filesDir, "fonts").apply { mkdirs() }.absolutePath)
            val caFile = File(configDir, "cacert.pem")
            if (caFile.isFile) {
                MPVLib.setOptionString("tls-verify", "yes")
                MPVLib.setOptionString("tls-ca-file", caFile.absolutePath)
            } else {
                // Bundled libmpv on Android has no default CA store path unless tls-ca-file is provided
                MPVLib.setOptionString("tls-verify", "no")
            }
            val netTimeoutSec = AppSettings.networkTimeoutSec.value.coerceIn(15, 60)
            MPVLib.setOptionString("network-timeout", netTimeoutSec.toString())
            MPVLib.setOptionString(
                "stream-lavf-o",
                "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=5"
            )
            MPVLib.setOptionString("demuxer-lavf-o", "analyzeduration=3000000,probesize=4194304")
            MPVLib.setOptionString("force-seekable", "yes")
            MPVLib.setOptionString("user-agent", "MPVX Player/2.0")
            val (demuxMaxBytes, demuxBackBytes, streamBufBytes, cacheSecs) = when {
                isLowRam -> listOf("48MiB", "16MiB", "1MiB", "25")
                totalRamMb in 1L..6144L -> listOf("96MiB", "24MiB", "2MiB", "40")
                else -> listOf("128MiB", "32MiB", "2MiB", "50")
            }
            MPVLib.setOptionString("cache", "yes")
            MPVLib.setOptionString("cache-pause", "yes")
            MPVLib.setOptionString("cache-pause-wait", "2.5")
            MPVLib.setOptionString("cache-secs", cacheSecs)
            MPVLib.setOptionString("cache-on-disk", "no")
            MPVLib.setOptionString("stream-buffer-size", streamBufBytes)
            MPVLib.setOptionString("demuxer-readahead-secs", cacheSecs)
            MPVLib.setOptionString("demuxer-max-bytes", demuxMaxBytes)
            MPVLib.setOptionString("demuxer-max-back-bytes", demuxBackBytes)

            MPVLib.setOptionString("force-window", "no")
            MPVLib.setOptionString("idle", "yes")

            if (AppSettings.mpvConfEnabled.value) {
                val paused = AppSettings.mpvConfPausedGroups.value
                val parsed = MpvConfManager.validateAndParse(AppSettings.mpvConfText.value)
                parsed.validEntries
                    .filter { MpvConfManager.isEntryAllowed(it.key, paused) }
                    .forEach { entry ->
                        runCatching { MPVLib.setOptionString(entry.key, entry.value) }
                    }
            }

            MPVLib.init()

            if (com.cmstudio.player.BuildConfig.ENABLE_LUA_SCRIPTING) {
                val stagedScripts = MpvLuaScriptManager.syncEnabledScripts(
                    ctx,
                    scriptsEnabled = AppSettings.enableLuaScripts.value,
                    enabledSet = AppSettings.enabledLuaScripts.value
                )
                stagedScripts.forEach { scriptPath ->
                    runCatching { MPVLib.command("load-script", scriptPath) }
                }
            }

            MPVLib.setOptionString(
                "msg-level",
                if (PlaybackDiagnosticsLog.verboseEnabled) "all=v" else "all=warn"
            )
            MPVLib.setPropertyString("force-window", "no")
            MPVLib.setPropertyString("idle", "yes")
            if (!observerRegistered) {
                MPVLib.addObserver(this)
                observerRegistered = true
            }
            if (!logObserverRegistered) {
                MPVLib.addLogObserver(this)
                logObserverRegistered = true
            }
            observeCoreProperties()
            isInitialized = true
            _snapshot.update { it.copy(
                initialized = true,
                voName = "$vo/$gpuApi",
                lastError = null
            ) }
            applyPostInitRenderOptionsLocked(config, shaderDir)
            PlaybackDiagnosticsLog.info(
                engine = "MPV",
                category = "INIT",
                message = "Initialized libmpv ($vo/$gpuApi, hwdec=${MpvBackendOptions.preferredHwdecMode(config.decoderPriority, avoidZeroCopy = legacyAndroid10)})"
            )
            true
        } catch (t: Throwable) {
            Log.e(TAG, "MPV init failed (vulkan=${config.useVulkan}): ${t.message}", t)
            PlaybackDiagnosticsLog.warn(
                engine = "MPV",
                category = "INIT",
                message = "MPV init failed (vulkan=${config.useVulkan}): ${t.localizedMessage ?: "unknown"}"
            )
            if (observerRegistered) {
                runCatching { MPVLib.removeObserver(this) }
                observerRegistered = false
            }
            if (logObserverRegistered) {
                runCatching { MPVLib.removeLogObserver(this) }
                logObserverRegistered = false
            }
            runCatching { MPVLib.destroy() }
            isInitialized = false
            // Automatic Safe OpenGL & HWDEC fallback if MPV init fails
            if (!config.forceOpenGlFallback) {
                val safeFallback = config.copy(
                    useGpuNext = false,
                    useVulkan = false,
                    forceOpenGlFallback = true,
                    decoderPriority = "AUTO"
                )
                activeRenderConfig = safeFallback
                return initLocked(ctx, safeFallback, env)
            }
            _snapshot.update { it.copy(
                initialized = false,
                lastError = "MPV engine failed to start: ${t.localizedMessage ?: "unknown error"}"
            ) }
            false
        }
    }

    private fun observeCoreProperties() {
        val boolProps = listOf("pause", "paused-for-cache", "core-idle", "seeking", "eof-reached")
        val longProps = listOf("video-params/w", "video-params/h", "video-params/rotate", "chapter", "aid", "sid", "secondary-sid")
        val doubleProps = listOf("time-pos", "duration", "demuxer-cache-duration", "container-fps", "video-bitrate", "video-params/aspect")
        val strProps = listOf("video-codec", "hwdec-current", "video-params/gamma", "video-params/primaries", "video-params/pixelformat", "sub-text", "media-title")
        val nodeProps = listOf("track-list", "chapter-list")

        boolProps.forEach { MPVLib.observeProperty(it, MPVLib.MpvFormat.MPV_FORMAT_FLAG) }
        longProps.forEach { MPVLib.observeProperty(it, MPVLib.MpvFormat.MPV_FORMAT_INT64) }
        doubleProps.forEach { MPVLib.observeProperty(it, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE) }
        strProps.forEach { MPVLib.observeProperty(it, MPVLib.MpvFormat.MPV_FORMAT_STRING) }
        nodeProps.forEach { MPVLib.observeProperty(it, MPVLib.MpvFormat.MPV_FORMAT_NODE) }
    }

    fun warmAssets(ctx: Context) {
        prepareMpvDirectories(ctx.applicationContext)
    }

    private fun prepareMpvDirectories(ctx: Context): Triple<File, File, File> = synchronized(assetPrepLock) {
        val configDir = File(ctx.filesDir, "mpv").apply { mkdirs() }
        val cacheDir = File(ctx.cacheDir, "mpv_cache").apply { mkdirs() }
        val shaderDir = File(configDir, "shaders/anime4k").apply { mkdirs() }
        val hdrToysDir = File(configDir, "shaders/hdr-toys").apply { mkdirs() }
        val sentinel = File(configDir, ".mpvx_shaders_ready_v2")
        if (sentinel.isFile &&
            File(configDir, "cacert.pem").isFile &&
            File(shaderDir, "Anime4K_Clamp_Highlights.glsl").isFile &&
            File(hdrToysDir, "tone-mapping/astra.glsl").isFile
        ) {
            return@synchronized Triple(configDir, cacheDir, shaderDir)
        }

        copyAssetIfMissing(ctx, "cacert.pem", File(configDir, "cacert.pem"))
        copyAssetIfMissing(ctx, "subfont.ttf", File(configDir, "subfont.ttf"))
        copyAssetDirectory(ctx, "shaders/anime4k", shaderDir)
        copyAssetDirectory(ctx, "shaders/hdr-toys", hdrToysDir)
        runCatching { sentinel.writeText("ok") }
        Triple(configDir, cacheDir, shaderDir)
    }

    private fun copyAssetIfMissing(ctx: Context, assetPath: String, dest: File) {
        if (dest.isFile && dest.length() > 0L) return
        try {
            dest.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
        } catch (_: Throwable) {
        }
    }

    private fun copyAssetDirectory(ctx: Context, assetDir: String, destDir: File) {
        try {
            val entries = ctx.assets.list(assetDir) ?: return
            destDir.mkdirs()
            for (name in entries) {
                val childAsset = "$assetDir/$name"
                val childDest = File(destDir, name)
                val nested = ctx.assets.list(childAsset)
                if (nested.isNullOrEmpty()) {
                    copyAssetIfMissing(ctx, childAsset, childDest)
                } else {
                    copyAssetDirectory(ctx, childAsset, childDest)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun closePendingFdsLocked() {
        pendingPlayableUri?.let {
            Utils.closeDetachedFdIfNeeded(it)
            pendingPlayableUri = null
        }
        pendingMediaLoad = null
        if (pendingInitialSubtitles.isNotEmpty()) {
            pendingInitialSubtitles.forEach { Utils.closeDetachedFdIfNeeded(it) }
            pendingInitialSubtitles = emptyList()
        }
        if (pendingInitialAudioUris.isNotEmpty()) {
            pendingInitialAudioUris.forEach { Utils.closeDetachedFdIfNeeded(it) }
            pendingInitialAudioUris = emptyList()
        }
    }

    fun isSameSurfaceAttached(surface: Surface): Boolean =
        nativeSurfaceAttached && attachedNativeSurface === surface && desiredSurface === surface && surface.isValid

    fun attachSurface(surface: Surface, width: Int = 0, height: Int = 0, context: Context? = null) {
        cancelIdleCoreReap()
        surfaceDetachInProgress = false
        val appCtx = (context ?: appContext)?.applicationContext
        desiredSurface = surface
        activeSurface = surface
        if (isSameSurfaceAttached(surface)) {
            if (isMainThread()) {
                engineExecutor.execute {
                    nativeLock.withLock {
                        if (!isInitialized || desiredSurface !== surface || !surface.isValid) return@withLock
                        if (width > 0 && height > 0) {
                            MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
                        }
                        drainPendingMediaLoadOrRedrawLocked(surfaceJustAttached = false)
                    }
                }
            } else {
                nativeLock.withLock {
                    if (!isInitialized || desiredSurface !== surface || !surface.isValid) return@withLock
                    if (width > 0 && height > 0) {
                        MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
                    }
                    drainPendingMediaLoadOrRedrawLocked(surfaceJustAttached = false)
                }
            }
            return
        }
        if (isMainThread()) {
            nativeSurfaceAttached = false
            engineExecutor.execute {
                if (desiredSurface === surface && surface.isValid) {
                    attachSurfaceLocked(surface, width, height, appCtx)
                }
            }
            return
        }
        attachSurfaceLocked(surface, width, height, appCtx)
    }

    private fun attachSurfaceLocked(surface: Surface, width: Int, height: Int, appCtx: Context?) {
        val env = if (!isInitialized && appCtx != null) prepareInitEnv(appCtx) else null
        nativeLock.withLock {
            if (desiredSurface !== surface || !surface.isValid) {
                if (desiredSurface !== surface) nativeSurfaceAttached = false
                return
            }
            if (!isInitialized) {
                if (appCtx != null && env != null) {
                    initLocked(appCtx, activeRenderConfig, env)
                }
                if (!isInitialized) return
            }
            val alreadySameNative = attachedNativeSurface === surface && nativeSurfaceAttached
            if (!alreadySameNative) {
                val currentNative = attachedNativeSurface
                if (currentNative != null && currentNative !== surface && nativeSurfaceAttached) {
                    detachSurfaceLocked(currentNative)
                }
                activeSurface = surface
                if (!surface.isValid || desiredSurface !== surface) {
                    nativeSurfaceAttached = false
                    return
                }
                MPVLib.attachSurface(surface)
                attachedNativeSurface = surface
                nativeSurfaceAttached = true
            }
            if (width > 0 && height > 0) {
                MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
            }
            if (!alreadySameNative) {
                // Enable window before VO and restore video track after VO so the new ANativeWindow
                // is bound before MediaCodec/FFmpeg emits frames (prevents blank screen on resume).
                MPVLib.setPropertyString("force-window", "yes")
                MPVLib.setPropertyString("vo", activeVoInUse)
                val suspendedVid = suspendedVideoTrackId
                if (suspendedVid > 0) {
                    runCatching { MPVLib.setPropertyInt("vid", suspendedVid) }
                    suspendedVideoTrackId = -1
                } else {
                    val vidStr = runCatching { MPVLib.getPropertyString("vid")?.trim() }.getOrNull().orEmpty()
                    val currentVid = vidStr.toIntOrNull() ?: -1
                    if (vidStr != "auto" && currentVid <= 0) {
                        runCatching { MPVLib.setPropertyString("vid", "auto") }
                    }
                }
            }
            drainPendingMediaLoadOrRedrawLocked(surfaceJustAttached = !alreadySameNative)
        }
    }

    private fun schedulePausedFrameRedraw() {
        pendingRedrawFuture?.cancel(false)
        if (surfaceDetachInProgress) return
        pendingRedrawFuture = runCatching {
            scheduler.schedule({
                if (surfaceDetachInProgress) return@schedule
                engineExecutor.execute {
                    nativeLock.withLock {
                        if (!surfaceDetachInProgress && isInitialized && nativeSurfaceAttached && _snapshot.value.isFileLoaded && !_snapshot.value.isPlaying) {
                            runCatching { MPVLib.command("seek", "0", "relative+exact") }
                        }
                    }
                }
            }, 120L, TimeUnit.MILLISECONDS)
        }.getOrNull()
    }

    private fun drainPendingMediaLoadOrRedrawLocked(surfaceJustAttached: Boolean) {
        if (surfaceDetachInProgress) return
        val queued = pendingMediaLoad
        if (queued != null) {
            pendingMediaLoad = null
            queued.run()
        } else if (surfaceJustAttached && _snapshot.value.isFileLoaded && !_snapshot.value.isPlaying && _snapshot.value.videoWidth > 0) {
            // Defer paused frame redraw slightly so newly bound VO/ANativeWindow settles before seek
            schedulePausedFrameRedraw()
        }
    }

    fun isSurfaceAttached(): Boolean = nativeSurfaceAttached && activeSurface?.isValid == true
    fun getActiveSurface(): Surface? = activeSurface

    fun resizeSurface(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
        }
    }

    fun detachSurface(expectedSurface: Surface? = null) {
        val currentDesired = desiredSurface
        if (expectedSurface != null && currentDesired != null && currentDesired !== expectedSurface) {
            // A newer surface is already active on UI; still enqueue cleanup of any old native surface
            if (isMainThread()) {
                if (isInitialized) {
                    engineExecutor.execute { detachSurfaceLocked(expectedSurface) }
                }
                return
            }
            detachSurfaceLocked(expectedSurface)
            return
        }
        if (expectedSurface == null || currentDesired === expectedSurface) {
            surfaceDetachInProgress = true
            pendingRedrawFuture?.cancel(false)
            desiredSurface = null
        }
        if (expectedSurface == null || activeSurface === expectedSurface) {
            nativeSurfaceAttached = false
            activeSurface = null
        }
        if (isMainThread()) {
            if (!isInitialized) return
            // Bounded wait gives libmpv time to unbind vo/ANativeWindow before Android frees it
            // (prevents Android 10 eglSubDriverAndroid RefBase::incStrong SIGSEGV), while staying
            // well under Android's 5s Input Dispatching ANR threshold.
            val detachWaitMs = if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) 500L else 250L
            val done = java.util.concurrent.CountDownLatch(1)
            engineExecutor.execute {
                try {
                    detachSurfaceLocked(expectedSurface)
                } finally {
                    done.countDown()
                }
            }
            runCatching { done.await(detachWaitMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
            return
        }
        detachSurfaceLocked(expectedSurface)
    }

    private fun detachSurfaceLocked(expectedSurface: Surface? = null) {
        nativeLock.withLock {
            val currentNative = attachedNativeSurface
            if (expectedSurface != null && currentNative != null && currentNative !== expectedSurface) {
                return
            }
            if (expectedSurface != null && currentNative == null && !nativeSurfaceAttached) {
                return
            }
            if (isInitialized) {
                // Detach VO/window/native Surface FIRST so Android never destroys ANativeWindow
                // while libmpv/EGL still renders (prevents Android 10 eglSubDriverAndroid SIGSEGV).
                runCatching { MPVLib.setPropertyString("vo", "null") }
                runCatching { MPVLib.setPropertyString("force-window", "no") }
                runCatching { MPVLib.detachSurface() }
                val activeVid = runCatching { MPVLib.getPropertyString("vid")?.trim()?.toIntOrNull() }.getOrNull() ?: -1
                if (activeVid > 0) {
                    suspendedVideoTrackId = activeVid
                    runCatching { MPVLib.setPropertyString("vid", "no") }
                }
            }
            if (expectedSurface == null || attachedNativeSurface === expectedSurface) {
                attachedNativeSurface = null
            }
            if (desiredSurface == null || desiredSurface === expectedSurface) {
                nativeSurfaceAttached = false
                activeSurface = null
            }
        }
        if (!nativeSurfaceAttached && !_snapshot.value.isFileLoaded) {
            scheduleIdleCoreReap()
        }
    }

    private fun cancelIdleCoreReap() {
        idleReapFuture?.cancel(false)
        idleReapFuture = null
    }

    private fun scheduleIdleCoreReap() {
        cancelIdleCoreReap()
        if (!isInitialized) return
        idleReapFuture = runCatching {
            scheduler.schedule({
                if (isInitialized && !nativeSurfaceAttached && desiredSurface == null && !_snapshot.value.isFileLoaded) {
                    Log.d(TAG, "Releasing idle libmpv core after grace period to reclaim native RAM")
                    engineExecutor.execute { nativeLock.withLock { releaseEngineLocked() } }
                }
            }, IDLE_MPV_CORE_GRACE_MS, TimeUnit.MILLISECONDS)
        }.getOrNull()
    }

    /**
     * Immediately silences native audio output when the player Activity begins closing so no
     * buffered audio tail escapes before onDestroy finishes.
     */
    fun muteForTeardown() {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            runCatching { MPVLib.setPropertyBoolean("mute", true) }
        }
    }

    fun getVideoOutAspect(): Double? {
        val snap = _snapshot.value
        val rawAspect = if (snap.videoAspect > 0.001) snap.videoAspect else {
            if (snap.videoWidth > 0 && snap.videoHeight > 0) {
                snap.videoWidth.toDouble() / snap.videoHeight.toDouble()
            } else null
        }
        return rawAspect?.let { aspect ->
            if (aspect <= 0.001) return null
            val isRotated = (snap.videoRotate % 180 == 90)
            if (isRotated) 1.0 / aspect else aspect
        }
    }

    fun loadMedia(
        context: Context,
        uri: Uri,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        speed: Float = 1.0f,
        pitchCorrection: Boolean = true,
        fastSeek: Boolean = false,
        repeatMode: String = "OFF",
        initialSubUris: List<Uri> = emptyList(),
        initialAudioUris: List<Uri> = emptyList(),
        autoPlay: Boolean = true,
        initialVolumePct: Int = 100,
        initialMuted: Boolean = false,
        subtitlesEnabled: Boolean = true
    ) {
        val ctx = context.applicationContext
        cancelIdleCoreReap()
        val playable = Utils.resolvePlayableUriForMpv(ctx, uri) ?: uri.toString()
        val resolvedSubs = initialSubUris.mapNotNull { Utils.resolvePlayableUriForMpv(ctx, it) ?: it.toString() }
        val resolvedAudio = initialAudioUris.mapNotNull { Utils.resolvePlayableUriForMpv(ctx, it) ?: it.toString() }
        if (!isInitialized && !ensureInitialized(ctx, activeRenderConfig)) {
            Utils.closeDetachedFdIfNeeded(playable)
            resolvedSubs.forEach { Utils.closeDetachedFdIfNeeded(it) }
            resolvedAudio.forEach { Utils.closeDetachedFdIfNeeded(it) }
            return
        }
        val ytdlOpts = YtdlpManager.buildMpvYtdlOptions(
            ctx,
            maxHeight = AppSettings.ytdlMaxHeight.value,
            codecPreference = AppSettings.ytdlCodecPreference.value,
            cookiesPath = AppSettings.ytdlCookiesPath.value,
            userAgent = AppSettings.ytdlCustomUserAgent.value,
            referer = AppSettings.ytdlCustomReferer.value,
            preferHdr = AppSettings.ytdlPreferHdr.value,
            writeSubs = AppSettings.ytdlWriteSubs.value,
            writeAutoSubs = AppSettings.ytdlWriteAutoSubs.value,
            geoBypass = AppSettings.ytdlGeoBypass.value,
            allowPlaylist = AppSettings.ytdlAllowPlaylist.value,
            proxyUrl = AppSettings.ytdlProxyUrl.value
        )
        nativeLock.withLock {
            if (!isInitialized) {
                Utils.closeDetachedFdIfNeeded(playable)
                resolvedSubs.forEach { Utils.closeDetachedFdIfNeeded(it) }
                resolvedAudio.forEach { Utils.closeDetachedFdIfNeeded(it) }
                return
            }
            closePendingFdsLocked()
            ytdlOpts.forEach { (k, v) ->
                runCatching { MPVLib.setOptionString(k, v) }
            }
            val customUa = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?.replace(Regex("[\\r\\n]+"), " ")?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: AppSettings.ytdlCustomUserAgent.value.takeIf { it.isNotBlank() }
                ?: "MPVX Player/2.0"
            val customRef = headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                ?.replace(Regex("[\\r\\n]+"), " ")?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: AppSettings.ytdlCustomReferer.value.takeIf { it.isNotBlank() }
                ?: ""
            MPVLib.setOptionString("user-agent", customUa)
            if (customRef.isNotEmpty()) {
                MPVLib.setOptionString("referrer", customRef)
            } else {
                MPVLib.setOptionString("referrer", "")
            }
            val extraHeaders = headers.filterKeys {
                !it.equals("User-Agent", ignoreCase = true) && !it.equals("Referer", ignoreCase = true)
            }
            val headerField = MpvBackendOptions.buildHttpHeaderOption(extraHeaders)
            if (headerField.isNotEmpty()) {
                MPVLib.setOptionString("http-header-fields", headerField)
            } else {
                MPVLib.setOptionString("http-header-fields", "")
            }
            val isRemoteLoad = isRemoteStreamUriString(playable)
            val isBuiltInTorrent = com.cmstudio.player.torrent.MpvxTorrentEngine.isBuiltInStreamUrl(playable)
            currentMediaIsRemote = isRemoteLoad
            val safeNetTimeout = com.cmstudio.player.torrent.MpvxTorrentRangeMath.calculateSafeNetworkTimeoutSec(
                isBuiltInTorrent = isBuiltInTorrent,
                userTimeoutSec = AppSettings.networkTimeoutSec.value
            )
            runCatching {
                MPVLib.setOptionString("network-timeout", safeNetTimeout.toString())
                MPVLib.setOptionString("cache-pause-wait", if (isBuiltInTorrent) "1.5" else "2.5")
                MPVLib.setOptionString(
                    "demuxer-lavf-o",
                    if (isBuiltInTorrent) {
                        "analyzeduration=10000000,probesize=10485760"
                    } else {
                        "analyzeduration=5000000,probesize=6291456"
                    }
                )
                MPVLib.setOptionString(
                    "stream-lavf-o",
                    if (isBuiltInTorrent) {
                        "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=3"
                    } else {
                        "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_delay_max=5"
                    }
                )
            }
            MPVLib.setPropertyBoolean("audio-pitch-correction", pitchCorrection)
            MPVLib.setPropertyDouble("speed", speed.toDouble().coerceIn(0.25, 4.0))
            val alang = MpvBackendOptions.mapPreferredLanguageToMpvCodes(AppSettings.audioLanguage.value)
            runCatching { MPVLib.setPropertyString("alang", if (alang.isNotEmpty()) alang else "") }
            val clampedInitVol = initialVolumePct.coerceIn(0, 200)
            MPVLib.setPropertyDouble("volume", clampedInitVol.toDouble())
            MPVLib.setPropertyBoolean("mute", initialMuted || clampedInitVol <= 0)
            MPVLib.setOptionString("hr-seek", if (fastSeek) "no" else "yes")
            MPVLib.setOptionString("loop-file", if (repeatMode == "ONE") "inf" else "no")
            if (subtitlesEnabled) {
                MPVLib.setOptionString("sid", "auto")
            } else {
                MPVLib.setOptionString("sid", "no")
                MPVLib.setOptionString("secondary-sid", "no")
            }

            val legacyAndroid10 = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
            val configuredHwdec = MpvBackendOptions.preferredHwdecMode(activeRenderConfig.decoderPriority, avoidZeroCopy = legacyAndroid10)
            runCatching { MPVLib.setPropertyString("hwdec", configuredHwdec) }
            runCatching { MPVLib.setOptionString("hwdec-codecs", MpvBackendOptions.safeHwdecCodecs()) }
            lastLoadedWasHwdecNo = configuredHwdec == "no"
            currentSourceUri = uri
            currentLoadAutoPlay = autoPlay
            currentLoadStartSec = if (startPositionMs > 0L) startPositionMs / 1000.0 else 0.0
            pendingAutoPlay = autoPlay
            pendingStartSeconds = if (startPositionMs > 0L) startPositionMs / 1000.0 else null
            pendingPlayableUri = playable
            pendingInitialSubtitles = resolvedSubs
            pendingInitialAudioUris = resolvedAudio
            pendingSubtitlesEnabled = subtitlesEnabled
            val newGen = loadGeneration.incrementAndGet()
            swRetryAttemptedForGen = if (lastLoadedWasHwdecNo) newGen else -1L

            lastNativeLogError = null
            lastPausedForCache = false
            lastSeeking = false
            _snapshot.update { it.copy(
                isFileLoaded = false,
                isBuffering = isRemoteLoad && autoPlay,
                isEnded = false,
                positionMs = startPositionMs.coerceAtLeast(0L),
                videoWidth = 0,
                videoHeight = 0,
                videoRotate = 0,
                videoAspect = 0.0,
                currentSubText = "",
                activeSecondarySid = 0,
                lastError = null
            ) }
            MPVLib.setPropertyBoolean("pause", !autoPlay)

            val executeLoad = Runnable {
                pendingPlayableUri = null
                try {
                    MPVLib.setPropertyString("vid", "auto")
                    MPVLib.setPropertyString("vo", activeVoInUse)
                    MPVLib.setPropertyString("force-window", "yes")
                    MPVLib.setPropertyBoolean("pause", !autoPlay)
                    MPVLib.command("loadfile", playable, "replace")
                } catch (t: Throwable) {
                    Utils.closeDetachedFdIfNeeded(playable)
                    Log.w(TAG, "MPV loadfile failed: ${t.message}")
                }
            }
            val surf = activeSurface
            if (nativeSurfaceAttached && surf != null && surf.isValid) {
                executeLoad.run()
            } else {
                // Surface not attached yet; defer loadfile until attachSurface finishes
                pendingMediaLoad = executeLoad
            }
        }
    }

    suspend fun loadMediaAsync(
        context: Context,
        uri: Uri,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        speed: Float = 1.0f,
        pitchCorrection: Boolean = true,
        fastSeek: Boolean = false,
        repeatMode: String = "OFF",
        initialSubUris: List<Uri> = emptyList(),
        initialAudioUris: List<Uri> = emptyList(),
        autoPlay: Boolean = true,
        initialVolumePct: Int = 100,
        initialMuted: Boolean = false,
        subtitlesEnabled: Boolean = true
    ) = withContext(Dispatchers.IO) {
        loadMedia(
            context, uri, startPositionMs, headers, speed,
            pitchCorrection, fastSeek, repeatMode, initialSubUris, initialAudioUris, autoPlay,
            initialVolumePct, initialMuted, subtitlesEnabled
        )
    }

    fun setMuted(muted: Boolean) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyBoolean("mute", muted)
        }
    }

    fun play() = setPaused(false)
    fun pause() = setPaused(true)
    fun togglePlayPause() {
        val pausedNow = !_snapshot.value.isPlaying
        setPaused(!pausedNow)
    }

    fun setPaused(paused: Boolean) {
        pendingAutoPlay = !paused
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyBoolean("pause", paused)
            if (paused && _snapshot.value.isFileLoaded) {
                // Ensure current video frame stays pinned on ANativeWindow
                runCatching {
                    MPVLib.command("seek", "0", "relative+exact")
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(positionMs = clamped) }
        val sec = clamped / 1000.0
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.command("seek", String.format(Locale.US, "%.3f", sec), "absolute")
            if (!_snapshot.value.isPlaying && _snapshot.value.isFileLoaded) {
                runCatching {
                    MPVLib.command("seek", "0", "relative+exact")
                }
            }
        }
    }

    fun stepFrame(forward: Boolean) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyBoolean("pause", true)
            MPVLib.command(if (forward) "frame-step" else "frame-back-step")
        }
    }

    fun setSpeed(speed: Float, pitchCorrection: Boolean) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyBoolean("audio-pitch-correction", pitchCorrection)
            MPVLib.setPropertyDouble("speed", speed.toDouble().coerceIn(0.25, 4.0))
        }
    }

    fun setRepeatMode(mode: String) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setOptionString("loop-file", if (mode == "ONE") "inf" else "no")
        }
    }

    fun setFastSeek(fast: Boolean) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setOptionString("hr-seek", if (fast) "no" else "yes")
        }
    }

    fun setVerboseLogging(enabled: Boolean) {
        PlaybackDiagnosticsLog.setVerboseEnabled(enabled)
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            runCatching { MPVLib.setOptionString("msg-level", if (enabled) "all=v" else "all=warn") }
        }
    }

    fun setAudioDelayMs(delayMs: Int) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyDouble("audio-delay", delayMs / 1000.0)
        }
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyDouble("sub-delay", delayMs / 1000.0)
        }
    }

    fun setSubtitleSpeedMilli(speedMilli: Int) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            val speed = (speedMilli / 1000.0).coerceIn(0.1, 10.0)
            MPVLib.setPropertyDouble("sub-speed", speed)
        }
    }

    fun setSubtitleFontsDir(path: String) {
        if (path.isBlank()) return
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            MPVLib.setPropertyString("sub-fonts-dir", path)
        }
    }

    suspend fun setSubtitleFontsDirAsync(path: String) = withContext(Dispatchers.IO) {
        setSubtitleFontsDir(path)
    }

    fun selectAudioTrack(mpvTrackId: Int) {
        _snapshot.update { snap ->
            val updatedTracks = snap.audioTracks.map { it.copy(selected = it.trackIndex == mpvTrackId) }
            val updatedDetails = snap.audioTrackDetails.map { it.copy(isSelected = it.id == mpvTrackId) }
            val chosenLayout = updatedDetails.firstOrNull { it.isSelected }?.channelLayout?.takeIf { it.isNotBlank() }
            snap.copy(
                audioTracks = updatedTracks,
                audioTrackDetails = updatedDetails,
                channelLayout = chosenLayout ?: snap.channelLayout
            )
        }
        val applyAndRefresh = Runnable {
            nativeLock.withLock {
                if (!isInitialized) return@Runnable
                runCatching {
                    if (mpvTrackId > 0) {
                        MPVLib.setPropertyInt("aid", mpvTrackId)
                    } else {
                        MPVLib.setPropertyString("aid", "no")
                    }
                }.onFailure { err ->
                    PlaybackDiagnosticsLog.warn("MPV", "AUDIO", "Failed switching audio track #$mpvTrackId: ${err.message}")
                }
            }
            refreshTrackLists()
            runCatching { scheduler.schedule({ refreshTrackLists() }, 200L, TimeUnit.MILLISECONDS) }
            runCatching { scheduler.schedule({ refreshTrackLists() }, 600L, TimeUnit.MILLISECONDS) }
        }
        if (isMainThread()) {
            engineExecutor.execute(applyAndRefresh)
            return
        }
        applyAndRefresh.run()
    }

    fun selectSubtitleTrack(mpvTrackId: Int) {
        if (isMainThread()) {
            engineExecutor.execute {
                nativeLock.withLock {
                    if (isInitialized) {
                        MPVLib.setPropertyString("sub-visibility", "yes")
                        MPVLib.setPropertyInt("sid", mpvTrackId)
                    }
                }
                refreshTrackLists()
            }
            return
        }
        nativeLock.withLock {
            if (!isInitialized) return
            MPVLib.setPropertyString("sub-visibility", "yes")
            MPVLib.setPropertyInt("sid", mpvTrackId)
        }
        refreshTrackLists()
    }

    fun selectSecondarySubtitleTrack(mpvTrackId: Int?) {
        _snapshot.update { it.copy(activeSecondarySid = if (mpvTrackId == null || mpvTrackId <= 0) 0 else mpvTrackId) }
        if (isMainThread()) {
            engineExecutor.execute {
                nativeLock.withLock {
                    if (isInitialized) {
                        if (mpvTrackId == null || mpvTrackId <= 0) {
                            MPVLib.setPropertyString("secondary-sid", "no")
                        } else {
                            MPVLib.setPropertyString("sub-visibility", "yes")
                            MPVLib.setPropertyInt("secondary-sid", mpvTrackId)
                        }
                    }
                }
                refreshTrackLists()
            }
            return
        }
        nativeLock.withLock {
            if (!isInitialized) return
            if (mpvTrackId == null || mpvTrackId <= 0) {
                MPVLib.setPropertyString("secondary-sid", "no")
            } else {
                MPVLib.setPropertyString("sub-visibility", "yes")
                MPVLib.setPropertyInt("secondary-sid", mpvTrackId)
            }
        }
        refreshTrackLists()
    }

    fun disableSubtitles() {
        _snapshot.update { it.copy(activeSecondarySid = 0, currentSubText = "") }
        if (isMainThread()) {
            engineExecutor.execute {
                nativeLock.withLock {
                    if (isInitialized) {
                        MPVLib.setPropertyString("sid", "no")
                        MPVLib.setPropertyString("secondary-sid", "no")
                    }
                }
                refreshTrackLists()
            }
            return
        }
        nativeLock.withLock {
            if (!isInitialized) return
            MPVLib.setPropertyString("sid", "no")
            MPVLib.setPropertyString("secondary-sid", "no")
        }
        refreshTrackLists()
    }

    fun addExternalAudio(context: Context, uri: Uri): Boolean {
        val path = Utils.resolvePlayableUriForMpv(context.applicationContext, uri) ?: return false
        val added = nativeLock.withLock {
            if (!isInitialized) {
                Utils.closeDetachedFdIfNeeded(path)
                return false
            }
            try {
                MPVLib.command("audio-add", path, "select")
                true
            } catch (_: Throwable) {
                Utils.closeDetachedFdIfNeeded(path)
                false
            }
        }
        if (added) {
            scheduler.schedule({ refreshTrackLists() }, 250L, TimeUnit.MILLISECONDS)
        }
        return added
    }

    suspend fun addExternalAudioAsync(context: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) { addExternalAudio(context, uri) }

    fun addExternalSubtitle(context: Context, uri: Uri): Boolean {
        val path = Utils.resolvePlayableUriForMpv(context.applicationContext, uri) ?: return false
        val added = nativeLock.withLock {
            if (!isInitialized) {
                Utils.closeDetachedFdIfNeeded(path)
                return false
            }
            try {
                MPVLib.setPropertyString("sub-visibility", "yes")
                MPVLib.command("sub-add", path, "select")
                true
            } catch (_: Throwable) {
                Utils.closeDetachedFdIfNeeded(path)
                false
            }
        }
        if (added) {
            scheduler.schedule({ refreshTrackLists() }, 250L, TimeUnit.MILLISECONDS)
        }
        return added
    }

    suspend fun addExternalSubtitleAsync(context: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) { addExternalSubtitle(context, uri) }

    fun applyAudioEffects(
        boostPct: Int,
        eqBandsDb: List<Float>,
        channelMode: String,
        nightCompressor: Boolean,
        normalizeVolume: Boolean = false,
        boostCapPct: Int = 200
    ) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            val clampedCap = boostCapPct.coerceIn(100, 200)
            val vol = boostPct.coerceIn(0, clampedCap).toDouble()
            MPVLib.setPropertyDouble("volume", vol)
            MPVLib.setPropertyBoolean("mute", vol <= 0.5)
            val chain = MpvBackendOptions.buildAudioFilterChain(eqBandsDb, channelMode, nightCompressor, normalizeVolume)
            MPVLib.setPropertyString("af", chain)
        }
    }

    fun applySubtitleStyle(
        fontSizeSp: Float,
        colorArgb: Long,
        bgArgb: Long,
        bgOpacity: Float,
        bottomPaddingDp: Int,
        bold: Boolean,
        italic: Boolean,
        alignment: String,
        overrideAssMode: String = "SCALE",
        scaleByWindow: Boolean = true,
        edgeType: String = "DROP_SHADOW",
        controlsVisible: Boolean = controlsVisibleForSubMargin
    ) {
        controlsVisibleForSubMargin = controlsVisible
        val style = CachedSubtitleStyle(
            fontSizeSp = fontSizeSp,
            colorArgb = colorArgb,
            bgArgb = bgArgb,
            bgOpacity = bgOpacity,
            bottomPaddingDp = bottomPaddingDp,
            bold = bold,
            italic = italic,
            alignment = alignment,
            overrideAssMode = overrideAssMode,
            scaleByWindow = scaleByWindow,
            edgeType = edgeType
        )
        lastSubtitleStyle = style
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            applySubtitleStyleLocked(style, controlsVisible)
        }
    }

    private fun applySubtitleStyleLocked(style: CachedSubtitleStyle, controlsVisible: Boolean = controlsVisibleForSubMargin) {
        val scale = (style.fontSizeSp / 22f).coerceIn(0.4f, 3.0f).toDouble()
        MPVLib.setPropertyDouble("sub-scale", scale)
        MPVLib.setPropertyString("sub-scale-by-window", if (style.scaleByWindow) "yes" else "no")
        val normalizedAss = when (style.overrideAssMode.trim().uppercase(Locale.ROOT)) {
            "NO", "YES", "FORCE", "STRIP" -> style.overrideAssMode.trim().lowercase(Locale.ROOT)
            else -> "scale"
        }
        MPVLib.setPropertyString("sub-ass-override", normalizedAss)
        val effectivePadDp = style.bottomPaddingDp + if (controlsVisible) 78 else 0
        MPVLib.setPropertyInt("sub-margin-y", (effectivePadDp * 1.6f).roundToInt().coerceIn(8, 300))
        MPVLib.setPropertyBoolean("sub-bold", style.bold)
        MPVLib.setPropertyBoolean("sub-italic", style.italic)
        MPVLib.setPropertyString("sub-align-x", when (style.alignment) {
            "LEFT" -> "left"
            "RIGHT" -> "right"
            else -> "center"
        })
        val fg = String.format(Locale.US, "#FF%06X", (style.colorArgb.toInt() and 0x00FFFFFF))
        val clampedOpacity = style.bgOpacity.coerceIn(0f, 1f)
        val alphaHex = ((clampedOpacity * 255f).roundToInt() and 0xFF)
        val bgRgb = style.bgArgb.toInt() and 0x00FFFFFF
        val bg = String.format(Locale.US, "#%02X%06X", alphaHex, bgRgb)
        MPVLib.setPropertyString("sub-color", fg)
        MPVLib.setPropertyString("sub-back-color", bg)
        if (clampedOpacity > 0.01f) {
            // In mpv/libass, SRT/VTT/ASS boxes use BorderStyle=3 with OutlineColour/BackColour
            // encoded as ASS &HAABBGGRR& (inverted alpha: 00 = opaque, FF = transparent).
            val assAlpha = (255 - alphaHex).coerceIn(0, 255)
            val r = (bgRgb shr 16) and 0xFF
            val g = (bgRgb shr 8) and 0xFF
            val b = bgRgb and 0xFF
            val assBoxColor = String.format(Locale.US, "&H%02X%02X%02X%02X&", assAlpha, b, g, r)
            MPVLib.setPropertyString("sub-border-style", "background-box")
            MPVLib.setPropertyDouble("sub-border-size", 4.0)
            MPVLib.setPropertyDouble("sub-shadow-offset", 0.0)
            MPVLib.setPropertyString("sub-shadow-color", "#00000000")
            runCatching {
                MPVLib.setPropertyString(
                    "sub-ass-style-overrides",
                    "BorderStyle=3,OutlineColour=$assBoxColor,BackColour=$assBoxColor,Shadow=0"
                )
            }
        } else {
            runCatching { MPVLib.setPropertyString("sub-ass-style-overrides", "") }
            MPVLib.setPropertyString("sub-border-style", "outline-and-shadow")
            when (style.edgeType.trim().uppercase(Locale.ROOT)) {
                "OUTLINE" -> {
                    MPVLib.setPropertyDouble("sub-border-size", 3.0)
                    MPVLib.setPropertyDouble("sub-shadow-offset", 0.0)
                    MPVLib.setPropertyString("sub-shadow-color", "#00000000")
                }
                "NONE" -> {
                    MPVLib.setPropertyDouble("sub-border-size", 0.0)
                    MPVLib.setPropertyDouble("sub-shadow-offset", 0.0)
                    MPVLib.setPropertyString("sub-shadow-color", "#00000000")
                }
                else -> {
                    MPVLib.setPropertyDouble("sub-border-size", 2.0)
                    MPVLib.setPropertyDouble("sub-shadow-offset", 1.5)
                    MPVLib.setPropertyString("sub-shadow-color", "#99000000")
                }
            }
        }
    }

    fun applyVideoGeometry(
        aspectMode: String,
        zoomScale: Float,
        panNormX: Float,
        panNormY: Float,
        mirrored: Boolean,
        flippedVertical: Boolean
    ) {
        val geom = CachedVideoGeometry(aspectMode, zoomScale, panNormX, panNormY, mirrored, flippedVertical)
        lastVideoGeometry = geom
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            applyVideoGeometryLocked(geom)
        }
    }

    private fun applyVideoGeometryLocked(geom: CachedVideoGeometry) {
        val normAspect = PlayerGeometryMath.normalizeAspectMode(geom.aspectMode)
        val isStretch = normAspect == "Stretch"
        MPVLib.setPropertyString("keepaspect", if (isStretch) "no" else "yes")
        val explicitRatio = PlayerGeometryMath.resolveExplicitAspectRatio(normAspect)
        val ratioStr = if (explicitRatio != null) {
            val rot = ((_snapshot.value.videoRotate % 360) + 360) % 360
            val directedRatio = if (rot == 90 || rot == 270) {
                1.0 / explicitRatio.toDouble()
            } else {
                explicitRatio.toDouble()
            }
            String.format(Locale.US, "%.4f", directedRatio)
        } else {
            "no"
        }
        MPVLib.setPropertyString("video-aspect-override", ratioStr)
        val panScan = if (normAspect == "Fill" || normAspect == "Zoom") 1.0 else 0.0
        MPVLib.setPropertyDouble("panscan", panScan)
        // MPV video-zoom is base-2 log scale (`2^video-zoom == linear scale`)
        val mpvZoom = if (geom.zoomScale > 0.01f) ln(geom.zoomScale.toDouble()) / ln(2.0) else 0.0
        MPVLib.setPropertyDouble("video-zoom", mpvZoom.coerceIn(-1.5, 2.5))
        MPVLib.setPropertyDouble("video-pan-x", geom.panNormX.toDouble().coerceIn(-0.8, 0.8))
        MPVLib.setPropertyDouble("video-pan-y", geom.panNormY.toDouble().coerceIn(-0.8, 0.8))

        val filters = mutableListOf<String>()
        if (activeRenderConfig.useYuv420p) filters += "format=yuv420p"
        if (geom.mirrored) filters += "hflip"
        if (geom.flippedVertical) filters += "vflip"
        MPVLib.setPropertyString("vf", filters.joinToString(","))
    }

    fun setVideoCrop(cropSpec: String) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            runCatching { MPVLib.setPropertyString("video-crop", cropSpec) }
        }
    }

    fun setVideoFilter(property: String, value: Int) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            runCatching {
                if (property == "sharpen") {
                    MPVLib.setPropertyDouble("sharpen", value.coerceIn(-5, 5).toDouble())
                } else {
                    MPVLib.setPropertyInt(property, value.coerceIn(-100, 100))
                }
            }
        }
    }

    fun setDeband(enabled: Boolean) {
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            runCatching {
                MPVLib.setPropertyString("deband", if (enabled) "yes" else "no")
            }
        }
    }

    fun needsReinitForRenderConfig(config: EngineRenderConfig): Boolean {
        if (!isInitialized) return false
        val legacyAndroid10 = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
        return MpvBackendOptions.resolveVideoBackend(activeRenderConfig, avoidGpuNext = legacyAndroid10) !=
            MpvBackendOptions.resolveVideoBackend(config, avoidGpuNext = legacyAndroid10) ||
            activeRenderConfig.mpvProfile != config.mpvProfile
    }

    fun reinitializeForRenderConfig(
        context: Context,
        config: EngineRenderConfig,
        surface: Surface? = activeSurface,
        width: Int = 0,
        height: Int = 0
    ): Boolean {
        val ctx = context.applicationContext
        appContext = ctx
        val env = prepareInitEnv(ctx)
        return nativeLock.withLock {
            val savedSurface = surface?.takeIf { it.isValid } ?: activeSurface?.takeIf { it.isValid }
            statsPollingFuture?.cancel(false)
            statsPollingFuture = null
            releaseEngineLocked()
            val ok = initLocked(ctx, config, env)
            if (ok && savedSurface != null && savedSurface.isValid &&
                (desiredSurface == null || desiredSurface === savedSurface)
            ) {
                attachSurfaceLocked(savedSurface, width, height, ctx)
            }
            ok
        }
    }

    suspend fun reinitializeForRenderConfigAsync(
        context: Context,
        config: EngineRenderConfig,
        surface: Surface? = activeSurface,
        width: Int = 0,
        height: Int = 0
    ): Boolean = withContext(Dispatchers.IO) {
        reinitializeForRenderConfig(context, config, surface, width, height)
    }

    fun applyRenderAndShaderConfig(context: Context, config: EngineRenderConfig) {
        val appCtx = context.applicationContext
        runEngineLockedOrEnqueue {
            val legacyAndroid10 = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
            val prevHwdec = MpvBackendOptions.preferredHwdecMode(activeRenderConfig.decoderPriority, avoidZeroCopy = legacyAndroid10)
            val nextHwdec = MpvBackendOptions.preferredHwdecMode(config.decoderPriority, avoidZeroCopy = legacyAndroid10)
            activeRenderConfig = config
            if (!isInitialized) return@runEngineLockedOrEnqueue
            val shaderDir = File(appCtx.filesDir, "mpv/shaders/anime4k")
            applyPostInitRenderOptionsLocked(config, shaderDir, hwdecChanged = prevHwdec != nextHwdec)
        }
    }

    suspend fun applyRenderAndShaderConfigAsync(context: Context, config: EngineRenderConfig) =
        withContext(Dispatchers.IO) { applyRenderAndShaderConfig(context, config) }

    fun grabFrameBitmap(): android.graphics.Bitmap? {
        return nativeLock.withLock {
            if (!isInitialized) return@withLock null
            runCatching { MPVLib.grabThumbnail(1080) }.getOrNull()
        }
    }

    suspend fun grabFrameBitmapAsync(): android.graphics.Bitmap? =
        withContext(Dispatchers.IO) { grabFrameBitmap() }

    private val thumbnailExecutor by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "mpv-thumb").apply { isDaemon = true }
        }
    }
    private val thumbnailDispatcher by lazy { thumbnailExecutor.asCoroutineDispatcher() }

    @Volatile
    private var thumbnailVmBound = false

    internal fun isRemoteStreamUriString(raw: String?): Boolean {
        val lower = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("smb://") ||
            lower.startsWith("ftp://") ||
            lower.startsWith("sftp://")
    }

    internal fun resolveThumbnailSourceSpec(uriString: String?, scheme: String?, path: String?): String? {
        val raw = uriString?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val lowerScheme = scheme?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lowerScheme.isEmpty() -> raw
            lowerScheme == "file" -> path?.takeIf { it.isNotBlank() } ?: raw
            lowerScheme == "http" || lowerScheme == "https" -> {
                if (YtdlpManager.isYtdlCandidateUrl(raw)) null else raw
            }
            else -> null
        }
    }

    suspend fun grabSeekThumbnailAsync(
        context: Context,
        sourcePathOrUrl: String,
        positionMs: Long,
        maxDimension: Int = 320
    ): android.graphics.Bitmap? = withContext(thumbnailDispatcher) {
        val cleanSource = sourcePathOrUrl.trim()
        if (cleanSource.isEmpty()) return@withContext null
        val appCtx = context.applicationContext
        runCatching {
            if (!thumbnailVmBound) {
                MPVLib.setThumbnailJavaVM(appCtx)
                thumbnailVmBound = true
            }
            MPVLib.grabThumbnailFast(
                cleanSource,
                (positionMs.coerceAtLeast(0L)) / 1000.0,
                maxDimension.coerceIn(120, 640),
                false
            )
        }.getOrNull()
    }

    fun clearSeekThumbnailCache() {
        if (!thumbnailVmBound) return
        thumbnailExecutor.execute {
            runCatching { MPVLib.clearThumbnailCache() }
        }
    }

    fun captureScreenshotToFile(outFile: File, includeSubtitles: Boolean): Boolean {
        return nativeLock.withLock {
            if (!isInitialized) return@withLock false
            runCatching {
                MPVLib.command(
                    "screenshot-to-file",
                    outFile.absolutePath,
                    if (includeSubtitles) "subtitles" else "video"
                )
                true
            }.getOrDefault(false)
        }
    }

    suspend fun captureScreenshotToFileAsync(outFile: File, includeSubtitles: Boolean): Boolean =
        withContext(Dispatchers.IO) { captureScreenshotToFile(outFile, includeSubtitles) }

    private fun applyPostInitRenderOptionsLocked(
        config: EngineRenderConfig,
        shaderDir: File,
        hwdecChanged: Boolean = false
    ) {
        val targetHwdec = MpvBackendOptions.preferredHwdecMode(
            config.decoderPriority,
            avoidZeroCopy = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q
        )
        MPVLib.setPropertyString("hwdec", targetHwdec)
        if (hwdecChanged && _snapshot.value.isFileLoaded) {
            if (activeSurface?.isValid == true) {
                runCatching { MPVLib.setPropertyString("vo", activeVoInUse) }
            }
            // Force exact frame redraw so paused or hwdec transitions never leave a black surface
            runCatching { MPVLib.command("seek", "0", "relative+exact") }
            val currentHwdec = runCatching { MPVLib.getPropertyString("hwdec-current") }.getOrNull().orEmpty()
            if (targetHwdec == "no" || currentHwdec.isNotBlank()) {
                _snapshot.update { it.copy(
                    hwdecCurrent = if (targetHwdec == "no") "no" else currentHwdec
                ) }
            }
        }
        if (config.hdrTonemapping) {
            val toneMappingCurve = if (activeVoInUse == "gpu-next") "bt.2446a" else "mobius"
            MPVLib.setPropertyString("tone-mapping", toneMappingCurve)
            MPVLib.setPropertyString("target-colorspace-hint", "auto")
        } else {
            MPVLib.setPropertyString("tone-mapping", "clip")
            MPVLib.setPropertyString("target-colorspace-hint", "no")
        }
        when (config.debanding.uppercase(Locale.ROOT)) {
            "CPU" -> {
                MPVLib.setPropertyString("deband", "no")
                if (debandCpuFilterActive) {
                    runCatching { MPVLib.command("vf", "remove", "@deband") }
                    debandCpuFilterActive = false
                }
                runCatching { MPVLib.command("vf", "add", "@deband:gradfun=radius=12") }
                    .onSuccess { debandCpuFilterActive = true }
            }
            "GPU" -> {
                if (debandCpuFilterActive) {
                    runCatching { MPVLib.command("vf", "remove", "@deband") }
                    debandCpuFilterActive = false
                }
                MPVLib.setPropertyString("deband", "yes")
                MPVLib.setPropertyInt("deband-iterations", config.debandIterations.coerceIn(1, 4))
                MPVLib.setPropertyInt("deband-threshold", config.debandThreshold.coerceIn(0, 256))
                MPVLib.setPropertyInt("deband-range", config.debandRange.coerceIn(1, 64))
                MPVLib.setPropertyInt("deband-grain", config.debandGrain.coerceIn(0, 256))
            }
            else -> {
                MPVLib.setPropertyString("deband", "no")
                if (debandCpuFilterActive) {
                    runCatching { MPVLib.command("vf", "remove", "@deband") }
                    debandCpuFilterActive = false
                }
            }
        }

        val anime4kFiles = MpvBackendOptions.resolveAnime4kShaderNames(
            enabled = config.anime4kEnabled,
            mode = config.anime4kMode,
            quality = config.anime4kQuality,
            darken = config.anime4kDarken,
            thin = config.anime4kThin,
            deblur = config.anime4kDeblur,
            in4k = config.anime4kIn4k
        ).mapNotNull { name ->
            val file = File(shaderDir, name)
            if (file.isFile) file.absolutePath else null
        }

        val hdrProfile = HdrToysProfile.fromId(config.hdrToysProfile)
        val shaderRootDir = shaderDir.parentFile ?: shaderDir
        // Chained HDR-Toys GLSL shaders overflow vo=gpu's parameter limit on OpenGL ES 3
        // and cause A/V desync or black-screen failures; only load them on gpu-next.
        val allowHdrToys = hdrProfile != HdrToysProfile.OFF && config.useGpuNext && activeVoInUse == "gpu-next"
        val hdrShaderFiles = if (allowHdrToys) {
            hdrProfile.shaderPaths.mapNotNull { rel ->
                val f = File(shaderRootDir, rel)
                if (f.isFile) f.absolutePath else null
            }
        } else {
            if (hdrProfile != HdrToysProfile.OFF) {
                PlaybackDiagnosticsLog.info(
                    engine = "MPV",
                    category = "SHADERS",
                    message = "Skipped HDR-Toys (${hdrProfile.id}) on vo=$activeVoInUse; requires gpu-next"
                )
            }
            emptyList()
        }

        if (allowHdrToys && hdrShaderFiles.size == hdrProfile.shaderPaths.size) {
            runCatching { MPVLib.setPropertyString("target-prim", hdrProfile.targetPrim) }
            runCatching { MPVLib.setPropertyString("target-trc", hdrProfile.targetTrc) }
            runCatching { MPVLib.setPropertyString("glsl-shader-opts", hdrProfile.shaderOptionsValue) }
        } else {
            runCatching { MPVLib.setPropertyString("target-prim", "auto") }
            runCatching { MPVLib.setPropertyString("target-trc", "auto") }
            runCatching { MPVLib.setPropertyString("glsl-shader-opts", "") }
        }

        val allShaderFiles = anime4kFiles + hdrShaderFiles
        if (allShaderFiles.isEmpty()) {
            MPVLib.command("change-list", "glsl-shaders", "clr", "")
        } else {
            MPVLib.command("change-list", "glsl-shaders", "set", allShaderFiles.joinToString(":"))
        }

        if (AppSettings.mpvConfEnabled.value) {
            val paused = AppSettings.mpvConfPausedGroups.value
            val parsed = MpvConfManager.validateAndParse(AppSettings.mpvConfText.value)
            var appliedCount = 0
            parsed.validEntries
                .filter { MpvConfManager.isEntryAllowed(it.key, paused) }
                .forEach { entry ->
                    runCatching {
                        MPVLib.setPropertyString(entry.key, entry.value)
                        appliedCount++
                    }.onFailure { err ->
                        PlaybackDiagnosticsLog.warn(
                            engine = "MPV",
                            category = "MPV_CONF",
                            message = "Skipped runtime mpv.conf option '${entry.key}=${entry.value}': ${err.localizedMessage ?: "unsupported"}"
                        )
                    }
                }
            if (appliedCount > 0) {
                PlaybackDiagnosticsLog.info(
                    engine = "MPV",
                    category = "MPV_CONF",
                    message = "Applied $appliedCount validated mpv.conf option(s)"
                )
            }
        }
    }

    fun executeCustomButtonCommand(title: String, commandText: String): Boolean {
        var executed = false
        runEngineLockedOrEnqueue {
            if (!isInitialized) return@runEngineLockedOrEnqueue
            commandText.lines().forEach { line ->
                val args = com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.parseCommandArgs(line)
                if (!args.isNullOrEmpty()) {
                    runCatching {
                        MPVLib.command(*args.toTypedArray())
                        executed = true
                    }
                }
            }
            if (executed) {
                runCatching { MPVLib.command("show-text", title, "1500") }
            }
        }
        return executed
    }

    fun releaseEngine() {
        cancelIdleCoreReap()
        statsPollingFuture?.cancel(false)
        statsPollingFuture = null
        desiredSurface = null
        activeSurface = null
        nativeSurfaceAttached = false
        if (isMainThread()) {
            _snapshot.update { MpvRuntimeSnapshot(initialized = false) }
            engineExecutor.execute { nativeLock.withLock { releaseEngineLocked() } }
            clearSeekThumbnailCache()
            return
        }
        nativeLock.withLock {
            releaseEngineLocked()
        }
        clearSeekThumbnailCache()
    }

    private fun releaseEngineLocked() {
        closePendingFdsLocked()
        if (!isInitialized) return
        runCatching { MPVLib.command("stop") }
        runCatching { MPVLib.setPropertyString("vo", "null") }
        runCatching { MPVLib.detachSurface() }
        if (observerRegistered) {
            runCatching { MPVLib.removeObserver(this) }
            observerRegistered = false
        }
        if (logObserverRegistered) {
            runCatching { MPVLib.removeLogObserver(this) }
            logObserverRegistered = false
        }
        runCatching { MPVLib.destroy() }
        isInitialized = false
        nativeSurfaceAttached = false
        attachedNativeSurface = null
        desiredSurface = null
        activeSurface = null
        suspendedVideoTrackId = -1
        lastPausedForCache = false
        lastSeeking = false
        _snapshot.update { MpvRuntimeSnapshot(initialized = false) }
    }

    suspend fun releaseEngineAsync() = withContext(Dispatchers.IO) { releaseEngine() }

    fun setStatsCollectionEnabled(enabled: Boolean) {
        statsCollectionEnabled = enabled
        if (!enabled) {
            statsPollingFuture?.cancel(false)
            statsPollingFuture = null
            return
        }
        ensureStatsPollingRunning()
    }

    private fun ensureStatsPollingRunning() {
        if (!statsCollectionEnabled) return
        val existing = statsPollingFuture
        if (existing != null && !existing.isCancelled && !existing.isDone) return
        statsPollingFuture = scheduler.scheduleWithFixedDelay(
            {
                if (!statsCollectionEnabled || !isInitialized) return@scheduleWithFixedDelay
                engineExecutor.execute {
                    refreshLiveStatsLocked()
                }
            },
            0L,
            1000L,
            TimeUnit.MILLISECONDS
        )
    }

    internal fun inferBitDepthFromPixelFormat(pixFmt: String): Int {
        val low = pixFmt.trim().lowercase(Locale.ROOT)
        if (low.isEmpty()) return 0
        return when {
            "p016" in low || "16le" in low || "16be" in low -> 16
            "p012" in low || "12le" in low || "12be" in low || "p12" in low -> 12
            "p010" in low || "10le" in low || "10be" in low || "p10" in low -> 10
            else -> 8
        }
    }

    internal fun parseVoPassesNode(node: MPVNode?): VoPassesParseResult {
        if (node == null) return VoPassesParseResult()
        var freshAvgNs = 0L
        var freshPeakNs = 0L
        var redrawAvgNs = 0L
        var redrawPeakNs = 0L
        val names = mutableListOf<String>()

        fun accumulateGroup(groupNode: MPVNode?, isFresh: Boolean) {
            val arr = groupNode?.asArray() ?: return
            for (pass in arr) {
                val avg = pass.get("avg")?.asInt()?.toLong()
                    ?: pass.get("last")?.asInt()?.toLong()
                    ?: 0L
                val peak = pass.get("peak")?.asInt()?.toLong() ?: avg
                if (isFresh) {
                    freshAvgNs += avg.coerceAtLeast(0L)
                    freshPeakNs += peak.coerceAtLeast(0L)
                } else {
                    redrawAvgNs += avg.coerceAtLeast(0L)
                    redrawPeakNs += peak.coerceAtLeast(0L)
                }
                val desc = pass.get("desc")?.asString()?.trim().orEmpty()
                if (desc.isNotEmpty() && names.size < 6) {
                    val us = avg.coerceAtLeast(0L) / 1000L
                    names += "$desc (${String.format(Locale.US, "%.2f", us / 1000.0)}ms)"
                }
            }
        }

        accumulateGroup(node.get("fresh"), isFresh = true)
        accumulateGroup(node.get("redraw"), isFresh = false)

        return VoPassesParseResult(
            freshAvgUs = freshAvgNs / 1000L,
            freshPeakUs = freshPeakNs / 1000L,
            redrawAvgUs = redrawAvgNs / 1000L,
            redrawPeakUs = redrawPeakNs / 1000L,
            passNames = names
        )
    }

    private fun refreshLiveStatsLocked() {
        nativeLock.withLock {
            if (!isInitialized || !_snapshot.value.isFileLoaded) return
            val displayFps = runCatching { MPVLib.getPropertyDouble("display-fps")?.toFloat() }.getOrNull()?.takeIf { it > 1f } ?: 0f
            val vfFps = runCatching { MPVLib.getPropertyDouble("estimated-vf-fps")?.toFloat() }.getOrNull()?.takeIf { it > 0f } ?: 0f
            val avsyncMs = ((runCatching { MPVLib.getPropertyDouble("avsync") }.getOrNull() ?: 0.0) * 1000.0).toFloat()
            val voDrops = runCatching { MPVLib.getPropertyInt("frame-drop-count")?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            val decDrops = runCatching { MPVLib.getPropertyInt("decoder-frame-drop-count")?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            val mistimed = runCatching { MPVLib.getPropertyInt("mistimed-frame-count")?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            val delayed = runCatching { MPVLib.getPropertyInt("vo-delayed-frame-count")?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            val jitter = runCatching { MPVLib.getPropertyDouble("vsync-jitter") }.getOrNull() ?: 0.0
            val voPasses = parseVoPassesNode(runCatching { MPVLib.getPropertyNode("vo-passes") }.getOrNull())
            val cacheSec = runCatching { MPVLib.getPropertyDouble("demuxer-cache-duration")?.toFloat() }.getOrNull()?.coerceAtLeast(0f) ?: 0f
            val cacheState = runCatching { MPVLib.getPropertyNode("demuxer-cache-state") }.getOrNull()
            val fwBytes = cacheState?.get("fw-bytes")?.asInt()?.toLong()
                ?: cacheState?.get("total-bytes")?.asInt()?.toLong()
                ?: 0L
            val pixFmt = runCatching { MPVLib.getPropertyString("video-params/pixelformat") }.getOrNull()?.trim().orEmpty()
            val bitDepth = inferBitDepthFromPixelFormat(pixFmt)
            val aoName = runCatching { MPVLib.getPropertyString("ao-current") }.getOrNull()?.trim().orEmpty()
            val srHz = runCatching { MPVLib.getPropertyInt("audio-params/samplerate") }.getOrNull()?.coerceAtLeast(0) ?: 0
            val aFmt = runCatching { MPVLib.getPropertyString("audio-params/format") }.getOrNull()?.trim().orEmpty()

            val nextStats = MpvLiveStatsSnapshot(
                displayFps = displayFps,
                estimatedVfFps = vfFps,
                avSyncMs = avsyncMs,
                voDroppedFrames = voDrops,
                decoderDroppedFrames = decDrops,
                mistimedFrames = mistimed,
                delayedFrames = delayed,
                vsyncJitter = jitter,
                freshPassAvgUs = voPasses.freshAvgUs,
                freshPassPeakUs = voPasses.freshPeakUs,
                redrawPassAvgUs = voPasses.redrawAvgUs,
                redrawPassPeakUs = voPasses.redrawPeakUs,
                passNames = voPasses.passNames,
                cacheBytes = fwBytes.coerceAtLeast(0L),
                cacheSeconds = cacheSec,
                pixelFormat = pixFmt,
                bitDepth = bitDepth,
                aoName = aoName,
                audioSampleRateHz = srHz,
                audioFormatName = aFmt
            )
            _snapshot.update { it.copy(stats = nextStats) }
        }
    }

    fun refreshTrackLists() {
        nativeLock.withLock {
            if (!isInitialized) return
            val node = runCatching { MPVLib.getPropertyNode("track-list") }.getOrNull() ?: return
            parseTracksNode(node)
        }
    }

    private fun parseTracksNode(node: MPVNode) {
        val arr = node.asArray() ?: return
        val vList = mutableListOf<PlayerTrackOption>()
        val aList = mutableListOf<PlayerTrackOption>()
        val aMetaList = mutableListOf<MpvAudioTrackMeta>()
        val sList = mutableListOf<PlayerTrackOption>()
        val activeSecSid = _snapshot.value.activeSecondarySid
        var selectedChannelLayout: String? = null

        for (entry in arr) {
            val type = entry.get("type")?.asString().orEmpty()
            val id = entry.get("id")?.asInt()?.toInt() ?: continue
            val rawSelected = entry.get("selected")?.asBoolean() ?: false
            val mainSel = entry.get("main-selection")?.asInt()?.toInt() ?: -1
            val isSecSub = type == "sub" && ((activeSecSid > 0 && id == activeSecSid) || mainSel == 1)
            val isPrimarySelected = if (type == "sub" && isSecSub && mainSel != 0) false else rawSelected
            val isExternal = entry.get("external")?.asBoolean() ?: false
            val isDefaultTrack = entry.get("default")?.asBoolean() ?: false
            val title = entry.get("title")?.asString()?.takeIf { it.isNotBlank() }
            val lang = entry.get("lang")?.asString()?.takeIf { it.isNotBlank() }
            val codec = entry.get("codec")?.asString()?.uppercase(Locale.US)
            val ch = if (type == "audio") entry.get("demux-channel-count")?.asInt()?.toInt() ?: 0 else 0
            val demuxChannels = if (type == "audio") entry.get("demux-channels")?.asString()?.takeIf { it.isNotBlank() } else null
            val sampleRateHz = if (type == "audio") entry.get("demux-samplerate")?.asInt()?.toInt() ?: 0 else 0
            val trackBitrateBps = if (type == "audio") (entry.get("demux-bitrate")?.asInt()?.toLong() ?: 0L).coerceAtLeast(0L) else 0L
            val chLabel = when (ch) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> if (ch > 0) "${ch}ch" else demuxChannels
            }
            val labelParts = listOfNotNull(
                title ?: lang?.let {
                    Locale.forLanguageTag(it.replace('_', '-')).getDisplayLanguage(Locale.ENGLISH).takeIf { d -> d.isNotBlank() }
                        ?: it.uppercase(Locale.US)
                } ?: "Track $id",
                if (title != null && lang != null) lang.uppercase(Locale.US) else null,
                codec,
                chLabel
            )
            val option = PlayerTrackOption(
                groupIndex = 0,
                trackIndex = id,
                label = labelParts.joinToString(" • "),
                selected = isPrimarySelected,
                secondarySelected = isSecSub,
                isExternal = isExternal
            )
            when (type) {
                "video" -> vList += option
                "audio" -> {
                    aList += option
                    aMetaList += MpvAudioTrackMeta(
                        id = id,
                        title = title.orEmpty(),
                        language = lang.orEmpty(),
                        codec = codec.orEmpty(),
                        channelCount = ch,
                        channelLayout = chLabel.orEmpty(),
                        sampleRateHz = sampleRateHz,
                        bitrateBps = trackBitrateBps,
                        isDefault = isDefaultTrack,
                        isSelected = isPrimarySelected
                    )
                    if (isPrimarySelected) {
                        selectedChannelLayout = chLabel ?: snapFallbackChannelLayout(ch)
                    }
                }
                "sub" -> sList += option
            }
        }
        _snapshot.update { snap ->
            snap.copy(
                videoTracks = vList,
                audioTracks = aList,
                audioTrackDetails = aMetaList,
                subtitleTracks = sList,
                channelLayout = selectedChannelLayout ?: snap.channelLayout
            )
        }
    }

    private fun snapFallbackChannelLayout(ch: Int): String = when (ch) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> if (ch > 0) "${ch}ch" else "Stereo"
    }

    private fun parseChaptersNode(node: MPVNode) {
        val arr = node.asArray() ?: return
        val durMs = _snapshot.value.durationMs
        val starts = mutableListOf<Pair<String, Long>>()
        arr.forEachIndexed { idx, item ->
            val title = item.get("title")?.asString()?.takeIf { it.isNotBlank() } ?: "Chapter ${idx + 1}"
            val timeSec = item.get("time")?.asDouble() ?: 0.0
            starts += title to (timeSec * 1000.0).roundToLong().coerceAtLeast(0L)
        }
        val mapped = starts.mapIndexed { idx, (title, startMs) ->
            val endMs = starts.getOrNull(idx + 1)?.second ?: durMs
            VideoChapterItem(title = title, startMs = startMs, endMs = endMs.coerceAtLeast(startMs))
        }
        _snapshot.update { it.copy(chapters = mapped) }
    }

    override fun logMessage(prefix: String, level: Int, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        // MPV log levels: 10=fatal, 20=error, 30=warn
        if (level <= 20) {
            lastNativeLogError = "[$prefix] $clean"
            PlaybackDiagnosticsLog.error("MPV", prefix.uppercase(Locale.US), clean)
        } else if (PlaybackDiagnosticsLog.verboseEnabled && level <= 30) {
            PlaybackDiagnosticsLog.warn("MPV", prefix.uppercase(Locale.US), clean)
        }
    }

    override fun eventProperty(property: String) {}

    override fun eventProperty(property: String, value: Long) {
        when (property) {
            "video-params/w" -> _snapshot.update { it.copy(videoWidth = value.toInt().coerceAtLeast(0)) }
            "video-params/h" -> _snapshot.update { it.copy(videoHeight = value.toInt().coerceAtLeast(0)) }
            "video-params/rotate" -> _snapshot.update { it.copy(videoRotate = value.toInt()) }
            "chapter" -> _snapshot.update { it.copy(currentChapterIndex = value.toInt()) }
            "secondary-sid" -> {
                _snapshot.update { it.copy(activeSecondarySid = value.toInt().coerceAtLeast(0)) }
                engineExecutor.execute { refreshTrackLists() }
            }
            "aid", "sid" -> engineExecutor.execute { refreshTrackLists() }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        when (property) {
            "pause" -> _snapshot.update { it.copy(isPlaying = !value) }
            "paused-for-cache" -> {
                lastPausedForCache = value
                _snapshot.update { it.copy(isBuffering = value) }
            }
            "core-idle" -> _snapshot.update { cur ->
                val pausedCache = lastPausedForCache
                val seekingNow = lastSeeking
                val activePlayBuffering = cur.isFileLoaded && cur.isPlaying && value && (pausedCache || seekingNow)
                cur.copy(isBuffering = activePlayBuffering || pausedCache)
            }
            "seeking" -> {
                lastSeeking = value
                _snapshot.update { cur ->
                    cur.copy(isBuffering = lastPausedForCache || (value && cur.isFileLoaded && currentMediaIsRemote))
                }
            }
            "eof-reached" -> if (value) {
                _snapshot.update { it.copy(isEnded = true, isPlaying = false, isBuffering = false) }
                postToMain { endCallback?.invoke() }
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        when (property) {
            "video-codec" -> _snapshot.update { it.copy(codecName = value.ifBlank { "MPV" }.uppercase(Locale.US)) }
            "hwdec-current" -> _snapshot.update { it.copy(hwdecCurrent = value) }
            "sub-text" -> _snapshot.update { it.copy(currentSubText = value) }
            "media-title" -> _snapshot.update { it.copy(mediaTitle = value.trim()) }
            "video-params/gamma" -> {
                _snapshot.update { snap ->
                    val hdr = when (value.lowercase(Locale.ROOT)) {
                        "pq", "st2084" -> "HDR10"
                        "hlg" -> "HLG"
                        else -> if (snap.hdrLabel == "SDR") "SDR" else snap.hdrLabel
                    }
                    snap.copy(hdrLabel = hdr)
                }
            }
            "video-params/pixelformat" -> {
                val trimmed = value.trim()
                val bd = inferBitDepthFromPixelFormat(trimmed)
                _snapshot.update { snap ->
                    snap.copy(stats = snap.stats.copy(pixelFormat = trimmed, bitDepth = bd))
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        when (property) {
            "time-pos" -> {
                val pos = (value * 1000.0).roundToLong().coerceAtLeast(0L)
                if (_snapshot.value.positionMs != pos) {
                    _snapshot.update { it.copy(positionMs = pos) }
                }
            }
            "duration" -> {
                val dur = (value * 1000.0).roundToLong().coerceAtLeast(0L)
                if (_snapshot.value.durationMs != dur) {
                    _snapshot.update { it.copy(durationMs = dur) }
                }
            }
            "demuxer-cache-duration" -> {
                val cacheMs = (value * 1000.0).roundToLong().coerceAtLeast(0L)
                _snapshot.update { snap ->
                    val nextBuffered = snap.positionMs + cacheMs
                    if (snap.bufferedMs == nextBuffered) snap else snap.copy(bufferedMs = nextBuffered)
                }
            }
            "container-fps" -> {
                val fps = value.toFloat()
                if (value > 1.0 && _snapshot.value.detectedFps != fps) {
                    _snapshot.update { it.copy(detectedFps = fps) }
                }
            }
            "video-bitrate" -> {
                val bps = value.roundToLong().coerceAtLeast(0L)
                if (_snapshot.value.bitrateBps != bps) {
                    _snapshot.update { it.copy(bitrateBps = bps) }
                }
            }
            "video-params/aspect" -> {
                if (_snapshot.value.videoAspect != value) {
                    _snapshot.update { it.copy(videoAspect = value) }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: MPVNode) {
        when (property) {
            "track-list" -> parseTracksNode(value)
            "chapter-list" -> parseChaptersNode(value)
        }
    }

    override fun event(eventId: Int, data: MPVNode) {
        when (eventId) {
            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                val eventGen = loadGeneration.get()
                val pausedForCache = lastPausedForCache
                _snapshot.update { it.copy(isFileLoaded = true, isBuffering = pausedForCache, isEnded = false) }
                PlaybackDiagnosticsLog.info("MPV", "PLAYBACK", "File loaded (${_snapshot.value.voName})")
                engineExecutor.execute {
                    nativeLock.withLock {
                        if (!isInitialized) {
                            closePendingFdsLocked()
                            return@withLock
                        }
                        if (eventGen != loadGeneration.get()) {
                            // Superseded by a newer loadMedia() call; leave new load's pending FDs intact
                            return@withLock
                        }
                        runCatching { MPVLib.setPropertyString("vid", "auto") }
                        pendingStartSeconds?.let { sec ->
                            runCatching { MPVLib.command("seek", String.format(Locale.US, "%.3f", sec), "absolute") }
                            pendingStartSeconds = null
                        }
                        val subs = pendingInitialSubtitles
                        pendingInitialSubtitles = emptyList()
                        val initSubsEnabled = pendingSubtitlesEnabled
                        if (subs.isEmpty() && !initSubsEnabled) {
                            runCatching {
                                MPVLib.setPropertyString("sid", "no")
                                MPVLib.setPropertyString("secondary-sid", "no")
                            }
                        }
                        subs.forEach { path ->
                            try {
                                MPVLib.setPropertyString("sub-visibility", "yes")
                                MPVLib.command("sub-add", path, "select")
                            } catch (_: Throwable) {
                                Utils.closeDetachedFdIfNeeded(path)
                            }
                        }
                        lastSubtitleStyle?.let { style ->
                            runCatching { applySubtitleStyleLocked(style, controlsVisibleForSubMargin) }
                        }
                        lastVideoGeometry?.let { geom ->
                            runCatching { applyVideoGeometryLocked(geom) }
                        }
                        val audios = pendingInitialAudioUris
                        pendingInitialAudioUris = emptyList()
                        audios.forEach { path ->
                            try {
                                MPVLib.command("audio-add", path, "select")
                            } catch (_: Throwable) {
                                Utils.closeDetachedFdIfNeeded(path)
                            }
                        }
                        if (audios.isNotEmpty()) {
                            runCatching { scheduler.schedule({ refreshTrackLists() }, 300L, TimeUnit.MILLISECONDS) }
                        }
                        MPVLib.setPropertyBoolean("pause", !pendingAutoPlay)
                        if (!pendingAutoPlay && nativeSurfaceAttached) {
                            // Draw the initial frame only when starting paused so autoplay isn't stalled by an extra seek
                            schedulePausedFrameRedraw()
                        }
                    }
                    refreshTrackLists()
                    if (statsCollectionEnabled) {
                        refreshLiveStatsLocked()
                    }
                    ensureStatsPollingRunning()
                }
            }
            MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                val reason = runCatching { data.get("reason")?.asInt()?.toInt() }.getOrNull()
                if (reason == 4 /* error */) {
                    val eventGen = loadGeneration.get()
                    val retryUri = currentSourceUri
                    val appCtx = appContext
                    val canRetrySoftware = !lastLoadedWasHwdecNo &&
                        swRetryAttemptedForGen != eventGen &&
                        retryUri != null &&
                        appCtx != null
                    if (canRetrySoftware && retryUri != null && appCtx != null) {
                        swRetryAttemptedForGen = eventGen
                        lastLoadedWasHwdecNo = true
                        val resumeSec = maxOf(_snapshot.value.positionMs / 1000.0, currentLoadStartSec)
                        val autoPlayRetry = currentLoadAutoPlay
                        PlaybackDiagnosticsLog.warn(
                            engine = "MPV",
                            category = "HWDEC_RETRY",
                            message = "Hardware decode failed (${lastNativeLogError ?: "reason=$reason"}); retrying cleanly with software decode (hwdec=no)"
                        )
                        engineExecutor.execute {
                            val resolvedRetry = Utils.resolvePlayableUriForMpv(appCtx, retryUri) ?: retryUri.toString()
                            nativeLock.withLock {
                                if (!isInitialized || loadGeneration.get() != eventGen) {
                                    Utils.closeDetachedFdIfNeeded(resolvedRetry)
                                    return@withLock
                                }
                                closePendingFdsLocked()
                                lastNativeLogError = null
                                runCatching { MPVLib.setPropertyString("hwdec", "no") }
                                pendingAutoPlay = autoPlayRetry
                                pendingStartSeconds = resumeSec.takeIf { it > 0.0 }
                                pendingPlayableUri = resolvedRetry
                                _snapshot.update { it.copy(hwdecCurrent = "no", lastError = null, isBuffering = true) }
                                val surf = activeSurface
                                val retryRun = Runnable {
                                    pendingPlayableUri = null
                                    try {
                                        MPVLib.setPropertyString("vid", "auto")
                                        MPVLib.setPropertyString("force-window", "yes")
                                        MPVLib.setPropertyString("vo", activeVoInUse)
                                        MPVLib.setPropertyBoolean("pause", !autoPlayRetry)
                                        MPVLib.command("loadfile", resolvedRetry, "replace")
                                    } catch (t: Throwable) {
                                        Utils.closeDetachedFdIfNeeded(resolvedRetry)
                                        Log.w(TAG, "MPV SW retry loadfile failed: ${t.message}")
                                    }
                                }
                                if (nativeSurfaceAttached && surf != null && surf.isValid) {
                                    retryRun.run()
                                } else {
                                    pendingMediaLoad = retryRun
                                }
                            }
                        }
                        return
                    }
                    val detail = lastNativeLogError?.takeIf { it.isNotBlank() }
                    PlaybackDiagnosticsLog.error("MPV", "ERROR", "MPV could not decode or open this media source (reason=$reason${if (detail != null) ", $detail" else ""})")
                    _snapshot.update { it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        lastError = if (detail != null) "MPV could not decode or open this media source: $detail" else "MPV could not decode or open this media source."
                    ) }
                    engineExecutor.execute {
                        nativeLock.withLock { closePendingFdsLocked() }
                    }
                }
            }
        }
    }

    fun createSurfaceView(context: Context, onSurfaceCreated: (() -> Unit)? = null): SurfaceView {
        return SurfaceView(context).apply {
            // Explicitly request 32-bit RGBA_8888 surface pixel format to prevent
            // Android/MIUI from defaulting to 16-bit RGB_565 (which causes color banding,
            // dithering blur, or black screen frame starvation on Mali GPUs / Redmi devices).
            holder.setFormat(android.graphics.PixelFormat.RGBA_8888)
            setZOrderMediaOverlay(false)
            holder.addCallback(object : SurfaceHolder.Callback2 {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    val w = width
                    val h = height
                    attachSurface(holder.surface, w, h, context)
                    post {
                        if (holder.surface.isValid) {
                            if (width > 0 && height > 0) {
                                resizeSurface(width, height)
                            }
                            onSurfaceCreated?.invoke()
                        }
                    }
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
                    if (w <= 0 || h <= 0 || !holder.surface.isValid) return
                    cancelIdleCoreReap()
                    desiredSurface = holder.surface
                    activeSurface = holder.surface
                    runEngineLockedOrEnqueue {
                        if (!isInitialized || desiredSurface !== holder.surface || !holder.surface.isValid) return@runEngineLockedOrEnqueue
                        val wasReattached = attachedNativeSurface !== holder.surface || !nativeSurfaceAttached
                        if (wasReattached) {
                            if (attachedNativeSurface != null && attachedNativeSurface !== holder.surface) {
                                runCatching { MPVLib.setPropertyString("vo", "null") }
                                runCatching { MPVLib.detachSurface() }
                                attachedNativeSurface = null
                            }
                            MPVLib.attachSurface(holder.surface)
                            attachedNativeSurface = holder.surface
                            activeSurface = holder.surface
                        }
                        nativeSurfaceAttached = true
                        MPVLib.setPropertyString("android-surface-size", "${w}x${h}")
                        if (wasReattached) {
                            MPVLib.setPropertyString("force-window", "yes")
                            MPVLib.setPropertyString("vo", activeVoInUse)
                        }
                        val suspendedVid = suspendedVideoTrackId
                        if (suspendedVid > 0) {
                            runCatching { MPVLib.setPropertyInt("vid", suspendedVid) }
                            suspendedVideoTrackId = -1
                        } else {
                            val vidStr = runCatching { MPVLib.getPropertyString("vid")?.trim() }.getOrNull().orEmpty()
                            val currentVid = vidStr.toIntOrNull() ?: -1
                            if (vidStr != "auto" && currentVid <= 0) {
                                runCatching { MPVLib.setPropertyString("vid", "auto") }
                            }
                        }
                        drainPendingMediaLoadOrRedrawLocked(surfaceJustAttached = wasReattached)
                        lastSubtitleStyle?.let { style ->
                            runCatching { applySubtitleStyleLocked(style, controlsVisibleForSubMargin) }
                        }
                        lastVideoGeometry?.let { geom ->
                            runCatching { applyVideoGeometryLocked(geom) }
                        }
                    }
                }

                override fun surfaceRedrawNeeded(holder: SurfaceHolder) {
                    if (!holder.surface.isValid || desiredSurface !== holder.surface) return
                    runEngineLockedOrEnqueue {
                        if (isInitialized && nativeSurfaceAttached && _snapshot.value.isFileLoaded && !_snapshot.value.isPlaying) {
                            schedulePausedFrameRedraw()
                        }
                    }
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    pendingRedrawFuture?.cancel(false)
                    detachSurface(holder.surface)
                }
            })
            if (holder.surface.isValid) {
                attachSurface(holder.surface, width, height, context)
                post {
                    if (holder.surface.isValid) {
                        onSurfaceCreated?.invoke()
                    }
                }
            }
        }
    }
}
