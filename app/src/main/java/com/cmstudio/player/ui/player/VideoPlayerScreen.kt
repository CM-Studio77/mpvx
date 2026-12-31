package com.cmstudio.player.ui.player

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.player.IntroLookupResult
import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.syncplay.SyncplayManager
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.glass.CinematicGlassHud
import com.cmstudio.player.ui.theme.CinematicGlassColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale

data class PlayerTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean,
    val secondarySelected: Boolean = false,
    val isExternal: Boolean = false,
    val isSupported: Boolean = true
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    videoTitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long = 0L,
    progressState: PlayerProgressState? = null,
    isHwDecoder: Boolean,
    decoderPriority: String = "AUTO",
    activeDecoderName: String = "",
    isLocked: Boolean,
    isInPipMode: Boolean = false,
    orientationMode: String = "Auto-Rotate",
    onToggleOrientation: () -> Unit = {},
    activeEngine: String = "Media3",
    smoothMotionEnabled: Boolean = false,
    targetFps: Int = 120,
    detectedFps: Float = 24f,
    droppedFrames: Int = 0,
    detectedBitDepth: Int = 0,
    liveStats: com.cmstudio.player.engine.MpvLiveStatsSnapshot = com.cmstudio.player.engine.MpvLiveStatsSnapshot(),
    hdrFormatText: String = "SDR",
    bitrateText: String = "",
    initialSheet: String = "",
    zoomScale: Float = 1.0f,
    panOffsetX: Float = 0f,
    panOffsetY: Float = 0f,
    aspectRatioMode: String = "Fit",
    codecName: String = "Video",
    resolutionText: String = "",
    channelLayoutText: String = "Stereo",
    mediaUri: Uri? = null,
    initialVolume: Float = 100f,
    initialBrightness: Float = 0.7f,
    currentSpeed: Float = 1.0f,
    repeatMode: String = "OFF",
    hasPreviousTrack: Boolean = false,
    hasNextTrack: Boolean = false,
    queueTitles: List<String> = emptyList(),
    currentQueueIndex: Int = 0,
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L,
    abLoopActive: Boolean = false,
    screenshotEventId: Int = 0,
    screenshotSuccessMessage: String? = null,
    playbackErrorMessage: String? = null,
    playbackErrorDetails: String? = null,
    onSharePlaybackError: () -> Unit = {},
    onBuildPlaybackErrorQr: (Int) -> android.graphics.Bitmap? = { null },
    audioTrackOptions: List<PlayerTrackOption> = emptyList(),
    liveExoTracks: androidx.media3.common.Tracks? = null,
    subtitleTrackOptions: List<PlayerTrackOption> = emptyList(),
    subtitlesDisabled: Boolean = true,
    onSelectAudioTrack: (Int, Int) -> Unit = { _, _ -> },
    onSelectSubtitleTrack: (Int, Int) -> Unit = { _, _ -> },
    onDisableSubtitles: () -> Unit = {},
    onRequestSubtitleFile: () -> Unit = {},
    onAttachExternalSubtitleUri: (Uri) -> Unit = {},
    onSubtitleDelayChange: (Int) -> Unit = {},
    onAudioDelayChange: (Int) -> Unit = {},
    onEqualizerPresetChange: (String) -> Unit = {},
    chapters: List<VideoChapterItem> = emptyList(),
    currentChapterIndex: Int = -1,
    videoTrackOptions: List<PlayerTrackOption> = emptyList(),
    isShuffleEnabled: Boolean = false,
    isMirrored: Boolean = false,
    isFlippedVertical: Boolean = false,
    ambientColorArgb: Long = 0L,
    sleepTimerRemainingMs: Long = 0L,
    sleepTimerUntilEnd: Boolean = false,
    secondarySubtitleText: String = "",
    secondarySubtitleTitle: String = "",
    translatedSubtitleText: String = "",
    primarySubtitleText: String = "",
    onSelectVideoQualityTrack: (Int, Int) -> Unit = { _, _ -> },
    onResetVideoQualityAuto: () -> Unit = {},
    onRequestExternalAudioFile: () -> Unit = {},
    onSelectSecondarySubtitleTrack: (PlayerTrackOption) -> Unit = {},
    onRequestSecondarySubtitleFile: () -> Unit = {},
    onClearSecondarySubtitle: () -> Unit = {},
    onRequestCustomSubtitleFont: () -> Unit = {},
    onClearCustomSubtitleFont: () -> Unit = {},
    onSubtitleSpeedChange: (Int) -> Unit = {},
    onCustomEqBandsChange: (List<Float>) -> Unit = {},
    onAudioChannelModeChange: (String) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onToggleMirror: () -> Unit = {},
    onToggleVerticalFlip: () -> Unit = {},
    onToggleAmbientMode: () -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfVideo: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onToggleBackgroundPlayback: () -> Unit = { AppSettings.setBackgroundPlayback(!AppSettings.backgroundPlayback.value) },
    onPlayPauseClick: () -> Unit,
    onPreviousTrack: () -> Unit = {},
    onNextTrack: () -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit = {},
    onSeek: (Long) -> Unit,
    onFrameStep: (Int) -> Unit = {},
    onToggleDecoder: () -> Unit,
    onDecoderPriorityChange: (String) -> Unit = {},
    onToggleLock: () -> Unit,
    onToggleSmoothMotion: () -> Unit = {},
    onEngineSwitch: (String) -> Unit = {},
    onSpeedChange: (Float) -> Unit = {},
    onRepeatModeCycle: () -> Unit = {},
    onSetAbStart: (Long) -> Unit = {},
    onSetAbEnd: (Long) -> Unit = {},
    onToggleAbLoop: (Boolean) -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    onAspectRatioChange: (String) -> Unit = {},
    onZoomPanChange: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onBrightnessChange: (Float) -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
    onCaptureScreenshot: () -> Unit = {},
    onDownloadStream: () -> Unit = {},
    onRetryPlayback: () -> Unit = {},
    onSwitchToSoftwareAndRetry: () -> Unit = {},
    autoCropActive: Boolean = false,
    onAutoCropClick: () -> Unit = {},
    isBuiltInTorrentPlayback: Boolean = false,
    onOpenTorrentSettings: () -> Unit = {},
    onRunCustomButton: (CustomPlayerButton) -> Unit = {},
    onControlsVisibilityChanged: (Boolean) -> Unit = {},
    onPipClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seekIntervalSec by AppSettings.doubleTapSeconds.collectAsState()
    val isVolGestureEnabled by AppSettings.volumeGesture.collectAsState()
    val isBrightGestureEnabled by AppSettings.brightnessGesture.collectAsState()
    val isSeekGestureEnabled by AppSettings.seekGesture.collectAsState()
    val isLongPress2xEnabled by AppSettings.longPress2x.collectAsState()
    val isLongPressSpeedVarEnabled by AppSettings.longPressSpeedVariable.collectAsState()
    val isPinchZoomEnabled by AppSettings.pinchZoomEnabled.collectAsState()
    val hapticEnabled by AppSettings.hapticFeedback.collectAsState()
    val isFrostedSheets by AppSettings.isFrostedPlayerSheets.collectAsState()
    val isLiquidGlass by AppSettings.isLiquidGlassEnabled.collectAsState()
    val isAmoled by AppSettings.isAmoled.collectAsState()
    val userFrostOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val seekbarStyle by AppSettings.seekbarStyle.collectAsState()
    val showHudTelemetry by AppSettings.showHudTelemetry.collectAsState()
    val playerControlSize by AppSettings.playerControlSize.collectAsState()
    val topRightCsv by AppSettings.topRightHudControls.collectAsState()
    val bottomLeftCsv by AppSettings.bottomLeftHudControls.collectAsState()
    val bottomRightCsv by AppSettings.bottomRightHudControls.collectAsState()
    val showRotationOverlay by AppSettings.showScreenRotationOverlay.collectAsState()
    val showAspectOverlay by AppSettings.showAspectRatioOverlay.collectAsState()
    val showSpeedOverlay by AppSettings.showPlaybackSpeedOverlay.collectAsState()
    val showDecoderOverlay by AppSettings.showDecoderOverlay.collectAsState()
    val showShuffleOverlay by AppSettings.showShuffleOverlay.collectAsState()
    val showLoopOverlay by AppSettings.showLoopOverlay.collectAsState()
    val showPipOverlay by AppSettings.showPipOverlay.collectAsState()
    val showScreenshotOverlay by AppSettings.showScreenshotOverlay.collectAsState()

    val btnSizeDp = when (playerControlSize) {
        "COMPACT" -> 34.dp
        "LARGE" -> 44.dp
        else -> 38.dp
    }
    val btnIconSizeDp = when (playerControlSize) {
        "COMPACT" -> 16.dp
        "LARGE" -> 22.dp
        else -> 18.dp
    }
    val currentConfig = LocalConfiguration.current
    val isLandscape = currentConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenWidthDp = currentConfig.screenWidthDp
    val isCompactWidth = screenWidthDp < 500 && !isLandscape
    val bottomBtnSizeDp = if (isCompactWidth) minOf(btnSizeDp, 32.dp) else btnSizeDp
    val bottomBtnIconSizeDp = if (isCompactWidth) minOf(btnIconSizeDp, 16.dp) else btnIconSizeDp
    val bottomClusterGapDp = if (isCompactWidth) 5.dp else 8.dp

    val activeSheetColor = when {
        isAmoled -> Color.Black
        isFrostedSheets || isLiquidGlass -> Color(0xFF141820).copy(alpha = userFrostOpacity.coerceIn(0.68f, 0.94f))
        else -> Color(0xFF141820)
    }
    val hudTheme by AppSettings.playerControlsTheme.collectAsState()
    val hideBtnBg by AppSettings.hidePlayerButtonsBg.collectAsState()
    val forceDarkBtnBg by AppSettings.forceDarkPlayerButtonsBg.collectAsState()
    val showSeekbarOuter by AppSettings.showSeekbarOuterContainer.collectAsState()
    val portraitCtrlPos by AppSettings.portraitControlsPosition.collectAsState()
    val hudAutoHideMs by AppSettings.hudAutoHideMs.collectAsState()
    val safeAreaWindow by AppSettings.safeAreaWindow.collectAsState()
    val showLoadingCircle by AppSettings.showLoadingCircle.collectAsState()
    val doubleTapAreaPct by AppSettings.doubleTapAreaWidthPct.collectAsState()
    val doubleTapCenterPP by AppSettings.doubleTapCenterPlayPause.collectAsState()
    val useSingleTapPause by AppSettings.useSingleTapToPause.collectAsState()
    val volOnRight by AppSettings.displayVolumeOnRight.collectAsState()
    val holdSpeedMult by AppSettings.holdSpeedMultiplier.collectAsState()
    val hSwipeSens by AppSettings.horizontalSwipeSensitivity.collectAsState()
    val showSeekHudPref by AppSettings.showGestureSeekOverlay.collectAsState()
    val showVbHudPref by AppSettings.showGestureVolBrightOverlay.collectAsState()
    val swipeUpPlaylistPref by AppSettings.swipeUpOpensPlaylist.collectAsState()
    val customSkipSec by AppSettings.customSkipDurationSec.collectAsState()
    val ambientEnabled by AppSettings.ambientModeEnabled.collectAsState()
    val dualSubEnabled by AppSettings.dualSubtitles.collectAsState()
    val secondarySubColor by AppSettings.secondarySubtitleColor.collectAsState()
    val subBottomPadDp by AppSettings.subtitleBottomPaddingDp.collectAsState()
    val portraitBottomCsv by AppSettings.portraitBottomHudControls.collectAsState()
    val controlsDrawerEnabled by AppSettings.controlsDrawerEnabled.collectAsState()
    val allowGesturesInPanels by AppSettings.allowGesturesInPanels.collectAsState()
    val showSeekRipple by AppSettings.showSeekRipple.collectAsState()
    val showSeekTimeInHud by AppSettings.showSeekTimeInHud.collectAsState()
    val showBufferedRangeOnSeekbar by AppSettings.showBufferedRangeOnSeekbar.collectAsState()
    val showChaptersOnSeekbar by AppSettings.showChaptersOnSeekbar.collectAsState()
    val seekOnRelease by AppSettings.seekOnRelease.collectAsState()
    val doubleTapLeftAction by AppSettings.doubleTapLeftAction.collectAsState()
    val doubleTapCenterAction by AppSettings.doubleTapCenterAction.collectAsState()
    val doubleTapRightAction by AppSettings.doubleTapRightAction.collectAsState()
    val showHoldSpeedOverlay by AppSettings.showHoldSpeedOverlay.collectAsState()
    val showZoomFeedbackOverlay by AppSettings.showZoomFeedbackOverlay.collectAsState()
    val showRepeatShuffleOverlay by AppSettings.showRepeatShuffleOverlay.collectAsState()
    val showActionFeedbackPills by AppSettings.showActionFeedbackPills.collectAsState()
    val holdDragMovesSubtitles by AppSettings.holdDragMovesSubtitles.collectAsState()
    val swipeSubtitlesToSeekDialog by AppSettings.swipeSubtitlesToSeekDialog.collectAsState()
    val invertSwipeSubtitlesDirection by AppSettings.invertSwipeSubtitlesDirection.collectAsState()
    val bgPlaybackEnabled by AppSettings.backgroundPlayback.collectAsState()
    val volumeBoostCap by AppSettings.volumeBoostCapPct.collectAsState()
    val introOutroEnabled by AppSettings.introOutroEnabled.collectAsState()
    val introProviderMode by AppSettings.introProvider.collectAsState()
    val autoSkipIntro by AppSettings.autoSkipIntro.collectAsState()
    val autoSkipOutro by AppSettings.autoSkipOutro.collectAsState()
    val sponsorBlockEnabled by AppSettings.sponsorBlockEnabled.collectAsState()
    val sponsorBlockCats by AppSettings.sponsorBlockCategories.collectAsState()
    val sponsorBlockApiUrl by AppSettings.sponsorBlockApiUrl.collectAsState()
    val autoSkipSponsor by AppSettings.autoSkipSponsor.collectAsState()
    val detectIntroFromChapters by AppSettings.detectIntroFromChapters.collectAsState()
    val customIntroCsv by AppSettings.customIntroKeywords.collectAsState()
    val customOutroCsv by AppSettings.customOutroKeywords.collectAsState()
    val showProviderStatusOverlay by AppSettings.showProviderStatusOverlay.collectAsState()
    val showBackgroundPlayOverlay by AppSettings.showBackgroundPlayOverlay.collectAsState()
    val showPlayerClock by AppSettings.showPlayerClock.collectAsState()
    val showRemainingTimeByDefault by AppSettings.showRemainingTimeByDefault.collectAsState()
    val playerClockFormat by AppSettings.playerClockFormat.collectAsState()
    val statsOverlayPage by AppSettings.statsOverlayPage.collectAsState()
    val syncplayState by SyncplayManager.state.collectAsState()

    val ui = remember {
        PlayerOverlayUiState(
            initialBrightness = initialBrightness,
            initialVolume = initialVolume,
            initialHoldSpeed = holdSpeedMult,
            initialCurrentSpeed = currentSpeed,
            initialShowEngineSheet = initialSheet == "decoder"
        )
    }
    LaunchedEffect(initialBrightness) {
        ui.currentBrightness = initialBrightness.coerceIn(0.01f, 1.0f)
    }
    LaunchedEffect(initialVolume) {
        ui.currentVolume = initialVolume
        ui.loudnessBoost = initialVolume
    }

    val introLookupState = remember { mutableStateOf(IntroLookupResult(emptyList(), "", false)) }
    val autoSkippedSegmentKeys = remember(videoTitle, durationMs) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(
        videoTitle,
        mediaUri,
        chapters,
        durationMs,
        introOutroEnabled,
        introProviderMode,
        detectIntroFromChapters,
        customIntroCsv,
        customOutroCsv,
        sponsorBlockEnabled,
        sponsorBlockCats,
        sponsorBlockApiUrl
    ) {
        introLookupState.value = if (!introOutroEnabled) {
            IntroLookupResult(emptyList(), "", false)
        } else {
            IntroOutroManager.lookupMarkers(
                titleOrFilename = videoTitle,
                chapters = chapters,
                totalDurationMs = durationMs,
                providerMode = introProviderMode,
                detectFromChaptersEnabled = detectIntroFromChapters,
                customIntroCsv = customIntroCsv,
                customOutroCsv = customOutroCsv,
                mediaUriString = mediaUri?.toString().orEmpty(),
                sponsorBlockEnabled = sponsorBlockEnabled,
                sponsorBlockCategories = sponsorBlockCats,
                sponsorBlockBaseUrl = sponsorBlockApiUrl
            )
        }
    }
    val introLookupResult = introLookupState.value
    val effectiveProgressState = progressState ?: remember {
        PlayerProgressState(
            initialPositionMs = currentPositionMs,
            initialDurationMs = durationMs,
            initialBufferedMs = bufferedPositionMs
        )
    }
    LaunchedEffect(currentPositionMs, durationMs, bufferedPositionMs) {
        if (progressState == null) {
            effectiveProgressState.update(currentPositionMs, durationMs, bufferedPositionMs)
        }
    }
    val activeIntroOutroSegment by remember(introLookupResult, introOutroEnabled, effectiveProgressState) {
        derivedStateOf {
            if (!introOutroEnabled || introLookupResult.segments.isEmpty()) null
            else introLookupResult.segments.firstOrNull { it.contains(effectiveProgressState.positionMs) }
        }
    }

    val hudGlassFill = when {
        hideBtnBg -> Color.Transparent
        forceDarkBtnBg -> Color(0xCC06080C)
        hudTheme == "CLASSIC" -> Color(0x9E0B0E14)
        hudTheme == "GLOSSY" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
    }
    val hudGlassBorder = when {
        hideBtnBg -> Color.Transparent
        hudTheme == "GLOSSY" -> Color.White.copy(alpha = 0.35f)
        hudTheme == "CLASSIC" -> Color.White.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    // Single shared visibility timer for the double-tap seek feedback. It is used
    // both by the gesture layer (which bumps doubleTapResetSeq on every tap) and by
    // the classic transport rewind/forward buttons. Because the effect key changes
    // on every tap, the ripple stays visible for 800ms after the *last* tap.
    LaunchedEffect(ui.doubleTapRippleSide, ui.doubleTapResetSeq) {
        if (ui.doubleTapRippleSide == null) return@LaunchedEffect
        delay(800L)
        ui.doubleTapRippleSide = null
        ui.accumulatedDoubleTapSec = 0
        ui.pendingDoubleTapTargetMs = null
    }
    LaunchedEffect(ui.actionFeedbackPillText) {
        if (ui.actionFeedbackPillText != null) {
            delay(1500L)
            ui.actionFeedbackPillText = null
        }
    }
    LaunchedEffect(ui.showBrightnessHud, ui.isBrightnessDragging, ui.brightnessHudSeq, ui.currentBrightness) {
        if (ui.showBrightnessHud && !ui.isBrightnessDragging) {
            delay(750L)
            ui.showBrightnessHud = false
        }
    }
    LaunchedEffect(ui.showVolumeHud, ui.isVolumeDragging, ui.volumeHudSeq, ui.currentVolume) {
        if (ui.showVolumeHud && !ui.isVolumeDragging) {
            delay(750L)
            ui.showVolumeHud = false
        }
    }
    LaunchedEffect(ui.isSpeedLocked, ui.speedLockBannerSeq, ui.showSpeedLockBanner) {
        if (ui.isSpeedLocked && ui.showSpeedLockBanner) {
            delay(2600L)
            ui.showSpeedLockBanner = false
        }
    }
    LaunchedEffect(currentSpeed, mediaUri) {
        if (kotlin.math.abs(currentSpeed - 1.0f) < 0.02f) {
            ui.isSpeedLocked = false
            ui.showSpeedLockBanner = false
        }
    }
    LaunchedEffect(mediaUri) {
        ui.isSpeedLocked = false
        ui.showSpeedLockBanner = false
        ui.showZoomBanner = false
    }
    LaunchedEffect(ui.showZoomBanner, ui.zoomBannerSeq) {
        if (ui.showZoomBanner) {
            delay(2400L)
            ui.showZoomBanner = false
        }
    }
    LaunchedEffect(screenshotEventId) {
        if (screenshotEventId > 0 && !screenshotSuccessMessage.isNullOrBlank()) {
            ui.visibleScreenshotMsg = screenshotSuccessMessage
            delay(2200L)
            ui.visibleScreenshotMsg = null
        }
    }
    LaunchedEffect(ui.controlsVisible, isInPipMode) {
        onControlsVisibilityChanged(ui.controlsVisible && !isInPipMode)
    }
    LaunchedEffect(ui.controlsVisible, isPlaying, ui.isAnySheetOpen, isLocked, isInPipMode, hudAutoHideMs, ui.isScrubbingGlassSeekbar, ui.userHudInteractionSeq) {
        if (isInPipMode) {
            ui.controlsVisible = false
            return@LaunchedEffect
        }
        if (ui.controlsVisible && isLocked) {
            delay(3000L)
            ui.controlsVisible = false
            return@LaunchedEffect
        }
        if (ui.controlsVisible && isPlaying && !ui.isAnySheetOpen && !isLocked && !ui.isScrubbingGlassSeekbar) {
            delay(hudAutoHideMs.toLong().coerceIn(1500L, 15000L))
            ui.controlsVisible = false
        }
    }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    if (isInPipMode) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        val subtitleDelayMs by AppSettings.subtitleDelayMs.collectAsState()
        val audioDelayMs by AppSettings.audioDelayMs.collectAsState()

        VideoPlayerAmbientStatsAndPillsLayer(
            ui = ui,
            ambientEnabled = ambientEnabled,
            ambientColorArgb = ambientColorArgb,
            dualSubEnabled = dualSubEnabled,
            secondarySubtitleText = secondarySubtitleText,
            translatedSubtitleText = translatedSubtitleText,
            primarySubtitleText = primarySubtitleText,
            secondarySubColor = secondarySubColor,
            subBottomPadDp = subBottomPadDp,
            statsOverlayPage = statsOverlayPage,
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
            currentPositionMs = 0L,
            bufferedPositionMs = 0L,
            durationMs = durationMs,
            progressState = effectiveProgressState,
            aspectRatioMode = aspectRatioMode,
            orientationMode = orientationMode,
            audioTracksCount = audioTrackOptions.size,
            subtitleTracksCount = subtitleTrackOptions.size,
            videoTracksCount = videoTrackOptions.size,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerUntilEnd = sleepTimerUntilEnd,
            syncplayState = syncplayState,
            hudGlassFill = hudGlassFill,
            liveStats = liveStats,
            onSpeedChange = onSpeedChange
        )

        VideoPlayerGestureAndFeedbackLayer(
            ui = ui,
            hudTheme = hudTheme,
            hudGlassFill = hudGlassFill,
            isLocked = isLocked,
            allowGesturesInPanels = allowGesturesInPanels,
            controlsDrawerEnabled = controlsDrawerEnabled,
            volOnRight = volOnRight,
            isVolGestureEnabled = isVolGestureEnabled,
            isBrightGestureEnabled = isBrightGestureEnabled,
            isSeekGestureEnabled = isSeekGestureEnabled,
            isLongPress2xEnabled = isLongPress2xEnabled,
            isLongPressSpeedVarEnabled = isLongPressSpeedVarEnabled,
            isPinchZoomEnabled = isPinchZoomEnabled,
            hapticEnabled = hapticEnabled,
            volumeBoostCap = volumeBoostCap,
            seekIntervalSec = seekIntervalSec,
            customSkipSec = customSkipSec,
            holdSpeedMult = holdSpeedMult,
            hSwipeSens = hSwipeSens,
            doubleTapAreaPct = doubleTapAreaPct,
            doubleTapCenterPP = doubleTapCenterPP,
            useSingleTapPause = useSingleTapPause,
            swipeUpPlaylistPref = swipeUpPlaylistPref,
            hasQueue = queueTitles.size > 1,
            doubleTapLeftAction = doubleTapLeftAction,
            doubleTapCenterAction = doubleTapCenterAction,
            doubleTapRightAction = doubleTapRightAction,
            holdDragMovesSubtitles = holdDragMovesSubtitles,
            swipeSubtitlesToSeekDialog = swipeSubtitlesToSeekDialog,
            invertSwipeSubtitlesDirection = invertSwipeSubtitlesDirection,
            showSeekHudPref = showSeekHudPref,
            showVbHudPref = showVbHudPref,
            showActionFeedbackPills = showActionFeedbackPills,
            showSeekRipple = showSeekRipple,
            showZoomFeedbackOverlay = showZoomFeedbackOverlay,
            showHoldSpeedOverlay = showHoldSpeedOverlay,
            showLoadingCircle = showLoadingCircle,
            currentPositionMs = 0L,
            durationMs = durationMs,
            progressState = effectiveProgressState,
            zoomScale = zoomScale,
            panOffsetX = panOffsetX,
            panOffsetY = panOffsetY,
            currentSpeed = currentSpeed,
            abLoopActive = abLoopActive,
            abLoopStartMs = abLoopStartMs,
            abLoopEndMs = abLoopEndMs,
            isBuffering = isBuffering,
            decoderPriority = decoderPriority,
            playbackErrorMessage = playbackErrorMessage,
            playbackErrorDetails = playbackErrorDetails,
            activeEngine = activeEngine,
            onPlayPauseClick = onPlayPauseClick,
            onSeek = onSeek,
            onSpeedChange = onSpeedChange,
            onZoomPanChange = onZoomPanChange,
            onBrightnessChange = onBrightnessChange,
            onVolumeChange = onVolumeChange,
            onRetryPlayback = onRetryPlayback,
            onSwitchToSoftwareAndRetry = onSwitchToSoftwareAndRetry,
            onSwitchEngineAndRetry = {
                val target = if (activeEngine.equals("MPV", ignoreCase = true)) "NATIVE" else "MPV"
                onEngineSwitch(target)
            },
            onSharePlaybackError = onSharePlaybackError,
            onBuildPlaybackErrorQr = onBuildPlaybackErrorQr,
            onBackClick = onBackClick
        )

        val engineShort = if (activeEngine.equals("MPV", ignoreCase = true)) "MPV" else "Exo"
        val decModeLabel = when (decoderPriority.uppercase(Locale.ROOT)) {
            "HW_ONLY" -> "HW+"
            "HW_COPY" -> "HW"
            "SW_PREFER" -> "SW"
            else -> if (activeDecoderName.isNotBlank()) (if (isHwDecoder) "HW+" else "SW") else "Auto"
        }
        val hudDecoderBadge = "$engineShort · $decModeLabel"

        // Compute clean spec badges from live playback stream info + filename release tags
        val specBadges = remember(
            videoTitle,
            resolutionText,
            hdrFormatText,
            codecName,
            detectedFps,
            detectedBitDepth,
            channelLayoutText,
            audioTrackOptions,
            subtitleTrackOptions
        ) {
            val resMatch = Regex("""(\d{3,4})\s*[x×]\s*(\d{3,4})""", RegexOption.IGNORE_CASE).find(resolutionText)
            val parsedW = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val parsedH = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val liveVideo = if (parsedW > 0 && parsedH > 0 || codecName.isNotBlank()) {
                listOf(
                    com.cmstudio.player.mediainfo.VideoTrackInfo(
                        index = 0,
                        codec = codecName.ifBlank { "Video" },
                        width = parsedW,
                        height = parsedH,
                        frameRate = detectedFps,
                        bitrateBps = 0L,
                        colorSpace = "BT.709",
                        hdrType = hdrFormatText.ifBlank { "SDR" },
                        bitDepth = detectedBitDepth.takeIf { it > 0 } ?: 8,
                        profile = "",
                        level = ""
                    )
                )
            } else emptyList()
            val selectedAudio = audioTrackOptions.firstOrNull { it.selected } ?: audioTrackOptions.firstOrNull()
            val knownAudioCodecs = setOf("AAC", "AC3", "EAC3", "EC3", "E-AC-3", "DD+", "DDP", "DTS", "DTS-HD", "DTS:X", "TRUEHD", "ATMOS", "FLAC", "OPUS", "VORBIS", "MP3", "PCM", "ALAC")
            val extractedAudioCodec = selectedAudio?.label
                ?.split("•", "|", ",")
                ?.map { it.trim() }
                ?.firstOrNull { token ->
                    val up = token.uppercase(Locale.US)
                    knownAudioCodecs.any { up.contains(it) }
                }.orEmpty()
            val parsedChCount = when {
                channelLayoutText.contains("7.1") -> 8
                channelLayoutText.contains("5.1") -> 6
                channelLayoutText.contains("Mono", ignoreCase = true) -> 1
                channelLayoutText.contains("Stereo", ignoreCase = true) || channelLayoutText.contains("2.0") -> 2
                else -> 0
            }
            val liveAudio = if (extractedAudioCodec.isNotBlank() || parsedChCount > 0) {
                listOf(
                    com.cmstudio.player.mediainfo.AudioTrackInfo(
                        index = 0,
                        codec = extractedAudioCodec,
                        language = "",
                        channelCount = parsedChCount,
                        sampleRateHz = 0,
                        bitrateBps = 0L,
                        isDefault = true,
                        title = selectedAudio?.label.orEmpty(),
                        channelLayout = channelLayoutText
                    )
                )
            } else emptyList()
            val selectedSub = subtitleTrackOptions.firstOrNull { it.selected }
            val knownSubFormats = listOf("ASS", "SSA", "SRT", "SUBRIP", "VTT", "WEBVTT", "PGS", "HDMV", "DVDSUB", "TTML")
            val extractedSubFormat = selectedSub?.label
                ?.uppercase(Locale.US)
                ?.let { up -> knownSubFormats.firstOrNull { up.contains(it) } }
                ?.replace("SUBRIP", "SRT")
                ?.replace("WEBVTT", "VTT")
                ?.replace("HDMV", "PGS")
                .orEmpty()
            val liveSubs = if (extractedSubFormat.isNotBlank()) {
                listOf(
                    com.cmstudio.player.mediainfo.SubtitleTrackInfo(
                        index = 0,
                        language = "",
                        format = extractedSubFormat,
                        isDefault = true,
                        isForced = false,
                        isHearingImpaired = selectedSub?.label?.contains("SDH", ignoreCase = true) == true,
                        title = selectedSub?.label.orEmpty()
                    )
                )
            } else emptyList()
            val report = com.cmstudio.player.mediainfo.MediaInfoAnalyzer.buildReportFromSnapshot(
                displayName = videoTitle,
                uriString = mediaUri?.toString().orEmpty(),
                width = parsedW,
                height = parsedH,
                durationMs = durationMs,
                videoTracks = liveVideo,
                audioTracks = liveAudio,
                subtitleTracks = liveSubs
            )
            report.specBadges
        }

        val handleMediaInfoToggle: () -> Unit = {
            if (specBadges.isNotEmpty()) {
                ui.showSpecBadgeStrip = !ui.showSpecBadgeStrip
            } else {
                ui.showMediaInfoScreen = true
            }
        }
        val handleOpenFullMediaInfo: () -> Unit = {
            ui.showSpecBadgeStrip = false
            ui.showMediaInfoScreen = true
        }

        val cycleAspectMode: () -> Unit = {
            val nextMode = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(aspectRatioMode)
            onAspectRatioChange(nextMode)
            ui.actionFeedbackPillText = "Aspect Ratio: $nextMode"
        }

        if (hudTheme == "GLASS" || hudTheme == "CINEMATIC" || hudTheme == "DOCK") {
            val hudAccentToken by AppSettings.hudAccentColor.collectAsState()
            val segCount by AppSettings.segmentedSeekbarCount.collectAsState()
            val segGap by AppSettings.segmentedSeekbarGap.collectAsState()
            val segRadius by AppSettings.segmentedSeekbarRadius.collectAsState()
            val segThickness by AppSettings.segmentedSeekbarThickness.collectAsState()
            val anime4kActive by AppSettings.anime4k.collectAsState()
            val anime4kModeVal by AppSettings.anime4kMode.collectAsState()
            val hdrToysProfileVal by AppSettings.hdrToysProfile.collectAsState()
            val debandModeVal by AppSettings.mpvDebanding.collectAsState()

            CinematicGlassHud(
                visible = ui.controlsVisible,
                progressState = effectiveProgressState,
                videoTitle = videoTitle,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                isLocked = isLocked,
                activeEngineLabel = if (activeEngine.equals("MPV", ignoreCase = true)) "MPV" else "Native",
                currentChapterTitle = chapters.getOrNull(currentChapterIndex)?.title ?: "",
                currentFps = detectedFps,
                currentSpeed = currentSpeed,
                isRepeatActive = repeatMode != "OFF",
                isAbLoopActive = abLoopActive,
                isBackgroundAudioActive = bgPlaybackEnabled,
                isShaderActive = anime4kActive || !anime4kModeVal.equals("OFF", ignoreCase = true) || !hdrToysProfileVal.equals("OFF", ignoreCase = true) || !debandModeVal.equals("NONE", ignoreCase = true),
                chapters = if (showChaptersOnSeekbar) chapters else emptyList(),
                mediaUri = mediaUri,
                accentColor = CinematicGlassColors.accentColorForToken(hudAccentToken),
                seekbarStyle = seekbarStyle,
                segmentCount = segCount,
                segmentGap = segGap.dp,
                segmentRadius = segRadius.dp,
                barHeight = segThickness.dp,
                controlSize = playerControlSize,
                showSeekbarOuterContainer = showSeekbarOuter,
                topRightControlsCsv = topRightCsv,
                bottomLeftControlsCsv = bottomLeftCsv,
                bottomRightControlsCsv = bottomRightCsv,
                portraitBottomControlsCsv = portraitBottomCsv,
                hasPreviousTrack = hasPreviousTrack,
                hasNextTrack = hasNextTrack,
                isShuffleEnabled = isShuffleEnabled,
                isMirrored = isMirrored,
                isFlippedVertical = isFlippedVertical,
                customSkipSec = customSkipSec,
                showFpsTelemetry = showHudTelemetry,
                showRotationBtn = showRotationOverlay,
                showAspectBtn = showAspectOverlay,
                showSpeedBtn = showSpeedOverlay,
                showPipBtn = showPipOverlay,
                showScreenshotBtn = showScreenshotOverlay,
                showShadersBtn = true,
                showAbLoopBtn = showLoopOverlay,
                showRepeatBtn = showLoopOverlay,
                showShuffleBtn = showShuffleOverlay,
                showLockBtn = true,
                showBgAudioBtn = showBackgroundPlayOverlay,
                showClock = showPlayerClock,
                showRemainingByDefault = showRemainingTimeByDefault,
                clockFormat = playerClockFormat,
                dockMode = hudTheme == "DOCK",
                showVolumeHud = ui.showVolumeHud && !ui.showSeekPreviewHud,
                isVolumeDragging = ui.isVolumeDragging,
                volumeLevel = ui.currentVolume,
                volumeBoostCap = volumeBoostCap,
                showBrightnessHud = ui.showBrightnessHud && !ui.showSeekPreviewHud,
                isBrightnessDragging = ui.isBrightnessDragging,
                brightnessLevel = ui.currentBrightness,
                doubleTapRippleSide = ui.doubleTapRippleSide,
                accumulatedDoubleTapSec = ui.accumulatedDoubleTapSec,
                showSeekRipple = showSeekRipple,
                actionFeedbackText = ui.actionFeedbackPillText,
                onBackClick = onBackClick,
                onCastClick = { ui.showCastDialog = true },
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousTrack,
                onNextClick = onNextTrack,
                onSeekCommitted = onSeek,
                onAudioTrackClick = { ui.showAudioSheet = true },
                onSubtitleClick = { ui.showSubtitlesSheet = true },
                onEngineClick = { ui.showEngineSheet = true },
                onMoreOptionsClick = { ui.showToolsSheet = true },
                onChapterClick = { ui.showChaptersSheet = true },
                onQualityClick = { ui.showQualitySheet = true },
                onEqualizerClick = { ui.showEqualizerSheet = true },
                onSleepTimerClick = { ui.showSleepTimerSheet = true },
                onCustomSkipClick = {
                    val deltaMs = customSkipSec.toLong() * 1000L
                    val curPos = effectiveProgressState.positionMs
                    val target = if (durationMs > 0L) (curPos + deltaMs).coerceAtMost(durationMs) else curPos + deltaMs
                    onSeek(target)
                    ui.actionFeedbackPillText = "Skipped +${customSkipSec}s"
                },
                onToggleShuffle = onToggleShuffle,
                onToggleMirror = onToggleMirror,
                onToggleVerticalFlip = onToggleVerticalFlip,
                onToggleLock = onToggleLock,
                onToggleRotation = onToggleOrientation,
                onToggleSpeed = { ui.showSpeedSheet = true },
                onToggleRepeat = onRepeatModeCycle,
                onToggleAbLoop = { ui.showAbLoopSheet = true },
                onToggleBackgroundAudio = onToggleBackgroundPlayback,
                onCaptureScreenshot = onCaptureScreenshot,
                onClipTrimClick = { ui.showClipTrimmerSheet = true },
                onZoomClick = { ui.showZoomSheet = true },
                onPipClick = onPipClick,
                onFullscreenAspectClick = cycleAspectMode,
                onShaderClick = { ui.showFiltersSheet = true },
                onMediaInfoClick = handleMediaInfoToggle,
                onOpenFullMediaInfo = handleOpenFullMediaInfo,
                specBadges = specBadges,
                showSpecBadgeStrip = ui.showSpecBadgeStrip,
                onScrubbingChange = { ui.isScrubbingGlassSeekbar = it },
                onUserInteraction = { ui.userHudInteractionSeq++ },
                decoderBadgeLabel = hudDecoderBadge,
                zoomScale = zoomScale,
                aspectRatioLabel = aspectRatioMode,
                repeatModeLabel = repeatMode,
                statsPage = statsOverlayPage,
                onStatsClick = { ui.showToolsSheet = true },
                showSeekPreviewHud = ui.showSeekPreviewHud,
                volumeOnRight = volOnRight,
                showEdgeDrawerHandle = controlsDrawerEnabled,
                onOpenEdgeDrawer = { ui.showEdgeDrawer = true },
                onPlaylistClick = if (queueTitles.size > 1) { { ui.showQueueSheet = true } } else null,
                abLoopStartMs = abLoopStartMs,
                abLoopEndMs = abLoopEndMs,
                introOutroEnabled = introOutroEnabled,
                autoSkipIntro = autoSkipIntro,
                autoSkipOutro = autoSkipOutro,
                autoSkipSponsor = autoSkipSponsor,
                introOutroSegments = introLookupResult.segments,
                activeIntroOutroSegment = activeIntroOutroSegment,
                onSkipSegment = { seg ->
                    val target = if (durationMs > 0L) seg.endMs.coerceAtMost(durationMs) else seg.endMs
                    onSeek(target)
                    ui.actionFeedbackPillText = "Skipped ${seg.kind.label}"
                }
            )
        } else {
            VideoPlayerClassicHud(
                controlsVisible = ui.controlsVisible,
                isCompactWidth = isCompactWidth,
                isLandscape = isLandscape,
                isLocked = isLocked,
                isInPipMode = isInPipMode,
                hudTheme = hudTheme,
                hudGlassFill = hudGlassFill,
                hudGlassBorder = hudGlassBorder,
                hideBtnBg = hideBtnBg,
                forceDarkBtnBg = forceDarkBtnBg,
                safeAreaWindow = safeAreaWindow,
                isLiquidGlass = isLiquidGlass,
                showSeekbarOuter = showSeekbarOuter,
                portraitCtrlPos = portraitCtrlPos,
                btnSizeDp = btnSizeDp,
                btnIconSizeDp = btnIconSizeDp,
                bottomBtnSizeDp = bottomBtnSizeDp,
                bottomBtnIconSizeDp = bottomBtnIconSizeDp,
                bottomClusterGapDp = bottomClusterGapDp,
                topRightCsv = topRightCsv,
                bottomLeftCsv = bottomLeftCsv,
                bottomRightCsv = bottomRightCsv,
                portraitBottomCsv = portraitBottomCsv,
                showRotationOverlay = showRotationOverlay,
                showAspectOverlay = showAspectOverlay,
                showSpeedOverlay = showSpeedOverlay,
                showDecoderOverlay = showDecoderOverlay,
                showShuffleOverlay = showShuffleOverlay,
                showLoopOverlay = showLoopOverlay,
                showPipOverlay = showPipOverlay,
                showScreenshotOverlay = showScreenshotOverlay,
                showBackgroundPlayOverlay = showBackgroundPlayOverlay,
                showPlayerClock = showPlayerClock,
                showRemainingTimeDefault = showRemainingTimeByDefault,
                clockFormat = playerClockFormat,
                showHudTelemetry = showHudTelemetry,
                showSeekTimeInHud = showSeekTimeInHud,
                showBufferedRangeOnSeekbar = showBufferedRangeOnSeekbar,
                showChaptersOnSeekbar = showChaptersOnSeekbar,
                seekOnRelease = seekOnRelease,
                showProviderStatusOverlay = showProviderStatusOverlay,
                introOutroEnabled = introOutroEnabled,
                autoSkipIntro = autoSkipIntro,
                autoSkipOutro = autoSkipOutro,
                autoSkipSponsor = autoSkipSponsor,
                introLookupResult = introLookupResult,
                activeIntroOutroSegment = activeIntroOutroSegment,
                autoSkippedSegmentKeys = autoSkippedSegmentKeys,
                videoTitle = videoTitle,
                mediaUri = mediaUri,
                activeEngine = activeEngine,
                decoderPriority = decoderPriority,
                isHwDecoder = isHwDecoder,
                activeDecoderName = activeDecoderName,
                subtitlesDisabled = subtitlesDisabled,
                orientationMode = orientationMode,
                currentSpeed = currentSpeed,
                repeatMode = repeatMode,
                abLoopActive = abLoopActive,
                abLoopStartMs = abLoopStartMs,
                abLoopEndMs = abLoopEndMs,
                zoomScale = zoomScale,
                aspectRatioMode = aspectRatioMode,
                isMirrored = isMirrored,
                isFlippedVertical = isFlippedVertical,
                isShuffleEnabled = isShuffleEnabled,
                ambientEnabled = ambientEnabled,
                customSkipSec = customSkipSec,
                sleepTimerRemainingMs = sleepTimerRemainingMs,
                chapters = chapters,
                currentChapterIndex = currentChapterIndex,
                queueTitles = queueTitles,
                codecName = codecName,
                resolutionText = resolutionText,
                hdrFormatText = hdrFormatText,
                bitrateText = bitrateText,
                detectedFps = detectedFps,
                droppedFrames = droppedFrames,
                hasPreviousTrack = hasPreviousTrack,
                hasNextTrack = hasNextTrack,
                isPlaying = isPlaying,
                seekIntervalSec = seekIntervalSec,
                currentPositionMs = if (ui.controlsVisible) effectiveProgressState.positionMs else 0L,
                bufferedPositionMs = if (ui.controlsVisible) effectiveProgressState.bufferedMs else 0L,
                durationMs = durationMs,
                seekbarStyle = seekbarStyle,
                controlsDrawerEnabled = controlsDrawerEnabled,
                showEdgeDrawer = ui.showEdgeDrawer,
                onDoubleTapRippleSide = {
                    ui.doubleTapRippleSide = it
                    ui.doubleTapResetSeq++
                },
                onActionFeedback = { ui.actionFeedbackPillText = it },
                onBackClick = onBackClick,
                onOpenQueue = { ui.showQueueSheet = true },
                onOpenCodecInspector = { ui.showCodecInspectorSheet = true },
                onOpenEngine = { ui.showEngineSheet = true },
                onOpenAudio = { ui.showAudioSheet = true },
                onOpenSubtitles = { ui.showSubtitlesSheet = true },
                onOpenTools = { ui.showToolsSheet = true },
                onOpenChapters = { ui.showChaptersSheet = true },
                onOpenQuality = { ui.showQualitySheet = true },
                onOpenEqualizer = { ui.showEqualizerSheet = true },
                onOpenSpeed = { ui.showSpeedSheet = true },
                onOpenAbLoop = { ui.showAbLoopSheet = true },
                onOpenSleepTimer = { ui.showSleepTimerSheet = true },
                onOpenAspectRatio = cycleAspectMode,
                onOpenZoom = { ui.showZoomSheet = true },
                onOpenEdgeDrawer = { ui.showEdgeDrawer = true },
                onToggleAmbientMode = onToggleAmbientMode,
                onToggleBackgroundPlayback = onToggleBackgroundPlayback,
                onToggleLock = onToggleLock,
                onToggleOrientation = onToggleOrientation,
                onRepeatModeCycle = onRepeatModeCycle,
                onToggleShuffle = onToggleShuffle,
                onToggleMirror = onToggleMirror,
                onToggleVerticalFlip = onToggleVerticalFlip,
                onCaptureScreenshot = onCaptureScreenshot,
                onPipClick = onPipClick,
                specBadges = specBadges,
                showSpecBadgeStrip = ui.showSpecBadgeStrip,
                onMediaInfoClick = handleMediaInfoToggle,
                onOpenFullMediaInfo = handleOpenFullMediaInfo,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousTrack = onPreviousTrack,
                onNextTrack = onNextTrack,
                onSeek = onSeek
            )
            }

            if (hasNextTrack && durationMs > 30_000L && currentQueueIndex + 1 in queueTitles.indices) {
                UpNextCountdownOverlay(
                    nextTitle = queueTitles[currentQueueIndex + 1],
                    durationMs = durationMs,
                    progressState = effectiveProgressState,
                    onPlayNext = onNextTrack,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 18.dp, bottom = if (ui.controlsVisible) 132.dp else 32.dp)
                )
            }

            AnimatedVisibility(
                visible = !ui.actionFeedbackPillText.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (isLandscape) 66.dp else 118.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xD90E131D),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Text(
                        text = ui.actionFeedbackPillText.orEmpty(),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
    }

    VideoPlayerAllSheetsHost(
        ui = ui,
        sheetState = sheetState,
        activeSheetColor = activeSheetColor,
        isLandscape = isLandscape,
        mediaUri = mediaUri,
        videoTitle = videoTitle,
        activeEngine = activeEngine,
        isHwDecoder = isHwDecoder,
        activeDecoderName = activeDecoderName,
        decoderPriority = decoderPriority,
        resolutionText = resolutionText,
        codecName = codecName,
        hdrFormatText = hdrFormatText,
        bitrateText = bitrateText,
        channelLayoutText = channelLayoutText,
        detectedFps = detectedFps,
        droppedFrames = droppedFrames,
        currentPositionMs = 0L,
        durationMs = durationMs,
        progressState = effectiveProgressState,
        currentSpeed = currentSpeed,
        repeatMode = repeatMode,
        abLoopActive = abLoopActive,
        abLoopStartMs = abLoopStartMs,
        abLoopEndMs = abLoopEndMs,
        aspectRatioMode = aspectRatioMode,
        isLocked = isLocked,
        zoomScale = zoomScale,
        panOffsetX = panOffsetX,
        panOffsetY = panOffsetY,
        smoothMotionEnabled = smoothMotionEnabled,
        targetFps = targetFps,
        orientationMode = orientationMode,
        isShuffleEnabled = isShuffleEnabled,
        isMirrored = isMirrored,
        isFlippedVertical = isFlippedVertical,
        ambientEnabled = ambientEnabled,
        sleepTimerRemainingMs = sleepTimerRemainingMs,
        sleepTimerUntilEnd = sleepTimerUntilEnd,
        secondarySubtitleTitle = secondarySubtitleTitle,
        primarySubtitleText = primarySubtitleText,
        audioTrackOptions = audioTrackOptions,
        subtitleTrackOptions = subtitleTrackOptions,
        subtitlesDisabled = subtitlesDisabled,
        chapters = chapters,
        currentChapterIndex = currentChapterIndex,
        videoTrackOptions = videoTrackOptions,
        queueTitles = queueTitles,
        currentQueueIndex = currentQueueIndex,
        statsOverlayPage = statsOverlayPage,
        customSkipSec = customSkipSec,
        controlsDrawerEnabled = controlsDrawerEnabled,
        showActionFeedbackPills = showActionFeedbackPills,
        showZoomFeedbackOverlay = showZoomFeedbackOverlay,
        showRepeatShuffleOverlay = showRepeatShuffleOverlay,
        onSelectAudioTrack = onSelectAudioTrack,
        onSelectSubtitleTrack = onSelectSubtitleTrack,
        onDisableSubtitles = onDisableSubtitles,
        onRequestSubtitleFile = onRequestSubtitleFile,
        onAttachExternalSubtitleUri = onAttachExternalSubtitleUri,
        onSubtitleDelayChange = onSubtitleDelayChange,
        onAudioDelayChange = onAudioDelayChange,
        onEqualizerPresetChange = onEqualizerPresetChange,
        onSelectVideoQualityTrack = onSelectVideoQualityTrack,
        onResetVideoQualityAuto = onResetVideoQualityAuto,
        onRequestExternalAudioFile = onRequestExternalAudioFile,
        onSelectSecondarySubtitleTrack = onSelectSecondarySubtitleTrack,
        onRequestSecondarySubtitleFile = onRequestSecondarySubtitleFile,
        onClearSecondarySubtitle = onClearSecondarySubtitle,
        onRequestCustomSubtitleFont = onRequestCustomSubtitleFont,
        onClearCustomSubtitleFont = onClearCustomSubtitleFont,
        onSubtitleSpeedChange = onSubtitleSpeedChange,
        onCustomEqBandsChange = onCustomEqBandsChange,
        onAudioChannelModeChange = onAudioChannelModeChange,
        onToggleShuffle = onToggleShuffle,
        onToggleMirror = onToggleMirror,
        onToggleVerticalFlip = onToggleVerticalFlip,
        onToggleAmbientMode = onToggleAmbientMode,
        onSetSleepTimerMinutes = onSetSleepTimerMinutes,
        onSetSleepTimerEndOfVideo = onSetSleepTimerEndOfVideo,
        onCancelSleepTimer = onCancelSleepTimer,
        onToggleBackgroundPlayback = onToggleBackgroundPlayback,
        onSelectQueueIndex = onSelectQueueIndex,
        onSeek = onSeek,
        onFrameStep = onFrameStep,
        onDecoderPriorityChange = onDecoderPriorityChange,
        onToggleLock = onToggleLock,
        onToggleSmoothMotion = onToggleSmoothMotion,
        onToggleOrientation = onToggleOrientation,
        onEngineSwitch = onEngineSwitch,
        onSpeedChange = onSpeedChange,
        onRepeatModeCycle = onRepeatModeCycle,
        onSetAbStart = onSetAbStart,
        onSetAbEnd = onSetAbEnd,
        onToggleAbLoop = onToggleAbLoop,
        onClearAbLoop = onClearAbLoop,
        onAspectRatioChange = onAspectRatioChange,
        onZoomPanChange = onZoomPanChange,
        onVolumeChange = onVolumeChange,
        onCaptureScreenshot = onCaptureScreenshot,
        onDownloadStream = onDownloadStream,
        onPipClick = onPipClick,
        autoCropActive = autoCropActive,
        onAutoCropClick = onAutoCropClick,
        isBuiltInTorrentPlayback = isBuiltInTorrentPlayback,
        onOpenTorrentSettings = onOpenTorrentSettings,
        onRunCustomButton = onRunCustomButton
    )

    // ── Media Info Screen overlay ──────────────────────────────────────────
    if (ui.showMediaInfoScreen && mediaUri != null) {
        val staticMpvSnapFlow = remember {
            com.cmstudio.player.engine.MpvEngineController.snapshot
                .map { snap ->
                    com.cmstudio.player.engine.MpvRuntimeSnapshot(
                        initialized = snap.initialized,
                        isFileLoaded = snap.isFileLoaded,
                        durationMs = (snap.durationMs / 1000L) * 1000L,
                        videoWidth = snap.videoWidth,
                        videoHeight = snap.videoHeight,
                        detectedFps = snap.detectedFps,
                        bitrateBps = snap.bitrateBps,
                        codecName = snap.codecName,
                        hdrLabel = snap.hdrLabel,
                        channelLayout = snap.channelLayout,
                        chapters = snap.chapters,
                        videoTracks = snap.videoTracks,
                        audioTracks = snap.audioTracks,
                        subtitleTracks = snap.subtitleTracks,
                        mediaTitle = snap.mediaTitle,
                        audioTrackDetails = snap.audioTrackDetails
                    )
                }
                .distinctUntilChanged()
        }
        val liveMpvSnap by staticMpvSnapFlow.collectAsState(
            initial = com.cmstudio.player.engine.MpvEngineController.snapshot.value
        )
        val parsedRes = remember(resolutionText) {
            val m = Regex("""(\d{3,4})\s*[x×]\s*(\d{3,4})""", RegexOption.IGNORE_CASE).find(resolutionText)
            (m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0) to (m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        val isMpvEngine = activeEngine.equals("MPV", ignoreCase = true)
        val effectiveLiveSnap = remember(
            isMpvEngine,
            liveMpvSnap,
            durationMs / 1000L,
            parsedRes,
            codecName,
            detectedFps,
            hdrFormatText,
            channelLayoutText,
            chapters
        ) {
            if (isMpvEngine) {
                liveMpvSnap
            } else {
                com.cmstudio.player.engine.MpvRuntimeSnapshot(
                    durationMs = (durationMs / 1000L) * 1000L,
                    videoWidth = parsedRes.first,
                    videoHeight = parsedRes.second,
                    codecName = codecName,
                    detectedFps = detectedFps,
                    hdrLabel = hdrFormatText,
                    channelLayout = channelLayoutText,
                    chapters = chapters
                )
            }
        }
        com.cmstudio.player.ui.mediainfo.MediaInfoScreen(
            uri = mediaUri,
            displayName = videoTitle,
            durationMs = durationMs,
            liveSnapshot = effectiveLiveSnap,
            liveExoTracks = liveExoTracks,
            playerChapters = chapters,
            playerAudioTracks = audioTrackOptions,
            playerSubtitleTracks = subtitleTrackOptions,
            onDismiss = {
                ui.showMediaInfoScreen = false
                ui.showSpecBadgeStrip = false
            }
        )
    }
}

@Composable
internal fun DelayChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.12f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 12.sp)
    }
}

