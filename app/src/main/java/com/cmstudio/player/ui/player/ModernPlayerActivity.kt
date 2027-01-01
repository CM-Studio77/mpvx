@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.cmstudio.player.ui.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.util.Rational
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.torrent.BuiltInTorrentCatalog
import com.cmstudio.player.torrent.BuiltInTorrentFile
import com.cmstudio.player.torrent.BuiltInTorrentStatus
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.torrent.TorrentPrefs
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.cmstudio.player.LaunchHeaders
import com.cmstudio.player.LaunchSubtitles
import com.cmstudio.player.MatroskaChapters
import com.cmstudio.player.PlaybackError
import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.QrCode
import com.cmstudio.player.R
import com.cmstudio.player.SubtitleConverter
import com.cmstudio.player.SubtitleFiles
import com.cmstudio.player.SubtitleUtils
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.engine.EngineRenderConfig
import com.cmstudio.player.engine.ExoResizeBehavior
import com.cmstudio.player.engine.ExoVideoFilterEffects
import com.cmstudio.player.engine.MpvBackendOptions
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.engine.MpvPlayerMedia3Adapter
import com.cmstudio.player.engine.MpvLiveStatsSnapshot
import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.engine.BufferingDebouncePolicy
import com.cmstudio.player.engine.NativeRecoveryDecision
import com.cmstudio.player.engine.PatientLoadControl
import com.cmstudio.player.engine.PlaybackEngineMode
import com.cmstudio.player.engine.PlaybackEngineRecoveryPolicy
import com.cmstudio.player.engine.PlaybackEngineResolver
import com.cmstudio.player.engine.PlayerGeometryMath
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import com.cmstudio.player.net.MpvxMedia3Cache
import com.cmstudio.player.net.MpvxOkHttpDataSource
import com.cmstudio.player.net.NetworkSpeed
import com.cmstudio.player.net.StreamProbeClient
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.render.DelayRenderersFactory
import com.cmstudio.player.service.MediaPlaybackService
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.WebmVttExtractorsFactory
import com.cmstudio.player.subtitle.parser.EnhancedSubtitleParserFactory
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.QueueTransferStore
import com.cmstudio.player.ui.network.NetworkBrowserClient
import com.cmstudio.player.ui.theme.MpvxTheme
import com.cmstudio.player.ytdlp.YtdlpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
class ModernPlayerActivity : ComponentActivity() {

