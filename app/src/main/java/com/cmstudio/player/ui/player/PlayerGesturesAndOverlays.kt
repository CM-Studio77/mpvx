package com.cmstudio.player.ui.player

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.syncplay.SyncplayManager
import com.cmstudio.player.syncplay.SyncplayState
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.glass.CinematicHudScreen
import com.cmstudio.player.ui.theme.FrostedVerticalSliderOverlay
import com.cmstudio.player.ui.theme.GestureLevelKind
import com.cmstudio.player.ui.theme.LiquidGlassBorder
import com.cmstudio.player.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Remembered mutable UI & sheet state container for [VideoPlayerScreen] so HUD, gesture layer,
 * and modal sheets share clean state without bloating composable bytecode size.
 */
@Stable
internal class PlayerOverlayUiState(
    initialBrightness: Float,
    initialVolume: Float,
    initialHoldSpeed: Float,
    initialCurrentSpeed: Float,
    initialShowEngineSheet: Boolean
) {
    var lastTapTimeMs by mutableLongStateOf(0L)
    var lastTapPosition by mutableStateOf(Offset.Zero)
    var pendingSingleTapJob by mutableStateOf<Job?>(null)

    var controlsVisible by mutableStateOf(true)
    var currentBrightness by mutableFloatStateOf(initialBrightness.coerceIn(0.01f, 1.0f))
    var currentVolume by mutableFloatStateOf(initialVolume)
    var isFastForwarding by mutableStateOf(false)
    var activeHoldSpeed by mutableFloatStateOf(initialHoldSpeed)
    var speedBeforeHold by mutableFloatStateOf(initialCurrentSpeed)

    var showBrightnessHud by mutableStateOf(false)
    var showVolumeHud by mutableStateOf(false)
    var isBrightnessDragging by mutableStateOf(false)
    var isVolumeDragging by mutableStateOf(false)
    var brightnessHudSeq by mutableIntStateOf(0)
    var volumeHudSeq by mutableIntStateOf(0)
    var seekPreviewDeltaMs by mutableLongStateOf(0L)
    var seekPreviewTargetMs by mutableLongStateOf(0L)
    var showSeekPreviewHud by mutableStateOf(false)
    var doubleTapRippleSide by mutableStateOf<String?>(null)
    var accumulatedDoubleTapSec by mutableIntStateOf(0)
    var doubleTapResetSeq by mutableIntStateOf(0)
    var pendingDoubleTapTargetMs by mutableStateOf<Long?>(null)
    var lastSeekTimeMs by mutableLongStateOf(0L)
    var actionFeedbackPillText by mutableStateOf<String?>(null)
    var visibleScreenshotMsg by mutableStateOf<String?>(null)
    var isScrubbingGlassSeekbar by mutableStateOf(false)
    var userHudInteractionSeq by mutableIntStateOf(0)
    var loudnessBoost by mutableFloatStateOf(initialVolume)
    var isSpeedLocked by mutableStateOf(false)
    var showSpeedLockBanner by mutableStateOf(false)
    var speedLockBannerSeq by mutableIntStateOf(0)
    var showZoomBanner by mutableStateOf(false)
    var zoomBannerSeq by mutableIntStateOf(0)

    // Sheet & Dialog flags
    var showCinematicSettingsSheet by mutableStateOf(false)
    var cinematicSettingsInitialScreen by mutableStateOf(CinematicHudScreen.MAIN_HUD)
    var showEngineSheet by mutableStateOf(initialShowEngineSheet)
    var showSubtitlesSheet by mutableStateOf(false)
    var showAudioSheet by mutableStateOf(false)
    var showChaptersSheet by mutableStateOf(false)
    var showQualitySheet by mutableStateOf(false)
    var showSleepTimerSheet by mutableStateOf(false)
    var showEqualizerSheet by mutableStateOf(false)
    var showEdgeDrawer by mutableStateOf(false)
    var showSpeedSheet by mutableStateOf(false)
    var showAspectRatioSheet by mutableStateOf(false)
    var showZoomSheet by mutableStateOf(false)
    var showFrameNavSheet by mutableStateOf(false)
    var showAbLoopSheet by mutableStateOf(false)
    var showClipTrimmerSheet by mutableStateOf(false)
    var showCodecInspectorSheet by mutableStateOf(false)
    var showQueueSheet by mutableStateOf(false)
    var showToolsSheet by mutableStateOf(false)
    var showFiltersSheet by mutableStateOf(false)
    var showSyncplaySheet by mutableStateOf(false)
    var showOnlineSubtitleSearchSheet by mutableStateOf(false)
    var showCastDialog by mutableStateOf(false)
    var showMediaInfoScreen by mutableStateOf(false)
    var showSpecBadgeStrip by mutableStateOf(false)
    var showWordLookupModal by mutableStateOf(false)
    var wordLookupSentence by mutableStateOf("")
    var wordLookupInitialWord by mutableStateOf<String?>(null)
    var showBatchSrtSheet by mutableStateOf(false)
    var showVocabDeckSheet by mutableStateOf(false)

    val isAnySheetOpen: Boolean
        get() = showEngineSheet || showSubtitlesSheet || showAudioSheet || showSpeedSheet ||
            showAspectRatioSheet || showZoomSheet || showFrameNavSheet || showAbLoopSheet || showClipTrimmerSheet ||
            showCodecInspectorSheet || showQueueSheet || showToolsSheet || showFiltersSheet ||
            showSyncplaySheet || showOnlineSubtitleSearchSheet || showCastDialog ||
            showChaptersSheet || showQualitySheet || showSleepTimerSheet || showEqualizerSheet || showEdgeDrawer ||
            showCinematicSettingsSheet || showWordLookupModal || showBatchSrtSheet || showVocabDeckSheet
}

/**
 * Ambient glow, dual/translated subtitles, live statistics HUD overlay, and persistent top pills.
 */