@Composable
internal fun ToolsHubItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val toolAccent = playerSheetAccent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = toolAccent.copy(alpha = 0.2f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = toolAccent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun PlayerOverlayHud(
    videoTitle: String,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    isHwDecoder: Boolean,
    isLocked: Boolean,
    orientationMode: String = "Auto-Rotate",
    onToggleOrientation: () -> Unit = {},
    activeEngine: String = "Media3",
    smoothMotionEnabled: Boolean = false,
    targetFps: Int = 120,
    initialSheet: String = "",
    onPlayPauseClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleDecoder: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleSmoothMotion: () -> Unit = {},
    onEngineSwitch: (String) -> Unit = {},
    onPipClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) = VideoPlayerScreen(
    videoTitle = videoTitle,
    isPlaying = isPlaying,
    currentPositionMs = currentPositionMs,
    durationMs = durationMs,
    isHwDecoder = isHwDecoder,
    isLocked = isLocked,
    orientationMode = orientationMode,
    onToggleOrientation = onToggleOrientation,
    activeEngine = activeEngine,
    smoothMotionEnabled = smoothMotionEnabled,
    targetFps = targetFps,
    initialSheet = initialSheet,
    onPlayPauseClick = onPlayPauseClick,
    onSeek = onSeek,
    onToggleDecoder = onToggleDecoder,
    onToggleLock = onToggleLock,
    onToggleSmoothMotion = onToggleSmoothMotion,
    onEngineSwitch = onEngineSwitch,
    onPipClick = onPipClick,
    onBackClick = onBackClick,
    modifier = modifier
)

@Composable
private fun UpNextCountdownOverlay(
    nextTitle: String,
    durationMs: Long,
    progressState: PlayerProgressState,
    onPlayNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dismissed by remember(nextTitle, durationMs) { mutableStateOf(false) }
    val posMs = progressState.positionMs
    val remainingSec = ((durationMs - posMs).coerceAtLeast(0L) / 1000L).toInt()
    val shouldShow = !dismissed && durationMs > 30_000L && posMs in (durationMs - 15_000L)..(durationMs - 400L)
    if (!shouldShow) return

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xD90E131D),
        border = BorderStroke(1.dp, playerSheetAccent().copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.width(150.dp)) {
                Text(
                    text = "Up Next in ${remainingSec}s",
                    color = playerSheetAccent(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = nextTitle,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onPlayNext,
                shape = RoundedCornerShape(10.dp),
                color = playerSheetAccent()
            ) {
                Text(
                    text = "Play Now",
                    color = playerOnAccentColor(playerSheetAccent()),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Text(
                text = "×",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { dismissed = true }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun playerSheetAccent(): Color {
    val primary = MaterialTheme.colorScheme.primary
    return if (primary.luminance() >= 0.28f) primary else lerp(primary, Color.White, 0.45f)
}

@Composable
internal fun playerOnAccentColor(accent: Color): Color {
    return if (accent.luminance() > 0.4f) Color(0xFF061E1C) else Color.White
}

internal fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
