package com.cmstudio.player.ui.player

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.glass.CinematicGlassSettingsSheet
import com.cmstudio.player.ui.player.glass.CinematicHudScreen
import com.cmstudio.player.ui.theme.CinematicGlassColors
import java.util.Locale
import kotlin.math.abs

/**
 * Central host for all player sheets & edge drawer extracted from [VideoPlayerScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoPlayerAllSheetsHost(
    ui: PlayerOverlayUiState,
    sheetState: SheetState,
    activeSheetColor: Color,
    isLandscape: Boolean,
    mediaUri: android.net.Uri? = null,
    videoTitle: String,
    activeEngine: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    decoderPriority: String,
    resolutionText: String,
    codecName: String,
    hdrFormatText: String,
    bitrateText: String,
    channelLayoutText: String,
    detectedFps: Float,
    droppedFrames: Int,
    currentPositionMs: Long,
    durationMs: Long,
    progressState: PlayerProgressState? = null,
    currentSpeed: Float,
    repeatMode: String,
    abLoopActive: Boolean,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    aspectRatioMode: String,
    isLocked: Boolean,
    zoomScale: Float,
    panOffsetX: Float,
    panOffsetY: Float,
    smoothMotionEnabled: Boolean,
    targetFps: Int,
    orientationMode: String,
    isShuffleEnabled: Boolean,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    ambientEnabled: Boolean,
    sleepTimerRemainingMs: Long,
    sleepTimerUntilEnd: Boolean,
    secondarySubtitleTitle: String,
    primarySubtitleText: String = "",
    audioTrackOptions: List<PlayerTrackOption>,
    subtitleTrackOptions: List<PlayerTrackOption>,
    subtitlesDisabled: Boolean,
    chapters: List<VideoChapterItem>,
    currentChapterIndex: Int,
    videoTrackOptions: List<PlayerTrackOption>,
    queueTitles: List<String>,
    currentQueueIndex: Int,
    statsOverlayPage: Int,
    customSkipSec: Int,
    controlsDrawerEnabled: Boolean,
    showActionFeedbackPills: Boolean,
    showZoomFeedbackOverlay: Boolean,
    showRepeatShuffleOverlay: Boolean,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onRequestSubtitleFile: () -> Unit,
    onAttachExternalSubtitleUri: (Uri) -> Unit,
    onSubtitleDelayChange: (Int) -> Unit,
    onAudioDelayChange: (Int) -> Unit,
    onEqualizerPresetChange: (String) -> Unit,
    onSelectVideoQualityTrack: (Int, Int) -> Unit,
    onResetVideoQualityAuto: () -> Unit,
    onRequestExternalAudioFile: () -> Unit,
    onSelectSecondarySubtitleTrack: (PlayerTrackOption) -> Unit,
    onRequestSecondarySubtitleFile: () -> Unit,
    onClearSecondarySubtitle: () -> Unit,
    onRequestCustomSubtitleFont: () -> Unit,
    onClearCustomSubtitleFont: () -> Unit,
    onSubtitleSpeedChange: (Int) -> Unit,
    onCustomEqBandsChange: (List<Float>) -> Unit,
    onAudioChannelModeChange: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit,
    onToggleAmbientMode: () -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfVideo: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onToggleBackgroundPlayback: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onFrameStep: (Int) -> Unit,
    onDecoderPriorityChange: (String) -> Unit,
    onToggleLock: () -> Unit,
    onToggleSmoothMotion: () -> Unit,
    onToggleOrientation: () -> Unit,
    onEngineSwitch: (String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onRepeatModeCycle: () -> Unit,
    onSetAbStart: (Long) -> Unit,
    onSetAbEnd: (Long) -> Unit,
    onToggleAbLoop: (Boolean) -> Unit,
    onClearAbLoop: () -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onZoomPanChange: (Float, Float, Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onCaptureScreenshot: () -> Unit,
    onDownloadStream: () -> Unit = {},
    onPipClick: () -> Unit,
    autoCropActive: Boolean = false,
    onAutoCropClick: () -> Unit = {},
    isBuiltInTorrentPlayback: Boolean = false,
    onOpenTorrentSettings: () -> Unit = {},
    onRunCustomButton: (CustomPlayerButton) -> Unit = {}
) {
    val bgPlaybackEnabled by AppSettings.backgroundPlayback.collectAsState()
    val subtitleDelayMs by AppSettings.subtitleDelayMs.collectAsState()
    val subtitleFontSize by AppSettings.subtitleFontSize.collectAsState()
    val subtitleEdgeType by AppSettings.subtitleEdgeType.collectAsState()
    val subtitleBgOpacity by AppSettings.subtitleBgOpacity.collectAsState()
    val subtitleBottomPaddingDp by AppSettings.subtitleBottomPaddingDp.collectAsState()
    val subtitleBold by AppSettings.subtitleBold.collectAsState()
    val audioDelayMs by AppSettings.audioDelayMs.collectAsState()
    val selectedEqPreset by AppSettings.eqPreset.collectAsState()
    val audioPitchCorrection by AppSettings.audioPitchCorrection.collectAsState()

    val sheetAccent = playerSheetAccent()
    val onSheetAccent = playerOnAccentColor(sheetAccent)
    val cycleAspectMode: () -> Unit = {
        val nextMode = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(aspectRatioMode)
        onAspectRatioChange(nextMode)
        ui.actionFeedbackPillText = "Aspect Ratio: $nextMode"
    }

    if (ui.showCinematicSettingsSheet) {
        val hudAccentTok by AppSettings.hudAccentColor.collectAsState()
        CinematicGlassSettingsSheet(
            initialScreen = ui.cinematicSettingsInitialScreen,
            onDismissRequest = { ui.showCinematicSettingsSheet = false },
            accentColor = CinematicGlassColors.accentColorForToken(hudAccentTok),
            videoTitle = videoTitle,
            activeEngine = if (activeEngine.equals("MPV", ignoreCase = true)) "MPV" else "Native (ExoPlayer)",
            isHwDecoder = isHwDecoder,
            activeDecoderName = activeDecoderName,
            resolutionText = resolutionText,
            codecName = codecName,
            currentFps = detectedFps,
            currentSpeed = currentSpeed,
            repeatMode = repeatMode,
            abLoopActive = abLoopActive,
            abLoopStartMs = abLoopStartMs,
            abLoopEndMs = abLoopEndMs,
            aspectRatioMode = aspectRatioMode,
            isLocked = isLocked,
            isBackgroundAudio = bgPlaybackEnabled,
            audioTracks = audioTrackOptions,
            subtitleTracks = subtitleTrackOptions,
            subtitlesDisabled = subtitlesDisabled,
            subtitleDelayMs = subtitleDelayMs,
            chapters = chapters,
            onSelectAudioTrack = onSelectAudioTrack,
            onSelectSubtitleTrack = onSelectSubtitleTrack,
            onDisableSubtitles = onDisableSubtitles,
            onSubtitleDelayChange = onSubtitleDelayChange,
            onRequestSubtitleFile = onRequestSubtitleFile,
            onSpeedChange = onSpeedChange,
            onRepeatCycle = onRepeatModeCycle,
            onSetAbLoopPoint = { isPointA ->
                val cur = progressState?.positionMs ?: currentPositionMs
                if (isPointA) onSetAbStart(cur) else onSetAbEnd(cur)
            },
            onClearAbLoop = onClearAbLoop,
            onToggleLock = onToggleLock,
            onToggleOrientation = onToggleOrientation,
            onToggleBackgroundAudio = onToggleBackgroundPlayback,
            onCaptureScreenshot = onCaptureScreenshot,
            onPipClick = onPipClick,
            onCycleAspectRatio = cycleAspectMode,
            onOpenEngineSheet = {
                ui.showCinematicSettingsSheet = false
                ui.showEngineSheet = true
            },
            onSeekTo = onSeek
        )
    }

    FrostedEngineDecoderSheet(
        visible = ui.showEngineSheet,
        activeEngine = activeEngine,
        isHwDecoder = isHwDecoder,
        activeDecoderName = activeDecoderName,
        decoderPriority = decoderPriority,
        smoothMotionEnabled = smoothMotionEnabled,
        targetFps = targetFps,
        showActionFeedbackPills = showActionFeedbackPills,
        onActionFeedback = { ui.actionFeedbackPillText = it },
        onEngineSwitch = onEngineSwitch,
        onDecoderPriorityChange = onDecoderPriorityChange,
        onToggleSmoothMotion = onToggleSmoothMotion,
        onDismiss = { ui.showEngineSheet = false }
    )

    VideoPlayerUtilitySheets(
        isLandscape = isLandscape,
        sheetState = sheetState,
        activeSheetColor = activeSheetColor,
        sheetAccent = sheetAccent,
        onSheetAccent = onSheetAccent,
        showActionFeedbackPills = showActionFeedbackPills,
        onActionFeedback = { ui.actionFeedbackPillText = it },
        showAspectRatioSheet = ui.showAspectRatioSheet,
        aspectRatioMode = aspectRatioMode,
        onAspectRatioChange = onAspectRatioChange,
        onDismissAspectRatio = { ui.showAspectRatioSheet = false },
        showZoomSheet = ui.showZoomSheet,
        zoomScale = zoomScale,
        panOffsetX = panOffsetX,
        panOffsetY = panOffsetY,
        onZoomPanChange = onZoomPanChange,
        onDismissZoom = { ui.showZoomSheet = false },
        showSpeedSheet = ui.showSpeedSheet,
        currentSpeed = currentSpeed,
        audioPitchCorrection = audioPitchCorrection,
        onSpeedChange = onSpeedChange,
        onDismissSpeed = { ui.showSpeedSheet = false },
        showFrameNavSheet = ui.showFrameNavSheet,
        detectedFps = detectedFps,
        currentPositionMs = if (ui.showFrameNavSheet || ui.showAbLoopSheet) (progressState?.positionMs ?: currentPositionMs) else 0L,
        durationMs = durationMs,
        mediaUri = mediaUri,
        videoTitle = videoTitle,
        onSeek = onSeek,
        onFrameStep = onFrameStep,
        onCaptureScreenshot = onCaptureScreenshot,
        onDismissFrameNav = { ui.showFrameNavSheet = false },
        showAbLoopSheet = ui.showAbLoopSheet,
        abLoopStartMs = abLoopStartMs,
        abLoopEndMs = abLoopEndMs,
        abLoopActive = abLoopActive,
        onSetAbStart = onSetAbStart,
        onSetAbEnd = onSetAbEnd,
        onToggleAbLoop = onToggleAbLoop,
        onClearAbLoop = onClearAbLoop,
        onDismissAbLoop = { ui.showAbLoopSheet = false },
        showCodecInspectorSheet = ui.showCodecInspectorSheet,
        isHwDecoder = isHwDecoder,
        activeDecoderName = activeDecoderName,
        codecName = codecName,
        resolutionText = resolutionText,
        hdrFormatText = hdrFormatText,
        bitrateText = bitrateText,
        channelLayoutText = channelLayoutText,
        droppedFrames = droppedFrames,
        onDismissCodecInspector = { ui.showCodecInspectorSheet = false },
        showCastDialog = ui.showCastDialog,
        castMediaTitle = videoTitle,
        castMediaUrl = mediaUri?.toString().orEmpty(),
        onDismissCast = { ui.showCastDialog = false }
    )

    if (ui.showAudioSheet) {
        FrostedAudioTracksSheet(
            sheetState = sheetState,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onAccent = onSheetAccent,
            audioTrackOptions = audioTrackOptions,
            channelLayoutText = channelLayoutText,
            loudnessBoost = ui.loudnessBoost,
            audioDelayMs = audioDelayMs,
            selectedEqPreset = selectedEqPreset,
            onSelectAudioTrack = onSelectAudioTrack,
            onRequestExternalAudioFile = onRequestExternalAudioFile,
            onVolumeChange = {
                ui.loudnessBoost = it
                onVolumeChange(it)
            },
            onAudioDelayChange = onAudioDelayChange,
            onSelectEqPreset = { preset ->
                AppSettings.setEqualizerPreset(preset)
                onEqualizerPresetChange(preset)
            },
            onOpenFullEqualizer = { ui.showEqualizerSheet = true },
            onDismiss = { ui.showAudioSheet = false }
        )
    }

    if (ui.showSubtitlesSheet) {
        FrostedSubtitlesSheet(
            sheetState = sheetState,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onAccent = onSheetAccent,
            subtitleTrackOptions = subtitleTrackOptions,
            subtitlesDisabled = subtitlesDisabled,
            secondarySubtitleTitle = secondarySubtitleTitle,
            subtitleDelayMs = subtitleDelayMs,
            subtitleFontSize = subtitleFontSize,
            subtitleBgOpacity = subtitleBgOpacity,
            subtitleBottomPaddingDp = subtitleBottomPaddingDp,
            subtitleEdgeType = subtitleEdgeType,
            subtitleBold = subtitleBold,
            onSelectSubtitleTrack = onSelectSubtitleTrack,
            onSelectSecondarySubtitleTrack = onSelectSecondarySubtitleTrack,
            onDisableSubtitles = onDisableSubtitles,
            onRequestSubtitleFile = onRequestSubtitleFile,
            onOpenOnlineSearch = { ui.showOnlineSubtitleSearchSheet = true },
            onSubtitleDelayChange = onSubtitleDelayChange,
            onSubtitleSpeedChange = onSubtitleSpeedChange,
            onRequestSecondarySubtitleFile = onRequestSecondarySubtitleFile,
            onClearSecondarySubtitle = onClearSecondarySubtitle,
            onRequestCustomSubtitleFont = onRequestCustomSubtitleFont,
            onClearCustomSubtitleFont = onClearCustomSubtitleFont,
            onOpenWordLookup = {
                ui.wordLookupSentence = primarySubtitleText
                ui.wordLookupInitialWord = null
                ui.showWordLookupModal = true
            },
            onOpenBatchTranslateSrt = { ui.showBatchSrtSheet = true },
            onOpenVocabDeck = { ui.showVocabDeckSheet = true },
            onDismiss = { ui.showSubtitlesSheet = false }
        )
    }

    if (ui.showWordLookupModal) {
        SubtitleWordLookupDialog(
            contextSentence = ui.wordLookupSentence.ifBlank { primarySubtitleText },
            initialWord = ui.wordLookupInitialWord,
            onDismiss = { ui.showWordLookupModal = false }
        )
    }

    if (ui.showBatchSrtSheet) {
        SubtitleBatchTranslateSheet(
            onAttachTranslatedSrt = onAttachExternalSubtitleUri,
            onDismiss = { ui.showBatchSrtSheet = false }
        )
    }

    if (ui.showVocabDeckSheet) {
        SubtitleVocabFlashcardsSheet(
            onDismiss = { ui.showVocabDeckSheet = false }
        )
    }

    if (ui.showOnlineSubtitleSearchSheet) {
        OnlineSubtitleSearchSheet(
            sheetState = sheetState,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onAccent = onSheetAccent,
            videoTitle = videoTitle,
            onAttachExternalSubtitleUri = onAttachExternalSubtitleUri,
            onDismiss = { ui.showOnlineSubtitleSearchSheet = false }
        )
    }

    AdaptivePlayerSheet(
        visible = ui.showQueueSheet,
        isLandscape = isLandscape,
        onDismissRequest = { ui.showQueueSheet = false },
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Up Next Queue (${queueTitles.size})"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("Up Next Queue (${queueTitles.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                itemsIndexed(queueTitles) { idx, title ->
                    val active = idx == currentQueueIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectQueueIndex(idx)
                                ui.showQueueSheet = false
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${idx + 1}. ", color = if (active) sheetAccent else Color.White.copy(alpha = 0.55f), fontWeight = FontWeight.Bold)
                        Text(title, color = if (active) sheetAccent else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (active) Icon(Icons.Rounded.PlayArrow, contentDescription = "Playing", tint = sheetAccent)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (ui.showToolsSheet) {
        val moreEngShort = if (activeEngine.equals("MPV", ignoreCase = true)) "MPV" else "Exo"
        val moreDecMode = when (decoderPriority.uppercase(Locale.ROOT)) {
            "HW_ONLY" -> "HW+"
            "HW_COPY" -> "HW"
            "SW_PREFER" -> "SW"
            else -> if (activeDecoderName.isNotBlank()) (if (isHwDecoder) "HW+" else "SW") else "Auto"
        }
        val moreDecoderBadge = "$moreEngShort · $moreDecMode"
        FrostedMoreToolsSheet(
            sheetState = sheetState,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onAccent = onSheetAccent,
            activeEngine = activeEngine,
            activeDecoderName = activeDecoderName,
            statsPage = statsOverlayPage,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerUntilEnd = sleepTimerUntilEnd,
            selectedEqPreset = selectedEqPreset,
            chaptersCount = chapters.size,
            currentChapterTitle = chapters.getOrNull(currentChapterIndex)?.title,
            videoTracksCount = videoTrackOptions.size,
            customSkipSec = customSkipSec,
            isMirrored = isMirrored,
            isFlippedVertical = isFlippedVertical,
            isShuffleEnabled = isShuffleEnabled,
            ambientEnabled = ambientEnabled,
            bgPlaybackEnabled = bgPlaybackEnabled,
            abLoopActive = abLoopActive,
            zoomScale = zoomScale,
            queueSize = queueTitles.size,
            onOpenSleepTimer = { ui.showSleepTimerSheet = true },
            onOpenEqualizer = { ui.showEqualizerSheet = true },
            onOpenEngineSheet = {
                ui.showCinematicSettingsSheet = false
                ui.showEngineSheet = true
            },
            onOpenEdgeDrawer = { ui.showEdgeDrawer = true },
            onOpenOnlineSubs = { ui.showOnlineSubtitleSearchSheet = true },
            onSelectStatsPage = { page -> AppSettings.setStatsOverlayPage(page) },
            onOpenChapters = { ui.showChaptersSheet = true },
            onOpenQuality = { ui.showQualitySheet = true },
            onCustomSkip = {
                val cur = progressState?.positionMs ?: currentPositionMs
                val target = if (durationMs > 0L) (cur + customSkipSec * 1000L).coerceAtMost(durationMs) else cur + customSkipSec * 1000L
                onSeek(target)
            },
            onToggleMirror = onToggleMirror,
            onToggleVerticalFlip = onToggleVerticalFlip,
            onToggleShuffle = onToggleShuffle,
            onToggleAmbientMode = onToggleAmbientMode,
            onToggleBackgroundPlayback = onToggleBackgroundPlayback,
            onOpenFrameNav = { ui.showFrameNavSheet = true },
            onOpenAbLoop = { ui.showAbLoopSheet = true },
            onOpenZoom = { ui.showZoomSheet = true },
            onOpenCodecInspector = { ui.showCodecInspectorSheet = true },
            onOpenQueue = { ui.showQueueSheet = true },
            onOpenVideoFilters = { ui.showFiltersSheet = true },
            onOpenShaders = { ui.showEngineSheet = true },
            onOpenControlsSheet = {
                ui.cinematicSettingsInitialScreen = CinematicHudScreen.HUD_CUSTOMIZATION
                ui.showCinematicSettingsSheet = true
            },
            onOpenSyncplay = { ui.showSyncplaySheet = true },
            onOpenCast = { ui.showCastDialog = true },
            onDownloadStream = onDownloadStream,
            showTorrentSettings = isBuiltInTorrentPlayback,
            onOpenTorrentSettings = onOpenTorrentSettings,
            decoderBadgeLabel = moreDecoderBadge,
            onDismiss = { ui.showToolsSheet = false }
        )
    }

    if (ui.showSyncplaySheet) {
        com.cmstudio.player.ui.network.SyncplayPlayerSheet(
            onDismiss = { ui.showSyncplaySheet = false }
        )
    }

    if (ui.showFiltersSheet) {
        val fContrast by AppSettings.filterContrast.collectAsState()
        val fBrightness by AppSettings.filterBrightness.collectAsState()
        val fSaturation by AppSettings.filterSaturation.collectAsState()
        val fGamma by AppSettings.filterGamma.collectAsState()
        val fHue by AppSettings.filterHue.collectAsState()
        val fSharpness by AppSettings.filterSharpness.collectAsState()
        val fDebandMode by AppSettings.mpvDebanding.collectAsState()
        val fDebandIter by AppSettings.debandIterations.collectAsState()
        val fDebandThresh by AppSettings.debandThreshold.collectAsState()
        val fDebandRange by AppSettings.debandRange.collectAsState()
        val fDebandGrain by AppSettings.debandGrain.collectAsState()
        VideoFiltersBottomSheet(
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            contrast = fContrast,
            brightness = fBrightness,
            saturation = fSaturation,
            gamma = fGamma,
            hue = fHue,
            sharpness = fSharpness,
            debandMode = fDebandMode,
            debandIterations = fDebandIter,
            debandThreshold = fDebandThresh,
            debandRange = fDebandRange,
            debandGrain = fDebandGrain,
            onFilterChange = { prop, v -> AppSettings.setVideoFilterValue(prop, v) },
            onApplyPreset = { preset ->
                AppSettings.applyVideoFilterPreset(
                    contrast = preset.contrast,
                    brightness = preset.brightness,
                    saturation = preset.saturation,
                    gamma = preset.gamma,
                    hue = preset.hue,
                    sharpness = preset.sharpness
                )
            },
            onDebandModeChange = { mode -> AppSettings.setMpvDebanding(mode) },
            onDebandParamChange = { iter, thresh, range, grain ->
                AppSettings.setDebandIterations(iter)
                AppSettings.setDebandThreshold(thresh)
                AppSettings.setDebandRange(range)
                AppSettings.setDebandGrain(grain)
            },
            onResetFilters = {
                AppSettings.resetVideoFilters()
                AppSettings.setMpvDebanding("NONE")
            },
            selectedEqPreset = selectedEqPreset,
            nightModeCompressor = AppSettings.nightModeCompressor.collectAsState().value,
            volumeNormalization = AppSettings.volumeNormalization.collectAsState().value,
            onApplyAudioEnhancement = { eqPreset, nightComp, norm ->
                AppSettings.setEqualizerPreset(eqPreset)
                AppSettings.setNightModeCompressor(nightComp)
                AppSettings.setVolumeNormalization(norm)
                onEqualizerPresetChange(eqPreset)
            },
            onOpenFullEqualizer = { ui.showEqualizerSheet = true },
            onOpenAdvancedShaders = { ui.showEngineSheet = true },
            onDismiss = { ui.showFiltersSheet = false }
        )
    }

    if (ui.showChaptersSheet) {
        ChaptersBottomSheet(
            chapters = chapters,
            currentChapterIndex = currentChapterIndex,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onSelectChapter = { onSeek(it.startMs) },
            onDismiss = { ui.showChaptersSheet = false }
        )
    }
    if (ui.showQualitySheet) {
        VideoQualityBottomSheet(
            videoTrackOptions = videoTrackOptions,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onResetAuto = onResetVideoQualityAuto,
            onSelectTrack = onSelectVideoQualityTrack,
            onDismiss = { ui.showQualitySheet = false }
        )
    }
    if (ui.showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = sleepTimerRemainingMs,
            untilEndOfVideo = sleepTimerUntilEnd,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onAccent = onSheetAccent,
            onSetMinutes = onSetSleepTimerMinutes,
            onSetEndOfVideo = onSetSleepTimerEndOfVideo,
            onCancel = onCancelSleepTimer,
            onDismiss = { ui.showSleepTimerSheet = false }
        )
    }
    if (ui.showEqualizerSheet) {
        EqualizerBottomSheet(
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            onSelectPreset = { preset ->
                AppSettings.setEqualizerPreset(preset)
                onEqualizerPresetChange(preset)
            },
            onCustomBandsChange = onCustomEqBandsChange,
            onAudioChannelModeChange = onAudioChannelModeChange,
            onDismiss = { ui.showEqualizerSheet = false }
        )
    }

    val drawerEngShort = if (activeEngine.equals("MPV", ignoreCase = true)) "MPV" else "Exo"
    val drawerDecMode = when (decoderPriority.uppercase(Locale.ROOT)) {
        "HW_ONLY" -> "HW+"
        "HW_COPY" -> "HW"
        "SW_PREFER" -> "SW"
        else -> if (activeDecoderName.isNotBlank()) (if (isHwDecoder) "HW+" else "SW") else "Auto"
    }
    PlayerControlGridDrawer(
        visible = ui.showEdgeDrawer,
        accent = sheetAccent,
        isMirrored = isMirrored,
        isFlippedVertical = isFlippedVertical,
        isShuffleEnabled = isShuffleEnabled,
        customSkipSec = customSkipSec,
        sleepTimerRemainingMs = sleepTimerRemainingMs,
        activeEngineLabel = "$drawerEngShort · $drawerDecMode",
        aspectRatioMode = aspectRatioMode,
        currentSpeed = currentSpeed,
        repeatMode = repeatMode,
        zoomScale = zoomScale,
        abLoopActive = abLoopActive,
        subtitlesDisabled = subtitlesDisabled,
        ambientEnabled = ambientEnabled,
        bgPlaybackEnabled = bgPlaybackEnabled,
        controlsDrawerEnabled = controlsDrawerEnabled,
        onDismiss = { ui.showEdgeDrawer = false },
        onOpenEngine = { ui.showEngineSheet = true },
        onOpenAspect = cycleAspectMode,
        onOpenSpeed = { ui.showSpeedSheet = true },
        onCycleRotation = onToggleOrientation,
        onOpenFrameNav = { ui.showFrameNavSheet = true },
        onOpenZoomReset = {
            if (abs(zoomScale - 1.0f) > 0.04f) {
                onZoomPanChange(1.0f, 0f, 0f)
                if (showZoomFeedbackOverlay && showActionFeedbackPills) ui.actionFeedbackPillText = "Zoom: 0% (Fit)"
            } else {
                onZoomPanChange(1.25f, 0f, 0f)
                if (showZoomFeedbackOverlay && showActionFeedbackPills) ui.actionFeedbackPillText = "Zoom: 125%"
            }
        },
        onOpenPip = onPipClick,
        onToggleLock = onToggleLock,
        onOpenAudio = { ui.showAudioSheet = true },
        onOpenSubtitles = { ui.showSubtitlesSheet = true },
        onCycleRepeat = {
            onRepeatModeCycle()
            if (showRepeatShuffleOverlay && showActionFeedbackPills) {
                val nextRepeat = when (repeatMode) {
                    "OFF" -> "Repeat One"
                    "ONE" -> "Repeat All"
                    else -> "Repeat Off"
                }
                ui.actionFeedbackPillText = nextRepeat
            }
        },
        onToggleShuffle = {
            onToggleShuffle()
            if (showRepeatShuffleOverlay && showActionFeedbackPills) {
                ui.actionFeedbackPillText = if (!isShuffleEnabled) "Shuffle ON" else "Shuffle OFF"
            }
        },
        onOpenChapters = { ui.showChaptersSheet = true },
        onOpenQuality = { ui.showQualitySheet = true },
        onToggleMirror = {
            onToggleMirror()
            if (showActionFeedbackPills) ui.actionFeedbackPillText = if (!isMirrored) "Mirror ON" else "Mirror OFF"
        },
        onToggleVerticalFlip = {
            onToggleVerticalFlip()
            if (showActionFeedbackPills) ui.actionFeedbackPillText = if (!isFlippedVertical) "Vertical Flip ON" else "Vertical Flip OFF"
        },
        onOpenAbLoop = { ui.showAbLoopSheet = true },
        onCustomSkipForward = {
            val cur = progressState?.positionMs ?: currentPositionMs
            val target = if (durationMs > 0L) (cur + customSkipSec * 1000L).coerceAtMost(durationMs) else cur + customSkipSec * 1000L
            onSeek(target)
        },
        onToggleBackgroundPlay = onToggleBackgroundPlayback,
        onToggleAmbient = {
            onToggleAmbientMode()
            if (showActionFeedbackPills) ui.actionFeedbackPillText = if (!ambientEnabled) "Ambience Mode ON" else "Ambience Mode OFF"
        },
        onOpenEqualizer = { ui.showEqualizerSheet = true },
        onOpenSleepTimer = { ui.showSleepTimerSheet = true },
        onCaptureScreenshot = onCaptureScreenshot,
        onOpenVideoFilters = { ui.showFiltersSheet = true },
        onOpenSyncplay = { ui.showSyncplaySheet = true },
        onDownloadStream = onDownloadStream,
        onOpenCast = {
            ui.showEdgeDrawer = false
            ui.showCastDialog = true
        },
        autoCropActive = autoCropActive,
        onAutoCropClick = onAutoCropClick,
        onOpenClipTrimmer = { ui.showClipTrimmerSheet = true },
        onRunCustomButton = onRunCustomButton
    )

    if (ui.showClipTrimmerSheet) {
        VideoClipTrimmerSheet(
            sheetState = sheetState,
            sheetColor = activeSheetColor,
            accent = sheetAccent,
            videoUri = mediaUri,
            videoTitle = videoTitle,
            currentPositionMs = progressState?.positionMs ?: currentPositionMs,
            durationMs = durationMs,
            abLoopStartMs = abLoopStartMs,
            abLoopEndMs = abLoopEndMs,
            onDismiss = { ui.showClipTrimmerSheet = false }
        )
    }
}
