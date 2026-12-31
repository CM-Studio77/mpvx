package com.cmstudio.player.ui.player

import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cmstudio.player.R
import com.cmstudio.player.player.IntroLookupResult
import com.cmstudio.player.player.IntroOutroSegment
import com.cmstudio.player.player.IntroSegmentKind
import com.cmstudio.player.ui.AppSettings
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Classic / Glossy Video Player HUD Overlay extracted cleanly from [VideoPlayerScreen]
 * to keep method bytecode well below JVM limits.
 */
@Composable
internal fun VideoPlayerClassicHud(
    controlsVisible: Boolean,
    isCompactWidth: Boolean,
    isLandscape: Boolean,
    isLocked: Boolean,
    isInPipMode: Boolean,
    hudTheme: String,
    hudGlassFill: Color,
    hudGlassBorder: Color,
    hideBtnBg: Boolean,
    forceDarkBtnBg: Boolean,
    safeAreaWindow: Boolean,
    isLiquidGlass: Boolean,
    showSeekbarOuter: Boolean,
    portraitCtrlPos: String,
    btnSizeDp: Dp,
    btnIconSizeDp: Dp,
    bottomBtnSizeDp: Dp,
    bottomBtnIconSizeDp: Dp,
    bottomClusterGapDp: Dp,
    topRightCsv: String,
    bottomLeftCsv: String,
    bottomRightCsv: String,
    portraitBottomCsv: String,
    showRotationOverlay: Boolean,
    showAspectOverlay: Boolean,
    showSpeedOverlay: Boolean,
    showDecoderOverlay: Boolean,
    showShuffleOverlay: Boolean,
    showLoopOverlay: Boolean,
    showPipOverlay: Boolean,
    showScreenshotOverlay: Boolean,
    showBackgroundPlayOverlay: Boolean = true,
    showPlayerClock: Boolean = true,
    showRemainingTimeDefault: Boolean = true,
    clockFormat: String = "SYSTEM",
    showHudTelemetry: Boolean,
    showSeekTimeInHud: Boolean,
    showBufferedRangeOnSeekbar: Boolean,
    showChaptersOnSeekbar: Boolean,
    seekOnRelease: Boolean = false,
    showProviderStatusOverlay: Boolean,
    introOutroEnabled: Boolean,
    autoSkipIntro: Boolean,
    autoSkipOutro: Boolean,
    autoSkipSponsor: Boolean = false,
    introLookupResult: IntroLookupResult,
    activeIntroOutroSegment: IntroOutroSegment?,
    autoSkippedSegmentKeys: MutableState<Set<String>>,
    videoTitle: String,
    mediaUri: Uri?,
    activeEngine: String = "",
    decoderPriority: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    subtitlesDisabled: Boolean,
    orientationMode: String,
    currentSpeed: Float,
    repeatMode: String,
    abLoopActive: Boolean,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    zoomScale: Float,
    aspectRatioMode: String,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    isShuffleEnabled: Boolean,
    ambientEnabled: Boolean,
    customSkipSec: Int,
    sleepTimerRemainingMs: Long,
    chapters: List<VideoChapterItem>,
    currentChapterIndex: Int,
    queueTitles: List<String>,
    codecName: String,
    resolutionText: String,
    hdrFormatText: String,
    bitrateText: String,
    detectedFps: Float,
    droppedFrames: Int,
    hasPreviousTrack: Boolean,
    hasNextTrack: Boolean,
    isPlaying: Boolean,
    seekIntervalSec: Int,
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    seekbarStyle: String,
    controlsDrawerEnabled: Boolean,
    showEdgeDrawer: Boolean,
    onDoubleTapRippleSide: (String) -> Unit,
    onActionFeedback: (String) -> Unit,
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenCodecInspector: () -> Unit,
    onOpenEngine: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAbLoop: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAspectRatio: () -> Unit,
    onOpenZoom: () -> Unit,
    onOpenEdgeDrawer: () -> Unit,
    onToggleAmbientMode: () -> Unit,
    onToggleBackgroundPlayback: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onRepeatModeCycle: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onPipClick: () -> Unit,
    specBadges: List<com.cmstudio.player.mediainfo.MediaSpecBadge> = emptyList(),
    showSpecBadgeStrip: Boolean = false,
    onMediaInfoClick: () -> Unit = {},
    onOpenFullMediaInfo: () -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onPreviousTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onSeek: (Long) -> Unit
) {
    var showRemainingTime by remember(showRemainingTimeDefault) { mutableStateOf(showRemainingTimeDefault) }
    val clockContext = androidx.compose.ui.platform.LocalContext.current
    var classicClockText by remember(clockFormat) {
        mutableStateOf(
            com.cmstudio.player.ui.player.glass.formatLivePlayerClock(clockContext, clockFormat)
        )
    }
    LaunchedEffect(controlsVisible, showPlayerClock, clockFormat) {
        if (!controlsVisible || !showPlayerClock) return@LaunchedEffect
        while (true) {
            classicClockText = com.cmstudio.player.ui.player.glass.formatLivePlayerClock(clockContext, clockFormat)
            kotlinx.coroutines.delay(15_000L)
        }
    }
    var playButtonScaleTarget by remember { mutableFloatStateOf(1.0f) }
    val playButtonScale by animateFloatAsState(
        targetValue = playButtonScaleTarget,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "classicPlayScale"
    )
    var rewindScaleTarget by remember { mutableFloatStateOf(1.0f) }
    val rewindScale by animateFloatAsState(
        targetValue = rewindScaleTarget,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "classicRewindScale"
    )
    var forwardScaleTarget by remember { mutableFloatStateOf(1.0f) }
    val forwardScale by animateFloatAsState(
        targetValue = forwardScaleTarget,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "classicForwardScale"
    )

    Box(modifier = Modifier.fillMaxSize()) {
    AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top Gradient Scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompactWidth) 130.dp else 135.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
            )

            val isHudTokenEnabled: (String) -> Boolean = { raw ->
                when (PlayerControlCatalog.canonicalToken(raw)) {
                    "SCREEN_ROTATION" -> showRotationOverlay
                    "ASPECT_RATIO" -> showAspectOverlay
                    "PLAYBACK_SPEED" -> showSpeedOverlay
                    "DECODER" -> showDecoderOverlay
                    "BACKGROUND_PLAYBACK" -> showBackgroundPlayOverlay
                    "SHUFFLE" -> showShuffleOverlay
                    "REPEAT_MODE" -> showLoopOverlay
                    "PICTURE_IN_PICTURE" -> showPipOverlay
                    "FRAME_NAVIGATION" -> showScreenshotOverlay
                    else -> true
                }
            }
            val topRightActions = remember(
                topRightCsv,
                showRotationOverlay, showAspectOverlay, showSpeedOverlay, showDecoderOverlay,
                showShuffleOverlay, showLoopOverlay, showPipOverlay, showScreenshotOverlay
            ) { PlayerControlCatalog.parseSlotCsv(topRightCsv).filter(isHudTokenEnabled) }
            val bottomLeftActions = remember(
                bottomLeftCsv,
                showRotationOverlay, showAspectOverlay, showSpeedOverlay, showDecoderOverlay,
                showShuffleOverlay, showLoopOverlay, showPipOverlay, showScreenshotOverlay
            ) { PlayerControlCatalog.parseSlotCsv(bottomLeftCsv).filter(isHudTokenEnabled) }
            val bottomRightActions = remember(
                bottomRightCsv,
                showRotationOverlay, showAspectOverlay, showSpeedOverlay, showDecoderOverlay,
                showShuffleOverlay, showLoopOverlay, showPipOverlay, showScreenshotOverlay
            ) { PlayerControlCatalog.parseSlotCsv(bottomRightCsv).filter(isHudTokenEnabled) }
            val portraitBottomActions = remember(
                portraitBottomCsv,
                showRotationOverlay, showAspectOverlay, showSpeedOverlay, showDecoderOverlay,
                showShuffleOverlay, showLoopOverlay, showPipOverlay, showScreenshotOverlay
            ) { PlayerControlCatalog.parseSlotCsv(portraitBottomCsv).filter(isHudTokenEnabled) }

            val dispatchActionSheet: (String) -> Unit = { action ->
                when (PlayerControlCatalog.canonicalToken(action)) {
                    "DECODER" -> onOpenEngine()
                    "AUDIO_TRACK" -> onOpenAudio()
                    "SUBTITLES" -> onOpenSubtitles()
                    "MORE_OPTIONS" -> onOpenTools()
                    "BOOKMARKS_CHAPTERS", "CURRENT_CHAPTER" -> onOpenChapters()
                    "VIDEO_QUALITY" -> onOpenQuality()
                    "EQUALIZER" -> onOpenEqualizer()
                    "AMBIENT_MODE" -> onToggleAmbientMode()
                    "BACKGROUND_PLAYBACK" -> onToggleBackgroundPlayback()
                    "LOCK_CONTROLS" -> onToggleLock()
                    "SCREEN_ROTATION" -> onToggleOrientation()
                    "PLAYBACK_SPEED" -> onOpenSpeed()
                    "REPEAT_MODE" -> onRepeatModeCycle()
                    "SHUFFLE" -> onToggleShuffle()
                    "AB_LOOP" -> onOpenAbLoop()
                    "CUSTOM_SKIP" -> {
                        val stepMs = customSkipSec * 1000L
                        val target = if (durationMs > 0L) (currentPositionMs + stepMs).coerceAtMost(durationMs) else currentPositionMs + stepMs
                        onSeek(target)
                    }
                    "SLEEP_TIMER" -> onOpenSleepTimer()
                    "MIRROR" -> onToggleMirror()
                    "VERTICAL_FLIP" -> onToggleVerticalFlip()
                    "FRAME_NAVIGATION" -> onCaptureScreenshot()
                    "ASPECT_RATIO" -> onOpenAspectRatio()
                    "VIDEO_ZOOM" -> onOpenZoom()
                    "PICTURE_IN_PICTURE" -> onPipClick()
                }
            }

            // 1. Top Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(
                        start = if (safeAreaWindow) 22.dp else 14.dp,
                        end = if (safeAreaWindow) 22.dp else 14.dp,
                        top = 16.dp,
                        bottom = 8.dp
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 6.dp else 8.dp)
                ) {
                    Surface(
                        onClick = onBackClick,
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier.size(btnSizeDp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(btnIconSizeDp))
                        }
                    }

                    Surface(
                        onClick = onOpenQueue,
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier.size(btnSizeDp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Playlist", tint = Color.White, modifier = Modifier.size(btnIconSizeDp))
                        }
                    }

                    if (hideBtnBg) {
                        Text(
                            text = videoTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.80f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 6f
                                )
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenCodecInspector() }
                                .padding(horizontal = 4.dp)
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = hudGlassFill,
                            border = BorderStroke(1.dp, hudGlassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(btnSizeDp)
                                .clickable { onOpenCodecInspector() }
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = videoTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val bgPlayEnabledTop by AppSettings.backgroundPlayback.collectAsState()
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 5.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (isCompactWidth && topRightActions.size > 3) {
                            Modifier.horizontalScroll(rememberScrollState())
                        } else Modifier
                    ) {
                        topRightActions.forEach { action ->
                            RenderHudActionToken(
                                token = action,
                                btnSizeDp = btnSizeDp,
                                btnIconSizeDp = btnIconSizeDp,
                                glassFill = hudGlassFill,
                                glassBorder = hudGlassBorder,
                                accentColor = playerSheetAccent(),
                                decoderPriority = decoderPriority,
                                isHwDecoder = isHwDecoder,
                                activeDecoderName = activeDecoderName,
                                subtitlesDisabled = subtitlesDisabled,
                                orientationMode = orientationMode,
                                currentSpeed = currentSpeed,
                                repeatMode = repeatMode,
                                abLoopActive = abLoopActive,
                                zoomScale = zoomScale,
                                aspectRatioMode = aspectRatioMode,
                                isMirrored = isMirrored,
                                isFlippedVertical = isFlippedVertical,
                                isShuffleEnabled = isShuffleEnabled,
                                ambientEnabled = ambientEnabled,
                                bgPlaybackEnabled = bgPlayEnabledTop,
                                customSkipSec = customSkipSec,
                                sleepTimerRemainingMs = sleepTimerRemainingMs,
                                chapters = chapters,
                                currentChapterIndex = currentChapterIndex,
                                activeEngine = activeEngine,
                                onAction = { dispatchActionSheet(action) }
                            )
                        }
                        Surface(
                            onClick = onMediaInfoClick,
                            shape = CircleShape,
                            color = if (showSpecBadgeStrip) playerSheetAccent().copy(alpha = 0.25f) else hudGlassFill,
                            border = BorderStroke(1.dp, if (showSpecBadgeStrip) playerSheetAccent() else hudGlassBorder),
                            modifier = Modifier.size(btnSizeDp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Media Info",
                                    tint = if (showSpecBadgeStrip) playerSheetAccent() else Color.White,
                                    modifier = Modifier.size(btnIconSizeDp)
                                )
                            }
                        }
                    }
                }

                // In-player frosted SpecBadgeStrip below top bar when (i) is toggled
                if (showSpecBadgeStrip && specBadges.isNotEmpty()) {
                    com.cmstudio.player.ui.mediainfo.SpecBadgeStrip(
                        badges = specBadges,
                        onClick = onOpenFullMediaInfo,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }

                // Runtime Telemetry Strip
                if (showHudTelemetry) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 8.dp, end = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ClassicTelemetryBadge(text = codecName, borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), fillColor = hudGlassFill)
                        if (resolutionText.isNotBlank()) {
                            ClassicTelemetryBadge(text = resolutionText, borderColor = Color(0xFF0284C7).copy(alpha = 0.65f), fillColor = hudGlassFill)
                        }
                        if (hdrFormatText.isNotBlank() && hdrFormatText != "SDR") {
                            ClassicTelemetryBadge(text = hdrFormatText, borderColor = Color(0xFFF59E0B).copy(alpha = 0.7f), fillColor = hudGlassFill)
                        }
                        if (activeDecoderName.isNotBlank()) {
                            ClassicTelemetryBadge(
                                text = "${if (isHwDecoder) "HW" else "SW"}: $activeDecoderName",
                                borderColor = hudGlassBorder,
                                fillColor = hudGlassFill,
                                onClick = onOpenEngine
                            )
                        }
                        if (bitrateText.isNotBlank()) {
                            ClassicTelemetryBadge(text = bitrateText, borderColor = hudGlassBorder, fillColor = hudGlassFill)
                        }
                        if (detectedFps > 1f) {
                            ClassicTelemetryBadge(
                                text = "${detectedFps.roundToInt()} FPS • Drops: $droppedFrames",
                                borderColor = Color(0xFF10B981).copy(alpha = 0.65f),
                                fillColor = hudGlassFill
                            )
                        }
                    }
                }
            }

            // 2. Center Playback Transport Cluster (Portrait "CENTER" option only)
            val showCenterTransport = !isLocked && isCompactWidth && portraitCtrlPos == "CENTER"
            if (showCenterTransport) {
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasPreviousTrack) {
                        ClassicHudCircleButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous Video",
                            size = 44.dp,
                            iconSize = 24.dp,
                            glassFill = hudGlassFill,
                            glassBorder = hudGlassBorder,
                            onClick = onPreviousTrack
                        )
                    }

                    Surface(
                        onClick = {
                            rewindScaleTarget = 0.85f
                            onDoubleTapRippleSide("LEFT")
                            onSeek((currentPositionMs - seekIntervalSec * 1000L).coerceAtLeast(0L))
                        },
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier
                            .size(50.dp)
                            .scale(rewindScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Rewind ${seekIntervalSec}s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    LaunchedEffect(rewindScaleTarget) {
                        if (rewindScaleTarget != 1.0f) {
                            delay(120L)
                            rewindScaleTarget = 1.0f
                        }
                    }

                    Surface(
                        onClick = {
                            playButtonScaleTarget = 0.9f
                            onPlayPauseClick()
                        },
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = if (isLiquidGlass) 0.32f else 0.14f)),
                        modifier = Modifier
                            .size(66.dp)
                            .scale(playButtonScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    LaunchedEffect(playButtonScaleTarget) {
                        if (playButtonScaleTarget != 1.0f) {
                            delay(120L)
                            playButtonScaleTarget = 1.0f
                        }
                    }

                    Surface(
                        onClick = {
                            forwardScaleTarget = 0.85f
                            onDoubleTapRippleSide("RIGHT")
                            val target = if (durationMs > 0L) (currentPositionMs + seekIntervalSec * 1000L).coerceAtMost(durationMs) else currentPositionMs + seekIntervalSec * 1000L
                            onSeek(target)
                        },
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier
                            .size(50.dp)
                            .scale(forwardScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward ${seekIntervalSec}s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    LaunchedEffect(forwardScaleTarget) {
                        if (forwardScaleTarget != 1.0f) {
                            delay(120L)
                            forwardScaleTarget = 1.0f
                        }
                    }

                    if (hasNextTrack) {
                        ClassicHudCircleButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "Next Video",
                            size = 44.dp,
                            iconSize = 24.dp,
                            glassFill = hudGlassFill,
                            glassBorder = hudGlassBorder,
                            onClick = onNextTrack
                        )
                    }
                }
            }

            // Bottom Gradient Scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompactWidth) 215.dp else 220.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))))
            )

            // 3. Bottom Quick-Action Strip + Full-Width Seekbar + Floating Frosted Capsule
            if (!isLocked) {
                val bgPlayEnabled by AppSettings.backgroundPlayback.collectAsState()
                val sheetAccentColor = playerSheetAccent()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .navigationBarsPadding()
                        .padding(
                            horizontal = if (safeAreaWindow) 22.dp else 16.dp,
                            vertical = if (isCompactWidth) 10.dp else 12.dp
                        )
                ) {
                    if (isCompactWidth && portraitBottomActions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .then(if (portraitBottomActions.size > 6) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                            horizontalArrangement = if (portraitBottomActions.size <= 5) {
                                Arrangement.spacedBy(8.dp, Alignment.End)
                            } else {
                                Arrangement.SpaceEvenly
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            portraitBottomActions.forEach { action ->
                                RenderHudActionToken(
                                    token = action,
                                    btnSizeDp = bottomBtnSizeDp,
                                    btnIconSizeDp = bottomBtnIconSizeDp,
                                    glassFill = hudGlassFill,
                                    glassBorder = hudGlassBorder,
                                    accentColor = sheetAccentColor,
                                    decoderPriority = decoderPriority,
                                    isHwDecoder = isHwDecoder,
                                    activeDecoderName = activeDecoderName,
                                    subtitlesDisabled = subtitlesDisabled,
                                    orientationMode = orientationMode,
                                    currentSpeed = currentSpeed,
                                    repeatMode = repeatMode,
                                    abLoopActive = abLoopActive,
                                    zoomScale = zoomScale,
                                    aspectRatioMode = aspectRatioMode,
                                    isMirrored = isMirrored,
                                    isFlippedVertical = isFlippedVertical,
                                    isShuffleEnabled = isShuffleEnabled,
                                    ambientEnabled = ambientEnabled,
                                    bgPlaybackEnabled = bgPlayEnabled,
                                    customSkipSec = customSkipSec,
                                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                                    chapters = chapters,
                                    currentChapterIndex = currentChapterIndex,
                                    activeEngine = activeEngine,
                                    onAction = { dispatchActionSheet(action) }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(bottomClusterGapDp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                bottomLeftActions.forEach { action ->
                                    RenderHudActionToken(
                                        token = action,
                                        btnSizeDp = bottomBtnSizeDp,
                                        btnIconSizeDp = bottomBtnIconSizeDp,
                                        glassFill = hudGlassFill,
                                        glassBorder = hudGlassBorder,
                                        accentColor = sheetAccentColor,
                                        decoderPriority = decoderPriority,
                                        isHwDecoder = isHwDecoder,
                                        activeDecoderName = activeDecoderName,
                                        subtitlesDisabled = subtitlesDisabled,
                                        orientationMode = orientationMode,
                                        currentSpeed = currentSpeed,
                                        repeatMode = repeatMode,
                                        abLoopActive = abLoopActive,
                                        zoomScale = zoomScale,
                                        aspectRatioMode = aspectRatioMode,
                                        isMirrored = isMirrored,
                                        isFlippedVertical = isFlippedVertical,
                                        isShuffleEnabled = isShuffleEnabled,
                                        ambientEnabled = ambientEnabled,
                                        bgPlaybackEnabled = bgPlayEnabled,
                                        customSkipSec = customSkipSec,
                                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                                        chapters = chapters,
                                        currentChapterIndex = currentChapterIndex,
                                        activeEngine = activeEngine,
                                        onAction = { dispatchActionSheet(action) }
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(bottomClusterGapDp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                bottomRightActions.forEach { action ->
                                    RenderHudActionToken(
                                        token = action,
                                        btnSizeDp = bottomBtnSizeDp,
                                        btnIconSizeDp = bottomBtnIconSizeDp,
                                        glassFill = hudGlassFill,
                                        glassBorder = hudGlassBorder,
                                        accentColor = sheetAccentColor,
                                        decoderPriority = decoderPriority,
                                        isHwDecoder = isHwDecoder,
                                        activeDecoderName = activeDecoderName,
                                        subtitlesDisabled = subtitlesDisabled,
                                        orientationMode = orientationMode,
                                        currentSpeed = currentSpeed,
                                        repeatMode = repeatMode,
                                        abLoopActive = abLoopActive,
                                        zoomScale = zoomScale,
                                        aspectRatioMode = aspectRatioMode,
                                        isMirrored = isMirrored,
                                        isFlippedVertical = isFlippedVertical,
                                        isShuffleEnabled = isShuffleEnabled,
                                        ambientEnabled = ambientEnabled,
                                        bgPlaybackEnabled = bgPlayEnabled,
                                        customSkipSec = customSkipSec,
                                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                                        chapters = chapters,
                                        currentChapterIndex = currentChapterIndex,
                                        activeEngine = activeEngine,
                                        onAction = { dispatchActionSheet(action) }
                                    )
                                }
                            }
                        }
                    }

                    // Seekbar Capsule
                    val progressFraction = (if (durationMs > 0L) currentPositionMs.toFloat() / durationMs else 0f).coerceIn(0f, 1f)
                    val bufferedFraction = (if (durationMs > 0L) bufferedPositionMs.toFloat() / durationMs else 0f).coerceIn(0f, 1f)
                    var seekBarWidthPx by remember { mutableFloatStateOf(1f) }
                    var isScrubbingSeekbar by remember { mutableStateOf(false) }
                    var scrubFraction by remember { mutableStateOf<Float?>(null) }
                    var lastScrubDispatchMs by remember { mutableLongStateOf(0L) }
                    val latestDurForSeekbar by rememberUpdatedState(durationMs)
                    val latestSeekOnRelease by rememberUpdatedState(seekOnRelease)
                    val activeFraction = scrubFraction ?: progressFraction
                    val activeDisplayMs = if (scrubFraction != null && durationMs > 0L) {
                        (scrubFraction!! * durationMs).toLong().coerceIn(0L, durationMs)
                    } else {
                        currentPositionMs
                    }

                    val isWavyStyle = seekbarStyle.equals("WAVY", ignoreCase = true) || seekbarStyle.equals("SQUIGGLE", ignoreCase = true)
                    val wavePhase = if (isWavyStyle && isPlaying) {
                        val wp by rememberInfiniteTransition(label = "wavySeekbar").animateFloat(
                            initialValue = 0f,
                            targetValue = (2f * PI).toFloat(),
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1400, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "wavePhase"
                        )
                        wp
                    } else 0f

                    SeekThumbnailPreviewBubble(
                        mediaUri = mediaUri,
                        positionMs = activeDisplayMs,
                        durationMs = durationMs,
                        visible = isScrubbingSeekbar && durationMs > 0L,
                        isPortrait = !isLandscape,
                        chapterTitle = SeekScrubberMath.chapterLabelFor(chapters, activeDisplayMs),
                        accentColor = sheetAccentColor,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    val timeShadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 5f
                    )
                    val remainingMs = (durationMs - activeDisplayMs).coerceAtLeast(0L)
                    val leftTimeLabel: @Composable () -> Unit = {
                        if (showSeekTimeInHud) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatDuration(activeDisplayMs),
                                    style = MaterialTheme.typography.labelMedium.copy(shadow = timeShadow),
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (showPlayerClock && classicClockText.isNotBlank()) {
                                    Text(
                                        text = classicClockText,
                                        style = MaterialTheme.typography.labelSmall.copy(shadow = timeShadow),
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    val rightTimeLabel: @Composable () -> Unit = {
                        if (showSeekTimeInHud) {
                            Text(
                                text = if (showRemainingTime && durationMs > 0L) "-${formatDuration(remainingMs)}" else formatDuration(durationMs),
                                style = MaterialTheme.typography.labelMedium.copy(shadow = timeShadow),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }
                            )
                        }
                    }
                    val seekbarInteractiveBox: @Composable (Modifier) -> Unit = { boxModifier ->
                        Box(
                            modifier = boxModifier
                                .height(26.dp)
                                .onGloballyPositioned { seekBarWidthPx = it.size.width.toFloat().coerceAtLeast(1f) }
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        val dur = latestDurForSeekbar
                                        if (dur > 0L) {
                                            val frac = (offset.x / seekBarWidthPx).coerceIn(0f, 1f)
                                            onSeek((frac * dur).toLong())
                                        }
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { startOffset ->
                                            isScrubbingSeekbar = true
                                            scrubFraction = (startOffset.x / seekBarWidthPx).coerceIn(0f, 1f)
                                        },
                                        onDragEnd = {
                                            val finalFrac = scrubFraction
                                            isScrubbingSeekbar = false
                                            scrubFraction = null
                                            val dur = latestDurForSeekbar
                                            if (finalFrac != null && dur > 0L) {
                                                onSeek((finalFrac * dur).toLong())
                                            }
                                        },
                                        onDragCancel = {
                                            isScrubbingSeekbar = false
                                            scrubFraction = null
                                        }
                                    ) { change, _ ->
                                        change.consume()
                                        val dur = latestDurForSeekbar
                                        if (dur > 0L) {
                                            val frac = (change.position.x / seekBarWidthPx).coerceIn(0f, 1f)
                                            scrubFraction = frac
                                            if (!latestSeekOnRelease) {
                                                val now = SystemClock.uptimeMillis()
                                                if (now - lastScrubDispatchMs >= 180L) {
                                                    lastScrubDispatchMs = now
                                                    onSeek((frac * dur).toLong())
                                                }
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            MpvxSeekbarCanvas(
                                isScrubbing = isScrubbingSeekbar,
                                seekbarStyle = seekbarStyle,
                                progressFraction = activeFraction,
                                bufferedFraction = if (showBufferedRangeOnSeekbar) bufferedFraction else 0f,
                                durationMs = durationMs,
                                accentColor = sheetAccentColor,
                                wavePhase = wavePhase,
                                chapters = if (showChaptersOnSeekbar) chapters else emptyList(),
                                introOutroSegments = if (introOutroEnabled) introLookupResult.segments else emptyList(),
                                abLoopStartMs = abLoopStartMs,
                                abLoopEndMs = abLoopEndMs,
                                abLoopActive = abLoopActive,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Current Chapter indicator pill
                    val curChapter = chapters.getOrNull(currentChapterIndex)
                    if (curChapter != null && curChapter.title.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = if (hudGlassFill == Color.Transparent) Color(0x990D111A) else hudGlassFill.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clip(CircleShape)
                                .clickable { onOpenChapters() }
                                .padding(bottom = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmarks,
                                    contentDescription = "Chapters",
                                    tint = sheetAccentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = curChapter.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (isLandscape || showSeekbarOuter) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = if (hudGlassFill == Color.Transparent) Color(0x8A0B0E14) else hudGlassFill,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = if (isLandscape) 6.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                leftTimeLabel()
                                seekbarInteractiveBox(Modifier.weight(1f).padding(horizontal = 12.dp))
                                rightTimeLabel()
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            seekbarInteractiveBox(Modifier.fillMaxWidth())
                            if (showSeekTimeInHud) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    leftTimeLabel()
                                    rightTimeLabel()
                                }
                            }
                        }
                    }

                    // Centered Floating Frosted Transport Capsule
                    Spacer(modifier = Modifier.height(if (isCompactWidth) 6.dp else 4.dp))
                    val capsuleFill = when {
                        forceDarkBtnBg -> Color(0xDB080B10)
                        hudTheme == "GLOSSY" -> sheetAccentColor.copy(alpha = 0.24f)
                        hudTheme == "CLASSIC" -> Color(0x940D1219)
                        else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
                    }
                    val capsuleBorderColor = when {
                        hudTheme == "GLOSSY" -> Color.White.copy(alpha = 0.30f)
                        hudTheme == "CLASSIC" -> Color.White.copy(alpha = 0.10f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    }
                    val capBtnSize = if (isCompactWidth) 36.dp else 44.dp
                    val capIconSize = if (isCompactWidth) 20.dp else 22.dp

                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = capsuleFill,
                        border = BorderStroke(1.dp, capsuleBorderColor),
                        shadowElevation = 6.dp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (isCompactWidth) 10.dp else 16.dp,
                                vertical = 4.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 4.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleLock,
                                modifier = Modifier.size(capBtnSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Lock Controls",
                                    tint = Color.White,
                                    modifier = Modifier.size(capIconSize)
                                )
                            }

                            IconButton(
                                onClick = onToggleOrientation,
                                modifier = Modifier.size(capBtnSize)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        when {
                                            orientationMode.contains("Landscape") -> R.drawable.ic_screen_lock_landscape_24dp
                                            orientationMode.contains("Portrait") -> R.drawable.ic_screen_lock_portrait_24dp
                                            else -> R.drawable.ic_auto_rotate_24dp
                                        }
                                    ),
                                    contentDescription = "Orientation: $orientationMode",
                                    tint = if (orientationMode != "Auto-Rotate" && orientationMode != "Auto") sheetAccentColor else Color.White,
                                    modifier = Modifier.size(capIconSize)
                                )
                            }

                            if (!showCenterTransport) {
                                IconButton(
                                    onClick = {
                                        if (hasPreviousTrack) {
                                            onPreviousTrack()
                                        } else {
                                            rewindScaleTarget = 0.85f
                                            onDoubleTapRippleSide("LEFT")
                                            onSeek((currentPositionMs - seekIntervalSec * 1000L).coerceAtLeast(0L))
                                        }
                                    },
                                    modifier = Modifier
                                        .size(capBtnSize)
                                        .scale(rewindScale)
                                ) {
                                    Icon(
                                        imageVector = if (hasPreviousTrack) Icons.Rounded.SkipPrevious else Icons.Rounded.Replay10,
                                        contentDescription = if (hasPreviousTrack) "Previous Video" else "Rewind ${seekIntervalSec}s",
                                        tint = Color.White,
                                        modifier = Modifier.size(capIconSize + 2.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        playButtonScaleTarget = 0.9f
                                        onPlayPauseClick()
                                    },
                                    modifier = Modifier
                                        .size(if (isCompactWidth) 44.dp else 50.dp)
                                        .scale(playButtonScale)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isCompactWidth) 28.dp else 32.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (hasNextTrack) {
                                            onNextTrack()
                                        } else {
                                            forwardScaleTarget = 0.85f
                                            onDoubleTapRippleSide("RIGHT")
                                            val target = if (durationMs > 0L) (currentPositionMs + seekIntervalSec * 1000L).coerceAtMost(durationMs) else currentPositionMs + seekIntervalSec * 1000L
                                            onSeek(target)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(capBtnSize)
                                        .scale(forwardScale)
                                ) {
                                    Icon(
                                        imageVector = if (hasNextTrack) Icons.Rounded.SkipNext else Icons.Rounded.Forward10,
                                        contentDescription = if (hasNextTrack) "Next Video" else "Forward ${seekIntervalSec}s",
                                        tint = Color.White,
                                        modifier = Modifier.size(capIconSize + 2.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (queueTitles.size > 1) onToggleShuffle() else onOpenAbLoop()
                                },
                                modifier = Modifier.size(capBtnSize)
                            ) {
                                Icon(
                                    imageVector = if (queueTitles.size > 1) Icons.Rounded.Shuffle else Icons.Rounded.Loop,
                                    contentDescription = if (queueTitles.size > 1) "Shuffle Queue" else "A-B Loop",
                                    tint = if ((queueTitles.size > 1 && isShuffleEnabled) || (queueTitles.size <= 1 && abLoopActive)) sheetAccentColor else Color.White,
                                    modifier = Modifier.size(capIconSize)
                                )
                            }

                            IconButton(
                                onClick = onOpenAspectRatio,
                                modifier = Modifier.size(capBtnSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = "Aspect Ratio ($aspectRatioMode)",
                                    tint = if (aspectRatioMode != "Fit") sheetAccentColor else Color.White,
                                    modifier = Modifier.size(capIconSize)
                                )
                            }
                        }
                    }
                }
            }

            // Mid-right `<` edge handle for 3-column grid drawer
            if (!isLocked && !isInPipMode) {
                PlayerControlEdgeHandle(
                    visible = controlsDrawerEnabled && !showEdgeDrawer,
                    glassFill = hudGlassFill,
                    glassBorder = hudGlassBorder,
                    onOpenDrawer = onOpenEdgeDrawer,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            // Interactive Slide-to-Unlock Pill
            if (isLocked) {
                val lockAccent = playerSheetAccent()
                val lockOnAccent = playerOnAccentColor(lockAccent)
                ClassicSlideToUnlockPill(
                    accentColor = lockAccent,
                    onAccentColor = lockOnAccent,
                    onUnlock = onToggleLock,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                )
            }
        }
    }

    // Auto-skip trigger and Skip Pill stay mounted outside AnimatedVisibility so they work even when controls auto-hide
    LaunchedEffect(activeIntroOutroSegment, autoSkipIntro, autoSkipOutro, autoSkipSponsor) {
                val seg = activeIntroOutroSegment ?: return@LaunchedEffect
                val shouldAuto = when (seg.kind) {
                    IntroSegmentKind.INTRO, IntroSegmentKind.RECAP -> autoSkipIntro
                    IntroSegmentKind.OUTRO, IntroSegmentKind.PREVIEW -> autoSkipOutro
                    IntroSegmentKind.SPONSOR, IntroSegmentKind.SELF_PROMO, IntroSegmentKind.INTERACTION -> autoSkipSponsor
                }
                val segKey = "${seg.kind.name}_${seg.startMs}"
                if (shouldAuto && segKey !in autoSkippedSegmentKeys.value) {
                    autoSkippedSegmentKeys.value = autoSkippedSegmentKeys.value + segKey
                    val target = if (durationMs > 0L) seg.endMs.coerceAtMost(durationMs) else seg.endMs
                    onSeek(target)
                    onActionFeedback("Auto-skipped ${seg.kind.label}")
                }
            }

            // Floating non-blocking Skip Intro / Skip Outro Pill
            AnimatedVisibility(
                visible = !isLocked && !isInPipMode && activeIntroOutroSegment != null,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = 20.dp,
                        bottom = if (controlsVisible) 136.dp else 36.dp
                    )
            ) {
                val seg = activeIntroOutroSegment
                if (seg != null) {
                    Surface(
                        onClick = {
                            val target = if (durationMs > 0L) seg.endMs.coerceAtMost(durationMs) else seg.endMs
                            val segKey = "${seg.kind.name}_${seg.startMs}"
                            autoSkippedSegmentKeys.value = autoSkippedSegmentKeys.value + segKey
                            onSeek(target)
                            onActionFeedback("Skipped ${seg.kind.label}")
                        },
                        shape = CircleShape,
                        color = playerSheetAccent(),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = seg.kind.buttonLabel,
                                tint = playerOnAccentColor(playerSheetAccent()),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = seg.kind.buttonLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = playerOnAccentColor(playerSheetAccent())
                            )
                        }
                    }
                }
            }

            // Optional Intro/Outro provider status indicator
            AnimatedVisibility(
                visible = showProviderStatusOverlay && introOutroEnabled && !isInPipMode && controlsVisible && introLookupResult.statusMessage.isNotBlank(),
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(top = 62.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC0D111A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = introLookupResult.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
    }
}

@Composable
private fun ClassicSlideToUnlockPill(
    accentColor: Color,
    onAccentColor: Color,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var trackInnerWidthPx by remember { mutableFloatStateOf(0f) }
    var thumbWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var unlockedTriggered by remember { mutableStateOf(false) }

    val maxDragPx = (trackInnerWidthPx - thumbWidthPx).coerceAtLeast(1f)
    val animatedOffsetPx by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "classicSlideUnlockOffset"
    )
    val progress = (animatedOffsetPx / maxDragPx).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xD910141D),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        shadowElevation = 16.dp,
        modifier = modifier
            .width(248.dp)
            .height(54.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .onSizeChanged { trackInnerWidthPx = it.width.toFloat() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(
                        fraction = ((thumbWidthPx + animatedOffsetPx) / trackInnerWidthPx.coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                    )
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(accentColor.copy(alpha = 0.28f))
            )

            Text(
                text = if (progress > 0.7f) "Release to unlock" else "Slide to unlock  >>>",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = (0.92f - progress * 0.6f).coerceIn(0.3f, 0.92f)),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(start = 32.dp)
            )

            Surface(
                shape = CircleShape,
                color = accentColor,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                    .size(46.dp)
                    .align(Alignment.CenterStart)
                    .onSizeChanged { thumbWidthPx = it.width.toFloat() }
                    .clickable(onClickLabel = "Unlock screen") { onUnlock() }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            if (!unlockedTriggered) {
                                val next = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                                dragOffsetPx = next
                                if (next / maxDragPx >= 0.85f) {
                                    unlockedTriggered = true
                                    onUnlock()
                                }
                            }
                        },
                        onDragStopped = {
                            if (!unlockedTriggered) {
                                dragOffsetPx = 0f
                            }
                        }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (progress > 0.5f) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = "Slide or tap to unlock controls",
                        tint = onAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicTelemetryBadge(
    text: String,
    borderColor: Color,
    fillColor: Color,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = CircleShape,
        color = fillColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ClassicHudCircleButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconSize: Dp,
    glassFill: Color,
    glassBorder: Color,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = glassFill,
        border = BorderStroke(1.dp, glassBorder),
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