    private var exoPlayer: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var mpvSurfaceView: SurfaceView? = null
    private var mpvMedia3Adapter: MpvPlayerMedia3Adapter? = null
    private var assHandlerRef: AssHandler? = null
    private var boundAssSubtitleView: SubtitleView? = null
    private var boundAssHandlerObj: AssHandler? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private val audioFxLock = Any()
    private val audioFxGeneration = AtomicInteger(0)
    private val audioFxExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "mpvx-audio-fx").apply { isDaemon = true }
    }
    @Volatile private var lastAppliedScreenBrightness: Float = -1f
    @Volatile private var lastBrightnessLayoutMs: Long = 0L
    @Volatile private var cachedSysMuted: Boolean = false
    @Volatile private var cachedSysMutedAtMs: Long = 0L
    @Volatile private var lastExoHadEffects: Boolean = false
    @Volatile private var lastExoEffectSignature: String = "0,0,0,0,0,0"
    @Volatile private var lastExoFilterFlushMs: Long = 0L
    private var pendingBoostPrefValue: Int? = null
    private var pendingBrightPrefValue: Float? = null
    private var pendingZoomPrefValue: Float? = null
    private val gesturePrefsFlushRunnable = Runnable { flushPendingGesturePrefs() }
    private var activeAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var boundVideoAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var intentIoJob: Job? = null
    private var torrentPrepJob: Job? = null
    private var mpvLoadJob: Job? = null
    private var subtitleFileJob: Job? = null
    private var secondarySubJob: Job? = null
    private var audioFileJob: Job? = null
    private var customFontJob: Job? = null
    private var resolvingIntentMedia: Boolean = false
    private var mediaPrepGeneration: Long = 0L
    private val ioPersistScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    @Volatile private var cachedCustomFontPath: String? = null
    @Volatile private var cachedCustomFontTypeface: Typeface? = null
    private var enhancedSubtitleParserFactory: EnhancedSubtitleParserFactory? = null

    private var activeEngineMode by mutableStateOf(PlaybackEngineMode.NATIVE)
    private var perVideoEngineOverride by mutableStateOf<PlaybackEngineMode?>(null)
    private var loadedMpvInitial: Boolean = false
    private var isSwitchingEngineState by mutableStateOf(false)
    @Volatile
    private var pendingAutoPlayOnSwitch: Boolean = true
    @Volatile
    private var isActivityInForeground: Boolean = true
    @Volatile
    private var nativeWasStopped: Boolean = false
    private var lastKnownVideoRotation by mutableIntStateOf(0)
    private var orientationModeState by mutableStateOf("Auto-Rotate")

    private var surfaceContainer: FrameLayout? = null
    private var lastAttachedEngineMode: PlaybackEngineMode? = null
    private var lastAttachedSurfaceType: String? = null

    private val subtitleDelayAtomic = AtomicInteger(0)
    private val subtitleSpeedAtomic = AtomicInteger(1000)
    private val audioDelayAtomic = AtomicInteger(0)
    private val audioChannelModeAtomic = AtomicReference(ChannelMixMath.MODE_AUTO)

    @Volatile private var syncplayPosMsVolatile: Long = 0L
    @Volatile private var syncplayDurMsVolatile: Long = 0L
    @Volatile private var syncplayPausedVolatile: Boolean = true
    @Volatile private var syncplayTitleVolatile: String = "MPVX Player"

    // Compose-observed playback & telemetry states
    private var currentUriState by mutableStateOf<Uri?>(null)
    private var videoTitleState by mutableStateOf("MPVX Player")
    private var queueUrisState by mutableStateOf<List<String>>(emptyList())
    private var queueTitlesState by mutableStateOf<List<String>>(emptyList())
    private var currentQueueIndexState by mutableIntStateOf(0)
    private var isInPipState by mutableStateOf(false)

    private var isPlayingState by mutableStateOf(true)
    private var isNativeBufferingState by mutableStateOf(false)
    private var currentPositionMsState by mutableLongStateOf(0L)
    private var durationMsState by mutableLongStateOf(0L)
    private var bufferedPositionMsState by mutableLongStateOf(0L)
    private val playerProgressState = PlayerProgressState()
    private var activePlaybackError by mutableStateOf<String?>(null)
    private var activePlaybackErrorDetails by mutableStateOf<String?>(null)
    private var networkSpeedMonitor: NetworkSpeed? = null

    private var isHwDecoderState by mutableStateOf(true)
    private var activeDecoderNameState by mutableStateOf("")
    private var detectedFpsState by mutableFloatStateOf(24f)
    private var droppedFramesTotalState by mutableIntStateOf(0)
    private var detectedBitDepthState by mutableIntStateOf(0)
    private var liveStatsState by mutableStateOf(MpvLiveStatsSnapshot())
    private var hdrFormatTextState by mutableStateOf("SDR")
    private var bitrateTextState by mutableStateOf("")
    private var codecNameState by mutableStateOf("Media3")
    private var resolutionTextState by mutableStateOf("")
    private var channelLayoutTextState by mutableStateOf("Stereo")
    private var naturalVideoAspect by mutableFloatStateOf(16f / 9f)
    private var videoWidthPx by mutableIntStateOf(0)
    private var videoHeightPx by mutableIntStateOf(0)
    private var hasResolvedVideoSize by mutableStateOf(false)

    private var currentSpeedState by mutableFloatStateOf(1.0f)
    private var zoomScaleState by mutableFloatStateOf(1.0f)
    private var panOffsetXState by mutableFloatStateOf(0f)
    private var panOffsetYState by mutableFloatStateOf(0f)
    private var currentAspectRatioMode by mutableStateOf("Fit")
    private var autoCropActiveState by mutableStateOf(false)
    private var isMirroredState by mutableStateOf(false)
    private var isFlippedVerticalState by mutableStateOf(false)
    private var ambientColorArgbState by mutableLongStateOf(0L)
    private var brightnessBoostAlphaState by mutableFloatStateOf(0f)

    private var abLoopStartMsState by mutableLongStateOf(-1L)
    private var abLoopEndMsState by mutableLongStateOf(-1L)
    private var abLoopActiveState by mutableStateOf(false)

    private var videoTrackOptionsState by mutableStateOf<List<PlayerTrackOption>>(emptyList())
    private var audioTrackOptionsState by mutableStateOf<List<PlayerTrackOption>>(emptyList())
    private var liveExoTracksState by mutableStateOf<Tracks?>(null)
    private var subtitleTrackOptionsState by mutableStateOf<List<PlayerTrackOption>>(emptyList())
    private var subtitlesDisabledState by mutableStateOf(true)
    private var addedSubtitles by mutableStateOf<List<MediaItem.SubtitleConfiguration>>(emptyList())
    private var addedExternalAudioUris by mutableStateOf<List<Uri>>(emptyList())
    private var activeMediaSourceFactory: DefaultMediaSourceFactory? = null
    private var activeCachedMediaSourceFactory: DefaultMediaSourceFactory? = null

    private var chaptersState by mutableStateOf<List<VideoChapterItem>>(emptyList())
    private var currentChapterIndexState by mutableIntStateOf(-1)

    private var secondaryCuesState by mutableStateOf<List<SecondaryCueItem>>(emptyList())
    private var activeSecondarySubTextState by mutableStateOf("")
    private var secondarySubTitleState by mutableStateOf("")
    private var activePrimaryCueTextState by mutableStateOf("")
    private var translatedCueTextState by mutableStateOf("")
    private var playerControlsVisibleState by mutableStateOf(true)

    private var sleepTimerRemainingMsState by mutableLongStateOf(0L)
    private var sleepTimerUntilEndState by mutableStateOf(false)

    private var screenshotEventCounter by mutableIntStateOf(0)
    private var screenshotSuccessText by mutableStateOf<String?>(null)

    private var pendingResumePositionMs: Long = -1L
    @Volatile
    private var resolvingYtdlpForUri: String? = null
    @Volatile
    private var nativeFallbackAttemptedForUri: String? = null
    @Volatile
    private var frameProcessingRetryCount: Int = 0
    @Volatile
    private var appliedAudioOverrideForUri: String? = null
    @Volatile
    private var appliedSubtitleOverrideForUri: String? = null
    @Volatile
    private var intentHttpHeadersState: Map<String, String> = emptyMap()
    private var probedMimeTypeState by mutableStateOf<String?>(null)
    private var pendingTorrentSourceState by mutableStateOf<String?>(null)
    private var pendingTorrentTitleState by mutableStateOf("Torrent Stream")
    private var pendingTorrentFileIndexState by mutableStateOf<Int?>(null)
    private var pendingTorrentPrepIdState by mutableStateOf<String?>(null)
    private var pendingTorrentCatalogState by mutableStateOf<BuiltInTorrentCatalog?>(null)
    private var pendingTorrentErrorState by mutableStateOf<String?>(null)
    private var isResolvingTorrentState by mutableStateOf(false)
    private var showTorrentSettingsSheet by mutableStateOf(false)
    private var showMeteredTorrentPrompt by mutableStateOf(false)
    private var meteredApprovedForSource: String? = null
    private var hasExplicitIntentTitleState by mutableStateOf(false)
    private var sourceStreamUrlState by mutableStateOf<String?>(null)
    private var streamArtworkUrlState by mutableStateOf<String?>(null)
    private var lastResolvedIsLandscape: Boolean? = null
    private var folderProfileState by mutableStateOf<com.cmstudio.player.ui.FolderPlaybackProfile?>(null)

    private var pendingFallbackPicker: ((Uri) -> Unit)? = null

    private val fallbackGetContentLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        val callback = pendingFallbackPicker
        pendingFallbackPicker = null
        if (pickedUri != null) {
            callback?.invoke(pickedUri)
        }
    }

    private fun launchDocumentPickerSafe(
        openLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>,
        mimeTypes: Array<String>,
        fallbackMime: String,
        onPicked: (Uri) -> Unit
    ) {
        val opened = runCatching { openLauncher.launch(mimeTypes) }.isSuccess
        if (!opened) {
            pendingFallbackPicker = onPicked
            val fallbackOpened = runCatching { fallbackGetContentLauncher.launch(fallbackMime) }.isSuccess
            if (!fallbackOpened) {
                pendingFallbackPicker = null
                Toast.makeText(this@ModernPlayerActivity, "No file picker available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val subtitlePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            attachExternalSubtitleUri(pickedUri)
        }
    }

    private val secondarySubtitlePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            loadSecondarySubtitleUri(pickedUri)
        }
    }

    private val customFontPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            importCustomSubtitleFont(pickedUri)
        }
    }

    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            attachExternalAudioUri(pickedUri)
        }
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val isMpv = activeEngineMode == PlaybackEngineMode.MPV
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> {
                    if (isMpv) {
                        MpvEngineController.togglePlayPause()
                    } else {
                        val player = exoPlayer ?: return
                        if (player.isPlaying) player.pause() else player.play()
                    }
                    updatePipAspectParams()
                }
                ACTION_PIP_REPLAY -> {
                    val step = AppSettings.seekIntervalSeconds.value * 1000L
                    if (isMpv) {
                        val pos = MpvEngineController.snapshot.value.positionMs
                        MpvEngineController.seekTo((pos - step).coerceAtLeast(0L))
                    } else {
                        val player = exoPlayer ?: return
                        player.seekTo((player.currentPosition - step).coerceAtLeast(0L))
                    }
                }
                ACTION_PIP_FORWARD -> {
                    val step = AppSettings.seekIntervalSeconds.value * 1000L
                    if (isMpv) {
                        val snap = MpvEngineController.snapshot.value
                        val dur = snap.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                        MpvEngineController.seekTo((snap.positionMs + step).coerceAtMost(dur))
                    } else {
                        val player = exoPlayer ?: return
                        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        player.seekTo((player.currentPosition + step).coerceAtMost(dur))
                    }
                }
            }
        }
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.cmstudio.player.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_REPLAY = "com.cmstudio.player.PIP_REPLAY"
        private const val ACTION_PIP_FORWARD = "com.cmstudio.player.PIP_FORWARD"
        const val EXTRA_TORRENT_SOURCE = "torrent_source_uri"
        const val EXTRA_TORRENT_FILE_INDEX = "torrent_file_index"
        const val EXTRA_TORRENT_PREPARATION_ID = "torrent_preparation_id"
    }

    @Volatile
    private var pausedByScreenLock = false

    private val screenLockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (isPlayingState && !AppSettings.backgroundPlayback.value) {
                        pausedByScreenLock = true
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    if (pausedByScreenLock &&
                        AppSettings.autoplayAfterScreenUnlock.value &&
                        !isDestroyed &&
                        lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                    ) {
                        pausedByScreenLock = false
                        if (activeEngineMode == PlaybackEngineMode.MPV) {
                            MpvEngineController.play()
                        } else {
                            exoPlayer?.play()
                        }
                    } else {
                        pausedByScreenLock = false
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        if (maybeForwardExternalAudioIntent(intent)) {
            finish()
            return
        }
        hideSystemUI()
        val initialOrient = AppSettings.screenOrientation.value
        orientationModeState = if (initialOrient == "Auto") "Auto-Rotate" else initialOrient
        applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter().apply {
                addAction(ACTION_PIP_PLAY_PAUSE)
                addAction(ACTION_PIP_REPLAY)
                addAction(ACTION_PIP_FORWARD)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            screenLockReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        subtitleDelayAtomic.set(AppSettings.subtitleDelayMs.value)
        subtitleSpeedAtomic.set(AppSettings.subtitleSpeedMilli.value)
        audioDelayAtomic.set(AppSettings.audioDelayMs.value)
        audioChannelModeAtomic.set(AppSettings.audioChannelMode.value)
        currentSpeedState = AppSettings.defaultSpeed.value.coerceIn(0.25f, 4.0f)
        currentAspectRatioMode = AppSettings.defaultAspectRatio.value
        zoomScaleState = if (AppSettings.rememberPinchZoom.value) AppSettings.savedPinchZoomScale.value.coerceIn(0.5f, 4.0f) else 1.0f

        parseAndLoadIntent(intent, rebuildPlayer = false)
        mpvMedia3Adapter = MpvPlayerMedia3Adapter(
            looper = Looper.getMainLooper(),
            titleProvider = { videoTitleState },
            uriProvider = { currentUriState }
        )
        currentUriState?.let { uri ->
            val rememberedAspect = AppSettings.getVideoAspectOverride(uri.toString())
            if (!rememberedAspect.isNullOrBlank()) currentAspectRatioMode = rememberedAspect
            perVideoEngineOverride = AppSettings.getVideoEngineOverride(uri.toString())
        }
        activeEngineMode = resolveEffectiveEngineForCurrentMedia()

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val savedBoostCap = AppSettings.volumeBoostCapPct.value.coerceIn(100, 200).toFloat()
        val savedBoostPct = AppSettings.audioBoost.value.toFloat().coerceIn(0f, savedBoostCap)
        val initialVolPct = if (audioManager != null) {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val isSysMuted = cur <= 0 || runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
            val sysPct = if (isSysMuted) 0f else ((cur.toFloat() / max.toFloat()) * 100f).coerceIn(0f, 100f)
            if (isSysMuted) 0f else if (savedBoostPct > 100f && cur >= (max - 1)) savedBoostPct else sysPct
        } else {
            savedBoostPct
        }
        val initialBright = if (AppSettings.rememberBrightness.value) {
            AppSettings.savedPlayerBrightness.value.coerceIn(0.01f, 2.0f).also { b ->
                brightnessBoostAlphaState = if (b > 1.0f) ((b - 1.0f) * 0.20f).coerceIn(0f, 0.20f) else 0f
                val lp = window.attributes
                lp.screenBrightness = b.coerceIn(0.01f, 1.0f)
                window.attributes = lp
            }
        } else {
            window.attributes.screenBrightness.let { if (it in 0.01f..1.0f) it else 0.7f }
        }

        val initialSheetArg = intent?.getStringExtra("initial_sheet").orEmpty()

        setContent {
            val darkMode by AppSettings.darkMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (darkMode.uppercase()) {
                "DARK" -> true
                "LIGHT" -> false
                else -> systemDark
            }
            val themePreset by AppSettings.themePreset.collectAsState()
            val isAmoled by AppSettings.isAmoled.collectAsState()
            val customPrimary by AppSettings.customPrimaryColor.collectAsState()
            val customAccent by AppSettings.customAccentColor.collectAsState()
            val customBg by AppSettings.customBackgroundColor.collectAsState()
            val customSurface by AppSettings.customSurfaceColor.collectAsState()

            val decoderPriority by AppSettings.decoderPriority.collectAsState()
            val videoSurfaceType by AppSettings.videoSurfaceType.collectAsState()
            val keepScreenOn by AppSettings.keepScreenOn.collectAsState()
            val smoothMotionEnabled by AppSettings.smoothMotion120fps.collectAsState()
            val autoHdrBrightnessBoost by AppSettings.autoHdrBrightnessBoost.collectAsState()
            val targetFps by AppSettings.targetFps.collectAsState()
            val repeatModeSetting by AppSettings.playerRepeatMode.collectAsState()
            val defaultEngineSetting by AppSettings.defaultEngine.collectAsState()
            val mpvProfile by AppSettings.mpvProfile.collectAsState()
            val useGpuNext by AppSettings.useGpuNext.collectAsState()
            val useVulkan by AppSettings.useVulkan.collectAsState()
            val useYuv420p by AppSettings.useYuv420p.collectAsState()
            val hdrTonemap by AppSettings.hdrTonemapping.collectAsState()
            val mpvDebanding by AppSettings.mpvDebanding.collectAsState()
            val debandIterations by AppSettings.debandIterations.collectAsState()
            val debandThreshold by AppSettings.debandThreshold.collectAsState()
            val debandRange by AppSettings.debandRange.collectAsState()
            val debandGrain by AppSettings.debandGrain.collectAsState()
            val anime4kEnabled by AppSettings.anime4k.collectAsState()
            val anime4kMode by AppSettings.anime4kMode.collectAsState()
            val anime4kQuality by AppSettings.anime4kQuality.collectAsState()
            val anime4kDarken by AppSettings.anime4kDarken.collectAsState()
            val anime4kThin by AppSettings.anime4kThin.collectAsState()
            val anime4kDeblur by AppSettings.anime4kDeblur.collectAsState()
            val hdrToysProfile by AppSettings.hdrToysProfile.collectAsState()
            val filterContrast by AppSettings.filterContrast.collectAsState()
            val filterBrightness by AppSettings.filterBrightness.collectAsState()
            val filterSaturation by AppSettings.filterSaturation.collectAsState()
            val filterGamma by AppSettings.filterGamma.collectAsState()
            val filterHue by AppSettings.filterHue.collectAsState()
            val filterSharpness by AppSettings.filterSharpness.collectAsState()
            val audioBoostSetting by AppSettings.audioBoost.collectAsState()
            val eqPresetSetting by AppSettings.eqPreset.collectAsState()
            val eqCustomBandsSetting by AppSettings.eqCustomBandsDb.collectAsState()
            val nightCompressorSetting by AppSettings.nightModeCompressor.collectAsState()
            val fastSeekSetting by AppSettings.fastSeekKeyframes.collectAsState()

            val subFontSize by AppSettings.subtitleFontSize.collectAsState()
            val subColor by AppSettings.subtitleColor.collectAsState()
            val subBgColor by AppSettings.subtitleBackground.collectAsState()
            val subBgOpacity by AppSettings.subtitleBgOpacity.collectAsState()
            val subEdgeType by AppSettings.subtitleEdgeType.collectAsState()
            val subBottomPadding by AppSettings.subtitleBottomPaddingDp.collectAsState()
            val subBold by AppSettings.subtitleBold.collectAsState()
            val subItalic by AppSettings.subtitleItalic.collectAsState()
            val subAlignment by AppSettings.subtitleAlignment.collectAsState()
            val subCustomFontUri by AppSettings.subtitleCustomFontUri.collectAsState()
            val subSpeedMilli by AppSettings.subtitleSpeedMilli.collectAsState()
            val subOverrideAss by AppSettings.subOverrideAssMode.collectAsState()
            val subScaleByWindow by AppSettings.subScaleByWindow.collectAsState()
            val volumeNormalization by AppSettings.volumeNormalization.collectAsState()
            val volumeBoostCap by AppSettings.volumeBoostCapPct.collectAsState()
            val keepScreenOnWhenPaused by AppSettings.keepScreenOnWhenPaused.collectAsState()
            val dualSubtitlesEnabled by AppSettings.dualSubtitles.collectAsState()
            val audioChannelMode by AppSettings.audioChannelMode.collectAsState()
            val ambientModeEnabled by AppSettings.ambientModeEnabled.collectAsState()
            val playerShuffle by AppSettings.playerShuffleMode.collectAsState()
            val showSysStatusBar by AppSettings.showSystemStatusBar.collectAsState()
            val showSysNavBar by AppSettings.showSystemNavBar.collectAsState()
            val translateSubsEnabled by AppSettings.translateSubtitlesEnabled.collectAsState()
            val translateSubsLang by AppSettings.translateSubtitlesLang.collectAsState()
            val subtitleAiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
            val subtitleAiEndpoint by AppSettings.subtitleAiEndpoint.collectAsState()
            val subtitleAiModel by AppSettings.subtitleAiModel.collectAsState()
            val autoDownloadOnlineSubs by AppSettings.autoDownloadOnlineSubtitles.collectAsState()
            val autoFetchStreamSubs by AppSettings.autoFetchStreamSubtitles.collectAsState()
            val onlineSubPreferredLang by AppSettings.onlineSubPreferredLang.collectAsState()
            val onlineSubSearchMode by AppSettings.onlineSubSearchMode.collectAsState()

            var isLocked by remember { mutableStateOf(false) }

            // Live sync of subtitle speed, channel mixing & system bars without rebuilding ExoPlayer
            LaunchedEffect(subSpeedMilli) { subtitleSpeedAtomic.set(subSpeedMilli) }
            LaunchedEffect(audioChannelMode) { audioChannelModeAtomic.set(audioChannelMode) }
            LaunchedEffect(showSysStatusBar, showSysNavBar) { hideSystemUI() }
            LaunchedEffect(hasResolvedVideoSize, videoWidthPx, videoHeightPx, naturalVideoAspect, orientationModeState, activeEngineMode, currentUriState) {
                applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
            }
            LaunchedEffect(hasResolvedVideoSize, videoWidthPx, videoHeightPx, lastKnownVideoRotation, isPlayingState, activeEngineMode) {
                updatePipAspectParams()
            }
            // Watchdog for stalled HTTP/CDN streams on ExoPlayer in AUTO mode: switch cleanly to MPV
            LaunchedEffect(
                activeEngineMode,
                isNativeBufferingState,
                isPlayingState,
                currentUriState,
                perVideoEngineOverride,
                resolvingIntentMedia,
                activePlaybackError,
                defaultEngineSetting
            ) {
                val uriStr = currentUriState?.toString().orEmpty()
                val isAutoMode = defaultEngineSetting.equals("AUTO", ignoreCase = true) && perVideoEngineOverride == null
                val stuckAtStart = currentPositionMsState <= 0L && !isPlayingState
                if (activeEngineMode == PlaybackEngineMode.NATIVE &&
                    isAutoMode &&
                    PlaybackEngineResolver.isNetworkStreamUri(uriStr) &&
                    isNativeBufferingState &&
                    stuckAtStart &&
                    !resolvingIntentMedia &&
                    resolvingYtdlpForUri == null &&
                    activePlaybackError == null &&
                    nativeFallbackAttemptedForUri != uriStr
                ) {
                    delay(8500L)
                    val stillStuck = exoPlayer?.let { p ->
                        p.playbackState == Player.STATE_BUFFERING &&
                            !p.isPlaying &&
                            p.currentPosition <= 0L
                    } ?: false
                    if (isActive &&
                        activeEngineMode == PlaybackEngineMode.NATIVE &&
                        currentUriState?.toString() == uriStr &&
                        stillStuck &&
                        activePlaybackError == null &&
                        nativeFallbackAttemptedForUri != uriStr
                    ) {
                        nativeFallbackAttemptedForUri = uriStr
                        PlaybackDiagnosticsLog.warn(
                            engine = "EXO",
                            category = "STALL_FALLBACK",
                            message = "ExoPlayer buffered >8.5s at 0ms on stream; switching cleanly to MPV"
                        )
                        Toast.makeText(
                            this@ModernPlayerActivity,
                            "Stream slow on Exo; switching to MPV...",
                            Toast.LENGTH_SHORT
                        ).show()
                        switchEngineInternal(
                            targetMode = PlaybackEngineMode.MPV,
                            resumePosMs = currentPositionMsState.coerceAtLeast(0L),
                            autoPlay = true
                        )
                    }
                }
            }
            LaunchedEffect(
                translateSubsEnabled,
                folderProfileState,
                translateSubsLang,
                subtitleAiEnabled,
                subtitleAiEndpoint,
                subtitleAiModel,
                activePrimaryCueTextState,
                subtitlesDisabledState
            ) {
                val effectiveTranslateEnabled = folderProfileState?.translateSubtitles ?: translateSubsEnabled
                if (!effectiveTranslateEnabled || subtitlesDisabledState || activePrimaryCueTextState.isBlank()) {
                    translatedCueTextState = ""
                } else {
                    val cueSnapshot = com.cmstudio.player.subtitle.OnlineSubtitleClient.sanitizeSubtitleCue(activePrimaryCueTextState)
                    if (cueSnapshot.isBlank()) {
                        translatedCueTextState = ""
                    } else {
                        val aiKey = if (subtitleAiEnabled) AppSettings.getSubtitleAiApiKey() else ""
                        val providerTag = if (aiKey.isNotBlank()) "ai:${subtitleAiModel.ifBlank { "default" }}" else "auto"
                        val cached = com.cmstudio.player.subtitle.OnlineSubtitleClient.peekCachedTranslation(
                            text = cueSnapshot,
                            targetLang = translateSubsLang,
                            providerTag = providerTag
                        )
                        if (cached != null) {
                            translatedCueTextState = cached
                        } else {
                            // Clear previous cue's translation immediately so stale dialogue never lingers on screen
                            translatedCueTextState = ""
                            kotlinx.coroutines.delay(180L)
                            val outcome = com.cmstudio.player.subtitle.OnlineSubtitleClient.translateCueSmart(
                                text = cueSnapshot,
                                targetLang = translateSubsLang,
                                aiApiKey = aiKey,
                                aiEndpoint = subtitleAiEndpoint,
                                aiModel = subtitleAiModel
                            )
                            val latestClean = com.cmstudio.player.subtitle.OnlineSubtitleClient.sanitizeSubtitleCue(activePrimaryCueTextState)
                            if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true && latestClean == cueSnapshot) {
                                val translated = outcome.text.trim()
                                translatedCueTextState = if (outcome.succeeded && translated.isNotEmpty() && !translated.equals(cueSnapshot, ignoreCase = true)) {
                                    translated
                                } else {
                                    ""
                                }
                            }
                        }
                    }
                }
            }

            LaunchedEffect(currentPositionMsState, durationMsState, isPlayingState, videoTitleState) {
                syncplayPosMsVolatile = currentPositionMsState.coerceAtLeast(0L)
                syncplayDurMsVolatile = durationMsState.coerceAtLeast(0L)
                syncplayPausedVolatile = !isPlayingState
                syncplayTitleVolatile = videoTitleState
            }

            // Watch Together (Syncplay) live state binding
            androidx.compose.runtime.DisposableEffect(Unit) {
                com.cmstudio.player.syncplay.SyncplayManager.init(this@ModernPlayerActivity)
                com.cmstudio.player.syncplay.SyncplayManager.playbackStateProvider = {
                    com.cmstudio.player.syncplay.SyncplayPlaybackState(
                        positionSec = syncplayPosMsVolatile.coerceAtLeast(0L) / 1000.0,
                        paused = syncplayPausedVolatile
                    )
                }
                com.cmstudio.player.syncplay.SyncplayManager.fileInfoProvider = {
                    com.cmstudio.player.syncplay.SyncplayFile(
                        durationSec = syncplayDurMsVolatile.takeIf { it > 0L }?.let { it / 1000.0 },
                        name = syncplayTitleVolatile.ifBlank { null }
                    )
                }
                com.cmstudio.player.syncplay.SyncplayManager.onRemotePause = { shouldPause ->
                    runOnUiThread {
                        if (activeEngineMode == PlaybackEngineMode.MPV) {
                            if (shouldPause) MpvEngineController.pause() else MpvEngineController.play()
                        } else {
                            exoPlayer?.let { p -> if (shouldPause) p.pause() else p.play() }
                        }
                    }
                }
                com.cmstudio.player.syncplay.SyncplayManager.onRemoteSeek = { targetSec ->
                    val targetMs = (targetSec * 1000.0).toLong().coerceAtLeast(0L)
                    runOnUiThread {
                        if (activeEngineMode == PlaybackEngineMode.MPV) {
                            MpvEngineController.seekTo(targetMs)
                        } else {
                            exoPlayer?.seekTo(targetMs)
                        }
                        currentPositionMsState = targetMs
                    }
                }
                onDispose {
                    com.cmstudio.player.syncplay.SyncplayManager.clearPlayerBindings()
                }
            }
            LaunchedEffect(videoTitleState, durationMsState) {
                com.cmstudio.player.syncplay.SyncplayManager.updateFileInfo(
                    com.cmstudio.player.syncplay.SyncplayFile(
                        durationSec = durationMsState.takeIf { it > 0L }?.let { it / 1000.0 },
                        name = videoTitleState.ifBlank { null }
                    )
                )
            }

            // Load Matroska chapters asynchronously whenever media URI or duration changes
            LaunchedEffect(currentUriState, durationMsState) {
                val uri = currentUriState
                if (uri == null) {
                    chaptersState = emptyList()
                } else {
                    val loaded = withContext(Dispatchers.IO) {
                        runCatching { MatroskaChapters.read(this@ModernPlayerActivity, uri) }
                            .getOrDefault(emptyList())
                    }
                    val totalDur = durationMsState
                    chaptersState = loaded.mapIndexed { idx, mark ->
                        val startMs = (mark.start * 1000.0).roundToInt().toLong().coerceAtLeast(0L)
                        val nextStartMs = loaded.getOrNull(idx + 1)?.let { (it.start * 1000.0).roundToInt().toLong() }
                        val endMs = nextStartMs ?: totalDur
                        VideoChapterItem(
                            title = mark.title.ifBlank { "Chapter ${idx + 1}" },
                            startMs = startMs,
                            endMs = endMs.coerceAtLeast(startMs)
                        )
                    }
                }
            }

            // Sleep timer countdown + final 5s audio fade
            LaunchedEffect(sleepTimerRemainingMsState > 0L, isPlayingState, activeEngineMode) {
                while (sleepTimerRemainingMsState > 0L) {
                    delay(1000L)
                    val next = (sleepTimerRemainingMsState - 1000L).coerceAtLeast(0L)
                    sleepTimerRemainingMsState = next
                    if (activeEngineMode == PlaybackEngineMode.MPV) {
                        if (next == 0L) MpvEngineController.pause()
                    } else {
                        val player = exoPlayer
                        val sysMuted = isSystemOrBoostMuted()
                        if (player != null && next in 1L..5000L) {
                            player.volume = if (sysMuted) 0f else (next.toFloat() / 5000f).coerceIn(0.05f, 1f)
                        }
                        if (next == 0L) {
                            exoPlayer?.pause()
                            exoPlayer?.volume = if (sysMuted) 0f else 1.0f
                        }
                    }
                }
            }

            // Compose YouTube-style Ambient Aura color sampling when enabled
            LaunchedEffect(ambientModeEnabled, isPlayingState, isInPipState, playerView, activeEngineMode) {
                if (!ambientModeEnabled || isInPipState || activeEngineMode == PlaybackEngineMode.MPV) {
                    ambientColorArgbState = 0L
                    return@LaunchedEffect
                }
                while (ambientModeEnabled && !isInPipState && activeEngineMode == PlaybackEngineMode.NATIVE) {
                    val pv = playerView
                    if (pv != null && isPlayingState) {
                        sampleAmbientAuraColor(pv)
                    }
                    delay(1200L)
                }
            }

            // Apply Keep Screen On dynamically (honors keepScreenOnWhenPaused across both engines)
            LaunchedEffect(keepScreenOn, keepScreenOnWhenPaused, isPlayingState) {
                if (keepScreenOn && (isPlayingState || keepScreenOnWhenPaused)) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Apply Repeat Mode & Fast Seek dynamically to active engine
            LaunchedEffect(repeatModeSetting, exoPlayer, activeEngineMode) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    MpvEngineController.setRepeatMode(repeatModeSetting)
                } else {
                    exoPlayer?.repeatMode = when (repeatModeSetting) {
                        "ONE" -> Player.REPEAT_MODE_ONE
                        "ALL" -> Player.REPEAT_MODE_ALL
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }

            LaunchedEffect(fastSeekSetting, activeEngineMode) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    MpvEngineController.setFastSeek(fastSeekSetting)
                } else {
                    exoPlayer?.setSeekParameters(if (fastSeekSetting) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT)
                }
            }

            // Live MPV snapshot sync & MediaPlaybackService notification refresh.
            //
            // libmpv emits a snapshot for every time-pos tick. Collecting that raw
            // flow as composition state recomposes the whole player at clock rate
            // and re-runs the metadata sync below for every tick. Instead we:
            //   1. sample the clock at ~10Hz into the dedicated PlayerProgressState
            //      (only seekbar / time labels observe it), and
            //   2. promote the snapshot to composition state only when something
            //      other than the clock changes (tracks, title, dimensions, cues,
            //      buffering, play state, errors).
            val mpvSnapshotState = remember { mutableStateOf(MpvRuntimeSnapshot()) }
            val mpvSnap = mpvSnapshotState.value

            LaunchedEffect(activeEngineMode) {
                if (activeEngineMode != PlaybackEngineMode.MPV) return@LaunchedEffect
                MpvEngineController.snapshot
                    .sample(100L)
                    .collect { snap ->
                        val effectivePos = if (snap.positionMs > 0L) {
                            snap.positionMs
                        } else if (isSwitchingEngineState && pendingResumePositionMs > 0L) {
                            pendingResumePositionMs
                        } else {
                            currentPositionMsState
                        }
                        val effectiveDur = if (snap.durationMs > 0L) snap.durationMs else durationMsState
                        if (!isSwitchingEngineState || snap.isFileLoaded) {
                            isPlayingState = snap.isPlaying
                        }
                        currentPositionMsState = effectivePos
                        durationMsState = effectiveDur
                        bufferedPositionMsState = snap.bufferedMs
                        playerProgressState.update(effectivePos, effectiveDur, snap.bufferedMs)
                        if (chaptersState.isNotEmpty() && snap.chapters.isEmpty()) {
                            currentChapterIndexState =
                                chaptersState.indexOfLast { snap.positionMs >= it.startMs }
                        }
                        updateSecondarySubAndAbLoop(snap.positionMs)
                        mpvMedia3Adapter?.notifyStateChanged()
                    }
            }

            LaunchedEffect(Unit) {
                MpvEngineController.snapshot.collect { snap ->
                    if (mpvSnapshotState.value.uiDiffersFrom(snap)) {
                        mpvSnapshotState.value = snap
                    }
                }
            }

            LaunchedEffect(mpvSnap, activeEngineMode, dualSubtitlesEnabled, secondaryCuesState, chaptersState, abLoopActiveState, abLoopStartMsState, abLoopEndMsState) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    if (mpvSnap.isFileLoaded && isSwitchingEngineState) {
                        isSwitchingEngineState = false
                        applyAspectAndSurfaceZoom()
                        Toast.makeText(this@ModernPlayerActivity, "Active Engine: MPV", Toast.LENGTH_SHORT).show()
                    }
                    val effectivePos = if (mpvSnap.positionMs > 0L) {
                        mpvSnap.positionMs
                    } else if (isSwitchingEngineState && pendingResumePositionMs > 0L) {
                        pendingResumePositionMs
                    } else {
                        currentPositionMsState
                    }
                    val effectiveDur = if (mpvSnap.durationMs > 0L) {
                        mpvSnap.durationMs
                    } else {
                        durationMsState
                    }
                    if (!isSwitchingEngineState || mpvSnap.isFileLoaded) {
                        isPlayingState = mpvSnap.isPlaying
                    }
                    currentPositionMsState = effectivePos
                    durationMsState = effectiveDur
                    bufferedPositionMsState = mpvSnap.bufferedMs
                    playerProgressState.update(effectivePos, effectiveDur, mpvSnap.bufferedMs)
                    if (mpvSnap.mediaTitle.isNotBlank() &&
                        !hasExplicitIntentTitleState &&
                        StreamTitleResolver.isOpaqueStreamToken(videoTitleState)
                    ) {
                        val cleanMpvTitle = StreamTitleResolver.cleanDisplayTitle(mpvSnap.mediaTitle)
                        if (cleanMpvTitle.isNotBlank() && !StreamTitleResolver.isOpaqueStreamToken(cleanMpvTitle)) {
                            videoTitleState = cleanMpvTitle
                            if (queueUrisState.size == 1) {
                                queueTitlesState = listOf(cleanMpvTitle)
                            }
                        }
                    }
                    if (mpvSnap.videoWidth > 0 && mpvSnap.videoHeight > 0) {
                        val (dispW, dispH) = PlayerControlCatalog.resolveDisplayDimensions(
                            mpvSnap.videoWidth,
                            mpvSnap.videoHeight,
                            mpvSnap.videoRotate
                        )
                        val outAspect = MpvEngineController.getVideoOutAspect()?.toFloat()
                        val resolvedAspect = if (outAspect != null && outAspect.isFinite() && outAspect > 0.05f) {
                            outAspect
                        } else {
                            dispW.toFloat() / dispH.toFloat()
                        }
                        val ratioOrSizeChanged = !hasResolvedVideoSize ||
                            videoWidthPx != dispW ||
                            videoHeightPx != dispH ||
                            lastKnownVideoRotation != mpvSnap.videoRotate ||
                            kotlin.math.abs(naturalVideoAspect - resolvedAspect) > 0.015f
                        videoWidthPx = dispW
                        videoHeightPx = dispH
                        lastKnownVideoRotation = mpvSnap.videoRotate
                        hasResolvedVideoSize = true
                        naturalVideoAspect = resolvedAspect
                        resolutionTextState = "${dispW}x${dispH}"
                        if (ratioOrSizeChanged) {
                            updatePipAspectParams()
                            applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
                            applyAspectAndSurfaceZoom()
                        }
                    }
                    codecNameState = mpvSnap.codecName.ifBlank { "MPV" }
                    activeDecoderNameState = mpvSnap.hwdecCurrent.trim().let { if (it.isBlank() || it.equals("no", ignoreCase = true)) "Software (${mpvSnap.voName.ifBlank { "gpu" }})" else it }
                    isHwDecoderState = mpvSnap.hwdecCurrent.isNotBlank() && !mpvSnap.hwdecCurrent.equals("no", ignoreCase = true)
                    if (mpvSnap.detectedFps > 1f && kotlin.math.abs(detectedFpsState - mpvSnap.detectedFps) > 0.05f) {
                        applyRefreshRateHint(mpvSnap.detectedFps, smoothMotionEnabled)
                    }
                    detectedFpsState = mpvSnap.detectedFps
                    detectedBitDepthState = mpvSnap.stats.bitDepth
                    liveStatsState = mpvSnap.stats
                    hdrFormatTextState = mpvSnap.hdrLabel
                    bitrateTextState = if (mpvSnap.bitrateBps > 0L) {
                        String.format(Locale.US, "%.1f Mbps", mpvSnap.bitrateBps / 1_000_000f)
                    } else ""
                    channelLayoutTextState = mpvSnap.channelLayout
                    if (mpvSnap.chapters.isNotEmpty()) {
                        chaptersState = mpvSnap.chapters
                        currentChapterIndexState = mpvSnap.currentChapterIndex
                    } else if (chaptersState.isNotEmpty()) {
                        currentChapterIndexState = chaptersState.indexOfLast { mpvSnap.positionMs >= it.startMs }
                    }
                    videoTrackOptionsState = mpvSnap.videoTracks
                    audioTrackOptionsState = mpvSnap.audioTracks
                    tryRestoreRememberedAudioTrack(mpvSnap.audioTracks, isMpv = true)
                    subtitleTrackOptionsState = mpvSnap.subtitleTracks
                    tryRestoreRememberedSubtitleTrack(mpvSnap.subtitleTracks, isMpv = true)
                    subtitlesDisabledState = mpvSnap.subtitleTracks.none { it.selected }
                    activePrimaryCueTextState = if (subtitlesDisabledState) "" else mpvSnap.currentSubText
                    if (mpvSnap.lastError != null && activePlaybackError == null) {
                        isSwitchingEngineState = false
                        activePlaybackError = mpvSnap.lastError
                        activePlaybackErrorDetails = "Engine: libmpv\nVO: ${mpvSnap.voName}\nError: ${mpvSnap.lastError}"
                    }
                    updateSecondarySubAndAbLoop(mpvSnap.positionMs)
                    mpvMedia3Adapter?.notifyStateChanged()
                }
            }

            val activeStatsPageSetting by AppSettings.statsOverlayPage.collectAsState()
            LaunchedEffect(activeEngineMode, exoPlayer, activeStatsPageSetting) {
                val statsActive = activeStatsPageSetting in 1..5
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    MpvEngineController.setStatsCollectionEnabled(statsActive)
                    return@LaunchedEffect
                }
                MpvEngineController.setStatsCollectionEnabled(false)
                while (activeEngineMode == PlaybackEngineMode.NATIVE && statsActive) {
                    val p = exoPlayer
                    if (p != null) {
                        val counters = p.videoDecoderCounters
                        val vfFps = p.videoFormat?.frameRate?.takeIf { it > 1f } ?: detectedFpsState
                        val dispHz = runCatching {
                            @Suppress("DEPRECATION")
                            windowManager.defaultDisplay?.refreshRate
                        }.getOrNull()?.takeIf { it > 1f } ?: 60f
                        val avgFrameUs = counters?.let { c ->
                            val cnt = c.videoFrameProcessingOffsetCount
                            if (cnt > 0) c.totalVideoFrameProcessingOffsetUs / cnt else 0L
                        } ?: 0L
                        val cacheSec = ((p.totalBufferedDuration).coerceAtLeast(0L) / 1000f)
                        val sr = p.audioFormat?.sampleRate?.takeIf { it > 0 } ?: 0
                        liveStatsState = MpvLiveStatsSnapshot(
                            displayFps = dispHz,
                            estimatedVfFps = vfFps,
                            voDroppedFrames = droppedFramesTotalState.toLong(),
                            decoderDroppedFrames = counters?.droppedBufferCount?.toLong() ?: 0L,
                            freshPassAvgUs = avgFrameUs,
                            freshPassPeakUs = avgFrameUs,
                            cacheSeconds = cacheSec,
                            bitDepth = detectedBitDepthState,
                            aoName = "AudioTrack",
                            audioSampleRateHz = sr
                        )
                    }
                    delay(1000L)
                }
            }

            var preHdrBrightness by remember { mutableStateOf<Float?>(null) }
            LaunchedEffect(autoHdrBrightnessBoost, hdrFormatTextState) {
                val isHdr = hdrFormatTextState != "SDR" && hdrFormatTextState.isNotBlank()
                if (autoHdrBrightnessBoost && isHdr) {
                    val lp = window.attributes
                    if (preHdrBrightness == null) {
                        preHdrBrightness = if (lp.screenBrightness in 0.01f..1.0f) lp.screenBrightness else 0.7f
                    }
                    val lifted = kotlin.math.max(lp.screenBrightness.takeIf { it > 0f } ?: 0.7f, 0.92f)
                    if (kotlin.math.abs(lp.screenBrightness - lifted) > 0.02f) {
                        lp.screenBrightness = lifted
                        window.attributes = lp
                    }
                } else {
                    val restore = preHdrBrightness
                    if (restore != null) {
                        val lp = window.attributes
                        lp.screenBrightness = restore.coerceIn(0.01f, 1.0f)
                        window.attributes = lp
                        preHdrBrightness = null
                    }
                }
            }

            LaunchedEffect(currentUriState, isPlayingState) {
                val uriStr = currentUriState?.toString().orEmpty()
                if (!uriStr.startsWith("http://", true) && !uriStr.startsWith("https://", true)) {
                    return@LaunchedEffect
                }
                while (true) {
                    com.cmstudio.player.ui.servers.MediaServerPlaybackSync.syncProgressIfApplicable(
                        uriString = uriStr,
                        positionMs = currentPositionMsState,
                        durationMs = durationMsState,
                        isPaused = !isPlayingState,
                        finished = false
                    )
                    if (!isPlayingState) break
                    delay(15_000L)
                }
            }

            val effectiveDecoderPriority = folderProfileState?.decoderPriority?.takeIf { it != "INHERIT" } ?: decoderPriority
            val effectiveHdrToysProfile = folderProfileState?.hdrPreset?.takeIf { it != "INHERIT" } ?: hdrToysProfile

            // Live MPV render/shader/audio DSP synchronization
            val renderConfig = EngineRenderConfig(
                mpvProfile = mpvProfile,
                decoderPriority = effectiveDecoderPriority,
                useGpuNext = useGpuNext,
                useVulkan = useVulkan,
                useYuv420p = useYuv420p,
                hdrTonemapping = hdrTonemap,
                hdrToysProfile = effectiveHdrToysProfile,
                debanding = mpvDebanding,
                debandIterations = debandIterations,
                debandThreshold = debandThreshold,
                debandRange = debandRange,
                debandGrain = debandGrain,
                anime4kEnabled = anime4kEnabled,
                anime4kMode = anime4kMode,
                anime4kQuality = anime4kQuality,
                anime4kDarken = anime4kDarken,
                anime4kThin = anime4kThin,
                anime4kDeblur = anime4kDeblur
            )
            LaunchedEffect(renderConfig, activeEngineMode) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    if (MpvEngineController.needsReinitForRenderConfig(renderConfig)) {
                        val pos = currentPositionMsState.coerceAtLeast(0L)
                        val play = isPlayingState
                        val sv = mpvSurfaceView
                        val ok = MpvEngineController.reinitializeForRenderConfigAsync(
                            context = applicationContext,
                            config = renderConfig,
                            surface = sv?.holder?.surface,
                            width = sv?.width ?: 0,
                            height = sv?.height ?: 0
                        )
                        if (ok) {
                            loadCurrentMediaIntoMpv(applicationContext, pos, play)
                        } else {
                            switchEngineInternal(PlaybackEngineMode.NATIVE, pos, play)
                        }
                    } else {
                        MpvEngineController.applyRenderAndShaderConfigAsync(applicationContext, renderConfig)
                    }
                }
            }

            LaunchedEffect(
                activeEngineMode,
                mpvSnap.isFileLoaded,
                filterContrast,
                filterBrightness,
                filterSaturation,
                filterGamma,
                filterHue,
                filterSharpness
            ) {
                if (activeEngineMode == PlaybackEngineMode.MPV && mpvSnap.isFileLoaded) {
                    MpvEngineController.setVideoFilter("contrast", filterContrast)
                    MpvEngineController.setVideoFilter("brightness", filterBrightness)
                    MpvEngineController.setVideoFilter("saturation", filterSaturation)
                    MpvEngineController.setVideoFilter("gamma", filterGamma)
                    MpvEngineController.setVideoFilter("hue", filterHue)
                    MpvEngineController.setVideoFilter("sharpen", filterSharpness)
                } else if (activeEngineMode == PlaybackEngineMode.NATIVE) {
                    // Debounce Media3 GL effect pipeline rebuilds so dragging sliders never freezes ExoPlayer.
                    delay(450L)
                    applyExoVideoFilters()
                }
            }

            LaunchedEffect(audioBoostSetting, eqPresetSetting, eqCustomBandsSetting, nightCompressorSetting, audioChannelMode, volumeNormalization, volumeBoostCap, activeEngineMode) {
                applyAudioEffects(activeAudioSessionId)
            }

            // Auto-download preferred online subtitle once per clean title/language if no matching subtitle track exists
            LaunchedEffect(
                autoDownloadOnlineSubs,
                autoFetchStreamSubs,
                onlineSubPreferredLang,
                onlineSubSearchMode,
                currentUriState,
                videoTitleState,
                durationMsState,
                activeEngineMode,
                mpvSnap.isFileLoaded,
                subtitleTrackOptionsState.size
            ) {
                val mediaUri = currentUriState ?: return@LaunchedEffect
                val isNetworkStream = PlaybackEngineResolver.isNetworkStreamUri(mediaUri.toString())
                if (!autoDownloadOnlineSubs && !(autoFetchStreamSubs && isNetworkStream)) return@LaunchedEffect
                val mediaReady = if (activeEngineMode == PlaybackEngineMode.MPV) {
                    mpvSnap.isFileLoaded
                } else {
                    durationMsState > 0L
                }
                if (!mediaReady) return@LaunchedEffect

                delay(450L)
                val rawCandidate = videoTitleState.ifBlank {
                    withContext(Dispatchers.IO) { resolveDisplayName(mediaUri) }
                }
                val searchTitleWithExt = StreamTitleResolver.cleanSubtitleSearchQuery(rawCandidate)
                if (searchTitleWithExt.isBlank()) return@LaunchedEffect
                val queryTitle = searchTitleWithExt
                    .replace(Regex("""\.(?:mp4|mkv|webm|avi|mov|flv|ts|m2ts|mpg|mpeg|m4v)$""", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (queryTitle.length < 2 || StreamTitleResolver.isOpaqueStreamToken(queryTitle)) return@LaunchedEffect

                val prefNorm = OnlineSubtitleClient.normalizeLanguageCode(onlineSubPreferredLang)
                val prefLocaleName = if (prefNorm != "all") {
                    Locale.forLanguageTag(prefNorm).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT)
                } else {
                    ""
                }
                val hasMatchingTrack = subtitleTrackOptionsState.any { opt ->
                    if (opt.label.equals("Off", ignoreCase = true) || opt.label.equals("None", ignoreCase = true)) {
                        false
                    } else if (prefNorm == "all") {
                        true
                    } else {
                        val lower = opt.label.lowercase(Locale.ROOT)
                        Regex("""\b${Regex.escape(prefNorm)}\b""").containsMatchIn(lower) ||
                            (prefLocaleName.length >= 3 && prefLocaleName in lower)
                    }
                }
                if (hasMatchingTrack) return@LaunchedEffect

                if (AppSettings.hasAttemptedAutoSubDownload(queryTitle, prefNorm)) {
                    return@LaunchedEffect
                }
                AppSettings.markAutoSubDownloadAttempted(queryTitle, prefNorm)

                val downloadedUri = OnlineSubtitleClient.autoDownloadBestSubtitleToCache(
                    context = applicationContext,
                    title = queryTitle,
                    preferredLang = prefNorm,
                    searchMode = onlineSubSearchMode,
                    subdlApiKey = AppSettings.getSubdlApiKey(),
                    wyzieApiKey = AppSettings.getWyzieApiKey()
                )
                if (downloadedUri != null && isActive && currentUriState == mediaUri) {
                    attachExternalSubtitleUri(downloadedUri)
                    Toast.makeText(
                        this@ModernPlayerActivity,
                        "Auto-loaded ${prefNorm.uppercase(Locale.US)} subtitle",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            // Apply SubtitleView / MPV styles in real time
            LaunchedEffect(subFontSize, subColor, subBgColor, subBgOpacity, subEdgeType, subBottomPadding, subBold, subItalic, subAlignment, subCustomFontUri, subOverrideAss, subScaleByWindow, playerControlsVisibleState, playerView, activeEngineMode) {
                applySubtitleStyling(playerView?.subtitleView)
            }

            // Apply Aspect Ratio, Mirror/Flip & Zoom/Pan cleanly for both engines
            LaunchedEffect(
                currentAspectRatioMode,
                zoomScaleState,
                panOffsetXState,
                panOffsetYState,
                isMirroredState,
                isFlippedVerticalState,
                naturalVideoAspect,
                videoWidthPx,
                videoHeightPx,
                hasResolvedVideoSize,
                mpvSnap.isFileLoaded,
                playerView,
                mpvSurfaceView,
                activeEngineMode
            ) {
                applyAspectAndSurfaceZoom()
            }

            // Capture a real frame thumbnail once playback stabilizes for online streams
            LaunchedEffect(currentUriState, sourceStreamUrlState, hasResolvedVideoSize, isPlayingState, activeEngineMode) {
                val mediaUri = currentUriState ?: return@LaunchedEffect
                val scheme = mediaUri.scheme?.lowercase(Locale.ROOT).orEmpty()
                if (scheme !in setOf("http", "https", "rtsp", "rtmp", "udp", "rtp")) return@LaunchedEffect
                if (!isPlayingState || !hasResolvedVideoSize) return@LaunchedEffect
                val uriStr = mediaUri.toString()
                val appCtx = applicationContext
                val alreadyCaptured = withContext(Dispatchers.IO) {
                    com.cmstudio.player.net.StreamThumbnailStore.hasCapturedFrame(appCtx, uriStr)
                }
                if (alreadyCaptured) return@LaunchedEffect
                delay(2200L)
                if (!isActive || currentUriState != mediaUri || !isPlayingState) return@LaunchedEffect
                captureStreamThumbnailFrameIfNeeded(uriStr, sourceStreamUrlState)
            }

            // Sync playback session & resume progress back to Jellyfin / Emby servers
            LaunchedEffect(currentUriState) {
                val reporter = com.cmstudio.player.ui.servers.JellyfinProgressReporter.fromStreamUrl(
                    currentUriState?.toString()
                ) ?: return@LaunchedEffect
                reporter.reportStart(currentPositionMsState)
                try {
                    while (isActive) {
                        delay(15_000L)
                        reporter.reportProgress(currentPositionMsState, isPaused = !isPlayingState)
                    }
                } finally {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        reporter.reportStop(currentPositionMsState)
                    }
                }
            }

            // ExoPlayer Polling Loop (when NATIVE engine is active)
            LaunchedEffect(exoPlayer, activeEngineMode, abLoopActiveState, abLoopStartMsState, abLoopEndMsState, dualSubtitlesEnabled, secondaryCuesState, chaptersState) {
                if (activeEngineMode != PlaybackEngineMode.NATIVE) return@LaunchedEffect
                while (activeEngineMode == PlaybackEngineMode.NATIVE) {
                    val player = exoPlayer
                    if (player != null) {
                        val rawPos = player.currentPosition.coerceAtLeast(0L)
                        val rawDur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                        val buf = player.bufferedPosition.coerceAtLeast(0L)

                        val effectivePos = if (rawPos > 0L) {
                            rawPos
                        } else if (isSwitchingEngineState && pendingResumePositionMs > 0L) {
                            pendingResumePositionMs
                        } else {
                            currentPositionMsState
                        }
                        val effectiveDur = if (rawDur > 0L) {
                            rawDur
                        } else {
                            durationMsState
                        }

                        currentPositionMsState = effectivePos
                        durationMsState = effectiveDur
                        bufferedPositionMsState = buf
                        playerProgressState.update(effectivePos, effectiveDur, buf)
                        isPlayingState = player.isPlaying

                        if (chaptersState.isNotEmpty()) {
                            currentChapterIndexState = chaptersState.indexOfLast { effectivePos >= it.startMs }
                        } else {
                            currentChapterIndexState = -1
                        }

                        updateSecondarySubAndAbLoop(effectivePos)
                    }
                    delay(180L)
                }
            }

            // Switch to TextureView automatically if Mirror or Vertical Flip is toggled on (Native ExoPlayer only)
            val effectiveSurfaceType = computeEffectiveSurfaceType(videoSurfaceType)

            MpvxTheme(
                darkTheme = effectiveDark,
                themePreset = themePreset,
                isAmoled = isAmoled,
                customPrimaryArgb = customPrimary,
                customAccentArgb = customAccent,
                customBackgroundArgb = customBg,
                customSurfaceArgb = customSurface,
                showCustomThemeBackdrop = false
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                surfaceContainer = this
                                attachActivePlaybackSurface(this, effectiveSurfaceType)
                            }
                        },
                        update = { container ->
                            surfaceContainer = container
                            if (lastAttachedEngineMode != activeEngineMode || lastAttachedSurfaceType != effectiveSurfaceType) {
                                attachActivePlaybackSurface(container, effectiveSurfaceType)
                            } else {
                                if (activeEngineMode == PlaybackEngineMode.NATIVE) {
                                    val pv = playerView
                                    if (pv != null) {
                                        if (pv.player !== exoPlayer && exoPlayer != null) {
                                            pv.player = exoPlayer
                                        }
                                        assHandlerRef?.let { bindAssSubtitleOverlay(pv.subtitleView, it) }
                                    }
                                }
                            }
                        },
                        onRelease = { container ->
                            container.removeAllViews()
                            surfaceContainer = null
                            boundAssSubtitleView = null
                            boundAssHandlerObj = null
                            lastAttachedEngineMode = null
                            lastAttachedSurfaceType = null
                            val preserveForBackgroundOrConfig = !isFinishing &&
                                (isChangingConfigurations || AppSettings.backgroundPlayback.value)
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.detachSurface()
                                if (!preserveForBackgroundOrConfig) {
                                    MpvEngineController.enqueueEngineCommand { MpvEngineController.releaseEngine() }
                                    loadedMpvInitial = false
                                }
                                mpvSurfaceView = null
                            } else {
                                playerView?.player = null
                                if (!preserveForBackgroundOrConfig) {
                                    releaseEffectsAndPlayer()
                                }
                                playerView = null
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (brightnessBoostAlphaState > 0.005f) { Box(modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White.copy(alpha = brightnessBoostAlphaState))) }
                    val rawStreamBuffering = if (activeEngineMode == PlaybackEngineMode.MPV) {
                        val remoteLoading = !mpvSnap.isFileLoaded &&
                            activePlaybackError == null &&
                            MpvEngineController.isRemoteStreamUriString(currentUriState?.toString())
                        mpvSnap.isBuffering || remoteLoading
                    } else {
                        isNativeBufferingState
                    }
                    var debouncedStreamBuffering by remember { mutableStateOf(false) }
                    LaunchedEffect(rawStreamBuffering) {
                        if (debouncedStreamBuffering == rawStreamBuffering) return@LaunchedEffect
                        delay(
                            if (rawStreamBuffering) BufferingDebouncePolicy.SHOW_DELAY_MS
                            else BufferingDebouncePolicy.HIDE_DELAY_MS
                        )
                        debouncedStreamBuffering = rawStreamBuffering
                    }

                    val torrentStatus by MpvxTorrentEngine.status.collectAsState()
                    val isBuiltInTorrentPlayback = MpvxTorrentEngine.isBuiltInStreamUrl(currentUriState?.toString())
                    VideoPlayerScreen(
                        mediaUri = currentUriState,
                        videoTitle = videoTitleState,
                        isPlaying = isPlayingState,
                        isBuffering = isSwitchingEngineState ||
                            resolvingYtdlpForUri != null ||
                            debouncedStreamBuffering,

                        currentPositionMs = 0L,
                        durationMs = durationMsState,

                        bufferedPositionMs = 0L,
                        progressState = playerProgressState,
                        isHwDecoder = isHwDecoderState,
                        decoderPriority = decoderPriority,
                        activeDecoderName = activeDecoderNameState,
                        isLocked = isLocked,
                        isInPipMode = isInPipState,
                        orientationMode = orientationModeState,
                        onToggleOrientation = {
                            val next = when (orientationModeState) {
                                "Auto-Rotate", "Auto" -> "Landscape"
                                "Landscape" -> "Portrait"
                                else -> "Auto-Rotate"
                            }
                            orientationModeState = next
                            applyOrientationPreference(if (next == "Auto-Rotate") "Auto" else next)
                        },
                        activeEngine = if (activeEngineMode == PlaybackEngineMode.MPV) "MPV" else "Native",
                        onEngineSwitch = { targetEngineId ->
                            switchEngineLive(PlaybackEngineMode.fromId(targetEngineId))
                        },
                        smoothMotionEnabled = smoothMotionEnabled,
                        targetFps = targetFps,
                        detectedFps = detectedFpsState,
                        droppedFrames = droppedFramesTotalState,
                        detectedBitDepth = detectedBitDepthState,
                        liveStats = liveStatsState,
                        hdrFormatText = hdrFormatTextState,
                        bitrateText = bitrateTextState,
                        initialSheet = initialSheetArg,
                        zoomScale = zoomScaleState,
                        panOffsetX = panOffsetXState,
                        panOffsetY = panOffsetYState,
                        aspectRatioMode = currentAspectRatioMode,
                        codecName = codecNameState,
                        resolutionText = resolutionTextState,
                        channelLayoutText = channelLayoutTextState,
                        initialVolume = initialVolPct,
                        initialBrightness = initialBright,
                        currentSpeed = currentSpeedState,
                        repeatMode = repeatModeSetting,
                        hasPreviousTrack = queueUrisState.size > 1 && (currentQueueIndexState > 0 || playerShuffle),
                        hasNextTrack = queueUrisState.size > 1 && (currentQueueIndexState < queueUrisState.lastIndex || playerShuffle),
                        queueTitles = queueTitlesState,
                        currentQueueIndex = currentQueueIndexState,
                        abLoopStartMs = abLoopStartMsState,
                        abLoopEndMs = abLoopEndMsState,
                        abLoopActive = abLoopActiveState,
                        screenshotEventId = screenshotEventCounter,
                        screenshotSuccessMessage = screenshotSuccessText,
                        playbackErrorMessage = activePlaybackError,
                        playbackErrorDetails = activePlaybackErrorDetails,
                        onSharePlaybackError = {
                            val details = activePlaybackErrorDetails ?: activePlaybackError.orEmpty()
                            if (details.isNotBlank()) PlaybackError.share(this@ModernPlayerActivity, details)
                        },
                        onBuildPlaybackErrorQr = { sizePx ->
                            val details = activePlaybackErrorDetails ?: activePlaybackError.orEmpty()
                            if (details.isBlank()) null else QrCode.of(details, sizePx)
                        },
                        videoTrackOptions = videoTrackOptionsState,
                        audioTrackOptions = audioTrackOptionsState,
                        liveExoTracks = liveExoTracksState,
                        subtitleTrackOptions = subtitleTrackOptionsState,
                        subtitlesDisabled = subtitlesDisabledState,
                        chapters = chaptersState,
                        currentChapterIndex = currentChapterIndexState,
                        isShuffleEnabled = playerShuffle,
                        isMirrored = isMirroredState,
                        isFlippedVertical = isFlippedVerticalState,
                        ambientColorArgb = ambientColorArgbState,
                        sleepTimerRemainingMs = sleepTimerRemainingMsState,
                        sleepTimerUntilEnd = sleepTimerUntilEndState,
                        secondarySubtitleText = activeSecondarySubTextState,
                        secondarySubtitleTitle = secondarySubTitleState,
                        translatedSubtitleText = translatedCueTextState,
                        primarySubtitleText = activePrimaryCueTextState,
                        onSelectVideoQualityTrack = { g, t -> selectTrack(C.TRACK_TYPE_VIDEO, g, t) },
                        onResetVideoQualityAuto = { resetVideoQualityToAuto() },
                        onSelectAudioTrack = { g, t -> selectTrack(C.TRACK_TYPE_AUDIO, g, t) },
                        onRequestExternalAudioFile = {
                            launchDocumentPickerSafe(
                                openLauncher = audioPickerLauncher,
                                mimeTypes = arrayOf("audio/*", "application/octet-stream", "*/*"),
                                fallbackMime = "audio/*"
                            ) { pickedUri -> attachExternalAudioUri(pickedUri) }
                        },
                        onSelectSubtitleTrack = { g, t -> selectTrack(C.TRACK_TYPE_TEXT, g, t) },
                        onSelectSecondarySubtitleTrack = { sub -> selectSecondarySubtitleOption(sub) },
                        onDisableSubtitles = { disableTrackType(C.TRACK_TYPE_TEXT) },
                        onRequestSubtitleFile = {
                            launchDocumentPickerSafe(
                                openLauncher = subtitlePickerLauncher,
                                mimeTypes = arrayOf("*/*"),
                                fallbackMime = "*/*"
                            ) { pickedUri -> attachExternalSubtitleUri(pickedUri) }
                        },
                        onAttachExternalSubtitleUri = { subUri -> attachExternalSubtitleUri(subUri) },
                        onRequestSecondarySubtitleFile = {
                            launchDocumentPickerSafe(
                                openLauncher = secondarySubtitlePickerLauncher,
                                mimeTypes = arrayOf("*/*"),
                                fallbackMime = "*/*"
                            ) { pickedUri -> loadSecondarySubtitleUri(pickedUri) }
                        },
                        onClearSecondarySubtitle = {
                            secondaryCuesState = emptyList()
                            activeSecondarySubTextState = ""
                            secondarySubTitleState = ""
                        },
                        onRequestCustomSubtitleFont = {
                            launchDocumentPickerSafe(
                                openLauncher = customFontPickerLauncher,
                                mimeTypes = arrayOf("*/*"),
                                fallbackMime = "*/*"
                            ) { pickedUri -> importCustomSubtitleFont(pickedUri) }
                        },
                        onClearCustomSubtitleFont = { AppSettings.setSubtitleCustomFont("", "System Default") },
                        onSubtitleDelayChange = { ms ->
                            val clamped = ms.coerceIn(-60_000, 60_000)
                            subtitleDelayAtomic.set(clamped)
                            AppSettings.setSubtitleDelayMs(clamped)
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.setSubtitleDelayMs(clamped)
                            }
                        },
                        onSubtitleSpeedChange = { milli ->
                            subtitleSpeedAtomic.set(milli)
                            AppSettings.setSubtitleSpeedMilli(milli)
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.setSubtitleSpeedMilli(milli)
                            }
                        },
                        onAudioDelayChange = { ms ->
                            audioDelayAtomic.set(ms)
                            AppSettings.setAudioDelayMs(ms)
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.setAudioDelayMs(ms)
                            }
                        },
                        onEqualizerPresetChange = { preset ->
                            AppSettings.setEqualizerPreset(preset)
                            applyAudioEffects(activeAudioSessionId)
                        },
                        onCustomEqBandsChange = { bands ->
                            AppSettings.setEqCustomBandsDb(EqualizerPresetsCatalog.serializeBands(bands))
                            AppSettings.setEqualizerPreset("Custom")
                            applyAudioEffects(activeAudioSessionId)
                        },
                        onAudioChannelModeChange = { mode ->
                            AppSettings.setAudioChannelMode(mode)
                            audioChannelModeAtomic.set(mode)
                            applyAudioEffects(activeAudioSessionId)
                        },
                        onToggleShuffle = {
                            AppSettings.setPlayerShuffleMode(!AppSettings.playerShuffleMode.value)
                        },
                        onToggleMirror = { isMirroredState = !isMirroredState },
                        onToggleVerticalFlip = { isFlippedVerticalState = !isFlippedVerticalState },
                        onToggleAmbientMode = {
                            AppSettings.setAmbientModeEnabled(!AppSettings.ambientModeEnabled.value)
                        },
                        onSetSleepTimerMinutes = { mins ->
                            sleepTimerUntilEndState = false
                            sleepTimerRemainingMsState = (mins * 60_000L).coerceAtLeast(60_000L)
                            exoPlayer?.volume = if (isSystemOrBoostMuted()) 0f else 1.0f
                        },
                        onSetSleepTimerEndOfVideo = {
                            sleepTimerRemainingMsState = 0L
                            sleepTimerUntilEndState = true
                        },
                        onCancelSleepTimer = {
                            sleepTimerRemainingMsState = 0L
                            sleepTimerUntilEndState = false
                            exoPlayer?.volume = if (isSystemOrBoostMuted()) 0f else 1.0f
                        },
                        onToggleBackgroundPlayback = {
                            val next = !AppSettings.backgroundPlayback.value
                            AppSettings.setBackgroundPlayback(next)
                            val toastText = if (next) "Background audio playback enabled" else "Background playback disabled"
                            Toast.makeText(this@ModernPlayerActivity, toastText, Toast.LENGTH_SHORT).show()
                        },
                        onPlayPauseClick = {
                            val pausedAfter: Boolean
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                if (MpvEngineController.snapshot.value.isEnded) {
                                    MpvEngineController.seekTo(0L)
                                    MpvEngineController.play()
                                    pausedAfter = false
                                } else {
                                    pausedAfter = MpvEngineController.snapshot.value.isPlaying
                                    MpvEngineController.togglePlayPause()
                                }
                            } else {
                                val p = exoPlayer
                                if (p != null && p.isPlaying) {
                                    p.pause()
                                    pausedAfter = true
                                } else {
                                    p?.let {
                                        it.volume = if (isSystemOrBoostMuted()) 0f else 1.0f
                                        if (it.playbackState == Player.STATE_ENDED) it.seekTo(0L)
                                        if (it.playbackState == Player.STATE_IDLE) it.prepare()
                                        it.play()
                                    }
                                    pausedAfter = false
                                }
                            }
                            com.cmstudio.player.syncplay.SyncplayManager.updatePlayerState(
                                positionSec = currentPositionMsState.coerceAtLeast(0L) / 1000.0,
                                paused = pausedAfter,
                                doSeek = null
                            )
                        },
                        onPreviousTrack = { jumpToQueueIndex(currentQueueIndexState - 1) },
                        onNextTrack = { jumpToQueueIndex(currentQueueIndexState + 1) },
                        onSelectQueueIndex = { idx -> jumpToQueueIndex(idx) },
                        onSeek = { posMs ->
                            val target = posMs.coerceAtLeast(0L)
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.seekTo(target)
                            } else {
                                exoPlayer?.seekTo(target)
                            }
                            currentPositionMsState = target
                            com.cmstudio.player.syncplay.SyncplayManager.updatePlayerState(
                                positionSec = target / 1000.0,
                                paused = !isPlayingState,
                                doSeek = true
                            )
                        },
                        onFrameStep = { stepSign -> stepFrames(stepSign) },
                        onToggleDecoder = {
                            val next = when (decoderPriority) {
                                "AUTO" -> "HW_COPY"
                                "HW_COPY" -> "HW_ONLY"
                                "HW_ONLY" -> "SW_PREFER"
                                else -> "AUTO"
                            }
                            switchDecoderPriorityAndRebuild(next)
                        },
                        onDecoderPriorityChange = { priority ->
                            switchDecoderPriorityAndRebuild(priority)
                        },
                        onToggleLock = { isLocked = !isLocked },
                        onToggleSmoothMotion = {
                            val next = !AppSettings.smoothMotion120fps.value
                            AppSettings.setSmoothMotion(next)
                            applyRefreshRateHint(detectedFpsState, next)
                        },
                        onSpeedChange = { speed ->
                            currentSpeedState = speed.coerceIn(0.25f, 4.0f)
                            val pitch = if (AppSettings.audioPitchCorrection.value) 1.0f else currentSpeedState
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.setSpeed(currentSpeedState, AppSettings.audioPitchCorrection.value)
                            } else {
                                exoPlayer?.playbackParameters = PlaybackParameters(currentSpeedState, pitch)
                            }
                        },
                        onRepeatModeCycle = {
                            val next = when (repeatModeSetting) {
                                "OFF" -> "ONE"
                                "ONE" -> "ALL"
                                else -> "OFF"
                            }
                            AppSettings.setPlayerRepeatMode(next)
                        },
                        onSetAbStart = { pos -> abLoopStartMsState = pos },
                        onSetAbEnd = { pos ->
                            abLoopEndMsState = pos
                            if (abLoopStartMsState >= 0L && pos > abLoopStartMsState + 200L) {
                                abLoopActiveState = true
                            }
                        },
                        onToggleAbLoop = { enabled ->
                            abLoopActiveState = enabled
                            if (enabled && abLoopStartMsState >= 0L) {
                                val pos = currentPositionMsState
                                val pastEnd = abLoopEndMsState >= 0L && pos > abLoopEndMsState
                                if (pos < abLoopStartMsState || pastEnd) {
                                    if (activeEngineMode == PlaybackEngineMode.MPV) {
                                        MpvEngineController.seekTo(abLoopStartMsState)
                                    } else {
                                        exoPlayer?.seekTo(abLoopStartMsState)
                                    }
                                }
                            }
                        },
                        onClearAbLoop = {
                            abLoopActiveState = false
                            abLoopStartMsState = -1L
                            abLoopEndMsState = -1L
                        },
                        onAspectRatioChange = { mode ->
                            currentAspectRatioMode = mode
                            autoCropActiveState = false
                            MpvEngineController.setVideoCrop("")
                    
                            zoomScaleState = 1.0f
                            panOffsetXState = 0f
                            panOffsetYState = 0f
                            currentUriState?.let { u -> AppSettings.setVideoAspectOverride(u.toString(), mode) }
                        },
                        onZoomPanChange = { scale, panX, panY ->
                            val clampedZoom = scale.coerceIn(0.5f, 4.0f)
                            zoomScaleState = clampedZoom
                            if (AppSettings.rememberPinchZoom.value) {
                                pendingZoomPrefValue = clampedZoom
                                AppSettings.setSavedPinchZoomScale(clampedZoom)
                                scheduleGesturePrefsFlush()
                            }
                            panOffsetXState = panX
                            panOffsetYState = panY
                        },
                        onBrightnessChange = { brightness ->
                            val clamped = brightness.coerceIn(0.01f, 2.0f)
                            val winBright = clamped.coerceIn(0.01f, 1.0f)
                            brightnessBoostAlphaState = if (clamped > 1.0f) ((clamped - 1.0f) * 0.20f).coerceIn(0f, 0.20f) else 0f
                            val nowMs = SystemClock.uptimeMillis()
                            val delta = abs(winBright - lastAppliedScreenBrightness)
                            val shouldApplyWindow = lastAppliedScreenBrightness < 0f ||
                                delta >= 0.04f ||
                                (delta >= 0.015f && nowMs - lastBrightnessLayoutMs >= 33L)
                            if (shouldApplyWindow) {
                                lastAppliedScreenBrightness = winBright
                                lastBrightnessLayoutMs = nowMs
                                val params = window.attributes
                                params.screenBrightness = winBright
                                window.attributes = params
                            }
                            if (AppSettings.rememberBrightness.value) {
                                pendingBrightPrefValue = clamped
                                scheduleGesturePrefsFlush()
                            }
                        },
                        onVolumeChange = { volPct -> applyVolumeAndBoost(volPct) },
                        onCaptureScreenshot = { captureLosslessScreenshot() },
                        onDownloadStream = { triggerCurrentStreamDownload() },
                        onRetryPlayback = { rebuildAndPrepareAtCurrentPos() },
                        onSwitchToSoftwareAndRetry = { switchDecoderPriorityAndRebuild("SW_PREFER") },
                        autoCropActive = autoCropActiveState,
                        onAutoCropClick = { toggleAutoCrop() },
                        isBuiltInTorrentPlayback = isBuiltInTorrentPlayback,
                        onOpenTorrentSettings = {
                            com.cmstudio.player.diagnostics.MpvxTelemetry.logEvent("torrent_settings_open")
                            showTorrentSettingsSheet = true
                        },
                        onRunCustomButton = { btn ->
                            if (activeEngineMode == PlaybackEngineMode.MPV) {
                                MpvEngineController.executeCustomButtonCommand(btn.title, btn.commandText)
                            } else {
                                Toast.makeText(this@ModernPlayerActivity, "${btn.title}: MPV command active in libmpv mode", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onControlsVisibilityChanged = { visible ->
                            playerControlsVisibleState = visible
                        },
                        onPipClick = { enterPiPMode() },
                        onBackClick = {
                            if (AppSettings.videoMiniPlayerEnabled.value &&
                                !AppSettings.pipOnHomeGestureOnly.value &&
                                isPlayingState && !isInPipState
                            ) {
                                enterPiPMode()
                            } else if (AppSettings.backgroundPlayback.value && isPlayingState) {
                                persistCurrentPlayback()
                                activeVideoPlayerForService()?.let { svcPlayer ->
                                    MediaPlaybackService.attachVideoPlayer(this@ModernPlayerActivity, svcPlayer)
                                }
                                moveTaskToBack(true)
                            } else {
                                persistCurrentPlayback()
                                MediaPlaybackService.detachVideoPlayer(this@ModernPlayerActivity, activeVideoPlayerForService())
                                finish()
                            }
                        }
                    )

                    val prefetchBucket = if (isBuiltInTorrentPlayback && durationMsState > 0L && currentPositionMsState > 0L) {
                        currentPositionMsState / 5000L
                    } else {
                        -1L
                    }
                    LaunchedEffect(currentUriState, prefetchBucket) {
                        if (isBuiltInTorrentPlayback && durationMsState > 0L && currentPositionMsState > 0L) {
                            val frac = (currentPositionMsState.toFloat() / durationMsState.toFloat()).coerceIn(0f, 1f)
                            if (frac >= 0.85f) {
                                MpvxTorrentEngine.prefetchNextEpisodeIfReady(frac)
                            }
                        }
                    }
                    // Top-right P2P/Buffering corner overlay removed to keep player clean and normal.
                    if (!isInPipState && showTorrentSettingsSheet && isBuiltInTorrentPlayback) {
                        TorrentQuickSettingsSheet(
                            streamingTelemetry = torrentStatus as? BuiltInTorrentStatus.Streaming,
                            onDismissRequest = { showTorrentSettingsSheet = false }
                        )
                    }
                    if (!isInPipState && (isResolvingTorrentState || pendingTorrentErrorState != null || pendingTorrentCatalogState != null)) {
                        InPlayerTorrentOverlay(
                            title = pendingTorrentTitleState.ifBlank { videoTitleState },
                            isResolving = isResolvingTorrentState,
                            errorMessage = pendingTorrentErrorState,
                            catalog = pendingTorrentCatalogState,
                            torrentStatus = torrentStatus,
                            onSelectFile = { catalog, file -> launchCatalogFileInPlayer(catalog, file) },
                            onRetry = {
                                val src = pendingTorrentSourceState
                                if (!src.isNullOrBlank()) {
                                    startBuiltInTorrentInPlayer(
                                        rawSource = src,
                                        preselectedIndex = pendingTorrentFileIndexState,
                                        preparationId = null,
                                        explicitTitle = pendingTorrentTitleState
                                    )
                                }
                            },
                            onClose = {
                                torrentPrepJob?.cancel()
                                MpvxTorrentEngine.stopActiveStream()
                                finish()
                            }
                        )
                    }
                    if (!isInPipState && showMeteredTorrentPrompt) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MeteredDataWarningBanner(
                                title = pendingTorrentTitleState.ifBlank { videoTitleState },
                                onStreamAnyway = {
                                    val src = pendingTorrentSourceState
                                    showMeteredTorrentPrompt = false
                                    if (!src.isNullOrBlank()) {
                                        meteredApprovedForSource = src
                                        startBuiltInTorrentInPlayer(
                                            rawSource = src,
                                            preselectedIndex = pendingTorrentFileIndexState,
                                            preparationId = pendingTorrentPrepIdState,
                                            explicitTitle = pendingTorrentTitleState
                                        )
                                    }
                                },
                                onCancel = {
                                    showMeteredTorrentPrompt = false
                                    pendingTorrentErrorState = null
                                    isResolvingTorrentState = false
                                    if (currentUriState == null) {
                                        torrentPrepJob?.cancel()
                                        MpvxTorrentEngine.stopActiveStream()
                                        finish()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun extractMediaDimensionsAndOrientation(ctx: Context, uri: Uri) {
        val appCtx = ctx.applicationContext
        val gen = mediaPrepGeneration
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "rtsp" || scheme == "rtmp") {
                    return@runCatching
                }
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(appCtx, uri)
                    val rotStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    val widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    val rot = rotStr?.toIntOrNull() ?: 0
                    val rawW = widthStr?.toIntOrNull() ?: 0
                    val rawH = heightStr?.toIntOrNull() ?: 0
                    if (rawW > 0 && rawH > 0) {
                        val (dispW, dispH) = PlayerControlCatalog.resolveDisplayDimensions(rawW, rawH, rot)
                        withContext(Dispatchers.Main) {
                            if (isDestroyed || mediaPrepGeneration != gen || currentUriState != uri) return@withContext
                            lastKnownVideoRotation = rot
                            if (!hasResolvedVideoSize || (videoWidthPx == 0 && videoHeightPx == 0)) {
                                videoWidthPx = dispW
                                videoHeightPx = dispH
                                naturalVideoAspect = dispW.toFloat() / dispH.toFloat()
                                hasResolvedVideoSize = true
                                resolutionTextState = "${dispW}x${dispH}"
                                applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
                            }
                        }
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }
    }

    private fun parseAndLoadIntent(intent: Intent?, rebuildPlayer: Boolean) {
        if (intent == null) return
        flushPendingGesturePrefs()
        val extractedUri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                streamUri ?: com.cmstudio.player.ui.extractSharedDeepLinkToken(
                    intent.getStringExtra(Intent.EXTRA_TEXT)
                )?.let { token -> runCatching { Uri.parse(token) }.getOrNull() }
            }
            else -> {
                intent.data ?: intent.getStringExtra("video_uri")?.let { runCatching { Uri.parse(it) }.getOrNull() }
            }
        }

        if (extractedUri == null) {
            if (currentUriState == null) {
                activePlaybackError = "No playable media URI was provided."
            }
            return
        }

        // Guard against external intents targeting private app storage (cookies, prefs, databases, scripts)
        if (!intent.getBooleanExtra("from_home", false) &&
            com.cmstudio.player.ui.isPrivateAppFilePath(extractedUri.toString(), applicationInfo.dataDir)
        ) {
            Toast.makeText(this, "Blocked access to private app file URI", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Route Syncplay invite links cleanly to ModernHomeActivity; resolve torrents directly inside Player.
        val schemeLower = extractedUri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val isSyncplayInvite = schemeLower == "mpvx" && extractedUri.host.equals("syncplay", ignoreCase = true)
        if (isSyncplayInvite) {
            val forward = Intent(this, com.cmstudio.player.ui.ModernHomeActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = extractedUri
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(forward) }
            finish()
            return
        }
        val explicitTorrentSource = intent.getStringExtra(EXTRA_TORRENT_SOURCE)?.trim()?.takeIf { it.isNotEmpty() }
        val isTorrentLink = explicitTorrentSource != null ||
            com.cmstudio.player.ui.servers.TorrentMagnetParser.isTorrentOrMagnet(
                extractedUri.toString(),
                intent.type
            )
        if (isTorrentLink) {
            val rawTorrent = explicitTorrentSource ?: extractedUri.toString()
            val fragmentIdx = MpvxTorrentRangeMath.parseDirectTorrentFileIndex(rawTorrent)
                ?: MpvxTorrentRangeMath.parseDirectTorrentFileIndex(extractedUri.toString())
            val extraIdx = intent.getIntExtra(EXTRA_TORRENT_FILE_INDEX, -1).takeIf { it >= 0 }
            val prepId = intent.getStringExtra(EXTRA_TORRENT_PREPARATION_ID)?.trim()?.takeIf { it.isNotEmpty() }
            val explicitTitle = listOfNotNull(
                intent.getStringExtra("video_title"),
                intent.getStringExtra("title"),
                intent.getStringExtra("name")
            ).firstOrNull { it.isNotBlank() }?.trim()
            val isLocalTorrent = rawTorrent.startsWith("content://", ignoreCase = true) ||
                rawTorrent.startsWith("file://", ignoreCase = true)
            if (AppSettings.torrentEngineMode.value == "BUILTIN" || isLocalTorrent || prepId != null) {
                startBuiltInTorrentInPlayer(
                    rawSource = rawTorrent,
                    preselectedIndex = extraIdx ?: fragmentIdx,
                    preparationId = prepId,
                    explicitTitle = explicitTitle
                )
                return
            } else {
                val forward = Intent(this, com.cmstudio.player.ui.ModernHomeActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = extractedUri
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { startActivity(forward) }
                finish()
                return
            }
        }
        torrentPrepJob?.cancel()
        if (!MpvxTorrentEngine.isBuiltInStreamUrl(extractedUri.toString())) {
            MpvxTorrentEngine.stopActiveStream()
        }
        showMeteredTorrentPrompt = false
        showTorrentSettingsSheet = false
        isResolvingTorrentState = false
        pendingTorrentCatalogState = null
        pendingTorrentErrorState = null
        pendingTorrentSourceState = null
        pendingTorrentFileIndexState = null

        val queueToken = intent.getStringExtra("queue_token")
        val tokenEntries = queueToken?.let { QueueTransferStore.getQueue(it) }
            ?.takeIf { it.first.isNotEmpty() }
        val urisExtra = intent.getStringArrayListExtra("queue_uris")
        val titlesExtra = intent.getStringArrayListExtra("queue_titles")
        val rawExplicitTitle = listOfNotNull(
            intent.getStringExtra("video_title"),
            intent.getStringExtra("title"),
            intent.getStringExtra("name"),
            intent.getStringExtra("filename"),
            intent.getStringExtra(Intent.EXTRA_TITLE),
            intent.getStringExtra(Intent.EXTRA_SUBJECT)
        ).firstOrNull { it.isNotBlank() }?.trim()
        val initialResolvedTitle = StreamTitleResolver.resolveBestTitle(
            explicitTitle = rawExplicitTitle,
            uriString = extractedUri.toString(),
            contentDisposition = null,
            fallback = "Video"
        )
        hasExplicitIntentTitleState = !rawExplicitTitle.isNullOrBlank() &&
            !StreamTitleResolver.isOpaqueStreamToken(rawExplicitTitle)
        if (tokenEntries != null) {
            queueUrisState = tokenEntries.first
            queueTitlesState = tokenEntries.second
            currentQueueIndexState = intent.getIntExtra("queue_index", 0).coerceIn(0, tokenEntries.first.lastIndex)
        } else if (!urisExtra.isNullOrEmpty()) {
            queueUrisState = urisExtra
            queueTitlesState = titlesExtra ?: urisExtra.map { raw ->
                StreamTitleResolver.resolveBestTitle(null, raw, null, fallback = "Video")
            }
            currentQueueIndexState = intent.getIntExtra("queue_index", 0).coerceIn(0, urisExtra.lastIndex)
        } else {
            queueUrisState = listOf(extractedUri.toString())
            queueTitlesState = listOf(initialResolvedTitle)
            currentQueueIndexState = 0
        }

        val isSameUri = currentUriState?.toString() == extractedUri.toString()
        val uriChanged = !isSameUri
        if (!isSameUri) {
            lastResolvedIsLandscape = null
        }
        probedMimeTypeState = null
        currentUriState = extractedUri
        extractMediaDimensionsAndOrientation(this, extractedUri)
        videoTitleState = initialResolvedTitle
        PlaybackDiagnosticsLog.info(
            engine = "PLAYER",
            category = "OPEN",
            message = "Opening '${videoTitleState}' (${extractedUri.scheme ?: "file"})"
        )
        val rawScheme = extractedUri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val parsedHeaders = linkedMapOf<String, String>()
        intent.getStringExtra("http_headers_json")?.takeIf { it.isNotBlank() }?.let { rawJson ->
            runCatching {
                val obj = org.json.JSONObject(rawJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) parsedHeaders[k] = v
                }
            }
        }
        intent.extras?.let { extras ->
            parsedHeaders.putAll(LaunchHeaders.read(extras, "headers"))
        }
        val extraUa = intent.getStringExtra("http_user_agent")?.trim().orEmpty()
        val extraAuth = intent.getStringExtra("http_authorization")?.trim().orEmpty()
        val extraReferer = intent.getStringExtra("http_referer")?.trim().orEmpty()
        if (extraUa.isNotEmpty()) parsedHeaders["User-Agent"] = extraUa
        if (extraAuth.isNotEmpty()) parsedHeaders["Authorization"] = extraAuth
        if (extraReferer.isNotEmpty()) parsedHeaders["Referer"] = extraReferer
        intentHttpHeadersState = parsedHeaders
        sourceStreamUrlState = intent.getStringExtra("source_stream_url")?.trim()?.takeIf { it.isNotEmpty() }
            ?: extractedUri.toString()
        val fHint = intent.getStringExtra("folder_id")
            ?: intent.getStringExtra("folder_path")
            ?: intent.getStringExtra("folder_name")
        val matchedFolderProfile = AppSettings.resolveFolderProfileForMedia(extractedUri.toString(), fHint)
        folderProfileState = matchedFolderProfile
        if (matchedFolderProfile != null && matchedFolderProfile.speed > 0f && !isSameUri) {
            currentSpeedState = matchedFolderProfile.speed
        }
        val artExtra = intent.getStringExtra("stream_artwork_url")?.trim()?.takeIf { it.isNotEmpty() }
        streamArtworkUrlState = artExtra
        if (artExtra != null) {
            com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(applicationContext, extractedUri.toString(), artExtra)
        }
        if (parsedHeaders.isNotEmpty()) {
            com.cmstudio.player.ui.network.NetworkPlaybackHeaders.registerForUrl(extractedUri.toString(), parsedHeaders)
        }
        activePlaybackError = null
        activePlaybackErrorDetails = null
        abLoopActiveState = false
        abLoopStartMsState = -1L
        abLoopEndMsState = -1L
        autoCropActiveState = false
        MpvEngineController.setVideoCrop("")

        zoomScaleState = if (AppSettings.rememberPinchZoom.value) AppSettings.savedPinchZoomScale.value.coerceIn(0.5f, 4.0f) else 1.0f
        panOffsetXState = 0f
        panOffsetYState = 0f
        droppedFramesTotalState = 0
        hasResolvedVideoSize = false
        videoWidthPx = 0
        videoHeightPx = 0
        appliedSubtitleOverrideForUri = null
        appliedAudioOverrideForUri = null
        activePrimaryCueTextState = ""
        translatedCueTextState = ""
        lastKnownVideoRotation = 0
        naturalVideoAspect = 16f / 9f

        val explicitPos = intent.getLongExtra("start_position_ms", -1L)
        pendingResumePositionMs = explicitPos.coerceAtLeast(0L)

        // Snapshot extras and resolve launch/saved/sidecar subtitles on IO to avoid Main-thread ContentResolver/file I/O
        val intentExtrasCopy = intent.extras?.let { Bundle(it) }
        addedSubtitles = emptyList()

        val intentExtraAudios = mutableListOf<Uri>()
        intent.getStringExtra("extra_audio_uri")?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            runCatching { Uri.parse(raw) }.getOrNull()?.let { intentExtraAudios += it }
        }
        intent.getStringArrayListExtra("extra_audio_uris")?.forEach { raw ->
            runCatching { Uri.parse(raw.trim()) }.getOrNull()?.let { u ->
                if (u !in intentExtraAudios) intentExtraAudios += u
            }
        }
        addedExternalAudioUris = intentExtraAudios
        resolvingYtdlpForUri = null
        nativeFallbackAttemptedForUri = null
        frameProcessingRetryCount = 0
        appliedAudioOverrideForUri = null
        appliedSubtitleOverrideForUri = null

        perVideoEngineOverride = AppSettings.getVideoEngineOverride(extractedUri.toString())
        loadedMpvInitial = false
        val nextMode = resolveEffectiveEngineForCurrentMedia()
        if (!rebuildPlayer) {
            activeEngineMode = nextMode
        }

        intentIoJob?.cancel()
        val prepGen = ++mediaPrepGeneration
        val needsRemoteResolution = rawScheme in setOf("smb", "ftp", "sftp")
        resolvingIntentMedia = needsRemoteResolution
        val appCtx = applicationContext
        data class IntentPrep(
            val effectiveUri: Uri,
            val titleFromUri: String,
            val probedMime: String?,
            val launchSubs: List<MediaItem.SubtitleConfiguration>,
            val sidecarSubs: List<MediaItem.SubtitleConfiguration>,
            val savedResume: Long?,
            val probedArtwork: String?
        )
        intentIoJob = lifecycleScope.launch {
            val prep = withContext(Dispatchers.IO) {
                val rawStr = extractedUri.toString()
                var effectiveUri: Uri = extractedUri
                if (needsRemoteResolution) {
                    val shares = AppSettings.networkShares.value
                    val matched = shares.firstOrNull { rawStr.startsWith(it.baseUrl, ignoreCase = true) }
                        ?: shares.firstOrNull {
                            it.protocol.equals(rawScheme, ignoreCase = true) &&
                                !extractedUri.host.isNullOrBlank() &&
                                it.baseUrl.contains(extractedUri.host!!, ignoreCase = true)
                        }
                    val shareCfg = matched ?: com.cmstudio.player.ui.model.NetworkShareConfig(
                        id = "intent_${rawScheme}",
                        name = extractedUri.host ?: "Remote",
                        protocol = rawScheme.uppercase(Locale.ROOT),
                        baseUrl = rawStr
                    )
                    val pwd = matched?.let { AppSettings.getNetworkSharePassword(it.id) }.orEmpty()
                    val resolved = runCatching {
                        NetworkBrowserClient.resolvePlaybackUrl(shareCfg, rawStr, pwd)
                    }.getOrDefault(rawStr)
                    if (resolved != rawStr) {
                        runCatching { Uri.parse(resolved) }.getOrNull()?.let { effectiveUri = it }
                    }
                }
                val probe = if (rawScheme == "http" || rawScheme == "https") {
                    StreamProbeClient.probeHttpStream(effectiveUri.toString(), parsedHeaders)
                } else {
                    null
                }
                val probedArtwork = probe?.icyLogo?.takeIf { it.isNotBlank() }
                if (probedArtwork != null) {
                    com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(appCtx, effectiveUri.toString(), probedArtwork)
                    com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(appCtx, extractedUri.toString(), probedArtwork)
                }
                val titleFromUri = StreamTitleResolver.resolveBestTitle(
                    explicitTitle = rawExplicitTitle?.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
                    uriString = probe?.resolvedUrl ?: effectiveUri.toString(),
                    contentDisposition = probe?.suggestedFilename,
                    fallback = resolveTitleFromUri(effectiveUri, rawExplicitTitle),
                    icyName = probe?.icyName
                )
                val intentSubs = parseLaunchSubtitles(intentExtrasCopy, appCtx)
                val savedSubConfig = restoreSavedExternalSubtitleConfigFor(extractedUri, appCtx)
                val launchSubs = if (savedSubConfig != null && intentSubs.none { it.uri == savedSubConfig.uri }) {
                    intentSubs + savedSubConfig
                } else {
                    intentSubs
                }
                val sidecarSubs = discoverSidecarSubtitles(effectiveUri)
                val savedResume = if (explicitPos < 0L && AppSettings.rememberPosition.value) {
                    PlaybackHistoryBridge.savedPositionForAsync(appCtx, effectiveUri)
                } else {
                    null
                }
                IntentPrep(
                    effectiveUri = effectiveUri,
                    titleFromUri = titleFromUri,
                    probedMime = probe?.inferredMimeType,
                    launchSubs = launchSubs,
                    sidecarSubs = sidecarSubs,
                    savedResume = savedResume,
                    probedArtwork = probedArtwork
                )
            }
            if (!isActive || prepGen != mediaPrepGeneration) return@launch
            val effectiveUri = prep.effectiveUri
            val titleFromUri = prep.titleFromUri
            val probedMime = prep.probedMime
            val launchSubs = prep.launchSubs
            val sidecarSubs = prep.sidecarSubs
            val savedResume = prep.savedResume
            val probedArtwork = prep.probedArtwork
            resolvingIntentMedia = false
            if (probedArtwork != null) {
                streamArtworkUrlState = probedArtwork
            }
            if (probedMime != null) {
                probedMimeTypeState = probedMime
            }
            currentUriState = effectiveUri
            videoTitleState = titleFromUri
            if (queueUrisState.size == 1 && tokenEntries == null && urisExtra.isNullOrEmpty()) {
                queueTitlesState = listOf(titleFromUri)
            }
            addedSubtitles = (launchSubs + addedSubtitles + sidecarSubs).distinctBy { it.uri }
            if (savedResume != null) {
                pendingResumePositionMs = savedResume
            }
            val effectiveMode = resolveEffectiveEngineForCurrentMedia()
            val needsReloadMedia = effectiveUri != extractedUri || needsRemoteResolution ||
                sidecarSubs.isNotEmpty() || launchSubs.isNotEmpty()
            if (rebuildPlayer || effectiveMode != activeEngineMode) {
                if (effectiveMode != activeEngineMode) {
                    switchEngineInternal(effectiveMode, pendingResumePositionMs.coerceAtLeast(0L), autoPlay = true)
                } else if (activeEngineMode == PlaybackEngineMode.MPV) {
                    loadedMpvInitial = true
                    loadCurrentMediaIntoMpv(appCtx, pendingResumePositionMs.coerceAtLeast(0L), autoPlay = true)
                } else {
                    val pv = playerView
                    val activeExo = exoPlayer
                    if (activeExo != null) {
                        prepareCurrentMediaOnPlayer(activeExo, pendingResumePositionMs)
                    } else if (pv != null) {
                        createAndPreparePlayer(appCtx, pv)
                    }
                }
            } else if (needsReloadMedia) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    loadedMpvInitial = true
                    loadCurrentMediaIntoMpv(appCtx, pendingResumePositionMs.coerceAtLeast(0L), autoPlay = true)
                } else {
                    exoPlayer?.let { p ->
                        prepareCurrentMediaOnPlayer(p, pendingResumePositionMs)
                    }
                }
            } else if (savedResume != null && savedResume > 0L) {
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    // A different URI always needs a fresh loadfile: the engine may
                    // still hold the previous video (background/PiP handoff).
                    if (uriChanged || !MpvEngineController.snapshot.value.isFileLoaded) {
                        loadedMpvInitial = true
                        loadCurrentMediaIntoMpv(appCtx, savedResume, autoPlay = true)
                    } else {
                        MpvEngineController.seekTo(savedResume)
                    }
                } else {
                    exoPlayer?.let { p ->
                        if (uriChanged || p.playbackState == Player.STATE_IDLE) {
                            prepareCurrentMediaOnPlayer(p, savedResume)
                        } else {
                            p.seekTo(savedResume)
                        }
                    }
                }
                pendingResumePositionMs = -1L
            } else if (probedMime != null && activeEngineMode == PlaybackEngineMode.NATIVE) {
                exoPlayer?.let { p ->
                    val alreadyInferred = PlaybackEngineResolver.inferStreamingMimeType(effectiveUri.toString())
                    val shouldReloadWithProbe = p.playbackState == Player.STATE_IDLE ||
                        (probedMime != alreadyInferred && !hasResolvedVideoSize && !p.isPlaying && currentPositionMsState <= 0L)
                    if (shouldReloadWithProbe) {
                        prepareCurrentMediaOnPlayer(p, pendingResumePositionMs)
                    }
                }
            } else if (activeEngineMode == PlaybackEngineMode.MPV &&
                !loadedMpvInitial &&
                (uriChanged || !MpvEngineController.snapshot.value.isFileLoaded)
            ) {
                loadedMpvInitial = true
                loadCurrentMediaIntoMpv(appCtx, pendingResumePositionMs.coerceAtLeast(0L), autoPlay = true)
            }
        }
    }

    private fun startBuiltInTorrentInPlayer(
        rawSource: String,
        preselectedIndex: Int?,
        preparationId: String?,
        explicitTitle: String?
    ) {
        val cleanSource = MpvxTorrentRangeMath.stripTorrentFileIndexFragment(
            com.cmstudio.player.ui.servers.TorrentMagnetParser.normalizeSource(rawSource) ?: rawSource.trim()
        )
        if (cleanSource.isEmpty()) {
            pendingTorrentErrorState = "Invalid torrent link or file."
            return
        }
        TorrentPrefs.init(applicationContext)
        val parsed = com.cmstudio.player.ui.servers.TorrentMagnetParser.parse(cleanSource)
        val initialTitle = explicitTitle?.takeIf { it.isNotBlank() }
            ?: parsed.displayName?.takeIf { it.isNotBlank() }
            ?: "Preparing Torrent Stream"
        pendingTorrentSourceState = cleanSource
        pendingTorrentFileIndexState = preselectedIndex ?: parsed.fileIndex
        pendingTorrentPrepIdState = preparationId
        pendingTorrentTitleState = initialTitle
        if (TorrentPrefs.wifiOnlyWarning.value &&
            TorrentPrefs.isMeteredNetwork(this) &&
            meteredApprovedForSource != cleanSource
        ) {
            pendingTorrentErrorState = null
            isResolvingTorrentState = false
            showMeteredTorrentPrompt = true
            return
        }
        showMeteredTorrentPrompt = false
        intentIoJob?.cancel()
        mpvLoadJob?.cancel()
        torrentPrepJob?.cancel()
        runCatching { exoPlayer?.pause() }
        runCatching { MpvEngineController.pause() }

        videoTitleState = initialTitle
        pendingTorrentCatalogState = null
        pendingTorrentErrorState = null
        activePlaybackError = null
        activePlaybackErrorDetails = null
        isResolvingTorrentState = true
        resolvingIntentMedia = true
        currentUriState = null

        val appCtx = applicationContext
        val effectiveIdx = pendingTorrentFileIndexState
        torrentPrepJob = lifecycleScope.launch {
            try {
                if (!preparationId.isNullOrBlank() && effectiveIdx != null) {
                    val fastUrl = runCatching { MpvxTorrentEngine.startStream(preparationId, effectiveIdx) }.getOrNull()
                    if (fastUrl != null) {
                        loadResolvedTorrentStreamIntoPlayer(fastUrl, initialTitle)
                        return@launch
                    }
                }
                val catalog = MpvxTorrentEngine.prepareTorrent(appCtx, cleanSource)
                if (!isActive) return@launch
                AppSettings.recordResolvedTorrentGroup(
                    canonicalSourceUri = catalog.source,
                    infoHash = catalog.infoHash,
                    rawTitle = catalog.title,
                    files = catalog.files
                )
                val target = effectiveIdx?.let { idx -> catalog.files.firstOrNull { it.index == idx } }
                    ?: catalog.files.singleOrNull()
                if (target != null) {
                    pendingTorrentTitleState = target.name
                    videoTitleState = target.name
                    val streamUrl = MpvxTorrentEngine.startStream(catalog.preparationId, target.index)
                    if (!isActive) return@launch
                    loadResolvedTorrentStreamIntoPlayer(streamUrl, target.name)
                } else {
                    pendingTorrentTitleState = catalog.title.ifBlank { initialTitle }
                    pendingTorrentCatalogState = catalog
                    isResolvingTorrentState = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isActive) return@launch
                isResolvingTorrentState = false
                pendingTorrentErrorState = t.message?.takeIf { it.isNotBlank() } ?: "Unable to open torrent stream."
            }
        }
    }

    private fun launchCatalogFileInPlayer(catalog: BuiltInTorrentCatalog, file: BuiltInTorrentFile) {
        torrentPrepJob?.cancel()
        pendingTorrentCatalogState = null
        pendingTorrentErrorState = null
        pendingTorrentFileIndexState = file.index
        pendingTorrentTitleState = file.name
        videoTitleState = file.name
        isResolvingTorrentState = true
        resolvingIntentMedia = true
        torrentPrepJob = lifecycleScope.launch {
            try {
                val streamUrl = MpvxTorrentEngine.startStream(catalog.preparationId, file.index)
                if (!isActive) return@launch
                loadResolvedTorrentStreamIntoPlayer(streamUrl, file.name)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!isActive) return@launch
                isResolvingTorrentState = false
                pendingTorrentErrorState = t.message?.takeIf { it.isNotBlank() } ?: "Failed to start torrent playback."
            }
        }
    }

    private fun loadResolvedTorrentStreamIntoPlayer(streamUrl: String, fileTitle: String) {
        val uri = runCatching { Uri.parse(streamUrl) }.getOrNull() ?: run {
            isResolvingTorrentState = false
            pendingTorrentErrorState = "Invalid local torrent stream URL."
            return
        }
        val appCtx = applicationContext
        currentUriState = uri
        sourceStreamUrlState = streamUrl
        videoTitleState = fileTitle.ifBlank { "Torrent Video" }
        queueUrisState = listOf(streamUrl)
        queueTitlesState = listOf(videoTitleState)
        currentQueueIndexState = 0
        probedMimeTypeState = MpvxTorrentRangeMath.inferMimeType(fileTitle)
        intentHttpHeadersState = emptyMap()
        hasResolvedVideoSize = false
        videoWidthPx = 0
        videoHeightPx = 0
        pendingResumePositionMs = 0L
        activePlaybackError = null
        activePlaybackErrorDetails = null
        resolvingIntentMedia = false
        isResolvingTorrentState = false
        pendingTorrentCatalogState = null
        pendingTorrentErrorState = null
        loadedMpvInitial = false

        val effectiveMode = resolveEffectiveEngineForCurrentMedia()
        if (effectiveMode != activeEngineMode) {
            switchEngineInternal(effectiveMode, 0L, autoPlay = true)
        } else if (activeEngineMode == PlaybackEngineMode.MPV) {
            loadedMpvInitial = true
            loadCurrentMediaIntoMpv(appCtx, 0L, autoPlay = true)
        } else {
            val pv = playerView
            if (pv != null) {
                // Rebuild ExoPlayer with torrent-safe extended socket timeout so large pieces never abort early.
                createAndPreparePlayer(appCtx, pv)
            }
        }
    }

    private fun resolveEffectiveEngineForCurrentMedia(): PlaybackEngineMode {
        val uriStr = currentUriState?.toString()
        val globalMode = PlaybackEngineMode.fromId(AppSettings.defaultEngine.value)
        return PlaybackEngineResolver.resolveEffectiveEngine(
            configuredGlobal = globalMode,
            perVideoOverride = perVideoEngineOverride,
            uriString = uriStr,
            title = videoTitleState,
            autoRouteDolbyVision = AppSettings.autoRoutingDolbyVision.value,
            autoRouteStreams = AppSettings.autoRoutingHlsDash.value,
            detectedHdrLabel = hdrFormatTextState
        )
    }

    private fun activeVideoPlayerForService(): Player? {
        return if (activeEngineMode == PlaybackEngineMode.MPV) mpvMedia3Adapter else exoPlayer
    }

    private fun computeEffectiveSurfaceType(videoSurfaceType: String = AppSettings.videoSurfaceType.value): String {
        return when {
            activeEngineMode == PlaybackEngineMode.MPV -> "MPV_SURFACE"
            isMirroredState || isFlippedVerticalState -> "TEXTURE_VIEW"
            else -> videoSurfaceType
        }
    }

    private fun switchEngineLive(requested: PlaybackEngineMode) {
        val uriStr = currentUriState?.toString()
        if (requested == PlaybackEngineMode.AUTO) {
            perVideoEngineOverride = null
            if (!uriStr.isNullOrBlank()) AppSettings.setVideoEngineOverride(uriStr, null)
            AppSettings.setDefaultEngine("AUTO")
        } else {
            perVideoEngineOverride = requested
            if (!uriStr.isNullOrBlank()) AppSettings.setVideoEngineOverride(uriStr, requested)
            AppSettings.setDefaultEngine(requested.id)
        }
        val effective = resolveEffectiveEngineForCurrentMedia()
        if (effective == activeEngineMode && activePlaybackError == null) {
            Toast.makeText(this, "Engine preference updated (${requested.shortLabel})", Toast.LENGTH_SHORT).show()
            return
        }
        val curPos = currentPositionMsState.coerceAtLeast(0L)
        val wasPlaying = isPlayingState
        switchEngineInternal(effective, curPos, wasPlaying)
    }

    private fun switchEngineInternal(targetMode: PlaybackEngineMode, resumePosMs: Long, autoPlay: Boolean) {
        flushPendingGesturePrefs()
        PlaybackDiagnosticsLog.info(
            engine = targetMode.name,
            category = "ENGINE",
            message = "Switching playback engine to ${targetMode.shortLabel} at ${resumePosMs}ms"
        )
        isSwitchingEngineState = true
        pendingAutoPlayOnSwitch = autoPlay
        activePlaybackError = null
        activePlaybackErrorDetails = null
        isNativeBufferingState = false
        resolvingYtdlpForUri = null
        activeDecoderNameState = ""
        codecNameState = if (targetMode == PlaybackEngineMode.MPV) "MPV" else "ExoPlayer"
        isHwDecoderState = AppSettings.decoderPriority.value != "SW_PREFER"
        hasResolvedVideoSize = false
        videoWidthPx = 0
        videoHeightPx = 0
        appliedSubtitleOverrideForUri = null
        appliedAudioOverrideForUri = null
        audioTrackOptionsState = emptyList()
        subtitleTrackOptionsState = emptyList()
        activePrimaryCueTextState = ""
        translatedCueTextState = ""

        val resumePos = resumePosMs.coerceAtLeast(0L)
        pendingResumePositionMs = resumePos
        currentPositionMsState = resumePos
        playerProgressState.update(resumePos, durationMsState, bufferedPositionMsState)
        Toast.makeText(this, "Switching to ${targetMode.shortLabel}...", Toast.LENGTH_SHORT).show()

        // Completely release and detach previous player/surface to eliminate duplicate screens/surfaces
        mpvLoadJob?.cancel()
        if (targetMode == PlaybackEngineMode.MPV) {
            MediaPlaybackService.detachVideoPlayer(this, exoPlayer)
            playerView?.player = null
            releaseEffectsAndPlayer()
            playerView = null
            loadedMpvInitial = false
            activeEngineMode = PlaybackEngineMode.MPV

            val appCtx = applicationContext
            mpvLoadJob = lifecycleScope.launch {
                val ok = MpvEngineController.ensureInitializedAsync(appCtx, AppSettings.currentEngineRenderConfig())
                if (!isActive || activeEngineMode != PlaybackEngineMode.MPV) return@launch
                if (!ok) {
                    isSwitchingEngineState = false
                    Toast.makeText(this@ModernPlayerActivity, "MPV backend unavailable; using Native ExoPlayer", Toast.LENGTH_SHORT).show()
                    activeEngineMode = PlaybackEngineMode.NATIVE
                }
                val effSurfaceType = computeEffectiveSurfaceType()
                hideSystemUI()
                surfaceContainer?.let { container ->
                    attachActivePlaybackSurface(container, effSurfaceType)
                }
            }
        } else {
            MediaPlaybackService.detachVideoPlayer(this, mpvMedia3Adapter)
            MpvEngineController.pause()
            MpvEngineController.detachSurface()
            MpvEngineController.enqueueEngineCommand { MpvEngineController.releaseEngine() }
            mpvSurfaceView = null
            loadedMpvInitial = false
            activeEngineMode = PlaybackEngineMode.NATIVE
            val effSurfaceType = computeEffectiveSurfaceType()
            hideSystemUI()
            surfaceContainer?.let { container ->
                attachActivePlaybackSurface(container, effSurfaceType)
            }
        }
    }

    private fun attachActivePlaybackSurface(container: FrameLayout, surfaceType: String) {
        if (lastAttachedEngineMode == activeEngineMode &&
            lastAttachedSurfaceType == surfaceType &&
            container.childCount > 0
        ) {
            return
        }

        container.setBackgroundColor(Color.BLACK)
        container.clipChildren = true
        container.clipToPadding = true
        container.removeAllViews()

        if (lastAttachedEngineMode == PlaybackEngineMode.MPV && activeEngineMode != PlaybackEngineMode.MPV) {
            MpvEngineController.detachSurface()
            MpvEngineController.enqueueEngineCommand { MpvEngineController.releaseEngine() }
            mpvSurfaceView = null
            loadedMpvInitial = false
        } else if (lastAttachedEngineMode == PlaybackEngineMode.NATIVE && activeEngineMode != PlaybackEngineMode.NATIVE) {
            playerView?.player = null
            releaseEffectsAndPlayer()
            playerView = null
        }

        lastAttachedEngineMode = activeEngineMode
        lastAttachedSurfaceType = surfaceType

        if (activeEngineMode == PlaybackEngineMode.MPV) {
            playerView?.player = null
            playerView = null
            val sv = MpvEngineController.createSurfaceView(container.context) {
                if (!loadedMpvInitial && !resolvingIntentMedia) {
                    loadedMpvInitial = true
                    loadCurrentMediaIntoMpv(
                        ctx = container.context,
                        resumePosMs = pendingResumePositionMs.coerceAtLeast(0L),
                        autoPlay = pendingAutoPlayOnSwitch
                    )
                }
                applyAspectAndSurfaceZoom()
            }
            sv.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                    if (mpvSurfaceView === sv && activeEngineMode == PlaybackEngineMode.MPV) {
                        applyAspectAndSurfaceZoom()
                    }
                }
            }
            mpvSurfaceView = sv
            container.addView(
                sv,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            // Kick off the media load immediately instead of waiting solely for the
            // SurfaceHolder callback. MpvEngineController.loadMedia() safely defers the
            // native `loadfile` until the surface is attached, so this guarantees playback
            // even when the surface arrives late (slow layout, engine switch, rotation).

            if (!loadedMpvInitial && !resolvingIntentMedia) {
                loadedMpvInitial = true
                loadCurrentMediaIntoMpv(
                    ctx = container.context,
                    resumePosMs = pendingResumePositionMs.coerceAtLeast(0L),
                    autoPlay = pendingAutoPlayOnSwitch
                )
            }
            sv.post {
                if (mpvSurfaceView === sv && activeEngineMode == PlaybackEngineMode.MPV) {
                    applyAspectAndSurfaceZoom()
                }
            }
        } else {
            MpvEngineController.detachSurface()
            mpvSurfaceView = null
            loadedMpvInitial = false

            val layoutId = if (surfaceType == "TEXTURE_VIEW") {
                R.layout.activity_player_textureview
            } else {
                R.layout.activity_player_surfaceview
            }
            val pv = LayoutInflater.from(container.context).inflate(layoutId, container, false) as PlayerView
            pv.useController = false
            pv.setBackgroundColor(Color.TRANSPARENT)
            pv.setShutterBackgroundColor(Color.TRANSPARENT)
            pv.clipChildren = true
            pv.clipToPadding = false
            pv.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)?.apply {
                clipChildren = false
                clipToPadding = false
                clipToOutline = false
                setBackgroundColor(Color.TRANSPARENT)
                addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                    if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                        if (playerView === pv && activeEngineMode == PlaybackEngineMode.NATIVE) {
                            applyAspectAndSurfaceZoom()
                        }
                    }
                }
            }
            val oldPv = playerView
            val existingExo = exoPlayer
            playerView = pv
            applySubtitleStyling(pv.subtitleView)

            container.addView(
                pv,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            applyAspectAndSurfaceZoom()

            if (existingExo != null) {
                // Switching SURFACE_VIEW <-> TEXTURE_VIEW (e.g. Mirror / Vertical Flip):
                // rebind the live ExoPlayer instead of destroying it and resetting playback to 00:00.
                PlayerView.switchTargetView(existingExo, oldPv, pv)
                pv.keepScreenOn = true
                oldPv?.player = null
            } else {
                oldPv?.player = null
                createAndPreparePlayer(
                    container.context,
                    pv,
                    startPosOverride = pendingResumePositionMs.takeIf { it >= 0L },
                    autoPlay = pendingAutoPlayOnSwitch
                )
            }
            pv.post {
                if (playerView === pv && activeEngineMode == PlaybackEngineMode.NATIVE) {
                    applyAspectAndSurfaceZoom()
                }
            }
        }
    }

    private fun loadCurrentMediaIntoMpv(ctx: Context, resumePosMs: Long, autoPlay: Boolean) {
        if (resolvingIntentMedia) return
        loadedMpvInitial = true
        val targetUri = currentUriState ?: return
        activePlaybackError = null
        activePlaybackErrorDetails = null
        appliedSubtitleOverrideForUri = null
        appliedAudioOverrideForUri = null
        audioTrackOptionsState = emptyList()
        activePrimaryCueTextState = ""
        translatedCueTextState = ""
        subtitleTrackOptionsState = emptyList()
        val appCtx = ctx.applicationContext
        val renderCfg = AppSettings.currentEngineRenderConfig()
        val subsSnapshot = buildList {
            val savedSub = currentUriState?.let { AppSettings.getVideoSubtitleOverride(it.toString()) }
            val hasSavedExternal = savedSub != null && !savedSub.disabled && savedSub.uriString.isNotBlank()
            if (AppSettings.subtitlesEnabled.value || hasSavedExternal) {
                addedSubtitles.forEach { add(it.uri) }
                if (hasSavedExternal) {
                    val savedUri = runCatching { Uri.parse(savedSub.uriString) }.getOrNull()
                    val exists = savedUri?.let { u ->
                        u.scheme != "file" || (u.path != null && File(u.path!!).isFile)
                    } == true
                    if (exists && none { it == savedUri }) {
                        add(savedUri)
                    }
                }
            }
        }
        val audioSnapshot = addedExternalAudioUris.toList()
        val initMuted = isSystemOrBoostMuted()
        val initVolPct = if (initMuted) 0 else resolveInitialMpvVolumePct()
        mpvLoadJob?.cancel()
        mpvLoadJob = lifecycleScope.launch {
            val ok = MpvEngineController.ensureInitializedAsync(appCtx, renderCfg)
            if (!isActive || currentUriState != targetUri || activeEngineMode != PlaybackEngineMode.MPV) return@launch
            if (!ok) {
                isSwitchingEngineState = false
                Toast.makeText(this@ModernPlayerActivity, "MPV failed to start; falling back to Native ExoPlayer", Toast.LENGTH_SHORT).show()
                MpvEngineController.detachSurface()
                mpvSurfaceView = null
                loadedMpvInitial = false
                activeEngineMode = PlaybackEngineMode.NATIVE
                surfaceContainer?.let { container ->
                    attachActivePlaybackSurface(container, computeEffectiveSurfaceType())
                }
                return@launch
            }
            MpvEngineController.setOnPlaybackEndedListener {
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    if (sleepTimerUntilEndState) {
                        sleepTimerUntilEndState = false
                        persistCurrentPlayback()
                        return@runOnUiThread
                    }
                    if (AppSettings.playerRepeatMode.value == "OFF" &&
                        AppSettings.autoPlayNext.value &&
                        queueUrisState.size > 1
                    ) {
                        if (AppSettings.playerShuffleMode.value) {
                            val nextIdx = (queueUrisState.indices - currentQueueIndexState).randomOrNull()
                            if (nextIdx != null) {
                                jumpToQueueIndex(nextIdx)
                                return@runOnUiThread
                            }
                        } else if (currentQueueIndexState < queueUrisState.lastIndex) {
                            jumpToQueueIndex(currentQueueIndexState + 1)
                            return@runOnUiThread
                        }
                    }
                    persistCurrentPlayback()
                    if (AppSettings.closeAfterEndOfPlayback.value && AppSettings.playerRepeatMode.value == "OFF") {
                        finish()
                    }
                }
            }
            val activeHeaders = linkedMapOf<String, String>().apply {
                putAll(com.cmstudio.player.ui.network.NetworkPlaybackHeaders.getHeadersForUrl(targetUri.toString()))
                putAll(intentHttpHeadersState)
            }
            val allowAutoPlayNow = autoPlay && (
                isActivityInForeground ||
                    AppSettings.backgroundPlayback.value ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode)
                )
            MpvEngineController.loadMediaAsync(
                context = appCtx,
                uri = targetUri,
                startPositionMs = resumePosMs,
                headers = activeHeaders,
                speed = currentSpeedState,
                pitchCorrection = AppSettings.audioPitchCorrection.value,
                fastSeek = AppSettings.fastSeekKeyframes.value,
                repeatMode = AppSettings.playerRepeatMode.value,
                initialSubUris = subsSnapshot,
                initialAudioUris = audioSnapshot,
                autoPlay = allowAutoPlayNow,
                initialVolumePct = initVolPct,
                initialMuted = initMuted,
                subtitlesEnabled = AppSettings.subtitlesEnabled.value
            )
            if (!isActive || currentUriState != targetUri || activeEngineMode != PlaybackEngineMode.MPV) return@launch
            applySubtitleStyling(null)
            MpvEngineController.setAudioDelayMs(audioDelayAtomic.get())
            MpvEngineController.setSubtitleDelayMs(subtitleDelayAtomic.get())
            MpvEngineController.setSubtitleSpeedMilli(subtitleSpeedAtomic.get())
            val bands = EqualizerPresetsCatalog.bandsForPreset(AppSettings.eqPreset.value, AppSettings.eqCustomBandsDb.value)
            MpvEngineController.applyAudioEffects(
                boostPct = if (isSystemOrBoostMuted()) 0 else AppSettings.audioBoost.value.coerceIn(0, AppSettings.volumeBoostCapPct.value),
                eqBandsDb = bands,
                channelMode = AppSettings.audioChannelMode.value,
                nightCompressor = AppSettings.nightModeCompressor.value,
                normalizeVolume = AppSettings.volumeNormalization.value,
                boostCapPct = AppSettings.volumeBoostCapPct.value
            )
            MpvEngineController.setVideoFilter("contrast", AppSettings.filterContrast.value)
            MpvEngineController.setVideoFilter("brightness", AppSettings.filterBrightness.value)
            MpvEngineController.setVideoFilter("saturation", AppSettings.filterSaturation.value)
            MpvEngineController.setVideoFilter("gamma", AppSettings.filterGamma.value)
            MpvEngineController.setVideoFilter("hue", AppSettings.filterHue.value)
            MpvEngineController.setVideoFilter("sharpen", AppSettings.filterSharpness.value)
            applyAspectAndSurfaceZoom()
            mpvMedia3Adapter?.notifyStateChanged()
        }
    }

    private fun updateSecondarySubAndAbLoop(pos: Long) {
        if (AppSettings.dualSubtitles.value && secondaryCuesState.isNotEmpty()) {
            val adjMs = SubtitleTimingMath.adjustedPositionUs(
                pos * 1000L, subtitleDelayAtomic.get(), subtitleSpeedAtomic.get()
            ) / 1000L
            val activeCue = secondaryCuesState.firstOrNull { adjMs in it.startMs..it.endMs }
            activeSecondarySubTextState = activeCue?.text.orEmpty()
        } else if (activeSecondarySubTextState.isNotEmpty()) {
            activeSecondarySubTextState = ""
        }

        if (abLoopActiveState &&
            abLoopStartMsState >= 0L &&
            abLoopEndMsState > abLoopStartMsState + 200L &&
            pos >= abLoopEndMsState
        ) {
            if (activeEngineMode == PlaybackEngineMode.MPV) {
                MpvEngineController.seekTo(abLoopStartMsState)
            } else {
                exoPlayer?.seekTo(abLoopStartMsState)
            }
        }
    }

    private fun bindAssSubtitleOverlay(subtitleView: SubtitleView?, handler: AssHandler) {
        subtitleView ?: return
        if (boundAssSubtitleView === subtitleView && boundAssHandlerObj === handler) {
            return
        }
        boundAssSubtitleView = subtitleView
        boundAssHandlerObj = handler
        for (i in subtitleView.childCount - 1 downTo 0) {
            if (subtitleView.getChildAt(i) is AssSubtitleView) {
                subtitleView.removeViewAt(i)
            }
        }
        subtitleView.withAssSupport(handler)
    }

    private fun applyExoVideoFilters(player: ExoPlayer? = exoPlayer) {
        val target = player ?: return
        if (target.playbackState == Player.STATE_BUFFERING || target.playbackState == Player.STATE_IDLE) {
            return
        }
        val c = AppSettings.filterContrast.value
        val b = AppSettings.filterBrightness.value
        val s = AppSettings.filterSaturation.value
        val g = AppSettings.filterGamma.value
        val h = AppSettings.filterHue.value
        val sh = AppSettings.filterSharpness.value
        val signature = "$c,$b,$s,$g,$h,$sh"
        if (signature == lastExoEffectSignature) {
            return
        }
        val effects = ExoVideoFilterEffects.build(
            contrast = c,
            brightness = b,
            saturation = s,
            gamma = g,
            hue = h,
            sharpness = sh
        )
        if (effects.isEmpty() && !lastExoHadEffects) {
            lastExoEffectSignature = signature
            return
        }
        lastExoEffectSignature = signature
        lastExoHadEffects = effects.isNotEmpty()
        // HDR / Dolby Vision streams can reject the GL effect pipeline on some
        // devices; fall back to an unfiltered picture instead of breaking playback.

        runCatching {
            target.setVideoEffects(effects)
        }
            .onFailure { error ->
                lastExoHadEffects = false
                lastExoEffectSignature = "0,0,0,0,0,0"
                PlaybackDiagnosticsLog.warn(
                    engine = "EXO",
                    category = "VIDEO_FILTERS",
                    message = "setVideoEffects failed: ${error.message}"
                )
                runCatching { target.setVideoEffects(emptyList()) }
            }
    }

    private fun createAndPreparePlayer(
        ctx: Context,
        pv: PlayerView,
        startPosOverride: Long? = null,
        autoPlay: Boolean = true
    ) {
        val appCtx = ctx.applicationContext
        pv.player = null
        releaseEffectsAndPlayer()
        appliedSubtitleOverrideForUri = null
        appliedAudioOverrideForUri = null
        audioTrackOptionsState = emptyList()
        activePrimaryCueTextState = ""
        translatedCueTextState = ""
        subtitleTrackOptionsState = emptyList()

        val initialMuted = isSystemOrBoostMuted()
        val selector = DefaultTrackSelector(appCtx).apply {
            setParameters(
                buildUponParameters()
                    .setPreferredAudioLanguage(AppSettings.audioLanguage.value.takeUnless { it == "Auto" })
                    .setPreferredTextLanguage(AppSettings.subtitleLanguage.value.takeUnless { it == "Auto" })
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !AppSettings.subtitlesEnabled.value)
                    .setAudioOffloadPreferences(
                        androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(
                                // Disable HW audio offload while muted so Qualcomm DSP cannot emit a brief unmuted startup burst.
                                if (AppSettings.audioOffload.value && !initialMuted) {
                                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                                } else {
                                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                                }
                            )
                            .build()
                    )
            )
        }
        trackSelector = selector

        val assHandler = AssHandler(renderType = AssRenderType.OVERLAY_CANVAS).also { assHandlerRef = it }
        val assParserFactory = AssSubtitleParserFactory(assHandler)
        val parserFactory = EnhancedSubtitleParserFactory(0.0).also { enhancedSubtitleParserFactory = it }
        val combinedSubtitleParserFactory = object : SubtitleParser.Factory {
            override fun supportsFormat(format: Format): Boolean =
                assParserFactory.supportsFormat(format) || parserFactory.supportsFormat(format)

            override fun getCueReplacementBehavior(format: Format): Int =
                if (assParserFactory.supportsFormat(format)) assParserFactory.getCueReplacementBehavior(format)
                else parserFactory.getCueReplacementBehavior(format)

            override fun create(format: Format): SubtitleParser =
                if (assParserFactory.supportsFormat(format)) assParserFactory.create(format)
                else parserFactory.create(format)
        }
        val defaultExtractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS)
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
        val extractorsFactory = WebmVttExtractorsFactory(
            defaultExtractors,
            combinedSubtitleParserFactory
        ).withAssMkvSupport(assParserFactory, assHandler)

        val extMode = when (MpvBackendOptions.normalizeDecoderPriority(AppSettings.decoderPriority.value)) {
            "HW_ONLY" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
            "HW_COPY" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            "SW_PREFER" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }

        @Suppress("WrongConstant")
        val renderersFactory = DelayRenderersFactory(
            appCtx,
            subtitleDelayAtomic,
            subtitleSpeedAtomic,
            audioDelayAtomic,
            audioChannelModeAtomic
        )
            .setExtensionRendererMode(extMode)
            .setMapDV7ToHevc(AppSettings.mapDv7ToHevc.value)
            .withAssSupport(assHandler)

        val activeIntentHeaders = intentHttpHeadersState
        val responsePrepGen = mediaPrepGeneration
        val baseUa = activeIntentHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: AppSettings.ytdlCustomUserAgent.value.takeIf { it.isNotBlank() }
            ?: "MPVX Player/2.0"
        val effectiveNetTimeoutSec = MpvxTorrentRangeMath.calculateSafeNetworkTimeoutSec(
            isBuiltInTorrent = MpvxTorrentEngine.isBuiltInStreamUrl(currentUriState?.toString()),
            userTimeoutSec = AppSettings.networkTimeoutSec.value
        )
        val httpFactory = MpvxOkHttpDataSource.Factory(
            callFactory = MpvxOkHttpDataSource.clientForTimeout(effectiveNetTimeoutSec),
            userAgent = baseUa,
            perUriHeadersProvider = { reqUrl ->
                linkedMapOf<String, String>().apply {
                    AppSettings.ytdlCustomReferer.value.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                    putAll(intentHttpHeadersState)
                    putAll(com.cmstudio.player.ui.network.NetworkPlaybackHeaders.getHeadersForUrl(reqUrl))
                }
            },
            onResponseMetadata = { finalUrl, contentType, contentDisposition ->
                runOnUiThread {
                    if (isDestroyed || mediaPrepGeneration != responsePrepGen) return@runOnUiThread
                    if (probedMimeTypeState == null) {
                        StreamProbeClient.sniffContainerMime(ByteArray(0), contentType, finalUrl)?.let { sniffed ->
                            probedMimeTypeState = sniffed
                            val uriInferred = PlaybackEngineResolver.inferStreamingMimeType(currentUriState?.toString())
                            if (uriInferred == null &&
                                (sniffed == MimeTypes.APPLICATION_M3U8 || sniffed == MimeTypes.APPLICATION_MPD) &&
                                activeEngineMode == PlaybackEngineMode.NATIVE &&
                                !hasResolvedVideoSize &&
                                currentPositionMsState <= 0L
                            ) {
                                exoPlayer?.let { p ->
                                    if (!p.isPlaying) {
                                        prepareCurrentMediaOnPlayer(p, pendingResumePositionMs)
                                    }
                                }
                            }
                        }
                    }
                    if (!hasExplicitIntentTitleState && StreamTitleResolver.isOpaqueStreamToken(videoTitleState)) {
                        val better = StreamTitleResolver.resolveBestTitle(
                            explicitTitle = null,
                            uriString = finalUrl,
                            contentDisposition = contentDisposition,
                            fallback = videoTitleState
                        )
                        if (better.isNotBlank() &&
                            better != videoTitleState &&
                            !StreamTitleResolver.isOpaqueStreamToken(better)
                        ) {
                            videoTitleState = better
                            if (queueUrisState.size == 1) {
                                queueTitlesState = listOf(better)
                            }
                        }
                    }
                }
            }
        ).apply {
            val defaultExtra = activeIntentHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            if (defaultExtra.isNotEmpty()) setDefaultRequestProperties(defaultExtra)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(appCtx, httpFactory),
            extractorsFactory
        )
            .setSubtitleParserFactory(combinedSubtitleParserFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
        activeMediaSourceFactory = mediaSourceFactory
        activeCachedMediaSourceFactory = DefaultMediaSourceFactory(
            MpvxMedia3Cache.buildCachedDataSourceFactory(appCtx, httpFactory),
            extractorsFactory
        )
            .setSubtitleParserFactory(combinedSubtitleParserFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))

        val bandwidthMeter = NetworkSpeed(
            androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(appCtx).build()
        ).also { networkSpeedMonitor = it }
        val bufPlay = AppSettings.bufferForPlaybackMs.value.coerceIn(250, 10000)
        val bufRebuffer = AppSettings.bufferForPlaybackAfterRebufferMs.value.coerceIn(500, 20000)
        val safeMinBuf = maxOf(AppSettings.minBufferMs.value.coerceAtLeast(1500), bufPlay, bufRebuffer)
        val safeMaxBuf = maxOf(AppSettings.maxBufferMs.value.coerceAtLeast(5000), safeMinBuf)
        val am = appCtx.getSystemService(android.app.ActivityManager::class.java)
        val memClassMb = am?.memoryClass ?: 192
        val targetBufferBytes = when {
            am?.isLowRamDevice == true || memClassMb <= 128 -> 16 * 1024 * 1024
            memClassMb <= 256 -> 28 * 1024 * 1024
            memClassMb <= 384 -> 40 * 1024 * 1024
            else -> 48 * 1024 * 1024
        }
        val loadControl = PatientLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(safeMinBuf, safeMaxBuf, bufPlay, bufRebuffer)
                .setBackBuffer(10_000, false)
                .setTargetBufferBytes(targetBufferBytes)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
        )

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(appCtx, renderersFactory)
            .setTrackSelector(selector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setBandwidthMeter(bandwidthMeter)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setStuckBufferingDetectionTimeoutMs(120_000)
            .setReleaseTimeoutMs(1_500L)
            .setDetachSurfaceTimeoutMs(1_000L)
            .setSeekParameters(
                if (AppSettings.fastSeekKeyframes.value) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT
            )
            .build()

        player.repeatMode = when (AppSettings.playerRepeatMode.value) {
            "ONE" -> Player.REPEAT_MODE_ONE
            "ALL" -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        val pitch = if (AppSettings.audioPitchCorrection.value) 1.0f else currentSpeedState
        player.playbackParameters = PlaybackParameters(currentSpeedState, pitch)
        player.volume = if (isSystemOrBoostMuted()) 0f else 1f

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                isNativeBufferingState = false
                if (activeEngineMode != PlaybackEngineMode.NATIVE || isDestroyed) return
                if (error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED &&
                    frameProcessingRetryCount < 1
                ) {
                    frameProcessingRetryCount += 1
                    PlaybackDiagnosticsLog.warn(
                        engine = "EXO",
                        category = "VIDEO_FILTERS",
                        message = "VideoFrameProcessingException (${error.localizedMessage}); clearing effects and retrying"
                    )
                    runCatching { player.setVideoEffects(emptyList()) }
                    AppSettings.resetVideoFilters()
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    prepareCurrentMediaOnPlayer(player, pos, autoPlay = player.playWhenReady)
                    return
                }
                val failedUriStr = currentUriState?.toString().orEmpty()
                val causeNames = PlaybackEngineRecoveryPolicy.collectCauseChainNames(error)
                val decision = PlaybackEngineRecoveryPolicy.classifyNativeError(
                    errorCodeName = error.errorCodeName,
                    causeClassNames = causeNames,
                    hasExternalAudioTracks = addedExternalAudioUris.isNotEmpty(),
                    isNetworkStream = PlaybackEngineResolver.isNetworkStreamUri(failedUriStr)
                )
                if (decision == NativeRecoveryDecision.LIVE_WINDOW_RECOVER) {
                    PlaybackDiagnosticsLog.warn(
                        engine = "EXO",
                        category = "LIVE_RECOVER",
                        message = "Live broadcast window drifted; seeking to live edge"
                    )
                    activePlaybackError = null
                    isNativeBufferingState = true
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                    return
                }
                if (decision == NativeRecoveryDecision.RETRY_WITHOUT_EXTERNAL_AUDIO) {
                    PlaybackDiagnosticsLog.warn(
                        engine = "EXO",
                        category = "AUDIO_RETRY",
                        message = "External audio merge failed (${error.errorCodeName}); retrying main video"
                    )
                    addedExternalAudioUris = emptyList()
                    prepareCurrentMediaOnPlayer(player, currentPositionMsState.coerceAtLeast(0L), autoPlay = true)
                    return
                }
                val shouldAutoFallbackToMpv = perVideoEngineOverride == null &&
                    decision == NativeRecoveryDecision.FALLBACK_TO_MPV &&
                    nativeFallbackAttemptedForUri != failedUriStr
                if (shouldAutoFallbackToMpv) {
                    nativeFallbackAttemptedForUri = failedUriStr
                    PlaybackDiagnosticsLog.warn(
                        engine = "EXO",
                        category = "AUTO_FALLBACK",
                        message = "${error.errorCodeName}; retrying stream cleanly in MPV"
                    )
                    Toast.makeText(
                        this@ModernPlayerActivity,
                        "Switching to MPV for stream compatibility...",
                        Toast.LENGTH_SHORT
                    ).show()
                    switchEngineInternal(
                        targetMode = PlaybackEngineMode.MPV,
                        resumePosMs = currentPositionMsState.coerceAtLeast(0L),
                        autoPlay = true
                    )
                    return
                }
                isPlayingState = false
                activePlaybackError = PlaybackError.plainly(this@ModernPlayerActivity, error)
                PlaybackDiagnosticsLog.error(
                    engine = "EXO",
                    category = "ERROR",
                    message = "${error.errorCodeName}: ${activePlaybackError ?: error.localizedMessage ?: "unknown"}"
                )
                activePlaybackErrorDetails = PlaybackError.details(
                    this@ModernPlayerActivity,
                    error,
                    activeDecoderNameState.ifBlank { "Media3" },
                    currentUriState?.toString()
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isNativeBufferingState = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && isSystemOrBoostMuted()) {
                    exoPlayer?.volume = 0f
                }
                if (playbackState == Player.STATE_READY && isSwitchingEngineState) {
                    isSwitchingEngineState = false
                    pv.post {
                        if (playerView === pv && activeEngineMode == PlaybackEngineMode.NATIVE) {
                            applyAspectAndSurfaceZoom()
                        }
                    }
                    Toast.makeText(this@ModernPlayerActivity, "Active Engine: Native (ExoPlayer)", Toast.LENGTH_SHORT).show()
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (sleepTimerUntilEndState) {
                        sleepTimerUntilEndState = false
                        persistCurrentPlayback()
                        return
                    }
                    if (AppSettings.playerRepeatMode.value == "OFF" &&
                        AppSettings.autoPlayNext.value &&
                        queueUrisState.size > 1
                    ) {
                        if (AppSettings.playerShuffleMode.value) {
                            val nextIdx = (queueUrisState.indices - currentQueueIndexState).randomOrNull()
                            if (nextIdx != null) {
                                jumpToQueueIndex(nextIdx)
                                return
                            }
                        } else if (currentQueueIndexState < queueUrisState.lastIndex) {
                            jumpToQueueIndex(currentQueueIndexState + 1)
                            return
                        }
                    }
                    persistCurrentPlayback()
                    if (AppSettings.closeAfterEndOfPlayback.value && AppSettings.playerRepeatMode.value == "OFF") {
                        finish()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayingState = isPlaying
                if (isPlaying && isSystemOrBoostMuted()) {
                    exoPlayer?.volume = 0f
                    syncExoAudioOffloadForMute(true)
                }
                if (isPlaying && isSwitchingEngineState) {
                    isSwitchingEngineState = false
                }
            }

            override fun onRenderedFirstFrame() {
                frameProcessingRetryCount = 0
                if (isSystemOrBoostMuted()) {
                    exoPlayer?.volume = 0f
                }
                if (isSwitchingEngineState) {
                    isSwitchingEngineState = false
                }
                pv.post {
                    if (playerView === pv && activeEngineMode == PlaybackEngineMode.NATIVE) {
                        applyAspectAndSurfaceZoom()
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    @Suppress("DEPRECATION")
                    val (dispW, dispH, displayAspect) = PlayerGeometryMath.resolveExoVideoSizeDisplayAspect(
                        width = videoSize.width,
                        height = videoSize.height,
                        unappliedRotationDegrees = videoSize.unappliedRotationDegrees,
                        pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
                    )
                    videoWidthPx = dispW
                    videoHeightPx = dispH
                    hasResolvedVideoSize = true
                    naturalVideoAspect = displayAspect
                    resolutionTextState = "${dispW}x${dispH}"
                    updatePipAspectParams()
                    applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
                    pv.post {
                        if (playerView === pv && activeEngineMode == PlaybackEngineMode.NATIVE) {
                            applyAspectAndSurfaceZoom()
                        }
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                videoTrackOptionsState = collectTrackOptions(tracks, C.TRACK_TYPE_VIDEO)
                val audioList = collectTrackOptions(tracks, C.TRACK_TYPE_AUDIO)
                val subList = collectTrackOptions(tracks, C.TRACK_TYPE_TEXT)
                audioTrackOptionsState = audioList
                liveExoTracksState = tracks
                val selAudioCh = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && (0 until it.length).any { idx -> it.isTrackSelected(idx) } }
                    ?.let { grp -> (0 until grp.length).firstOrNull { grp.isTrackSelected(it) }?.let { grp.getTrackFormat(it).channelCount } }
                    ?: 0
                if (selAudioCh > 0) {
                    channelLayoutTextState = when (selAudioCh) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1"
                        8 -> "7.1"
                        else -> "${selAudioCh}ch"
                    }
                }
                tryRestoreRememberedAudioTrack(audioList, isMpv = false)
                subtitleTrackOptionsState = subList
                tryRestoreRememberedSubtitleTrack(subList, isMpv = false)
                subtitlesDisabledState = subList.none { it.selected }
                if (subtitlesDisabledState) activePrimaryCueTextState = ""
                updatePipAspectParams()
            }

            override fun onCues(cueGroup: CueGroup) {
                val joined = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                activePrimaryCueTextState = joined
            }

            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                // Update title from ExoPlayer stream metadata when it was an opaque token
                if (!hasExplicitIntentTitleState && StreamTitleResolver.isOpaqueStreamToken(videoTitleState)) {
                    val metaTitle = mediaMetadata.title?.toString()?.trim().orEmpty()
                    if (metaTitle.isNotBlank() && !StreamTitleResolver.isOpaqueStreamToken(metaTitle)) {
                        val cleaned = StreamTitleResolver.cleanDisplayTitle(metaTitle)
                        if (cleaned.isNotBlank()) {
                            videoTitleState = cleaned
                            if (queueUrisState.size == 1) {
                                queueTitlesState = listOf(cleaned)
                            }
                        }
                    }
                }
            }
        })

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeDecoderNameState = decoderName
                val lower = decoderName.lowercase(Locale.US)
                isHwDecoderState = !(lower.startsWith("c2.android.") ||
                    lower.startsWith("omx.google.") ||
                    lower.contains("ffmpeg") ||
                    lower.contains("dav1d") ||
                    lower.contains("gav1"))
                PlaybackDiagnosticsLog.info(
                    engine = "EXO",
                    category = "DECODER",
                    message = "Video decoder initialized: $decoderName (${if (isHwDecoderState) "HW" else "SW"}, ${initializationDurationMs}ms)"
                )
            }

            override fun onVideoInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                codecNameState = when (format.sampleMimeType?.lowercase(Locale.US)) {
                    MimeTypes.VIDEO_H264 -> "H.264"
                    MimeTypes.VIDEO_H265 -> "H.265"
                    MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
                    MimeTypes.VIDEO_AV1 -> "AV1"
                    MimeTypes.VIDEO_VP9 -> "VP9"
                    MimeTypes.VIDEO_VP8 -> "VP8"
                    else -> format.sampleMimeType
                        ?.substringAfter('/')
                        ?.uppercase(Locale.US)
                        ?: "Video"
                }
                if (format.rotationDegrees != 0) {
                    lastKnownVideoRotation = format.rotationDegrees
                }
                if (!hasResolvedVideoSize && format.width > 0 && format.height > 0) {
                    val (dispW, dispH) = PlayerControlCatalog.resolveDisplayDimensions(
                        format.width,
                        format.height,
                        format.rotationDegrees
                    )
                    val sar = format.pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
                    val swapped = ((format.rotationDegrees % 180 + 180) % 180) == 90
                    val baseAspect = dispW.toFloat() / dispH.toFloat()
                    videoWidthPx = dispW
                    videoHeightPx = dispH
                    hasResolvedVideoSize = true
                    naturalVideoAspect = if (swapped) baseAspect / sar else baseAspect * sar
                    resolutionTextState = "${dispW}x${dispH}"
                    applyOrientationPreference(if (orientationModeState == "Auto-Rotate") "Auto" else orientationModeState)
                }
                if (format.frameRate > 1f && format.frameRate != Format.NO_VALUE.toFloat()) {
                    detectedFpsState = format.frameRate
                    enhancedSubtitleParserFactory?.setFallbackFrameRate(format.frameRate.toDouble())
                    applyRefreshRateHint(format.frameRate, AppSettings.smoothMotion120fps.value)
                }
                hdrFormatTextState = when (format.colorInfo?.colorTransfer) {
                    C.COLOR_TRANSFER_ST2084 -> if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) "Dolby Vision" else "HDR10"
                    C.COLOR_TRANSFER_HLG -> "HLG"
                    else -> "SDR"
                }
                bitrateTextState = if (format.bitrate > 0) {
                    String.format(Locale.US, "%.1f Mbps", format.bitrate / 1_000_000f)
                } else ""
                val fmtLumaBits = format.colorInfo?.lumaBitdepth ?: Format.NO_VALUE
                val codecsLower = format.codecs?.lowercase(Locale.US).orEmpty()
                detectedBitDepthState = when {
                    fmtLumaBits > 0 && fmtLumaBits != Format.NO_VALUE -> fmtLumaBits
                    "hvc1.2" in codecsLower || "hev1.2" in codecsLower || "main10" in codecsLower ||
                        "av01.0.08" in codecsLower || "av01.0.09" in codecsLower ||
                        "vp09.02" in codecsLower || "vp9.2" in codecsLower -> 10
                    format.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 ||
                        format.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> 10
                    else -> 8
                }
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                channelLayoutTextState = when (format.channelCount) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> if (format.channelCount > 0) "${format.channelCount}ch" else "Audio"
                }
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long
            ) {
                droppedFramesTotalState += droppedFrames
                if (droppedFrames > 0) {
                    PlaybackDiagnosticsLog.warn(
                        engine = "EXO",
                        category = "DROPPED_FRAMES",
                        message = "Dropped $droppedFrames video frames in ${elapsedMs}ms (total=$droppedFramesTotalState)"
                    )
                }
            }

            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    activeAudioSessionId = audioSessionId
                    if (isSystemOrBoostMuted()) {
                        exoPlayer?.volume = 0f
                        syncExoAudioOffloadForMute(true)
                    }
                    applyAudioEffects(audioSessionId)
                }
            }
        })

        exoPlayer = player
        applyExoVideoFilters(player)
        assHandler.init(player)
        pv.player = player
        bindAssSubtitleOverlay(pv.subtitleView, assHandler)
        prepareCurrentMediaOnPlayer(player, startPosOverride ?: pendingResumePositionMs)
    }

    private fun prepareCurrentMediaOnPlayer(player: ExoPlayer, resumePosMs: Long, autoPlay: Boolean = true) {
        val targetUri = currentUriState ?: return
        val targetStr = targetUri.toString()
        if (YtdlpManager.isYtdlCandidateUrl(targetStr) && resolvingYtdlpForUri != targetStr) {
            resolvingYtdlpForUri = targetStr
            isNativeBufferingState = true
            lifecycleScope.launch {
                val resolved = YtdlpManager.extractMediaFormats(
                    context = applicationContext,
                    url = targetStr,
                    cookiesPath = AppSettings.ytdlCookiesPath.value,
                    userAgent = AppSettings.ytdlCustomUserAgent.value,
                    referer = AppSettings.ytdlCustomReferer.value
                ).getOrNull()
                if (resolvingYtdlpForUri == targetStr) {
                    resolvingYtdlpForUri = null
                }
                if (isDestroyed || exoPlayer !== player || currentUriState?.toString() != targetStr) {
                    return@launch
                }
                if (resolved != null && resolved.defaultVideoUrl.isNotBlank()) {
                    if (resolved.title.isNotBlank()) {
                        videoTitleState = resolved.title
                    }
                    if (resolved.thumbnailUrl.isNotBlank()) {
                        streamArtworkUrlState = resolved.thumbnailUrl
                        com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(applicationContext, targetStr, resolved.thumbnailUrl)
                        com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(applicationContext, resolved.defaultVideoUrl, resolved.thumbnailUrl)
                    }
                    sourceStreamUrlState = targetStr
                    val resolvedUri = Uri.parse(resolved.defaultVideoUrl)
                    currentUriState = resolvedUri
                    if (!resolved.defaultAudioUrl.isNullOrBlank()) {
                        val audioUri = Uri.parse(resolved.defaultAudioUrl)
                        addedExternalAudioUris = addedExternalAudioUris.filterNot { it == audioUri } + audioUri
                    }
                    if (resolved.httpHeaders.isNotEmpty()) {
                        intentHttpHeadersState = resolved.httpHeaders
                        com.cmstudio.player.ui.network.NetworkPlaybackHeaders.registerForUrl(
                            resolvedUri.toString(),
                            resolved.httpHeaders
                        )
                        resolved.defaultAudioUrl?.let { audioUrl ->
                            com.cmstudio.player.ui.network.NetworkPlaybackHeaders.registerForUrl(
                                audioUrl,
                                resolved.httpHeaders
                            )
                        }
                    }
                    prepareCurrentMediaOnPlayer(player, resumePosMs, autoPlay)
                } else {
                    isNativeBufferingState = false
                    Toast.makeText(
                        this@ModernPlayerActivity,
                        "Web stream resolved via MPV extractor",
                        Toast.LENGTH_SHORT
                    ).show()
                    switchEngineInternal(PlaybackEngineMode.MPV, resumePosMs, autoPlay)
                }
            }
            return
        }
        if (!hasResolvedVideoSize) {
            videoWidthPx = 0
            videoHeightPx = 0
        }
        activePlaybackError = null
        isNativeBufferingState = PlaybackEngineResolver.isNetworkStreamUri(targetStr)
        val sanitizedMime = PlaybackEngineResolver.sanitizeDeclaredMimeType(probedMimeTypeState, targetStr)
        val builder = MediaItem.Builder().setUri(targetUri)
        sanitizedMime?.let { inferredMime ->
            builder.setMimeType(inferredMime)
        }
        if (addedSubtitles.isNotEmpty()) {
            builder.setSubtitleConfigurations(addedSubtitles)
        }
        val mainItem = builder.build()
        val bypassCache = PlaybackEngineResolver.shouldBypassStreamDiskCache(targetStr, sanitizedMime)
        val selectedFactory = if (bypassCache) {
            activeMediaSourceFactory
        } else {
            activeCachedMediaSourceFactory ?: activeMediaSourceFactory
        }
        if (addedExternalAudioUris.isNotEmpty() && selectedFactory != null) {
            val videoSource = selectedFactory.createMediaSource(mainItem)
            val audioSources = addedExternalAudioUris.map { audioUri ->
                val audioBuilder = MediaItem.Builder().setUri(audioUri)
                PlaybackEngineResolver.inferStreamingMimeType(audioUri.toString())?.let { audioMime ->
                    audioBuilder.setMimeType(audioMime)
                }
                selectedFactory.createMediaSource(audioBuilder.build())
            }
            val merged = MergingMediaSource(true, true, videoSource, *audioSources.toTypedArray())
            player.setMediaSource(merged)
        } else if (selectedFactory != null && !bypassCache) {
            player.setMediaSource(selectedFactory.createMediaSource(mainItem))
        } else {
            player.setMediaItem(mainItem)
        }
        val startMuted = isSystemOrBoostMuted()
        player.volume = if (startMuted) 0f else 1f
        if (startMuted) syncExoAudioOffloadForMute(true)
        player.prepare()
        if (resumePosMs > 0L) {
            player.seekTo(resumePosMs)
        }
        pendingResumePositionMs = -1L
        if (isSystemOrBoostMuted()) {
            player.volume = 0f
        }
        player.playWhenReady = autoPlay
    }

    private fun switchDecoderPriorityAndRebuild(priority: String) {
        AppSettings.setDecoderPriority(priority)
        activeDecoderNameState = ""
        activePlaybackError = null
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            // `renderConfig` LaunchedEffect pushes new `hwdec` into MpvEngineController immediately
            return
        }
        val pos = exoPlayer?.currentPosition ?: currentPositionMsState
        val pv = playerView ?: return
        createAndPreparePlayer(this, pv, startPosOverride = pos)
    }

    private fun rebuildAndPrepareAtCurrentPos() {
        val pos = currentPositionMsState.coerceAtLeast(0L)
        activePlaybackError = null
        activePlaybackErrorDetails = null
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            loadCurrentMediaIntoMpv(this, pos, autoPlay = true)
            return
        }
        val pv = playerView ?: return
        createAndPreparePlayer(this, pv, startPosOverride = pos)
    }

    private fun jumpToQueueIndex(targetIndex: Int) {
        if (targetIndex !in queueUrisState.indices) return
        flushPendingGesturePrefs()
        val nextUri = runCatching { Uri.parse(queueUrisState[targetIndex]) }.getOrNull() ?: return
        persistCurrentPlayback()
        currentQueueIndexState = targetIndex
        currentUriState = nextUri
        resolvingYtdlpForUri = null
        nativeFallbackAttemptedForUri = null
        frameProcessingRetryCount = 0
        appliedAudioOverrideForUri = null
        appliedSubtitleOverrideForUri = null
        probedMimeTypeState = null
        intentHttpHeadersState = emptyMap()
        sourceStreamUrlState = nextUri.toString()
        streamArtworkUrlState = null
        hasResolvedVideoSize = false
        videoWidthPx = 0
        videoHeightPx = 0
        appliedSubtitleOverrideForUri = null
        appliedAudioOverrideForUri = null
        activePrimaryCueTextState = ""
        translatedCueTextState = ""
        lastKnownVideoRotation = 0
        naturalVideoAspect = 16f / 9f
        extractMediaDimensionsAndOrientation(this, nextUri)
        val queueTitle = queueTitlesState.getOrNull(targetIndex)?.takeIf { it.isNotBlank() }
        videoTitleState = queueTitle ?: nextUri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Video"
        abLoopActiveState = false
        abLoopStartMsState = -1L
        abLoopEndMsState = -1L
        autoCropActiveState = false
        MpvEngineController.setVideoCrop("")
        droppedFramesTotalState = 0
        appliedSubtitleOverrideForUri = null
        addedSubtitles = listOfNotNull(restoreSavedExternalSubtitleConfigFor(nextUri))
        addedExternalAudioUris = emptyList()
        activePrimaryCueTextState = ""
        translatedCueTextState = ""
        if (!com.cmstudio.player.torrent.MpvxTorrentEngine.isBuiltInStreamUrl(nextUri.toString())) {
            com.cmstudio.player.torrent.MpvxTorrentEngine.stopActiveStream()
        }
        perVideoEngineOverride = AppSettings.getVideoEngineOverride(nextUri.toString())
        val queueFolderProf = AppSettings.resolveFolderProfileForMedia(nextUri.toString())
        folderProfileState = queueFolderProf
        if (queueFolderProf != null && queueFolderProf.speed > 0f) {
            currentSpeedState = queueFolderProf.speed
        }
        currentAspectRatioMode = AppSettings.getVideoAspectOverride(nextUri.toString()) ?: AppSettings.defaultAspectRatio.value
        zoomScaleState = if (AppSettings.rememberPinchZoom.value) AppSettings.savedPinchZoomScale.value.coerceIn(0.5f, 4.0f) else 1.0f
        panOffsetXState = 0f
        panOffsetYState = 0f

        intentIoJob?.cancel()
        val prepGen = ++mediaPrepGeneration
        resolvingIntentMedia = false
        val appCtx = applicationContext
        intentIoJob = lifecycleScope.launch {
            val prep = withContext(Dispatchers.IO) {
                val resolvedTitle = queueTitle ?: resolveTitleFromUri(nextUri, null)
                val sidecars = discoverSidecarSubtitles(nextUri)
                val resumeMs = if (AppSettings.rememberPosition.value) {
                    PlaybackHistoryBridge.savedPositionForAsync(appCtx, nextUri)
                } else {
                    0L
                }
                Triple(resolvedTitle, sidecars, resumeMs)
            }
            if (!isActive || prepGen != mediaPrepGeneration) return@launch
            videoTitleState = prep.first
            addedSubtitles = prep.second
            val resumeMs = prep.third
            val nextMode = resolveEffectiveEngineForCurrentMedia()
            if (nextMode != activeEngineMode) {
                switchEngineInternal(nextMode, resumeMs, autoPlay = true)
            } else if (activeEngineMode == PlaybackEngineMode.MPV) {
                loadCurrentMediaIntoMpv(appCtx, resumeMs, autoPlay = true)
            } else {
                exoPlayer?.let { prepareCurrentMediaOnPlayer(it, resumeMs) }
            }
        }
    }

    private fun stepFrames(stepSign: Int) {
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            MpvEngineController.stepFrame(stepSign > 0)
            return
        }
        val player = exoPlayer ?: return
        player.pause()
        val fps = if (detectedFpsState > 1f) detectedFpsState else 24f
        val stepMs = max(16L, (1000.0 / fps).roundToInt().toLong())
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + stepSign * stepMs).coerceIn(0L, dur)
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo(target)
        val restoreParams = if (AppSettings.fastSeekKeyframes.value) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT
        ambientAuraHandler.postDelayed({
            if (!isDestroyed && exoPlayer === player) {
                runCatching { player.setSeekParameters(restoreParams) }
            }
        }, 250L)
        currentPositionMsState = target
    }

    private fun attachExternalSubtitleUri(pickedUri: Uri) {
        subtitleFileJob?.cancel()
        val appCtx = applicationContext
        subtitleFileJob = lifecycleScope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val displayName = resolveDisplayName(pickedUri)
                    val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext !in setOf("srt", "vtt", "ass", "ssa", "ttml", "xml", "smi", "sami", "sub")) {
                        return@withContext Triple(displayName, ext, null)
                    }
                    var subUri = SubtitleFiles.copy(appCtx, pickedUri, displayName) ?: pickedUri
                    val config = if (activeEngineMode != PlaybackEngineMode.MPV) {
                        val converted = SubtitleConverter().convertSubtitles(appCtx, listOf(subUri))
                        if (converted.isNotEmpty() && converted[0] != null) {
                            subUri = converted[0]
                        }
                        SubtitleUtils.buildSubtitle(appCtx, subUri, displayName, null, true)
                    } else {
                        null
                    }
                    Triple(displayName, ext, Pair(subUri, config))
                }
                if (!isActive) return@launch
                val (displayName, ext, payload) = prepared
                if (payload == null) {
                    Toast.makeText(this@ModernPlayerActivity, "Unsupported subtitle format: .$ext", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val (subUri, config) = payload
                val videoKey = currentUriState?.toString().orEmpty()
                if (videoKey.isNotBlank()) {
                    AppSettings.setVideoSubtitleOverride(
                        videoKey = videoKey,
                        uriString = subUri.toString(),
                        displayName = displayName,
                        trackIndex = -1,
                        disabled = false
                    )
                    appliedSubtitleOverrideForUri = videoKey
                }
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    AppSettings.setSubtitlesEnabled(true)
                    val added = MpvEngineController.addExternalSubtitleAsync(appCtx, subUri)
                    if (added) {
                        Toast.makeText(this@ModernPlayerActivity, "Loaded subtitle: $displayName", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@ModernPlayerActivity, "Failed to load subtitle in MPV", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                if (config != null) {
                    addedSubtitles = addedSubtitles.filterNot { it.uri == config.uri } + config
                }
                // Ensure text tracks are NOT disabled when user explicitly loads external subtitles
                AppSettings.setSubtitlesEnabled(true)
                trackSelector?.let { ts ->
                    ts.setParameters(
                        ts.parameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    )
                }
                val pos = exoPlayer?.currentPosition ?: 0L
                val wasPlaying = exoPlayer?.playWhenReady ?: true
                exoPlayer?.let { p ->
                    prepareCurrentMediaOnPlayer(p, pos, autoPlay = wasPlaying)
                }
                Toast.makeText(this@ModernPlayerActivity, "Loaded subtitle: $displayName", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@ModernPlayerActivity, "Failed to load subtitle: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun attachExternalAudioUri(pickedUri: Uri) {
        audioFileJob?.cancel()
        val appCtx = applicationContext
        audioFileJob = lifecycleScope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val displayName = resolveDisplayName(pickedUri)
                    val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext !in setOf("mp3", "aac", "m4a", "ac3", "eac3", "dts", "flac", "opus", "ogg", "wav", "mka")) {
                        return@withContext Triple(displayName, ext, null)
                    }
                    val copiedUri = SubtitleFiles.copy(appCtx, pickedUri, "ext_audio_$displayName") ?: pickedUri
                    Triple(displayName, ext, copiedUri)
                }
                if (!isActive) return@launch
                val (displayName, ext, copiedUri) = prepared
                if (copiedUri == null) {
                    Toast.makeText(this@ModernPlayerActivity, "Unsupported audio format: .$ext", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    val added = MpvEngineController.addExternalAudioAsync(appCtx, copiedUri)
                    Toast.makeText(
                        this@ModernPlayerActivity,
                        if (added) "Loaded audio track: $displayName" else "Failed to load audio track in MPV",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                addedExternalAudioUris = addedExternalAudioUris.filterNot { it == copiedUri } + copiedUri
                val pos = exoPlayer?.currentPosition ?: 0L
                val wasPlaying = exoPlayer?.playWhenReady ?: true
                exoPlayer?.let { p ->
                    prepareCurrentMediaOnPlayer(p, pos, autoPlay = wasPlaying)
                }
                Toast.makeText(this@ModernPlayerActivity, "Loaded audio track: $displayName", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@ModernPlayerActivity, "Failed to load audio: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun selectSecondarySubtitleOption(sub: PlayerTrackOption) {
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            val nextId = if (sub.secondarySelected) null else sub.trackIndex
            MpvEngineController.selectSecondarySubtitleTrack(nextId)
            AppSettings.setDualSubtitles(nextId != null)
            return
        }
        val group = exoPlayer?.currentTracks?.groups?.getOrNull(sub.groupIndex)
        val fmt = if (group != null && sub.trackIndex in 0 until group.length) {
            runCatching { group.getTrackFormat(sub.trackIndex) }.getOrNull()
        } else {
            null
        }
        val matchedConfig = addedSubtitles.firstOrNull { cfg ->
            val name = cfg.uri.lastPathSegment.orEmpty()
            (fmt?.label != null && name.contains(fmt.label!!, ignoreCase = true)) ||
                (cfg.label != null && sub.label.contains(cfg.label!!, ignoreCase = true))
        }
        if (matchedConfig != null) {
            loadSecondarySubtitleUri(matchedConfig.uri)
        } else {
            Toast.makeText(
                this,
                "Switch to MPV Engine (in More) or load an external subtitle for Dual (S) tracks",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun discoverSidecarSubtitles(videoUri: Uri): List<MediaItem.SubtitleConfiguration> {
        val list = mutableListOf<MediaItem.SubtitleConfiguration>()
        try {
            val filePath = resolveLocalPath(videoUri) ?: return emptyList()
            val videoFile = File(filePath)
            val parentDir = videoFile.parentFile ?: return emptyList()
            val baseName = videoFile.nameWithoutExtension
            val exts = listOf("srt", "vtt", "ass", "ssa", "ttml")
            for (ext in exts) {
                val candidate = File(parentDir, "$baseName.$ext")
                if (candidate.exists() && candidate.canRead()) {
                    val subUri = Uri.fromFile(candidate)
                    list.add(SubtitleUtils.buildSubtitle(this, subUri, candidate.name, null, list.isEmpty()))
                }
            }
        } catch (_: Throwable) {
        }
        return list
    }

    private fun parseLaunchSubtitles(
        extras: Bundle?,
        context: Context = this
    ): List<MediaItem.SubtitleConfiguration> {
        if (extras == null || !LaunchSubtitles.present(extras)) return emptyList()
        val subs = LaunchSubtitles.urisByPosition(extras, *LaunchSubtitles.FILES)
        val enabled = LaunchSubtitles.uris(extras, *LaunchSubtitles.ENABLE)
        val names = LaunchSubtitles.strings(extras, *LaunchSubtitles.NAMES)
        val langs = LaunchSubtitles.strings(extras, *LaunchSubtitles.LANGUAGES)
        val out = mutableListOf<MediaItem.SubtitleConfiguration>()
        subs.forEachIndexed { idx, subUri ->
            if (subUri != null) {
                val label = names.getOrNull(idx)
                val lang = langs.getOrNull(idx)
                val select = enabled.contains(subUri) || (enabled.isEmpty() && idx == 0)
                out.add(SubtitleUtils.buildSubtitle(context, subUri, label, lang, select))
            }
        }
        return out
    }

    private fun resolveLocalPath(uri: Uri): String? {
        if ("file".equals(uri.scheme, ignoreCase = true)) return uri.path
        if ("content".equals(uri.scheme, ignoreCase = true)) {
            val authority = uri.authority.orEmpty()
            // Avoid synchronous Binder IPC into slow cloud/SAF DocumentsProviders on main thread.
            if (!authority.equals(MediaStore.AUTHORITY, ignoreCase = true) &&
                !authority.startsWith("com.android.providers.media", ignoreCase = true)
            ) {
                return null
            }
            try {
                @Suppress("DEPRECATION")
                contentResolver.query(uri, arrayOf(MediaStore.Video.Media.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                        if (idx >= 0) return c.getString(idx)
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun resolveDisplayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return uri.lastPathSegment ?: "subtitle.srt"
    }

    private fun resolveTitleFromUri(uri: Uri, fallback: String?): String {
        val cleaned = StreamTitleResolver.resolveBestTitle(
            explicitTitle = fallback,
            uriString = uri.toString(),
            contentDisposition = null,
            fallback = ""
        )
        if (cleaned.isNotBlank() && !StreamTitleResolver.isOpaqueStreamToken(cleaned)) {
            return cleaned
        }
        val display = resolveDisplayName(uri)
        return StreamTitleResolver.cleanDisplayTitle(display).ifBlank { cleaned.ifBlank { "Video" } }
    }

    private fun collectTrackOptions(tracks: Tracks, trackType: Int): List<PlayerTrackOption> {
        val result = mutableListOf<PlayerTrackOption>()
        var trackNum = 1
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == trackType) {
                for (tIdx in 0 until group.length) {
                    val isSupported = group.isTrackSupported(tIdx)
                    if (!isSupported && trackType != C.TRACK_TYPE_AUDIO) continue
                    val fmt = group.getTrackFormat(tIdx)
                    val fullLabel = if (trackType == C.TRACK_TYPE_VIDEO) {
                        val res = if (fmt.height > 0) "${fmt.height}p" else if (fmt.width > 0) "${fmt.width}w" else "Track $trackNum"
                        val mbps = if (fmt.bitrate > 0) String.format(Locale.US, " • %.1f Mbps", fmt.bitrate / 1_000_000f) else ""
                        "$res$mbps"
                    } else {
                        val label = fmt.label?.takeIf { it.isNotBlank() }
                            ?: fmt.language?.let { lang ->
                                val locale = Locale.forLanguageTag(lang.replace('_', '-'))
                                locale.getDisplayLanguage(Locale.ENGLISH).ifBlank { lang.uppercase(Locale.US) }
                            }
                            ?: "Track $trackNum"
                        val rawCodecTag = fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                        val codecTag = when (rawCodecTag) {
                            "MP4A-LATM", "MP4A" -> "AAC"
                            "MPEG" -> "MP3"
                            "EAC3", "E-AC3" -> "E-AC3"
                            else -> rawCodecTag
                        }
                        val chTag = if (trackType == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) {
                            when (fmt.channelCount) {
                                1 -> "Mono"
                                2 -> "Stereo"
                                6 -> "5.1"
                                8 -> "7.1"
                                else -> "${fmt.channelCount}ch"
                            }
                        } else null
                        val meta = listOfNotNull(codecTag, chTag).joinToString(" • ")
                        val base = if (meta.isNotBlank()) "$label ($meta)" else label
                        val full = if (!isSupported && trackType == C.TRACK_TYPE_AUDIO) "$base • Needs MPV" else base
                        val isExt = (trackType == C.TRACK_TYPE_TEXT &&
                            addedSubtitles.any { cfg -> (cfg.label != null && label.contains(cfg.label!!, ignoreCase = true)) }) ||
                            (trackType == C.TRACK_TYPE_AUDIO && addedExternalAudioUris.isNotEmpty() && groupIndex > 0)
                        result.add(
                            PlayerTrackOption(
                                groupIndex = groupIndex,
                                trackIndex = tIdx,
                                label = full,
                                selected = group.isTrackSelected(tIdx),
                                isExternal = isExt,
                                isSupported = isSupported
                            )
                        )
                        trackNum++
                        continue
                    }
                    result.add(PlayerTrackOption(groupIndex, tIdx, fullLabel, group.isTrackSelected(tIdx), isSupported = isSupported))
                    trackNum++
                }
            }
        }
        return result
    }

    private fun resetVideoQualityToAuto() {
        trackSelector?.let { ts ->
            ts.setParameters(ts.parameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build())
        }
    }

    private fun loadSecondarySubtitleUri(pickedUri: Uri) {
        secondarySubJob?.cancel()
        val appCtx = applicationContext
        val fpsSnapshot = detectedFpsState.toDouble()
        secondarySubJob = lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val displayName = resolveDisplayName(pickedUri)
                    val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext !in setOf("srt", "vtt", "ass", "ssa", "ttml", "xml", "smi", "sami", "sub")) {
                        return@withContext Triple(displayName, ext, null)
                    }
                    val copied = SubtitleFiles.copy(appCtx, pickedUri, "dual_$displayName") ?: pickedUri
                    val mime = SubtitleUtils.getSubtitleMime(appCtx, copied)
                    val bytes = appCtx.contentResolver.openInputStream(copied)?.use { input ->
                        val maxBytes = 4 * 1024 * 1024
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            if (total > maxBytes) {
                                throw java.io.IOException("Subtitle file exceeds 4 MB limit")
                            }
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    } ?: return@withContext Triple(displayName, "", emptyList<SecondaryCueItem>() to false)
                    val parser = EnhancedSubtitleParserFactory(fpsSnapshot).create(
                        Format.Builder().setSampleMimeType(mime).build()
                    )
                    val parsedCues = mutableListOf<SecondaryCueItem>()
                    parser.parse(bytes, SubtitleParser.OutputOptions.allCues()) { cwt ->
                        val joined = cwt.cues.mapNotNull { it.text?.toString()?.trim() }
                            .filter { it.isNotEmpty() }
                            .joinToString("\n")
                        if (joined.isNotEmpty()) {
                            val startMs = (cwt.startTimeUs / 1000L).coerceAtLeast(0L)
                            val endMs = if (cwt.endTimeUs != C.TIME_UNSET && cwt.endTimeUs > cwt.startTimeUs) {
                                cwt.endTimeUs / 1000L
                            } else if (cwt.durationUs > 0L) {
                                startMs + (cwt.durationUs / 1000L)
                            } else {
                                startMs + 4000L
                            }
                            parsedCues.add(SecondaryCueItem(startMs, endMs, joined))
                        }
                    }
                    Triple(displayName, ext, parsedCues to true)
                }
                if (!isActive) return@launch
                val (displayName, ext, statusPair) = result
                if (statusPair == null) {
                    Toast.makeText(this@ModernPlayerActivity, "Unsupported subtitle format: .$ext", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (!statusPair.second) {
                    Toast.makeText(this@ModernPlayerActivity, "Unable to read subtitle file", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val parsedCues = statusPair.first
                secondaryCuesState = parsedCues
                secondarySubTitleState = displayName
                AppSettings.setDualSubtitles(true)
                Toast.makeText(this@ModernPlayerActivity, "Secondary subtitle loaded (${parsedCues.size} cues)", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@ModernPlayerActivity, "Failed to parse secondary subtitle: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun importCustomSubtitleFont(pickedUri: Uri) {
        customFontJob?.cancel()
        val appCtx = applicationContext
        customFontJob = lifecycleScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val name = resolveDisplayName(pickedUri)
                    val fontDir = File(appCtx.filesDir, "fonts").apply { mkdirs() }
                    val dest = File(fontDir, "custom_subtitle_font.ttf")
                    appCtx.contentResolver.openInputStream(pickedUri)?.use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                    val tf = Typeface.createFromFile(dest)
                    Triple(name, dest.absolutePath, tf)
                }
                if (!isActive) return@launch
                val (name, path, tf) = loaded
                if (tf != null) {
                    cachedCustomFontPath = path
                    cachedCustomFontTypeface = tf
                    AppSettings.setSubtitleCustomFont(path, name)
                    Toast.makeText(this@ModernPlayerActivity, "Applied custom font: $name", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ModernPlayerActivity, "Invalid font file: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val ambientAuraHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun sampleAmbientAuraColor(pv: PlayerView) {
        if (isDestroyed || isFinishing) return
        val tex = pv.videoSurfaceView as? TextureView
        if (tex != null && tex.isAvailable) {
            val bmp = runCatching { tex.getBitmap(24, 14) }.getOrNull() ?: return
            try {
                ambientColorArgbState = averageDominantEdgeArgb(bmp)
            } finally {
                bmp.recycle()
            }
            return
        }
        val sv = pv.videoSurfaceView as? SurfaceView ?: return
        // Automatic SurfaceView PixelCopy can trigger SkiaOpenGLPipeline GL errors on Android <= 10 (e.g., Galaxy J6 Mali)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sv.holder.surface.isValid && sv.width > 0 && sv.height > 0) {
            val bmp = try {
                Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888)
            } catch (_: Throwable) {
                return
            }
            try {
                PixelCopy.request(
                    sv,
                    bmp,
                    { res ->
                        if (res == PixelCopy.SUCCESS && !isDestroyed && !isFinishing) {
                            ambientColorArgbState = averageDominantEdgeArgb(bmp)
                        }
                        bmp.recycle()
                    },
                    ambientAuraHandler
                )
            } catch (_: Throwable) {
                bmp.recycle()
            }
        }
    }

    private fun averageDominantEdgeArgb(bmp: Bitmap): Long {
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
        for (y in 0 until bmp.height step 2) {
            for (x in 0 until bmp.width step 2) {
                val px = bmp.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        if (count <= 0L) return 0L
        val r = (rSum / count).toInt().coerceIn(0, 255)
        val g = (gSum / count).toInt().coerceIn(0, 255)
        val b = (bSum / count).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun tryRestoreRememberedAudioTrack(audioList: List<PlayerTrackOption>, isMpv: Boolean) {
        if (audioList.size <= 1) return
        val uriKey = currentUriState?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (appliedAudioOverrideForUri == uriKey) return
        val saved = AppSettings.getVideoAudioTrackOverrideDetail(uriKey) ?: run {
            appliedAudioOverrideForUri = uriKey
            return
        }
        val matchIdx = MpvBackendOptions.resolveCrossEngineAudioListIndex(
            savedTrackIndex = saved.trackIndex,
            savedOrdinal = saved.listOrdinal,
            savedLabel = saved.trackLabel,
            targetLabels = audioList.map { it.label },
            targetTrackIndices = audioList.map { it.trackIndex },
            targetIsMpv = isMpv
        )
        val match = audioList.getOrNull(matchIdx)
        if (match != null) {
            appliedAudioOverrideForUri = uriKey
            if (!match.selected) {
                selectTrack(C.TRACK_TYPE_AUDIO, match.groupIndex, match.trackIndex, persistOverride = false)
            }
        }
    }

    private fun restoreSavedExternalSubtitleConfigFor(
        videoUri: Uri,
        context: Context = applicationContext
    ): MediaItem.SubtitleConfiguration? {
        val saved = AppSettings.getVideoSubtitleOverride(videoUri.toString()) ?: return null
        if (saved.disabled || saved.uriString.isBlank()) return null
        val subUri = runCatching { Uri.parse(saved.uriString) }.getOrNull() ?: return null
        if (subUri.scheme == "file" && (subUri.path == null || !File(subUri.path!!).isFile)) {
            return null
        }
        return runCatching {
            SubtitleUtils.buildSubtitle(context, subUri, saved.displayName.ifBlank { "Saved Subtitle" }, null, true)
        }.getOrNull()
    }

    private fun tryRestoreRememberedSubtitleTrack(subList: List<PlayerTrackOption>, isMpv: Boolean) {
        val uriKey = currentUriState?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (appliedSubtitleOverrideForUri == uriKey) return
        val saved = AppSettings.getVideoSubtitleOverride(uriKey) ?: run {
            appliedSubtitleOverrideForUri = uriKey
            return
        }
        if (saved.disabled) {
            appliedSubtitleOverrideForUri = uriKey
            if (subList.any { it.selected }) {
                if (isMpv) MpvEngineController.selectSubtitleTrack(0)
                else trackSelector?.let { sel ->
                    sel.setParameters(sel.parameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build())
                }
            }
            return
        }
        if (subList.isEmpty()) return
        val normalizeTrackName: (String) -> String = { raw ->
            raw.replace(Regex("^#\\d+:\\s*"), "")
                .replace(Regex("\\s*\\([^)]*\\)\\s*$"), "")
                .substringBefore(" • ")
                .trim()
        }
        val savedNorm = normalizeTrackName(saved.displayName)
        val savedLooksMpv = saved.displayName.contains(" • ") && !saved.displayName.contains("(")
        val savedLooksExo = saved.displayName.contains("(") && saved.displayName.contains(")")
        val crossEngineToExo = savedLooksMpv && !isMpv
        val crossEngineToMpv = savedLooksExo && isMpv

        val match = (if (saved.displayName.isNotBlank()) {
            subList.firstOrNull { it.label.equals(saved.displayName, ignoreCase = true) }
                ?: run {
                    // When multiple tracks share the same normalized title (e.g., "#1" and "#2: TG: [@ClipmateZone]"),
                    // translate MPV 1-based track IDs to ExoPlayer 0-based list ordinals so #1 never jumps to #2.
                    val ordinal = when {
                        crossEngineToExo && saved.trackIndex >= 1 -> saved.trackIndex - 1
                        crossEngineToMpv && saved.trackIndex >= 0 -> saved.trackIndex
                        !isMpv && saved.trackIndex >= 0 -> saved.trackIndex
                        isMpv && saved.trackIndex >= 1 -> saved.trackIndex - 1
                        else -> -1
                    }
                    val ordinalCandidate = subList.getOrNull(ordinal)
                    if (ordinalCandidate != null && savedNorm.isNotBlank() &&
                        normalizeTrackName(ordinalCandidate.label).equals(savedNorm, ignoreCase = true)
                    ) {
                        ordinalCandidate
                    } else {
                        subList.firstOrNull {
                            savedNorm.isNotBlank() && normalizeTrackName(it.label).equals(savedNorm, ignoreCase = true)
                        }
                    }
                }
        } else null) ?: if (!crossEngineToExo && !crossEngineToMpv) {
            subList.firstOrNull { it.trackIndex == saved.trackIndex && saved.trackIndex >= 0 }
        } else {
            val mappedOrdinal = if (crossEngineToExo && saved.trackIndex >= 1) saved.trackIndex - 1 else saved.trackIndex
            subList.getOrNull(mappedOrdinal)
        }
        if (match != null) {
            appliedSubtitleOverrideForUri = uriKey
            if (!match.selected) {
                selectTrack(C.TRACK_TYPE_TEXT, match.groupIndex, match.trackIndex, persistOverride = false)
            }
        }
    }

    private fun selectTrack(
        trackType: Int,
        groupIndex: Int,
        trackIndex: Int,
        persistOverride: Boolean = true
    ) {
        if (persistOverride && trackType == C.TRACK_TYPE_AUDIO) {
            currentUriState?.toString()?.takeIf { it.isNotBlank() }?.let { uriKey ->
                val listOrdinal = audioTrackOptionsState
                    .indexOfFirst { it.groupIndex == groupIndex && it.trackIndex == trackIndex }
                val chosenLabel = audioTrackOptionsState
                    .getOrNull(listOrdinal)
                    ?.label
                    .orEmpty()
                AppSettings.setVideoAudioTrackOverride(uriKey, trackIndex, chosenLabel, listOrdinal)
                appliedAudioOverrideForUri = uriKey
            }
        }
        if (persistOverride && trackType == C.TRACK_TYPE_TEXT) {
            currentUriState?.toString()?.takeIf { it.isNotBlank() }?.let { uriKey ->
                val chosenLabel = subtitleTrackOptionsState
                    .firstOrNull { it.groupIndex == groupIndex && it.trackIndex == trackIndex }
                    ?.label
                    .orEmpty()
                AppSettings.setVideoSubtitleOverride(
                    videoKey = uriKey,
                    uriString = "",
                    displayName = chosenLabel,
                    trackIndex = trackIndex,
                    disabled = false
                )
                appliedSubtitleOverrideForUri = uriKey
            }
        }
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            when (trackType) {
                C.TRACK_TYPE_AUDIO -> MpvEngineController.selectAudioTrack(trackIndex)
                C.TRACK_TYPE_TEXT -> {
                    MpvEngineController.selectSubtitleTrack(trackIndex)
                    if (persistOverride) {
                        AppSettings.setSubtitlesEnabled(true)
                    }
                }
            }
            return
        }
        val selector = trackSelector ?: return
        val currentTracks = exoPlayer?.currentTracks ?: return
        val group = currentTracks.groups.getOrNull(groupIndex) ?: return
        if (trackIndex !in 0 until group.length) return
        if (trackType == C.TRACK_TYPE_AUDIO && !group.isTrackSupported(trackIndex)) {
            Toast.makeText(this, "Switching to MPV engine to play this audio codec", Toast.LENGTH_SHORT).show()
            val curPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: currentPositionMsState
            val wasPlaying = exoPlayer?.playWhenReady ?: isPlayingState
            switchEngineInternal(PlaybackEngineMode.MPV, curPos, wasPlaying)
            return
        }
        val builder = selector.parameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .clearOverridesOfType(trackType)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
        selector.setParameters(builder.build())
        if (trackType == C.TRACK_TYPE_AUDIO) {
            audioTrackOptionsState = audioTrackOptionsState.map {
                it.copy(selected = it.groupIndex == groupIndex && it.trackIndex == trackIndex)
            }
            val ch = group.getTrackFormat(trackIndex).channelCount
            if (ch > 0) {
                channelLayoutTextState = when (ch) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> "${ch}ch"
                }
            }
        }
        if (persistOverride && trackType == C.TRACK_TYPE_TEXT) {
            AppSettings.setSubtitlesEnabled(true)
        }
    }

    private fun disableTrackType(trackType: Int) {
        if (trackType == C.TRACK_TYPE_TEXT) {
            AppSettings.setSubtitlesEnabled(false)
            com.cmstudio.player.diagnostics.MpvxTelemetry.logEvent(
                "subtitle_global_off",
                mapOf("engine" to activeEngineMode.name)
            )
            currentUriState?.toString()?.takeIf { it.isNotBlank() }?.let { uriKey ->
                AppSettings.setVideoSubtitleOverride(videoKey = uriKey, disabled = true)
                appliedSubtitleOverrideForUri = uriKey
            }
        }
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            if (trackType == C.TRACK_TYPE_TEXT) {
                MpvEngineController.disableSubtitles()
            }
            return
        }
        val selector = trackSelector ?: return
        selector.setParameters(
            selector.parameters.buildUpon()
                .clearOverridesOfType(trackType)
                .setTrackTypeDisabled(trackType, true)
                .build()
        )
    }

    private fun applySubtitleStyling(subtitleView: SubtitleView?) {
        val overrideAss = AppSettings.subOverrideAssMode.value
        val scaleByWindow = AppSettings.subScaleByWindow.value
        val controlsVisible = playerControlsVisibleState && !isInPictureInPictureMode
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            MpvEngineController.applySubtitleStyle(
                fontSizeSp = AppSettings.subtitleFontSize.value,
                colorArgb = AppSettings.subtitleColor.value,
                bgArgb = AppSettings.subtitleBackground.value,
                bgOpacity = AppSettings.subtitleBgOpacity.value,
                bottomPaddingDp = AppSettings.subtitleBottomPaddingDp.value,
                bold = AppSettings.subtitleBold.value,
                italic = AppSettings.subtitleItalic.value,
                alignment = AppSettings.subtitleAlignment.value,
                overrideAssMode = overrideAss,
                scaleByWindow = scaleByWindow,
                edgeType = AppSettings.subtitleEdgeType.value,
                controlsVisible = controlsVisible
            )
        }
        subtitleView ?: return
        val fgArgb = (AppSettings.subtitleColor.value or 0xFF000000L).toInt()
        val baseBg = AppSettings.subtitleBackground.value.toInt() and 0x00FFFFFF
        val alphaByte = ((AppSettings.subtitleBgOpacity.value.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF) shl 24
        val bgArgb = alphaByte or baseBg
        val edgeType = when (AppSettings.subtitleEdgeType.value) {
            "OUTLINE" -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
            "RAISED" -> CaptionStyleCompat.EDGE_TYPE_RAISED
            "DEPRESSED" -> CaptionStyleCompat.EDGE_TYPE_DEPRESSED
            "NONE" -> CaptionStyleCompat.EDGE_TYPE_NONE
            else -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        }
        val customFontPath = AppSettings.subtitleCustomFontUri.value.takeIf { it.isNotBlank() }
        val baseTypeface = when {
            customFontPath == null -> Typeface.DEFAULT
            customFontPath == cachedCustomFontPath -> cachedCustomFontTypeface ?: Typeface.DEFAULT
            else -> {
                if (customFontJob?.isActive != true) {
                    customFontJob = lifecycleScope.launch(Dispatchers.IO) {
                        val loadedTf = runCatching { Typeface.createFromFile(File(customFontPath)) }.getOrNull()
                        cachedCustomFontPath = customFontPath
                        cachedCustomFontTypeface = loadedTf
                        withContext(Dispatchers.Main) {
                            applySubtitleStyling(playerView?.subtitleView)
                        }
                    }
                }
                Typeface.DEFAULT
            }
        }
        val bold = AppSettings.subtitleBold.value
        val italic = AppSettings.subtitleItalic.value
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val typeface = Typeface.create(baseTypeface, style)
        subtitleView.textAlignment = when (AppSettings.subtitleAlignment.value) {
            "LEFT" -> View.TEXT_ALIGNMENT_TEXT_START
            "RIGHT" -> View.TEXT_ALIGNMENT_TEXT_END
            else -> View.TEXT_ALIGNMENT_CENTER
        }
        subtitleView.setApplyEmbeddedStyles(overrideAss == "NO")
        subtitleView.setStyle(
            CaptionStyleCompat(fgArgb, bgArgb, Color.TRANSPARENT, edgeType, Color.BLACK, typeface)
        )
        val windowScale = if (scaleByWindow) {
            (resources.displayMetrics.heightPixels.coerceAtLeast(480) / 1080f).coerceIn(0.75f, 1.85f)
        } else 1f
        subtitleView.setFixedTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (AppSettings.subtitleFontSize.value.coerceIn(12f, 44f) * windowScale).coerceIn(12f, 56f)
        )
        val effectiveBottomPadDp = AppSettings.subtitleBottomPaddingDp.value + if (controlsVisible) 78 else 0
        subtitleView.setBottomPaddingFraction((effectiveBottomPadDp / 400f).coerceIn(0.02f, 0.42f))
    }

    private fun applyAspectAndSurfaceZoom() {
        val viewportW = surfaceContainer?.width?.takeIf { it > 0 }
            ?: mpvSurfaceView?.width?.takeIf { it > 0 }
            ?: playerView?.width?.takeIf { it > 0 }
            ?: resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val viewportH = surfaceContainer?.height?.takeIf { it > 0 }
            ?: mpvSurfaceView?.height?.takeIf { it > 0 }
            ?: playerView?.height?.takeIf { it > 0 }
            ?: resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val normalizedAspect = PlayerGeometryMath.normalizeAspectMode(currentAspectRatioMode)
        val effectiveScale = PlayerGeometryMath.resolveEffectiveZoomScale(
            aspectMode = normalizedAspect,
            zoomScale = zoomScaleState,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            viewportW = viewportW,
            viewportH = viewportH,
            naturalVideoAspect = naturalVideoAspect
        )

        if (activeEngineMode == PlaybackEngineMode.MPV) {
            val normX = (panOffsetXState / viewportW.toFloat()).coerceIn(-0.8f, 0.8f)
            val normY = (panOffsetYState / viewportH.toFloat()).coerceIn(-0.8f, 0.8f)
            MpvEngineController.applyVideoGeometry(
                aspectMode = normalizedAspect,
                zoomScale = effectiveScale,
                panNormX = normX,
                panNormY = normY,
                mirrored = isMirroredState,
                flippedVertical = isFlippedVerticalState
            )
            return
        }

        val pv = playerView ?: return
        pv.setBackgroundColor(Color.TRANSPARENT)
        pv.setShutterBackgroundColor(Color.TRANSPARENT)
        // Must be false so the zoomed SurfaceView can extend beyond the PlayerView bounds (edge-to-edge zoom)
        pv.clipChildren = false
        pv.clipToPadding = false
        // Expand PlayerView layout to full display metrics so there are no side black bars
        val lp = pv.layoutParams
        if (lp != null && (lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.MATCH_PARENT)) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT
            pv.layoutParams = lp
        }
        val contentFrame = pv.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)
        contentFrame?.apply {
            clipChildren = false
            clipToPadding = false
            clipToOutline = false
            setBackgroundColor(Color.TRANSPARENT)
        }

        val renderPlan = PlayerGeometryMath.resolveNativeZoomRenderPlan(
            aspectMode = normalizedAspect,
            effectiveScale = effectiveScale,
            viewportW = viewportW,
            viewportH = viewportH,
            naturalVideoAspect = naturalVideoAspect
        )
        val targetResizeMode = when (renderPlan.resizeBehavior) {
            ExoResizeBehavior.ZOOM_CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            ExoResizeBehavior.FILL_STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            ExoResizeBehavior.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val modeChanged = pv.resizeMode != targetResizeMode
        if (modeChanged) {
            pv.resizeMode = targetResizeMode
        }
        contentFrame?.setAspectRatio(renderPlan.aspectRatio)
        if (modeChanged) {
            pv.requestLayout()
            contentFrame?.requestLayout()
        }

        // Apply residual zoom strictly on videoSurfaceView while RESIZE_MODE_ZOOM expands
        // exo_content_frame & SurfaceView bounds across the full display (preventing ColorOS 16:9 side borders at 400% zoom).
        val surface = pv.videoSurfaceView ?: return
        surface.clipToOutline = false
        surface.clipBounds = null
        val flipX = if (isMirroredState) -1f else 1f
        val flipY = if (isFlippedVerticalState) -1f else 1f
        surface.scaleX = renderPlan.residualSurfaceScale * flipX
        surface.scaleY = renderPlan.residualSurfaceScale * flipY
        val (renderedW, renderedH) = if (renderPlan.resizeBehavior == ExoResizeBehavior.FILL_STRETCH) {
            (viewportW.toFloat() * effectiveScale) to (viewportH.toFloat() * effectiveScale)
        } else {
            val (fitW, fitH) = PlayerGeometryMath.computeFittedFrameSize(
                viewportW.toFloat(),
                viewportH.toFloat(),
                renderPlan.aspectRatio
            )
            (fitW * effectiveScale) to (fitH * effectiveScale)
        }
        val (tx, ty) = if (effectiveScale > 1.0f || renderPlan.resizeBehavior == ExoResizeBehavior.ZOOM_CROP) {
            PlayerGeometryMath.computeClampedPanTranslation(
                panX = panOffsetXState,
                panY = panOffsetYState,
                renderedW = renderedW,
                renderedH = renderedH,
                viewportW = viewportW.toFloat(),
                viewportH = viewportH.toFloat()
            )
        } else {
            0f to 0f
        }
        surface.translationX = tx
        surface.translationY = ty
    }

    private fun scheduleGesturePrefsFlush() {
        ambientAuraHandler.removeCallbacks(gesturePrefsFlushRunnable)
        ambientAuraHandler.postDelayed(gesturePrefsFlushRunnable, 180L)
    }

    private fun flushPendingGesturePrefs() {
        ambientAuraHandler.removeCallbacks(gesturePrefsFlushRunnable)
        pendingBoostPrefValue?.let { v ->
            pendingBoostPrefValue = null
            if (AppSettings.audioBoost.value != v) AppSettings.setAudioBoost(v)
        }
        pendingBrightPrefValue?.let { b ->
            pendingBrightPrefValue = null
            AppSettings.setSavedPlayerBrightness(b)
        }
        pendingZoomPrefValue?.let { z ->
            pendingZoomPrefValue = null
            AppSettings.setSavedPinchZoomScale(z)
        }
    }

    private fun isSystemOrBoostMuted(overrideBoostPct: Float? = null): Boolean {
        val boostVal = overrideBoostPct ?: AppSettings.audioBoost.value.toFloat()
        if (boostVal <= 0.5f) return true
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - cachedSysMutedAtMs < 1_000L && cachedSysMutedAtMs > 0L) {
            return cachedSysMuted
        }
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val sysVol = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        val sysMuted = runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        val muted = sysVol <= 0 || sysMuted
        cachedSysMuted = muted
        cachedSysMutedAtMs = nowMs
        return muted
    }

    private fun invalidateSystemMuteCache() {
        cachedSysMutedAtMs = 0L
    }

    private fun resolveInitialMpvVolumePct(): Int {
        val maxCap = AppSettings.volumeBoostCapPct.value.coerceIn(100, 200)
        return AppSettings.audioBoost.value.coerceIn(0, maxCap)
    }

    private fun syncExoAudioOffloadForMute(muted: Boolean) {
        val selector = trackSelector ?: return
        val desiredMode = if (AppSettings.audioOffload.value && !muted) {
            androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val currentMode = selector.parameters.audioOffloadPreferences.audioOffloadMode
        if (currentMode != desiredMode) {
            selector.setParameters(
                selector.buildUponParameters()
                    .setAudioOffloadPreferences(
                        androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(desiredMode)
                            .build()
                    )
            )
        }
    }

    private fun applyVolumeAndBoost(volPct: Float) {
        val maxCap = AppSettings.volumeBoostCapPct.value.coerceIn(100, 200).toFloat()
        val clamped = volPct.coerceIn(0f, maxCap)
        val shouldMute = clamped <= 0.5f
        val roundedInt = clamped.roundToInt()
        pendingBoostPrefValue = roundedInt
        invalidateSystemMuteCache()
        scheduleGesturePrefsFlush()
        if (activeEngineMode == PlaybackEngineMode.NATIVE) {
            exoPlayer?.volume = if (shouldMute) 0f else 1f
            syncExoAudioOffloadForMute(shouldMute)
        } else {
            MpvEngineController.setMuted(shouldMute)
        }
        val appCtx = applicationContext
        val systemRatio = (clamped / 100f).coerceIn(0f, 1f)
        val gen = audioFxGeneration.get()
        if (!audioFxExecutor.isShutdown) {
            runCatching {
                audioFxExecutor.execute {
                    if (isDestroyed || audioFxGeneration.get() != gen) return@execute
                    val audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@execute
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val targetStreamVol = (systemRatio * maxVol).roundToInt().coerceIn(0, maxVol)
                    val currentStreamVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(-1)
                    if (currentStreamVol != targetStreamVol) {
                        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStreamVol, 0) }
                    }
                }
            }
        }
        applyAudioEffects(activeAudioSessionId, clamped)
    }

    private fun releaseAudioEffectsLocked() {
        synchronized(audioFxLock) {
            runCatching { dynamicsProcessing?.release() }
            dynamicsProcessing = null
            runCatching { equalizer?.release() }
            equalizer = null
            runCatching { loudnessEnhancer?.release() }
            loudnessEnhancer = null
            boundVideoAudioSessionId = C.AUDIO_SESSION_ID_UNSET
        }
    }

    private fun applyAudioEffects(sessionId: Int, overrideVolPct: Float? = null) {
        val boostCap = AppSettings.volumeBoostCapPct.value.coerceIn(100, 200)
        val normalize = AppSettings.volumeNormalization.value
        val eqPreset = AppSettings.eqPreset.value
        val eqCustomCsv = AppSettings.eqCustomBandsDb.value
        val channelMode = AppSettings.audioChannelMode.value
        val nightMode = AppSettings.nightModeCompressor.value
        val boostVal = overrideVolPct ?: AppSettings.audioBoost.value.toFloat()
        val shouldMute = boostVal <= 0.5f || isSystemOrBoostMuted(boostVal)
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            val boostPct = if (shouldMute) 0 else boostVal.roundToInt().coerceIn(0, boostCap)
            val eqBands = EqualizerPresetsCatalog.bandsForPreset(eqPreset, eqCustomCsv)
            MpvEngineController.applyAudioEffects(
                boostPct = boostPct,
                eqBandsDb = eqBands,
                channelMode = channelMode,
                nightCompressor = nightMode,
                normalizeVolume = normalize,
                boostCapPct = boostCap
            )
            return
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            exoPlayer?.volume = if (shouldMute) 0f else 1f
            syncExoAudioOffloadForMute(shouldMute)
        } else {
            runOnUiThread {
                exoPlayer?.volume = if (shouldMute) 0f else 1f
                syncExoAudioOffloadForMute(shouldMute)
            }
        }
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        val boostPct = boostVal.coerceIn(0f, boostCap.toFloat())
        val bandGainsDb = EqualizerPresetsCatalog.bandsForPreset(eqPreset, eqCustomCsv)
        val gen = audioFxGeneration.get()
        if (audioFxExecutor.isShutdown) return
        runCatching {
            audioFxExecutor.execute {
                if (isDestroyed || audioFxGeneration.get() != gen) return@execute
                // Execute all AudioFlinger/mediaserver Binder IPC off the Main thread to prevent Input Dispatching ANRs.
                synchronized(audioFxLock) {
                    if (isDestroyed || audioFxGeneration.get() != gen) return@synchronized
                    if (boundVideoAudioSessionId != sessionId) {
                        runCatching { dynamicsProcessing?.release() }
                        dynamicsProcessing = null
                        runCatching { equalizer?.release() }
                        equalizer = null
                        runCatching { loudnessEnhancer?.release() }
                        loudnessEnhancer = null
                        boundVideoAudioSessionId = sessionId
                    }

                    // Never attach/enable positive DSP gain (LoudnessEnhancer/EQ/Limiter) while muted;
                    // Qualcomm AudioFlinger/offload can otherwise leak a brief unmuted startup burst.
                    if (shouldMute) {
                        runCatching {
                            loudnessEnhancer?.setTargetGain(0)
                            loudnessEnhancer?.enabled = false
                        }
                        runCatching { equalizer?.enabled = false }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            runCatching { dynamicsProcessing?.enabled = false }
                        }
                        return@synchronized
                    }

                    try {
                        if (boostPct > 100f) {
                            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(sessionId).also { loudnessEnhancer = it }
                            val gainMb = (((boostPct - 100f) / 100f) * 1500f).roundToInt().coerceIn(0, 1500)
                            enhancer.setTargetGain(gainMb)
                            enhancer.enabled = true
                        } else {
                            loudnessEnhancer?.enabled = false
                        }
                    } catch (_: Throwable) {
                    }

                    try {
                        val eq = equalizer ?: Equalizer(0, sessionId).also { equalizer = it }
                        eq.enabled = true
                        val bands = eq.numberOfBands.toInt()
                        val minLv = eq.bandLevelRange[0]
                        val maxLv = eq.bandLevelRange[1]
                        for (b in 0 until bands) {
                            val targetDb = bandGainsDb.getOrElse((b * 5) / bands.coerceAtLeast(1)) { 0f }
                            val ratio = (targetDb / 12f).coerceIn(-1f, 1f)
                            val level: Short = if (ratio >= 0f) {
                                (ratio * maxLv).roundToInt().toShort()
                            } else {
                                (-ratio * minLv).roundToInt().toShort()
                            }
                            eq.setBandLevel(b.toShort(), level.coerceIn(minLv, maxLv))
                        }
                    } catch (_: Throwable) {
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        try {
                            if (nightMode || normalize) {
                                val dp = dynamicsProcessing ?: run {
                                    val cfg = DynamicsProcessing.Config.Builder(
                                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                                        2, true, 0, true, 1, false, 0, true
                                    ).build()
                                    DynamicsProcessing(0, sessionId, cfg).also { dynamicsProcessing = it }
                                }
                                val limiter = if (nightMode) {
                                    DynamicsProcessing.Limiter(true, true, 0, 10f, 60f, 4f, -4f, 4f)
                                } else {
                                    DynamicsProcessing.Limiter(true, true, 0, 18f, 160f, 2.2f, -10f, 3f)
                                }
                                dp.setLimiterAllChannelsTo(limiter)
                                dp.enabled = true
                            } else {
                                dynamicsProcessing?.enabled = false
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    private fun applyRefreshRateHint(fps: Float, enabled: Boolean) {
        val surface = if (activeEngineMode == PlaybackEngineMode.MPV) {
            mpvSurfaceView?.holder?.surface
        } else {
            (playerView?.videoSurfaceView as? SurfaceView)?.holder?.surface
        } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                if (enabled && fps > 1f) {
                    surface.setFrameRate(fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
                } else {
                    surface.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun toggleAutoCrop() {
        if (autoCropActiveState) {
            autoCropActiveState = false
            MpvEngineController.setVideoCrop("")
            zoomScaleState = 1.0f
            panOffsetXState = 0f
            panOffsetYState = 0f
            Toast.makeText(this, "Auto-Crop cleared", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = currentUriState ?: return
        lifecycleScope.launch {
            val detected = withContext(Dispatchers.IO) {
                val samples = mutableListOf<com.cmstudio.player.player.AutoCropEdges>()
                val mpvBmp = if (activeEngineMode == PlaybackEngineMode.MPV) {
                    runCatching { MpvEngineController.grabFrameBitmap() }.getOrNull()
                } else null
                if (mpvBmp != null) {
                    com.cmstudio.player.player.AutoCropAnalyzer.analyzeFrame(mpvBmp)?.let { samples += it }
                    mpvBmp.recycle()
                }
                if (samples.isEmpty()) {
                    val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                    if (scheme != "http" && scheme != "https" && scheme != "rtsp" && scheme != "rtmp") {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(applicationContext, uri)
                            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            val probeFracs = listOf(0.18f, 0.45f, 0.72f)
                            probeFracs.forEach { frac ->
                                val timeUs = ((durMs * frac).toLong() * 1000L).coerceAtLeast(0L)
                                val frame = runCatching {
                                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                }.getOrNull()
                                if (frame != null) {
                                    com.cmstudio.player.player.AutoCropAnalyzer.analyzeFrame(frame)?.let { samples += it }
                                    frame.recycle()
                                }
                            }
                        } catch (_: Throwable) {
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }
                }
                if (samples.size >= 3) {
                    com.cmstudio.player.player.AutoCropAnalyzer.combine(samples)
                } else {
                    samples.firstOrNull { it.hasCrop }
                }
            }
            if (isDestroyed || currentUriState != uri) return@launch
            if (detected == null || !detected.hasCrop) {
                Toast.makeText(this@ModernPlayerActivity, "No black bars detected on current video", Toast.LENGTH_SHORT).show()
                return@launch
            }
            autoCropActiveState = true
            if (activeEngineMode == PlaybackEngineMode.MPV && videoWidthPx > 0 && videoHeightPx > 0) {
                val spec = com.cmstudio.player.player.AutoCropAnalyzer.formatMpvVideoCrop(detected, videoWidthPx, videoHeightPx)
                if (spec.isNotBlank()) MpvEngineController.setVideoCrop(spec)
            } else {
                zoomScaleState = com.cmstudio.player.player.AutoCropAnalyzer.computeNormalizedZoom(detected)
            }
            Toast.makeText(this@ModernPlayerActivity, "Auto-Crop: ${detected.toDisplaySummary()}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureLosslessScreenshot() {
        val includeSubs = AppSettings.includeSubtitlesInScreenshot.value
        val captureMpvGrabAsync: () -> Unit = {
            lifecycleScope.launch {
                val rawBmp = withContext(Dispatchers.IO) { MpvEngineController.grabFrameBitmap() }
                if (!isActive) {
                    rawBmp?.recycle()
                    return@launch
                }
                if (rawBmp != null) saveBitmapToGallery(rawBmp)
                else Toast.makeText(this@ModernPlayerActivity, "Video surface is not ready", Toast.LENGTH_SHORT).show()
            }
        }
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            if (!includeSubs) {
                captureMpvGrabAsync()
                return
            }
            val sv = mpvSurfaceView
            if (sv != null && sv.holder.surface.isValid && sv.width > 0 && sv.height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val bitmap = try {
                    Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888)
                } catch (_: OutOfMemoryError) {
                    Toast.makeText(this, "Not enough memory for screenshot", Toast.LENGTH_SHORT).show()
                    captureMpvGrabAsync()
                    return
                } catch (_: Throwable) {
                    captureMpvGrabAsync()
                    return
                }
                try {
                    PixelCopy.request(
                        sv,
                        bitmap,
                        { copyResult ->
                            if (isDestroyed || isFinishing) {
                                bitmap.recycle()
                                return@request
                            }
                            if (copyResult == PixelCopy.SUCCESS) {
                                saveBitmapToGallery(bitmap)
                            } else {
                                bitmap.recycle()
                                captureMpvGrabAsync()
                            }
                        },
                        ambientAuraHandler
                    )
                } catch (_: Throwable) {
                    bitmap.recycle()
                    captureMpvGrabAsync()
                }
            } else {
                captureMpvGrabAsync()
            }
            return
        }

        val pv = playerView ?: return
        val surfaceView = pv.videoSurfaceView as? SurfaceView
        val textureView = pv.videoSurfaceView as? TextureView

        val compositeSubtitlesIfRequested: (Bitmap) -> Unit = { bmp ->
            if (includeSubs) {
                pv.subtitleView?.takeIf { it.visibility == View.VISIBLE && it.width > 0 && it.height > 0 }?.let { sub ->
                    val canvas = android.graphics.Canvas(bmp)
                    val sx = bmp.width.toFloat() / sub.width.toFloat().coerceAtLeast(1f)
                    val sy = bmp.height.toFloat() / sub.height.toFloat().coerceAtLeast(1f)
                    canvas.scale(sx, sy)
                    sub.draw(canvas)
                }
            }
            saveBitmapToGallery(bmp)
        }

        if (surfaceView != null && surfaceView.holder.surface.isValid && surfaceView.width > 0 && surfaceView.height > 0) {
            val bitmap = try {
                Bitmap.createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                Toast.makeText(this, "Not enough memory for screenshot", Toast.LENGTH_SHORT).show()
                return
            } catch (_: Throwable) {
                Toast.makeText(this, "Video surface is not ready", Toast.LENGTH_SHORT).show()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    PixelCopy.request(
                        surfaceView,
                        bitmap,
                        { copyResult ->
                            if (isDestroyed || isFinishing) {
                                bitmap.recycle()
                                return@request
                            }
                            if (copyResult == PixelCopy.SUCCESS) {
                                compositeSubtitlesIfRequested(bitmap)
                            } else {
                                bitmap.recycle()
                                Toast.makeText(this, "Frame capture failed (code $copyResult)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        ambientAuraHandler
                    )
                } catch (_: Throwable) {
                    bitmap.recycle()
                    Toast.makeText(this, "Video surface is not ready", Toast.LENGTH_SHORT).show()
                }
            } else {
                bitmap.recycle()
            }
        } else if (textureView != null && textureView.isAvailable) {
            val bitmap = textureView.getBitmap()
            if (bitmap != null) {
                compositeSubtitlesIfRequested(bitmap)
            } else {
                Toast.makeText(this, "Unable to read video frame", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Video surface is not ready", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToGallery(bitmap: Bitmap) {
        val nowDate = Date()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(nowDate)
        val dateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(nowDate)
        val formatPref = AppSettings.screenshotFormat.value
        val quality = if (formatPref == "PNG") {
            ((9 - AppSettings.pngCompressionLevel.value.coerceIn(0, 9)) * 10 + 10).coerceIn(10, 100)
        } else {
            AppSettings.screenshotQuality.value.coerceIn(60, 100)
        }
        val folderName = AppSettings.screenshotFolder.value
            .replace("/", "")
            .replace("..", "")
            .trim()
            .ifBlank { "MPVX Screenshots" }
        val (ext, mime, compressFmt) = when (formatPref) {
            "JPEG" -> Triple("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
            "WEBP" -> Triple(
                "webp",
                "image/webp",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
            )
            else -> Triple("png", "image/png", Bitmap.CompressFormat.PNG)
        }
        val fileName = ScreenshotTemplateFormatter.formatFilename(
            template = AppSettings.screenshotFilenameTemplate.value,
            videoTitle = videoTitleState,
            timestampText = timestamp,
            dateText = dateText,
            extension = ext
        )
        if (isDestroyed || isFinishing) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        val appCtx = applicationContext
        val job = lifecycleScope.launch {
            val savedError = withContext(Dispatchers.IO) {
                var pendingUri: Uri? = null
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Images.Media.MIME_TYPE, mime)
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folderName")
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                        val uri = appCtx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("MediaStore insert returned null")
                        pendingUri = uri
                        val ok = appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                            bitmap.compress(compressFmt, quality, out)
                        } ?: throw IllegalStateException("Unable to open gallery output stream")
                        if (!ok) throw IllegalStateException("Image encoding failed")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        appCtx.contentResolver.update(uri, values, null, null)
                        pendingUri = null
                    } else {
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), folderName)
                        dir.mkdirs()
                        val ok = FileOutputStream(File(dir, fileName)).use { out ->
                            bitmap.compress(compressFmt, quality, out)
                        }
                        if (!ok) throw IllegalStateException("Image encoding failed")
                    }
                    null
                } catch (e: Exception) {
                    pendingUri?.let { orphan -> runCatching { appCtx.contentResolver.delete(orphan, null, null) } }
                    e.localizedMessage ?: "Unknown save error"
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }
            if (!isActive) return@launch
            if (savedError == null) {
                screenshotSuccessText = "Saved: $fileName"
                screenshotEventCounter++
            } else {
                Toast.makeText(this@ModernPlayerActivity, "Save failed: $savedError", Toast.LENGTH_SHORT).show()
            }
        }
        job.invokeOnCompletion { cause ->
            if (cause != null && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun applyOrientationPreference(mode: String) {
        requestedOrientation = when (mode) {
            "Landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            "Reverse Landscape" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            "Sensor Landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "Portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "Reverse Portrait" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            "Sensor Portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "Auto", "Auto-Rotate", "Match Video" -> {
                val effAspect: Double? = if (activeEngineMode == PlaybackEngineMode.MPV) {
                    MpvEngineController.getVideoOutAspect() ?: if (hasResolvedVideoSize && videoWidthPx > 0 && videoHeightPx > 0) {
                        videoWidthPx.toDouble() / videoHeightPx.toDouble()
                    } else null
                } else {
                    if (hasResolvedVideoSize && videoWidthPx > 0 && videoHeightPx > 0) {
                        videoWidthPx.toDouble() / videoHeightPx.toDouble()
                    } else if (hasResolvedVideoSize && naturalVideoAspect > 0f) {
                        naturalVideoAspect.toDouble()
                    } else null
                }
                if (effAspect == null || effAspect <= 0.0) {
                    val stickyLandscape = lastResolvedIsLandscape
                        ?: PlaybackEngineResolver.isNetworkStreamUri(currentUriState?.toString().orEmpty())
                    if (stickyLandscape) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                } else if (effAspect > 1.0) {
                    lastResolvedIsLandscape = true
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    lastResolvedIsLandscape = false
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                }
            }
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun updatePipAspectParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                setPictureInPictureParams(buildPipParams())
            } catch (_: Throwable) {
            }
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(): PictureInPictureParams {
        val rawAspect = when {
            naturalVideoAspect > 0.05f -> naturalVideoAspect
            videoHeightPx > 0 -> videoWidthPx.toFloat() / videoHeightPx.toFloat()
            else -> 16f / 9f
        }
        // Android mandates PiP ratio strictly between 1/2.39 and 2.39/1
        val clamped = rawAspect.coerceIn(0.42f, 2.38f)
        val num = (clamped * 1000).roundToInt()
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(num, 1000))
            .setActions(buildPipRemoteActions())

        val activeSurfaceView = if (activeEngineMode == PlaybackEngineMode.MPV) mpvSurfaceView else playerView?.videoSurfaceView
        activeSurfaceView?.let { surface ->
            if (surface.isAttachedToWindow && surface.width > 0 && surface.height > 0) {
                val rect = Rect()
                surface.getGlobalVisibleRect(rect)
                if (!rect.isEmpty) {
                    builder.setSourceRectHint(rect)
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(AppSettings.autoPiP.value && isPlayingState)
        }
        return builder.build()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipRemoteActions(): List<RemoteAction> {
        val stepFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val replayIntent = PendingIntent.getBroadcast(
            this, 201, Intent(ACTION_PIP_REPLAY).setPackage(packageName), stepFlags
        )
        val playPauseIntent = PendingIntent.getBroadcast(
            this, 202, Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName), stepFlags
        )
        val forwardIntent = PendingIntent.getBroadcast(
            this, 203, Intent(ACTION_PIP_FORWARD).setPackage(packageName), stepFlags
        )
        val replayAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_rew),
            "Rewind",
            "Rewind",
            replayIntent
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPlayingState) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlayingState) "Pause" else "Play",
            if (isPlayingState) "Pause" else "Play",
            playPauseIntent
        )
        val forwardAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_ff),
            "Forward",
            "Forward",
            forwardIntent
        )
        return listOf(replayAction, playPauseAction, forwardAction)
    }

    private fun enterPiPMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            try {
                isInPipState = enterPictureInPictureMode(buildPipParams())
            } catch (_: Throwable) {
                isInPipState = false
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isActivityInForeground = true
        MediaPlaybackService.detachVideoPlayer(this, activeVideoPlayerForService())
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            hideSystemUI()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (AppSettings.autoPiP.value && isPlayingState && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            enterPiPMode()
        }
    }

    override fun onResume() {
        super.onResume()
        isActivityInForeground = true
        MediaPlaybackService.detachVideoPlayer(this, activeVideoPlayerForService())
        hideSystemUI()
        if (activeEngineMode == PlaybackEngineMode.NATIVE) {
            playerView?.let { pv ->
                pv.onResume()
                val p = exoPlayer
                if (p != null) {
                    if (pv.player !== p) {
                        pv.player = p
                    }
                    if (nativeWasStopped && p.playbackState == Player.STATE_READY && !p.isPlaying) {
                        p.seekTo(p.currentPosition)
                    }
                }
            }
        } else {
            mpvSurfaceView?.let { sv ->
                val surf = sv.holder.surface
                if (surf.isValid) {
                    if (MpvEngineController.isSameSurfaceAttached(surf)) {
                        if (sv.width > 0 && sv.height > 0) {
                            MpvEngineController.resizeSurface(sv.width, sv.height)
                        }
                    } else {
                        MpvEngineController.attachSurface(surf, sv.width, sv.height, this)
                    }
                }
            }
        }
        nativeWasStopped = false
    }

    override fun onPause() {
        super.onPause()
        flushPendingGesturePrefs()
        persistCurrentPlayback()
        if (activeEngineMode == PlaybackEngineMode.NATIVE) {
            playerView?.onPause()
        }
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip) {
            isActivityInForeground = false
        }
        if (!inPip && !AppSettings.backgroundPlayback.value) {
            if (activeEngineMode == PlaybackEngineMode.MPV) {
                MpvEngineController.pause()
            } else {
                exoPlayer?.pause()
            }
        } else if (!inPip && !isChangingConfigurations && !isFinishing &&
            AppSettings.backgroundPlayback.value && isPlayingState && activePlaybackError == null
        ) {
            // Promote while Activity is still foreground-eligible on Android 12–16 to prevent FGS start crashes
            val servicePlayer = activeVideoPlayerForService()
            val activelyPlaying = if (activeEngineMode == PlaybackEngineMode.MPV) {
                MpvEngineController.snapshot.value.isPlaying
            } else {
                exoPlayer?.let { p ->
                    p.playWhenReady &&
                        p.playbackState != Player.STATE_ENDED &&
                        p.playbackState != Player.STATE_IDLE
                } == true
            }
            if (servicePlayer != null && activelyPlaying &&
                MediaPlaybackService.attachedVideoPlayer !== servicePlayer
            ) {
                runCatching {
                    MediaPlaybackService.attachVideoPlayer(this, servicePlayer)
                }.onFailure { err ->
                    PlaybackDiagnosticsLog.warn("SERVICE", "LIFECYCLE", "Background handoff skipped: ${err.message}")
                }
            }
        }
    }

    override fun finish() {
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip) {
            isActivityInForeground = false
        }
        if (!inPip && !AppSettings.backgroundPlayback.value) {
            if (activeEngineMode == PlaybackEngineMode.MPV) {
                MpvEngineController.muteForTeardown()
            } else {
                exoPlayer?.volume = 0f
            }
        }
        super.finish()
    }

    override fun onStop() {
        super.onStop()
        val servicePlayer = activeVideoPlayerForService()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip && !isChangingConfigurations) {
            nativeWasStopped = true
            isActivityInForeground = false
            if (isFinishing || !AppSettings.backgroundPlayback.value) {
                MpvEngineController.pause()
                exoPlayer?.pause()
                if (isFinishing) {
                    MpvEngineController.muteForTeardown()
                    exoPlayer?.volume = 0f
                    MediaPlaybackService.detachVideoPlayer(this, servicePlayer)
                }
                return
            }
        }
        if (!inPip && !isChangingConfigurations && !isFinishing &&
            AppSettings.backgroundPlayback.value && servicePlayer != null && isPlayingState &&
            MediaPlaybackService.attachedVideoPlayer !== servicePlayer &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            runCatching {
                MediaPlaybackService.attachVideoPlayer(this, servicePlayer)
            }.onFailure { err ->
                PlaybackDiagnosticsLog.warn("SERVICE", "LIFECYCLE", "Background handoff skipped: ${err.message}")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (maybeForwardExternalAudioIntent(intent)) {
            finish()
            return
        }
        setIntent(intent)
        persistCurrentPlayback()
        parseAndLoadIntent(intent, rebuildPlayer = true)
    }

    private fun maybeForwardExternalAudioIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val extractedUri: Uri = when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                streamUri ?: com.cmstudio.player.ui.extractSharedDeepLinkToken(
                    intent.getStringExtra(Intent.EXTRA_TEXT)
                )?.let { token -> runCatching { Uri.parse(token) }.getOrNull() }
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return false

        val fromHome = intent.getBooleanExtra("from_home", false)
        val forceVideo = intent.getBooleanExtra(
            com.cmstudio.player.ui.music.AudioIntentHelper.EXTRA_FORCE_VIDEO_PLAYER,
            false
        )
        val hasQueueOrExtraAudio = !intent.getStringExtra("queue_token").isNullOrBlank() ||
            !intent.getStringArrayListExtra("queue_uris").isNullOrEmpty() ||
            !intent.getStringExtra("extra_audio_uri").isNullOrBlank()

        if (!com.cmstudio.player.ui.music.AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = extractedUri.toString(),
                scheme = extractedUri.scheme,
                mimeType = intent.type,
                fromHome = fromHome,
                forceVideoPlayer = forceVideo,
                hasQueueOrExtraAudio = hasQueueOrExtraAudio
            )
        ) {
            return false
        }

        if (com.cmstudio.player.ui.isPrivateAppFilePath(extractedUri.toString(), applicationInfo.dataDir)) {
            Toast.makeText(this, "Blocked access to private app file URI", Toast.LENGTH_SHORT).show()
            return true
        }

        val forward = Intent(this, com.cmstudio.player.ui.ModernHomeActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(extractedUri, intent.type)
            clipData = intent.clipData ?: android.content.ClipData.newRawUri("audio", extractedUri)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            listOf("video_title", "title", "name", "filename", Intent.EXTRA_TITLE, Intent.EXTRA_SUBJECT)
                .forEach { key ->
                    intent.getStringExtra(key)?.takeIf { it.isNotBlank() }?.let { putExtra(key, it) }
                }
            intent.getStringExtra("artist")?.takeIf { it.isNotBlank() }?.let { putExtra("artist", it) }
        }
        return runCatching {
            startActivity(forward)
            true
        }.getOrDefault(false)
    }

    private fun persistCurrentPlayback() {
        val uri = currentUriState ?: return
        val pos: Long
        val dur: Long
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            val snap = MpvEngineController.snapshot.value
            pos = snap.positionMs.coerceAtLeast(0L)
            dur = snap.durationMs.coerceAtLeast(0L)
        } else {
            val p = exoPlayer ?: return
            pos = p.currentPosition.coerceAtLeast(0L)
            dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        }
        if (pos > 0L || dur > 0L) {
            val appCtx = applicationContext
            val titleSnapshot = videoTitleState
            val rememberPosSnapshot = AppSettings.rememberPosition.value
            ioPersistScope.launch {
                PlaybackHistoryBridge.recordPlaybackAsync(
                    context = appCtx,
                    uri = uri,
                    title = titleSnapshot,
                    mimeType = "video/*",
                    positionMs = pos,
                    durationMs = dur,
                    rememberPosition = rememberPosSnapshot
                )
            }
        }
    }

    private fun captureStreamThumbnailFrameIfNeeded(uriStr: String, sourceUrlStr: String?) {
        val appCtx = applicationContext
        if (activeEngineMode == PlaybackEngineMode.MPV) {
            ioPersistScope.launch {
                val bmp = runCatching { MpvEngineController.grabFrameBitmap() }.getOrNull() ?: return@launch
                try {
                    com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, uriStr, bmp)
                    if (!sourceUrlStr.isNullOrBlank() && sourceUrlStr != uriStr) {
                        com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, sourceUrlStr, bmp)
                    }
                } finally {
                    runCatching { bmp.recycle() }
                }
            }
            return
        }
        val surfaceView = playerView?.videoSurfaceView as? SurfaceView
        val textureView = playerView?.videoSurfaceView as? TextureView
        if (surfaceView != null && surfaceView.holder.surface.isValid && surfaceView.width > 0 && surfaceView.height > 0) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            val targetW = surfaceView.width.coerceAtMost(480).coerceAtLeast(1)
            val targetH = ((surfaceView.height.toFloat() / surfaceView.width.toFloat()) * targetW)
                .toInt()
                .coerceAtLeast(1)
            val bmp = runCatching { Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
            try {
                PixelCopy.request(
                    surfaceView,
                    bmp,
                    { copyResult ->
                        if (copyResult == PixelCopy.SUCCESS) {
                            ioPersistScope.launch {
                                try {
                                    com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, uriStr, bmp)
                                    if (!sourceUrlStr.isNullOrBlank() && sourceUrlStr != uriStr) {
                                        com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, sourceUrlStr, bmp)
                                    }
                                } finally {
                                    runCatching { bmp.recycle() }
                                }
                            }
                        } else {
                            runCatching { bmp.recycle() }
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (_: Throwable) {
                runCatching { bmp.recycle() }
            }
        } else if (textureView != null && textureView.isAvailable && textureView.width > 0 && textureView.height > 0) {
            val targetW = textureView.width.coerceAtMost(480).coerceAtLeast(1)
            val targetH = ((textureView.height.toFloat() / textureView.width.toFloat()) * targetW)
                .toInt()
                .coerceAtLeast(1)
            val bmp = runCatching { textureView.getBitmap(targetW, targetH) }.getOrNull() ?: return
            ioPersistScope.launch {
                try {
                    com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, uriStr, bmp)
                    if (!sourceUrlStr.isNullOrBlank() && sourceUrlStr != uriStr) {
                        com.cmstudio.player.net.StreamThumbnailStore.saveCapturedFrame(appCtx, sourceUrlStr, bmp)
                    }
                } finally {
                    runCatching { bmp.recycle() }
                }
            }
        }
    }

    private fun triggerCurrentStreamDownload() {
        val currentUri = currentUriState
        val targetUrl = sourceStreamUrlState?.trim()?.takeIf { it.isNotEmpty() }
            ?: currentUri?.toString()?.trim().orEmpty()
        if (targetUrl.isEmpty()) {
            Toast.makeText(this, "No active stream URL to download", Toast.LENGTH_SHORT).show()
            return
        }
        val scheme = runCatching { Uri.parse(targetUrl).scheme?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (scheme !in setOf("http", "https")) {
            Toast.makeText(this, "Download is available for HTTP/HTTPS streams & videos", Toast.LENGTH_SHORT).show()
            return
        }
        val item = com.cmstudio.player.download.StreamDownloadManager.enqueueDownload(
            context = applicationContext,
            url = targetUrl,
            title = videoTitleState,
            artworkUrl = streamArtworkUrlState,
            headers = intentHttpHeadersState,
            qualityHeight = AppSettings.ytdlMaxHeight.value
        )
        if (item != null) {
            Toast.makeText(this, "Downloading '${item.title}' to Downloads/MPVX", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Could not start stream download", Toast.LENGTH_SHORT).show()
        }
    }

    private fun releaseEffectsAndPlayer() {
        boundAssSubtitleView = null
        boundAssHandlerObj = null
        try { assHandlerRef?.release() } catch (_: Throwable) {}
        assHandlerRef = null
        audioFxGeneration.incrementAndGet()
        if (!audioFxExecutor.isShutdown) {
            runCatching { audioFxExecutor.execute { releaseAudioEffectsLocked() } }
        }
        activeAudioSessionId = C.AUDIO_SESSION_ID_UNSET
        lastExoHadEffects = false
        lastExoEffectSignature = "0,0,0,0,0,0"
        try { exoPlayer?.release() } catch (_: Throwable) {}
        exoPlayer = null
        activeMediaSourceFactory = null
        activeCachedMediaSourceFactory = null
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            ambientAuraHandler.postDelayed({
                if (isDestroyed) return@postDelayed
                invalidateSystemMuteCache()
                val muted = isSystemOrBoostMuted()
                if (activeEngineMode == PlaybackEngineMode.MPV) {
                    MpvEngineController.setMuted(muted)
                } else {
                    exoPlayer?.volume = if (muted) 0f else 1f
                    syncExoAudioOffloadForMute(muted)
                    applyAudioEffects(activeAudioSessionId)
                }
            }, 40L)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        intentIoJob?.cancel()
        torrentPrepJob?.cancel()
        mpvLoadJob?.cancel()
        subtitleFileJob?.cancel()
        secondarySubJob?.cancel()
        audioFileJob?.cancel()
        customFontJob?.cancel()
        runCatching { unregisterReceiver(pipActionReceiver) }
        runCatching { unregisterReceiver(screenLockReceiver) }
        MediaPlaybackService.detachVideoPlayer(this, activeVideoPlayerForService())
        flushPendingGesturePrefs()
        ambientAuraHandler.removeCallbacksAndMessages(null)
        persistCurrentPlayback()
        releaseEffectsAndPlayer()
        runCatching { audioFxExecutor.shutdown() }
        MpvEngineController.setOnPlaybackEndedListener(null)
        if (isFinishing) {
            com.cmstudio.player.torrent.MpvxTorrentEngine.stopActiveStream()
            MpvEngineController.enqueueEngineCommand { MpvEngineController.releaseEngine() }
            loadedMpvInitial = false
        }
        mpvMedia3Adapter?.release()
        mpvMedia3Adapter = null
        mpvSurfaceView = null
        playerView = null
        surfaceContainer?.removeAllViews()
        surfaceContainer = null
        lastAttachedEngineMode = null
        lastAttachedSurfaceType = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
            surfaceContainer?.post { applyAspectAndSurfaceZoom() }
        }
    }

    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val lp = window.attributes
            if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                window.attributes = lp
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (AppSettings.showSystemStatusBar.value) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        if (AppSettings.showSystemNavBar.value) {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }
}

/**
 * Compares the UI-relevant fields of two MPV snapshots, ignoring the playback
 * clock (`positionMs`) and the buffered edge (`bufferedMs`). These two change on
 * every demuxer tick and are routed through [PlayerProgressState] instead of
 * driving whole-screen recomposition.
 */
private fun MpvRuntimeSnapshot.uiDiffersFrom(previous: MpvRuntimeSnapshot): Boolean =
    initialized != previous.initialized ||
        isPlaying != previous.isPlaying ||
        isBuffering != previous.isBuffering ||
        isFileLoaded != previous.isFileLoaded ||
        isEnded != previous.isEnded ||
        durationMs != previous.durationMs ||
        videoWidth != previous.videoWidth ||
        videoHeight != previous.videoHeight ||
        videoRotate != previous.videoRotate ||
        detectedFps != previous.detectedFps ||
        bitrateBps != previous.bitrateBps ||
        codecName != previous.codecName ||
        hwdecCurrent != previous.hwdecCurrent ||
        voName != previous.voName ||
        hdrLabel != previous.hdrLabel ||
        channelLayout != previous.channelLayout ||
        chapters != previous.chapters ||
        currentChapterIndex != previous.currentChapterIndex ||
        videoTracks != previous.videoTracks ||
        audioTracks != previous.audioTracks ||
        subtitleTracks != previous.subtitleTracks ||
        currentSubText != previous.currentSubText ||
        activeSecondarySid != previous.activeSecondarySid ||
        videoAspect != previous.videoAspect ||
        mediaTitle != previous.mediaTitle ||
        lastError != previous.lastError ||
        stats != previous.stats