@Composable
internal fun BoxScope.VideoPlayerAmbientStatsAndPillsLayer(
    ui: PlayerOverlayUiState,
    ambientEnabled: Boolean,
    ambientColorArgb: Long,
    dualSubEnabled: Boolean,
    secondarySubtitleText: String,
    translatedSubtitleText: String,
    primarySubtitleText: String = "",
    secondarySubColor: Long,
    subBottomPadDp: Int,
    statsOverlayPage: Int,
    activeEngine: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    codecName: String,
    resolutionText: String,
    hdrFormatText: String,
    bitrateText: String,
    detectedFps: Float,
    droppedFrames: Int,
    channelLayoutText: String,
    currentSpeed: Float,
    audioDelayMs: Int,
    subtitleDelayMs: Int,
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    progressState: PlayerProgressState? = null,
    aspectRatioMode: String,
    orientationMode: String,
    audioTracksCount: Int,
    subtitleTracksCount: Int,
    videoTracksCount: Int,
    sleepTimerRemainingMs: Long,
    sleepTimerUntilEnd: Boolean,
    syncplayState: SyncplayState,
    hudGlassFill: Color,
    liveStats: com.cmstudio.player.engine.MpvLiveStatsSnapshot = com.cmstudio.player.engine.MpvLiveStatsSnapshot(),
    onSpeedChange: (Float) -> Unit
) {
    if (ambientEnabled && ambientColorArgb != 0L) {
        val aura = Color(ambientColorArgb)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(aura.copy(alpha = 0.24f), aura.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
        )
    }

    val effectiveSubBottomPadDp = subBottomPadDp + if (ui.controlsVisible) 78 else 0

    if (dualSubEnabled && secondarySubtitleText.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xAA0A0D14),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = (effectiveSubBottomPadDp + 44).dp)
        ) {
            Text(
                text = secondarySubtitleText,
                color = Color(secondarySubColor),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }

    val subtitleTapLookupEnabled by AppSettings.subtitleTapLookupEnabled.collectAsState()
    val syncplayToastChat by com.cmstudio.player.syncplay.SyncplayManager.latestToastChat.collectAsState()
    LaunchedEffect(syncplayToastChat) {
        if (syncplayToastChat != null) {
            kotlinx.coroutines.delay(4000L)
            com.cmstudio.player.syncplay.SyncplayManager.dismissToastChat()
        }
    }

    if (translatedSubtitleText.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xB8000000),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = (effectiveSubBottomPadDp + if (dualSubEnabled && secondarySubtitleText.isNotBlank()) 82 else 40).dp)
                .clickable {
                    ui.wordLookupSentence = primarySubtitleText.ifBlank { translatedSubtitleText }
                    ui.wordLookupInitialWord = null
                    ui.showWordLookupModal = true
                }
        ) {
            Text(
                text = translatedSubtitleText,
                color = Color(0xFFBAE6FD),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }

    if (subtitleTapLookupEnabled && primarySubtitleText.isNotBlank() && translatedSubtitleText.isBlank() && !ui.isAnySheetOpen && !ui.controlsVisible) {
        val lookupWords = remember(primarySubtitleText) {
            com.cmstudio.player.subtitle.SubtitleLearningAndBatchEngine.extractTappableWords(primarySubtitleText).take(10)
        }
        if (lookupWords.isNotEmpty()) {
            val extraOffset = when {
                translatedSubtitleText.isNotBlank() && dualSubEnabled && secondarySubtitleText.isNotBlank() -> 122
                translatedSubtitleText.isNotBlank() || (dualSubEnabled && secondarySubtitleText.isNotBlank()) -> 82
                else -> 44
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = (effectiveSubBottomPadDp + extraOffset).dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                lookupWords.forEach { w ->
                    Surface(
                        shape = CircleShape,
                        color = Color(0xB80F172A),
                        border = BorderStroke(0.8.dp, playerSheetAccent().copy(alpha = 0.55f)),
                        modifier = Modifier.clickable {
                            ui.wordLookupSentence = primarySubtitleText
                            ui.wordLookupInitialWord = w
                            ui.showWordLookupModal = true
                        }
                    ) {
                        Text(
                            text = w,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (statsOverlayPage in 1..5) {
        val statsUseVulkan by AppSettings.useVulkan.collectAsState()
        val statsDebandMode by AppSettings.mpvDebanding.collectAsState()
        val statsAnimeMode by AppSettings.anime4kMode.collectAsState()
        val resolvedVoLabel = if (activeEngine.equals("MPV", ignoreCase = true)) {
            if (statsUseVulkan) "gpu / vulkan" else "gpu / opengl"
        } else {
            "SurfaceView / Media3"
        }
        LiveStatsHudOverlayCard(
            page = statsOverlayPage,
            activeEngine = activeEngine,
            isHwDecoder = isHwDecoder,
            activeDecoderName = activeDecoderName,
            codecName = codecName,
            resolutionText = resolutionText,
            hdrFormatText = hdrFormatText,
            bitrateText = bitrateText,
            detectedFps = detectedFps,
            droppedFrames = droppedFrames,
            channelLayoutText = channelLayoutText,
            currentSpeed = currentSpeed,
            audioDelayMs = audioDelayMs,
            subtitleDelayMs = subtitleDelayMs,
            currentPositionMs = progressState?.positionMs ?: currentPositionMs,
            bufferedPositionMs = progressState?.bufferedMs ?: bufferedPositionMs,
            durationMs = durationMs,
            aspectRatioMode = aspectRatioMode,
            orientationMode = orientationMode,
            audioTracksCount = audioTracksCount,
            subtitleTracksCount = subtitleTracksCount,
            accent = playerSheetAccent(),
            videoTracksCount = videoTracksCount,
            voLabel = resolvedVoLabel,
            aoLabel = liveStats.aoName.ifBlank { "AudioTrack" },
            debandingMode = statsDebandMode,
            anime4kMode = statsAnimeMode,
            liveStats = liveStats,
            onSelectPage = { AppSettings.setStatsOverlayPage(it) },
            onCloseStats = { AppSettings.setStatsOverlayPage(0) },
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, top = 74.dp)
        )
    }

    val isPortraitHud = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val topBannerOffset = if (isPortraitHud) 118.dp else 74.dp
    val showSpeedPillNow = ui.isSpeedLocked && ui.showSpeedLockBanner
    val showSyncConnectedPill = syncplayState.isConnected && ui.controlsVisible
    val showSleepPill = (sleepTimerRemainingMs > 0L || sleepTimerUntilEnd) && ui.controlsVisible
    if (showSleepPill || showSpeedPillNow || showSyncConnectedPill || syncplayToastChat != null) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = topBannerOffset),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            syncplayToastChat?.let { chat ->
                Surface(
                    shape = CircleShape,
                    color = Color(0xDD111827),
                    border = BorderStroke(1.dp, playerSheetAccent()),
                    modifier = Modifier.clickable {
                        com.cmstudio.player.syncplay.SyncplayManager.dismissToastChat()
                        ui.showSyncplaySheet = true
                    }
                ) {
                    Text(
                        text = "${chat.sender}: ${chat.message}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            if (showSyncConnectedPill) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC064E3B),
                    border = BorderStroke(1.dp, Color(0xFF10B981)),
                    modifier = Modifier.clickable { ui.showSyncplaySheet = true }
                ) {
                    Text(
                        text = "Sync: #${syncplayState.room.orEmpty()} (${syncplayState.users.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            if (showSpeedPillNow) {
                Surface(
                    shape = CircleShape,
                    color = playerSheetAccent(),
                    modifier = Modifier.clickable {
                        ui.isSpeedLocked = false
                        ui.showSpeedLockBanner = false
                        onSpeedChange(1.0f)
                    }
                ) {
                    Text(
                        text = "${String.format(Locale.US, "%.1fx", ui.activeHoldSpeed)} Locked • Tap to 1x",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = playerOnAccentColor(playerSheetAccent()),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            if (showSleepPill) {
                Surface(
                    shape = CircleShape,
                    color = hudGlassFill,
                    border = BorderStroke(1.dp, playerSheetAccent().copy(alpha = 0.7f)),
                    modifier = Modifier.clickable { ui.showSleepTimerSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = playerSheetAccent(), modifier = Modifier.size(13.dp))
                        Text(
                            text = if (sleepTimerRemainingMs > 0L) formatDuration(sleepTimerRemainingMs) else "Sleep @ End",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

internal fun isConsecutiveMultiTap(
    elapsedSinceLastTapMs: Long,
    tapDistancePx: Float,
    maxTapSlopPx: Float,
    currentZone: GestureTapZone,
    lastZone: GestureTapZone,
    windowMs: Long = 420L
): Boolean {
    if (elapsedSinceLastTapMs < 0L || elapsedSinceLastTapMs > windowMs) return false
    if (tapDistancePx <= maxTapSlopPx) return true
    return currentZone == lastZone && (currentZone == GestureTapZone.LEFT || currentZone == GestureTapZone.RIGHT)
}

internal fun shouldLockHoldSpeed(
    isFastForwarding: Boolean,
    isSpeedLocked: Boolean,
    dy: Float
): Boolean = isFastForwarding && !isSpeedLocked && dy < -110f

internal fun computeVariableHoldSpeed(
    startSpeedMult: Float,
    dx: Float,
    screenWidth: Float,
    enabled: Boolean = true
): Float {
    if (!enabled || screenWidth <= 0f || abs(dx) < 24f) return startSpeedMult
    val presets = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f)
    val startIdx = presets.indexOfFirst { abs(it - startSpeedMult) < 0.05f }.takeIf { it >= 0 } ?: 3
    val indexDelta = (dx / screenWidth) * (presets.size - 1) * 3.5f
    return presets[(startIdx + indexDelta.toInt()).coerceIn(0, presets.lastIndex)]
}

/**
 * Full-screen pointer disambiguation gesture surface plus transient gesture/buffering/error overlays.
 */
@Composable
internal fun BoxScope.VideoPlayerGestureAndFeedbackLayer(
    ui: PlayerOverlayUiState,
    hudTheme: String,
    hudGlassFill: Color,
    isLocked: Boolean,
    allowGesturesInPanels: Boolean,
    controlsDrawerEnabled: Boolean,
    volOnRight: Boolean,
    isVolGestureEnabled: Boolean,
    isBrightGestureEnabled: Boolean,
    isSeekGestureEnabled: Boolean,
    isLongPress2xEnabled: Boolean,
    isLongPressSpeedVarEnabled: Boolean = false,
    isPinchZoomEnabled: Boolean,
    hapticEnabled: Boolean,
    volumeBoostCap: Int,
    seekIntervalSec: Int,
    customSkipSec: Int,
    holdSpeedMult: Float,
    hSwipeSens: Float,
    doubleTapAreaPct: Int,
    doubleTapCenterPP: Boolean,
    useSingleTapPause: Boolean,
    swipeUpPlaylistPref: Boolean,
    hasQueue: Boolean,
    doubleTapLeftAction: String,
    doubleTapCenterAction: String,
    doubleTapRightAction: String,
    holdDragMovesSubtitles: Boolean,
    swipeSubtitlesToSeekDialog: Boolean,
    invertSwipeSubtitlesDirection: Boolean,
    showSeekHudPref: Boolean,
    showVbHudPref: Boolean,
    showActionFeedbackPills: Boolean,
    showSeekRipple: Boolean,
    showZoomFeedbackOverlay: Boolean,
    showHoldSpeedOverlay: Boolean,
    showLoadingCircle: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    progressState: PlayerProgressState? = null,
    zoomScale: Float,
    panOffsetX: Float,
    panOffsetY: Float,
    currentSpeed: Float,
    abLoopActive: Boolean,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    isBuffering: Boolean,
    decoderPriority: String,
    playbackErrorMessage: String?,
    playbackErrorDetails: String?,
    activeEngine: String = "Native",
    onPlayPauseClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onZoomPanChange: (Float, Float, Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onRetryPlayback: () -> Unit,
    onSwitchToSoftwareAndRetry: () -> Unit,
    onSwitchEngineAndRetry: (() -> Unit)? = null,
    onSharePlaybackError: () -> Unit,
    onBuildPlaybackErrorQr: (Int) -> Bitmap?,
    onBackClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val latestLeftAction by rememberUpdatedState(doubleTapLeftAction)
    val latestCenterAction by rememberUpdatedState(doubleTapCenterAction)
    val latestRightAction by rememberUpdatedState(doubleTapRightAction)
    val latestHoldMoveSub by rememberUpdatedState(holdDragMovesSubtitles)
    val latestSwipeSubDialog by rememberUpdatedState(swipeSubtitlesToSeekDialog)
    val latestInvertSubSwipe by rememberUpdatedState(invertSwipeSubtitlesDirection)
    val latestVolCap by rememberUpdatedState(volumeBoostCap)
    val latestAllowGesturesPanels by rememberUpdatedState(allowGesturesInPanels)
    val latestControlsDrawerEnabled by rememberUpdatedState(controlsDrawerEnabled)
    val latestLongPressSpeedVar by rememberUpdatedState(isLongPressSpeedVarEnabled)
    val latestSpeedMult by rememberUpdatedState(holdSpeedMult)
    val latestHSens by rememberUpdatedState(hSwipeSens)
    val latestVolOnRight by rememberUpdatedState(volOnRight)
    val latestDoubleTapPct by rememberUpdatedState(doubleTapAreaPct)
    val latestDoubleTapCenterPP by rememberUpdatedState(doubleTapCenterPP)
    val latestSingleTapPause by rememberUpdatedState(useSingleTapPause)
    val latestSwipeUpPlaylist by rememberUpdatedState(swipeUpPlaylistPref)
    val latestHasQueue by rememberUpdatedState(hasQueue)
    val latestPosMs by rememberUpdatedState(currentPositionMs)
    val latestProgressState by rememberUpdatedState(progressState)
    fun currentPlaybackPosMs(): Long = latestProgressState?.positionMs ?: latestPosMs
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPanX by rememberUpdatedState(panOffsetX)
    val latestPanY by rememberUpdatedState(panOffsetY)
    val latestSpeed by rememberUpdatedState(currentSpeed)
    val latestSeekSec by rememberUpdatedState(seekIntervalSec)
    val latestVolEnabled by rememberUpdatedState(isVolGestureEnabled)
    val latestBrightEnabled by rememberUpdatedState(isBrightGestureEnabled)
    val latestSeekEnabled by rememberUpdatedState(isSeekGestureEnabled)
    val latestLongPress2x by rememberUpdatedState(isLongPress2xEnabled)
    val latestPinchEnabled by rememberUpdatedState(isPinchZoomEnabled)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestShowVbHudPref by rememberUpdatedState(showVbHudPref)
    val latestShowSeekHudPref by rememberUpdatedState(showSeekHudPref)
    val latestShowActionFeedbackPills by rememberUpdatedState(showActionFeedbackPills)
    val latestCustomSkipSec by rememberUpdatedState(customSkipSec)

    val edgeSlopPx = with(density) { 20.dp.toPx() }
    val multiTapSlopPx = with(density) { 140.dp.toPx() }
    val topGestureDeadZonePx = with(density) { 44.dp.toPx() }
    val bottomGestureDeadZonePx = with(density) { 36.dp.toPx() }
    val isGlassHudActive = hudTheme == "GLASS" || hudTheme == "CINEMATIC"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isLocked, ui.isAnySheetOpen, allowGesturesInPanels) {
                if (isLocked) {
                    awaitEachGesture {
                        awaitFirstDown(pass = PointerEventPass.Main).consume()
                        val downTime = SystemClock.uptimeMillis()
                        while (true) {
                            val ev = awaitPointerEvent(pass = PointerEventPass.Main)
                            val active = ev.changes.filter { it.pressed }
                            ev.changes.forEach { it.consume() }
                            if (active.isEmpty()) break
                        }
                        if (SystemClock.uptimeMillis() - downTime < 350L) {
                            ui.controlsVisible = !ui.controlsVisible
                        }
                    }
                    return@pointerInput
                }
                if (ui.isAnySheetOpen && !latestAllowGesturesPanels) {
                    return@pointerInput
                }

                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Main)
                    val startTime = SystemClock.uptimeMillis()
                    val startPos = down.position
                    val screenWidth = size.width.toFloat().coerceAtLeast(1f)
                    val screenHeight = size.height.toFloat().coerceAtLeast(1f)
                    val isInSideEdgeSlop = startPos.x < edgeSlopPx || startPos.x > (screenWidth - edgeSlopPx)
                    val isInVerticalDeadZone = startPos.y < topGestureDeadZonePx || startPos.y > (screenHeight - bottomGestureDeadZonePx)

                    val downZone = PlayerGestureZoneMath.zoneForTapX(startPos.x, screenWidth, latestDoubleTapPct)
                    val lastTapZone = PlayerGestureZoneMath.zoneForTapX(ui.lastTapPosition.x, screenWidth, latestDoubleTapPct)
                    val downDx = startPos.x - ui.lastTapPosition.x
                    val downDy = startPos.y - ui.lastTapPosition.y
                    val downDistFromLast = sqrt(downDx * downDx + downDy * downDy)
                    val isConsecutiveOnDown = ui.lastTapTimeMs > 0L && isConsecutiveMultiTap(
                        elapsedSinceLastTapMs = startTime - ui.lastTapTimeMs,
                        tapDistancePx = downDistFromLast,
                        maxTapSlopPx = multiTapSlopPx,
                        currentZone = downZone,
                        lastZone = lastTapZone,
                        windowMs = 420L
                    )
                    if (isConsecutiveOnDown) {
                        ui.pendingSingleTapJob?.cancel()
                        ui.pendingSingleTapJob = null
                    }

                    var isDragging = false
                    var isZooming = false
                    var dragAxisLock = DragAxisLock.NONE
                    var currentPos = startPos
                    var localZoom = latestZoom
                    var localPanX = latestPanX
                    var localPanY = latestPanY

                    val initialBrightAtDown = ui.currentBrightness
                    val initialVolAtDown = ui.currentVolume
                    val initialSeekAtDown = currentPlaybackPosMs()
                    val initialSubPadAtDown = AppSettings.subtitleBottomPaddingDp.value
                    var pendingSubPadDp: Int? = null
                    var hasSeekTarget = false
                    var gestureFinishedNormally = false

                    try {
                    while (true) {
                        val remainingHoldMs = (450L - (SystemClock.uptimeMillis() - startTime)).coerceAtLeast(1L)
                        val event = if (!isDragging && !isZooming && !ui.isFastForwarding && latestLongPress2x && SystemClock.uptimeMillis() - startTime < 450L) {
                            withTimeoutOrNull(remainingHoldMs) {
                                awaitPointerEvent(pass = PointerEventPass.Main)
                            }
                        } else {
                            awaitPointerEvent(pass = PointerEventPass.Main)
                        }
                        if (event == null) {
                            // Stationary hold crossed 450ms threshold without needing pointer movement
                            if (latestLongPress2x && !ui.isFastForwarding && !isDragging && !isZooming) {
                                ui.pendingSingleTapJob?.cancel()
                                ui.pendingSingleTapJob = null
                                ui.lastTapTimeMs = 0L
                                ui.isFastForwarding = true
                                ui.speedBeforeHold = latestSpeed
                                ui.activeHoldSpeed = latestSpeedMult
                                if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSpeedChange(latestSpeedMult)
                            }
                            continue
                        }
                        val activePointers = event.changes.filter { it.pressed }

                        if (activePointers.isEmpty()) {
                            gestureFinishedNormally = true
                            pendingSubPadDp?.let { finalPad ->
                                AppSettings.setSubtitleBottomPaddingDp(finalPad)
                                pendingSubPadDp = null
                            }
                            ui.isBrightnessDragging = false
                            ui.isVolumeDragging = false
                            if (ui.isFastForwarding) {
                                ui.isFastForwarding = false
                                if (!ui.isSpeedLocked) {
                                    onSpeedChange(ui.speedBeforeHold)
                                }
                            }
                            if (dragAxisLock == DragAxisLock.CENTER_UP && !ui.isSpeedLocked &&
                                latestSwipeUpPlaylist && latestHasQueue &&
                                (currentPos.y - startPos.y) < -110f
                            ) {
                                ui.showQueueSheet = true
                            }
                            if (dragAxisLock == DragAxisLock.HORIZONTAL_SEEK && hasSeekTarget) {
                                onSeek(ui.seekPreviewTargetMs)
                                ui.showSeekPreviewHud = false
                            }
                            if (dragAxisLock == DragAxisLock.SUB_SEEK_H) {
                                val dirSign = if (currentPos.x - startPos.x >= 0f) 1 else -1
                                val finalSign = if (latestInvertSubSwipe) -dirSign else dirSign
                                val stepMs = 4000L * finalSign
                                val durMax = latestDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                onSeek((currentPlaybackPosMs() + stepMs).coerceIn(0L, durMax))
                                if (latestShowActionFeedbackPills) {
                                    ui.actionFeedbackPillText = if (finalSign > 0) "Next Dialogue (+4s)" else "Previous Dialogue (-4s)"
                                }
                            }
                            if (!isDragging && !isZooming && !ui.isFastForwarding && !isInSideEdgeSlop) {
                                val elapsed = SystemClock.uptimeMillis() - startTime
                                if (elapsed < 340L) {
                                    val now = SystemClock.uptimeMillis()
                                    val dx = currentPos.x - ui.lastTapPosition.x
                                    val dy = currentPos.y - ui.lastTapPosition.y
                                    val tapDist = sqrt(dx * dx + dy * dy)
                                    val zone = PlayerGestureZoneMath.zoneForTapX(currentPos.x, screenWidth, latestDoubleTapPct)
                                    val prevZone = PlayerGestureZoneMath.zoneForTapX(ui.lastTapPosition.x, screenWidth, latestDoubleTapPct)
                                    // Any tap landing quickly near the previous one (or in the same
                                    // left/right seek zone) is treated as a multi-tap and never toggles HUD.
                                    val isMultiTapCandidate = isConsecutiveOnDown || (
                                        ui.lastTapTimeMs > 0L && isConsecutiveMultiTap(
                                            elapsedSinceLastTapMs = now - ui.lastTapTimeMs,
                                            tapDistancePx = tapDist,
                                            maxTapSlopPx = multiTapSlopPx,
                                            currentZone = zone,
                                            lastZone = prevZone,
                                            windowMs = 460L
                                        )
                                    )

                                    if (isMultiTapCandidate) {
                                        ui.pendingSingleTapJob?.cancel()
                                        ui.pendingSingleTapJob = null
                                        ui.lastTapTimeMs = now
                                        ui.lastTapPosition = currentPos
                                        ui.lastSeekTimeMs = now
                                        val action = when (zone) {
                                            GestureTapZone.LEFT -> latestLeftAction
                                            GestureTapZone.RIGHT -> latestRightAction
                                            GestureTapZone.CENTER -> if (!latestDoubleTapCenterPP) {
                                                DoubleTapActionCatalog.ACTION_NONE
                                            } else latestCenterAction
                                        }
                                        val intervalMs = latestSeekSec * 1000L
                                        val maxDur = latestDurationMs.coerceAtLeast(0L)
                                        when (action) {
                                            DoubleTapActionCatalog.ACTION_SEEK -> {
                                                val isCenterZone = zone == GestureTapZone.CENTER
                                                val sideStr = when (zone) {
                                                    GestureTapZone.LEFT -> "LEFT"
                                                    GestureTapZone.RIGHT -> "RIGHT"
                                                    GestureTapZone.CENTER -> ""
                                                }
                                                val isContinuingSameSide = sideStr.isNotEmpty() && ui.doubleTapRippleSide == sideStr && ui.pendingDoubleTapTargetMs != null
                                                val basePosMs = if (isContinuingSameSide) ui.pendingDoubleTapTargetMs!! else currentPlaybackPosMs()
                                                ui.accumulatedDoubleTapSec = if (isContinuingSameSide) {
                                                    ui.accumulatedDoubleTapSec + latestSeekSec
                                                } else latestSeekSec
                                                ui.doubleTapRippleSide = sideStr
                                                // Restart the shared visibility timer in
                                                // VideoPlayerScreen; it clears the ripple,
                                                // accumulated counter, and target 800ms after the last tap.
                                                if (!isCenterZone) {
                                                    ui.doubleTapResetSeq++
                                                }
                                                val target = if (zone == GestureTapZone.LEFT) {
                                                    (basePosMs - intervalMs).coerceAtLeast(0L)
                                                } else {
                                                    if (maxDur > 0L) (basePosMs + intervalMs).coerceAtMost(maxDur) else basePosMs + intervalMs
                                                }
                                                ui.pendingDoubleTapTargetMs = if (isCenterZone) null else target
                                                onSeek(target)
                                                if (isCenterZone && latestShowActionFeedbackPills) {
                                                    ui.actionFeedbackPillText = "Seek +${latestSeekSec}s"
                                                }
                                            }
                                            DoubleTapActionCatalog.ACTION_CUSTOM_SKIP -> {
                                                val cur = currentPlaybackPosMs()
                                                val target = if (maxDur > 0L) (cur + latestCustomSkipSec * 1000L).coerceAtMost(maxDur) else cur + latestCustomSkipSec * 1000L
                                                onSeek(target)
                                                if (latestShowActionFeedbackPills) ui.actionFeedbackPillText = "Skip +${latestCustomSkipSec}s"
                                            }
                                            DoubleTapActionCatalog.ACTION_PLAY_PAUSE -> onPlayPauseClick()
                                            // No-op for multi-taps mapped to "None": a rapid tap
                                            // sequence must never pop the controller/HUD.
                                            else -> Unit
                                        }
                                        if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else {
                                        ui.pendingSingleTapJob?.cancel()
                                        ui.lastTapTimeMs = now
                                        ui.lastTapPosition = currentPos
                                        ui.pendingSingleTapJob = coroutineScope.launch {
                                            // Slightly longer than the 420ms multi-tap down window so a
                                            // follow-up tap always cancels the HUD toggle cleanly.
                                            kotlinx.coroutines.delay(430L)
                                            ui.pendingSingleTapJob = null
                                            if (latestSingleTapPause) {
                                                onPlayPauseClick()
                                            }
                                            if (!ui.isAnySheetOpen) {
                                                ui.controlsVisible = !ui.controlsVisible
                                            }
                                        }
                                    }
                                }
                            } else if (isDragging || isZooming || ui.isFastForwarding) {
                                ui.lastTapTimeMs = 0L
                            }
                            break
                        }

                        if (activePointers.size >= 2 && latestPinchEnabled) {
                            if (!isZooming) {
                                ui.pendingSingleTapJob?.cancel()
                                ui.pendingSingleTapJob = null
                                ui.lastTapTimeMs = 0L
                                isZooming = true
                                isDragging = false
                                dragAxisLock = DragAxisLock.NONE
                                ui.isBrightnessDragging = false
                                ui.isVolumeDragging = false
                                ui.showBrightnessHud = false
                                ui.showVolumeHud = false
                                ui.showSeekPreviewHud = false
                            }
                            val zoomFactor = event.calculateZoom()
                            val pan = event.calculatePan()
                            localZoom = (localZoom * zoomFactor).coerceIn(0.5f, 4.0f)
                            if (localZoom > 1.0f) {
                                val maxPanX = screenWidth * (localZoom - 1f) * 0.5f
                                val maxPanY = screenHeight * (localZoom - 1f) * 0.5f
                                localPanX = (localPanX + pan.x).coerceIn(-maxPanX, maxPanX)
                                localPanY = (localPanY + pan.y).coerceIn(-maxPanY, maxPanY)
                            } else {
                                localPanX = 0f
                                localPanY = 0f
                            }
                            onZoomPanChange(localZoom, localPanX, localPanY)
                            ui.showZoomBanner = true
                            ui.zoomBannerSeq++
                            event.changes.forEach { it.consume() }
                        } else if (activePointers.size == 1 && !isZooming) {
                            val change = activePointers[0]
                            currentPos = change.position
                            val dx = currentPos.x - startPos.x
                            val dy = currentPos.y - startPos.y
                            val distance = sqrt(dx * dx + dy * dy)

                            val holdDuration = SystemClock.uptimeMillis() - startTime
                            if (latestLongPress2x && distance < 22f && holdDuration > 450L && !ui.isFastForwarding && !isDragging) {
                                ui.pendingSingleTapJob?.cancel()
                                ui.pendingSingleTapJob = null
                                ui.lastTapTimeMs = 0L
                                ui.isFastForwarding = true
                                ui.speedBeforeHold = latestSpeed
                                ui.activeHoldSpeed = latestSpeedMult
                                if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSpeedChange(latestSpeedMult)
                            }
                            if (ui.isFastForwarding && !ui.isSpeedLocked) {
                                if (shouldLockHoldSpeed(ui.isFastForwarding, ui.isSpeedLocked, dy)) {
                                    ui.isSpeedLocked = true
                                    ui.showSpeedLockBanner = true
                                    ui.speedLockBannerSeq++
                                    if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } else if (latestLongPressSpeedVar && abs(dx) >= 24f) {
                                    val newSpeed = computeVariableHoldSpeed(
                                        startSpeedMult = latestSpeedMult,
                                        dx = dx,
                                        screenWidth = screenWidth,
                                        enabled = latestLongPressSpeedVar
                                    )
                                    if (abs(newSpeed - ui.activeHoldSpeed) > 0.01f) {
                                        ui.activeHoldSpeed = newSpeed
                                        onSpeedChange(newSpeed)
                                        if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }

                            if (!ui.isFastForwarding && dragAxisLock == DragAxisLock.NONE) {
                                val axis = resolvePrimaryDragAxis(dx = dx, dy = dy, minThresholdPx = 24f, dominanceRatio = 1.4f)
                                if (axis != null) {
                                    val zone = PlayerGestureZoneMath.zoneForTapX(startPos.x, screenWidth, latestDoubleTapPct)
                                    val inSubZone = startPos.y > screenHeight * 0.78f
                                    dragAxisLock = when {
                                        axis == "H" && latestControlsDrawerEnabled && startPos.x > screenWidth * 0.86f && dx < 0f -> DragAxisLock.EDGE_DRAWER
                                        isInSideEdgeSlop -> DragAxisLock.IGNORED
                                        axis == "H" && inSubZone && latestSwipeSubDialog -> DragAxisLock.SUB_SEEK_H
                                        axis == "H" -> if (latestSeekEnabled) DragAxisLock.HORIZONTAL_SEEK else DragAxisLock.IGNORED
                                        isInVerticalDeadZone -> DragAxisLock.IGNORED
                                        axis == "V" && inSubZone && latestHoldMoveSub -> DragAxisLock.SUB_MOVE_V
                                        axis == "V" && zone == GestureTapZone.CENTER && dy < -40f && latestSwipeUpPlaylist && latestHasQueue -> DragAxisLock.CENTER_UP
                                        axis == "V" -> resolveVerticalGestureSideLock(
                                            startX = startPos.x,
                                            screenWidth = screenWidth,
                                            volumeOnRight = latestVolOnRight,
                                            brightnessEnabled = latestBrightEnabled,
                                            volumeEnabled = latestVolEnabled
                                        )
                                        else -> DragAxisLock.IGNORED
                                    }
                                    isDragging = true
                                    val hudVisibility = resolveExclusiveHudVisibility(
                                        axisLock = dragAxisLock,
                                        showVbHudPref = latestShowVbHudPref,
                                        showSeekHudPref = latestShowSeekHudPref && latestDurationMs > 0L
                                    )
                                    ui.showBrightnessHud = hudVisibility.showBrightnessHud
                                    ui.showVolumeHud = hudVisibility.showVolumeHud
                                    ui.showSeekPreviewHud = hudVisibility.showSeekPreviewHud
                                    ui.isBrightnessDragging = dragAxisLock == DragAxisLock.VERTICAL_BRIGHTNESS
                                    ui.isVolumeDragging = dragAxisLock == DragAxisLock.VERTICAL_VOLUME
                                }
                            }

                            if (!ui.isFastForwarding && dragAxisLock != DragAxisLock.NONE && dragAxisLock != DragAxisLock.IGNORED) {
                                if (dragAxisLock == DragAxisLock.EDGE_DRAWER && dx < -65f) {
                                    ui.showEdgeDrawer = true
                                }

                                when (dragAxisLock) {
                                    DragAxisLock.SUB_MOVE_V -> {
                                        val nextPad = (initialSubPadAtDown + (-dy / 4.5f).roundToInt()).coerceIn(0, 120)
                                        pendingSubPadDp = nextPad
                                        if (latestShowActionFeedbackPills) ui.actionFeedbackPillText = "Sub Position: ${nextPad}dp"
                                        change.consume()
                                    }
                                    DragAxisLock.HORIZONTAL_SEEK -> if (latestSeekEnabled && latestDurationMs > 0L) {
                                        val deltaFraction = (dx / screenWidth) * PlayerGestureZoneMath.normalizeSeekSensitivity(latestHSens)
                                        val deltaMs = (deltaFraction * 90_000L).toLong()
                                        ui.seekPreviewDeltaMs = deltaMs
                                        ui.seekPreviewTargetMs = (initialSeekAtDown + deltaMs).coerceIn(0L, latestDurationMs)
                                        hasSeekTarget = true
                                        ui.showVolumeHud = false
                                        ui.showBrightnessHud = false
                                        ui.isVolumeDragging = false
                                        ui.isBrightnessDragging = false
                                        ui.showSeekPreviewHud = latestShowSeekHudPref
                                        change.consume()
                                    }
                                    DragAxisLock.VERTICAL_VOLUME -> if (latestVolEnabled) {
                                        val capF = latestVolCap.coerceIn(100, 200).toFloat()
                                        val deltaY = -dy / (screenHeight * 0.7f) * 100f
                                        val next = (initialVolAtDown + deltaY).coerceIn(0f, capF)
                                        ui.currentVolume = next
                                        ui.loudnessBoost = next
                                        onVolumeChange(next)
                                        ui.showSeekPreviewHud = false
                                        ui.showBrightnessHud = false
                                        ui.isBrightnessDragging = false
                                        ui.isVolumeDragging = true
                                        ui.volumeHudSeq++
                                        ui.showVolumeHud = latestShowVbHudPref
                                        change.consume()
                                    }
                                    DragAxisLock.VERTICAL_BRIGHTNESS -> if (latestBrightEnabled) {
                                        val deltaY = -dy / (screenHeight * 0.7f)
                                        val next = (initialBrightAtDown + deltaY).coerceIn(0.01f, 2.0f)
                                        ui.currentBrightness = next
                                        onBrightnessChange(next)
                                        ui.showSeekPreviewHud = false
                                        ui.showVolumeHud = false
                                        ui.isVolumeDragging = false
                                        ui.isBrightnessDragging = true
                                        ui.brightnessHudSeq++
                                        ui.showBrightnessHud = latestShowVbHudPref
                                        change.consume()
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                    } finally {
                        if (!gestureFinishedNormally) {
                            ui.isBrightnessDragging = false
                            ui.isVolumeDragging = false
                            ui.showBrightnessHud = false
                            ui.showVolumeHud = false
                            ui.showSeekPreviewHud = false
                            if (ui.isFastForwarding) {
                                ui.isFastForwarding = false
                                if (!ui.isSpeedLocked) {
                                    onSpeedChange(ui.speedBeforeHold)
                                }
                            }
                        }
                    }
                }
            }
    )

    // Gesture 1 HUD: Colorful Level-by-Level Brightness Capsule (Classic HUD only; Glass HUD renders inside CinematicGlassHud)
    if (!isGlassHudActive && ui.showBrightnessHud && !ui.showSeekPreviewHud) {
        val safeBright = ui.currentBrightness.coerceIn(0f, 2f)
        val normalFrac = safeBright.coerceIn(0f, 1f)
        val boostFrac = if (safeBright > 1f) (safeBright - 1f).coerceIn(0f, 1f) else 0f
        val brightIcon = when {
            safeBright <= 0.33f -> Icons.Rounded.BrightnessLow
            safeBright <= 0.66f -> Icons.Rounded.BrightnessMedium
            else -> Icons.Rounded.BrightnessHigh
        }
        FrostedVerticalSliderOverlay(
            percentageText = "${(safeBright * 100f).roundToInt()}%",
            fillFraction = normalFrac,
            overflowFraction = boostFrac,
            overflowColor = Color(0xFFFF7A00),
            icon = brightIcon,
            isDragging = ui.isBrightnessDragging,
            kind = GestureLevelKind.BRIGHTNESS,
            modifier = Modifier
                .align(if (volOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(end = if (volOnRight) 24.dp else 0.dp, start = if (volOnRight) 0.dp else 24.dp)
        )
    }

    // Gesture 2 HUD: Colorful Level-by-Level Volume Capsule (shown on opposite side of drag thumb)
    if (!isGlassHudActive && ui.showVolumeHud && !ui.showSeekPreviewHud) {
        val safeVol = ui.currentVolume.coerceAtLeast(0f)
        val normalFrac = (safeVol.coerceIn(0f, 100f) / 100f)
        val maxBoost = (volumeBoostCap - 100).coerceAtLeast(1).toFloat()
        val boostFrac = if (safeVol > 100f) ((safeVol - 100f) / maxBoost).coerceIn(0f, 1f) else 0f
        val volIcon = when {
            safeVol <= 0.5f -> Icons.AutoMirrored.Rounded.VolumeOff
            safeVol > 100f -> Icons.Rounded.Bolt
            safeVol <= 30f -> Icons.AutoMirrored.Rounded.VolumeMute
            safeVol <= 65f -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        }
        FrostedVerticalSliderOverlay(
            percentageText = "${safeVol.roundToInt()}%",
            fillFraction = normalFrac,
            overflowFraction = boostFrac,
            overflowColor = Color(0xFFEF4444),
            icon = volIcon,
            isDragging = ui.isVolumeDragging,
            kind = GestureLevelKind.VOLUME,
            modifier = Modifier
                .align(if (volOnRight) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(start = if (volOnRight) 24.dp else 0.dp, end = if (volOnRight) 0.dp else 24.dp)
        )
    }

    // Gesture 3 HUD: Horizontal Scrub Preview — clean floating numbers only (no background card/shadow)
    if (ui.showSeekPreviewHud && !ui.showVolumeHud && !ui.showBrightnessHud) {
        val textOutline = Shadow(
            color = Color.Black.copy(alpha = 0.85f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formatDuration(ui.seekPreviewTargetMs),
                style = TextStyle(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    shadow = textOutline
                ),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "[ ${if (ui.seekPreviewDeltaMs >= 0) "+" else ""}${ui.seekPreviewDeltaMs / 1000}s ]",
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = playerSheetAccent(),
                    shadow = textOutline
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }

    // Gesture 4 HUD: Double-Tap Circular Arc Seek Ripple or Compact Skip Pill (Classic HUD only; Glass HUD draws its own single overlay)
    if (!isGlassHudActive && ui.doubleTapRippleSide != null) {
        if (showSeekRipple) {
            DoubleTapSeekArcOverlay(
                side = ui.doubleTapRippleSide!!,
                accumulatedSec = ui.accumulatedDoubleTapSec.coerceAtLeast(seekIntervalSec),
                modifier = Modifier.align(if (ui.doubleTapRippleSide == "LEFT") Alignment.CenterStart else Alignment.CenterEnd)
            )
        } else {
            DoubleTapCompactSeekPill(
                side = ui.doubleTapRippleSide!!,
                accumulatedSec = ui.accumulatedDoubleTapSec.coerceAtLeast(seekIntervalSec),
                modifier = Modifier
                    .align(if (ui.doubleTapRippleSide == "LEFT") Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp)
            )
        }
    }

    // Gesture 5 HUD: Active Zoom Indicator Pill (auto-dismisses after zoom settles)
    val isPortraitOverlay = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val overlayTopPad = if (isPortraitOverlay) 118.dp else 76.dp
    if (abs(zoomScale - 1.0f) > 0.04f && showZoomFeedbackOverlay && ui.showZoomBanner) {
        val zoomAccent = playerSheetAccent()
        val zoomOnAccent = playerOnAccentColor(zoomAccent)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = zoomAccent,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = overlayTopPad)
                .clickable {
                    ui.showZoomBanner = false
                    onZoomPanChange(1.0f, 0f, 0f)
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Zoom", tint = zoomOnAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Zoom: ${(zoomScale * 100).roundToInt()}% • Reset",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = zoomOnAccent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Gesture 6 HUD: Hold Speed Fast Forward Pulse Pill
    AnimatedVisibility(
        visible = ui.isFastForwarding && showHoldSpeedOverlay,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = overlayTopPad)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFF7A00),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                val cue = if (isLongPressSpeedVarEnabled) "Slide ↔ speed / ↑ Lock" else "↑ Lock"
                Text(
                    text = "${String.format(Locale.US, "%.1fX", ui.activeHoldSpeed)}  ·  $cue",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Active A-B Loop Badge
    if (abLoopActive && abLoopEndMs > abLoopStartMs && !ui.controlsVisible) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = playerSheetAccent().copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = 18.dp)
                .clickable { ui.showAbLoopSheet = true }
        ) {
            Text(
                text = "A-B Loop: ${formatDuration(abLoopStartMs)} → ${formatDuration(abLoopEndMs)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = playerOnAccentColor(playerSheetAccent()),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }

    // Verified Screenshot Toast Banner
    AnimatedVisibility(
        visible = ui.visibleScreenshotMsg != null,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = 80.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF059669),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ui.visibleScreenshotMsg.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Buffering Indicator (Classic HUD only; Glass HUD renders a single non-overlapping GlassCenterOrb ring)
    AnimatedVisibility(
        visible = isBuffering && showLoadingCircle && playbackErrorMessage.isNullOrBlank() && !isGlassHudActive,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = Modifier.align(Alignment.Center)
    ) {
        GlowingCircularBufferIndicator(
            accentColor = playerSheetAccent(),
            text = "Buffering"
        )
    }

    // Structured Playback Error Overlay
    if (!playbackErrorMessage.isNullOrBlank()) {
        var showQrError by remember(playbackErrorMessage) { mutableStateOf(false) }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xEC0D1119),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(40.dp)
                )
                Text("Playback Error", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    text = playbackErrorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
                if (showQrError) {
                    val qrBmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(
                        initialValue = null,
                        playbackErrorDetails,
                        showQrError,
                    ) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            onBuildPlaybackErrorQr(360)
                        }
                    }
                    val loadedQrBmp = qrBmp
                    if (loadedQrBmp != null) {
                        Surface(color = Color.White, shape = RoundedCornerShape(12.dp)) {
                            Image(
                                bitmap = loadedQrBmp.asImageBitmap(),
                                contentDescription = "Error Diagnostic QR",
                                modifier = Modifier.size(160.dp).padding(8.dp)
                            )
                        }
                    } else if (!playbackErrorDetails.isNullOrBlank()) {
                        Text(
                            text = playbackErrorDetails,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Start
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onRetryPlayback) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                    if (onSwitchEngineAndRetry != null) {
                        OutlinedButton(onClick = onSwitchEngineAndRetry) {
                            val altLabel = if (activeEngine.equals("MPV", ignoreCase = true)) "Try Native" else "Try MPV"
                            Text(altLabel, color = Color.White)
                        }
                    } else if (decoderPriority != "SW_PREFER") {
                        OutlinedButton(onClick = onSwitchToSoftwareAndRetry) {
                            Text("Try SW Decoder", color = Color.White)
                        }
                    }
                }
                if (onSwitchEngineAndRetry != null && decoderPriority != "SW_PREFER") {
                    TextButton(onClick = onSwitchToSoftwareAndRetry) {
                        Text("Try Software Decoder", color = Color.White.copy(alpha = 0.85f))
                    }
                }
                if (!playbackErrorDetails.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { showQrError = !showQrError }) {
                            Text(if (showQrError) "Hide Details" else "Details / QR", color = Color.White.copy(alpha = 0.85f))
                        }
                        TextButton(onClick = onSharePlaybackError) {
                            Text("Share", color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
                TextButton(onClick = onBackClick) {
                    Text("Close Player", color = Color.White.copy(alpha = 0.7f))
                }
            }
        }
    }
}
