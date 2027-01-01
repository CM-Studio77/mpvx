package com.cmstudio.player.ui.player

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.ui.AppSettings
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * 4 Primary Tab categories in the Unified Quick Settings Sheet.
 */
enum class QuickSettingsTab(val label: String, val icon: ImageVector) {
    AUDIO("Audio & DSP", Icons.Rounded.GraphicEq),
    SUBTITLES("Subtitles", Icons.Rounded.Subtitles),
    VIDEO("Video & Engine", Icons.Rounded.HighQuality),
    TOOLS("Tools & More", Icons.Rounded.Tune)
}

/**
 * Consolidated Unified Quick Settings Modal Bottom Sheet.
 *
 * Merges all 16 separate player sheets into a single, cohesive, tabbed control hub:
 * 1. Audio & DSP (Tracks, Sync, Equalizer presets & 5-band sliders, dialogue boost, channel modes)
 * 2. Subtitles & Fonts (Tracks, Dual subs, Sync delay, Online search, Custom fonts, Styling, Position)
 * 3. Video & Engine (Exo/MPV switch, HW/SW decoder priority, Smooth motion, Aspect ratio, Zoom/pan, Video quality)
 * 4. Tools & More (Speed, A-B repeat, Sleep timer, Chapters, Queue, Background audio, Mirror, Screenshot, PiP)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedQuickSettingsSheet(
    initialTab: QuickSettingsTab = QuickSettingsTab.TOOLS,
    onDismissRequest: () -> Unit,
    accentColor: Color,
    onAccentColor: Color,
    sheetBackground: Color = Color(0xFA11151E),
    // Audio tab props
    audioTrackOptions: List<PlayerTrackOption> = emptyList(),
    onSelectAudioTrack: (Int, Int) -> Unit = { _, _ -> },
    onRequestExternalAudioFile: () -> Unit = {},
    onAudioDelayChange: (Int) -> Unit = {},
    onEqualizerPresetChange: (String) -> Unit = {},
    onCustomEqBandsChange: (List<Float>) -> Unit = {},
    onAudioChannelModeChange: (String) -> Unit = {},
    // Subtitles tab props
    subtitleTrackOptions: List<PlayerTrackOption> = emptyList(),
    subtitlesDisabled: Boolean = false,
    onSelectSubtitleTrack: (Int, Int) -> Unit = { _, _ -> },
    onDisableSubtitles: () -> Unit = {},
    onRequestSubtitleFile: () -> Unit = {},
    onSubtitleDelayChange: (Int) -> Unit = {},
    onSubtitleSpeedChange: (Int) -> Unit = {},
    secondarySubtitleTitle: String = "",
    onSelectSecondarySubtitleTrack: (PlayerTrackOption) -> Unit = {},
    onRequestSecondarySubtitleFile: () -> Unit = {},
    onClearSecondarySubtitle: () -> Unit = {},
    onRequestCustomSubtitleFont: () -> Unit = {},
    onClearCustomSubtitleFont: () -> Unit = {},
    onOpenOnlineSubtitleSearch: () -> Unit = {},
    // Video tab props
    activeEngine: String = "Media3",
    onEngineSwitch: (String) -> Unit = {},
    isHwDecoder: Boolean = true,
    decoderPriority: String = "AUTO",
    activeDecoderName: String = "",
    onToggleDecoder: () -> Unit = {},
    onDecoderPriorityChange: (String) -> Unit = {},
    aspectRatioMode: String = "Fit",
    onAspectRatioChange: (String) -> Unit = {},
    zoomScale: Float = 1.0f,
    panOffsetX: Float = 0f,
    panOffsetY: Float = 0f,
    onZoomPanChange: (Float, Float, Float) -> Unit = { _, _, _ -> },
    videoTrackOptions: List<PlayerTrackOption> = emptyList(),
    onSelectVideoQualityTrack: (Int, Int) -> Unit = { _, _ -> },
    onResetVideoQualityAuto: () -> Unit = {},
    smoothMotionEnabled: Boolean = false,
    targetFps: Int = 120,
    onToggleSmoothMotion: () -> Unit = {},
    onFrameStep: (Int) -> Unit = {},
    codecName: String = "",
    resolutionText: String = "",
    hdrFormatText: String = "",
    bitrateText: String = "",
    detectedFps: Float = 0f,
    droppedFrames: Int = 0,
    // Tools tab props
    currentSpeed: Float = 1.0f,
    onSpeedChange: (Float) -> Unit = {},
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L,
    abLoopActive: Boolean = false,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    onSetAbStart: (Long) -> Unit = {},
    onSetAbEnd: (Long) -> Unit = {},
    onToggleAbLoop: (Boolean) -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    sleepTimerRemainingMs: Long = 0L,
    sleepTimerUntilEnd: Boolean = false,
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfVideo: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    chapters: List<VideoChapterItem> = emptyList(),
    currentChapterIndex: Int = -1,
    onSeekToChapter: (Long) -> Unit = {},
    queueTitles: List<String> = emptyList(),
    currentQueueIndex: Int = 0,
    onSelectQueueIndex: (Int) -> Unit = {},
    isShuffleEnabled: Boolean = false,
    onToggleShuffle: () -> Unit = {},
    repeatMode: String = "OFF",
    onRepeatModeCycle: () -> Unit = {},
    isMirrored: Boolean = false,
    isFlippedVertical: Boolean = false,
    onToggleMirror: () -> Unit = {},
    onToggleVerticalFlip: () -> Unit = {},
    ambientEnabled: Boolean = false,
    onToggleAmbient: () -> Unit = {},
    bgPlaybackEnabled: Boolean = false,
    onToggleBackgroundPlayback: () -> Unit = {},
    onCaptureScreenshot: () -> Unit = {},
    onPipClick: () -> Unit = {}
) {
    var selectedTab by remember { mutableStateOf(initialTab) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = sheetBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            // Header: Title & Close Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Quick Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Top Tab Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickSettingsTab.values().forEach { tab ->
                    val isSelected = selectedTab == tab
                    Surface(
                        onClick = { selectedTab = tab },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) accentColor else Color.White.copy(alpha = 0.08f),
                        border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (isSelected) onAccentColor else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) onAccentColor else Color.White
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.1f),
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
            )

            // Tab Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                when (selectedTab) {
                    QuickSettingsTab.AUDIO -> AudioTabContent(
                        accentColor = accentColor,
                        onAccentColor = onAccentColor,
                        audioTracks = audioTrackOptions,
                        onSelectAudioTrack = onSelectAudioTrack,
                        onRequestExternalAudioFile = onRequestExternalAudioFile,
                        onAudioDelayChange = onAudioDelayChange,
                        onEqualizerPresetChange = onEqualizerPresetChange,
                        onCustomEqBandsChange = onCustomEqBandsChange,
                        onAudioChannelModeChange = onAudioChannelModeChange
                    )
                    QuickSettingsTab.SUBTITLES -> SubtitlesTabContent(
                        accentColor = accentColor,
                        onAccentColor = onAccentColor,
                        subtitleTracks = subtitleTrackOptions,
                        subtitlesDisabled = subtitlesDisabled,
                        onSelectSubtitleTrack = onSelectSubtitleTrack,
                        onDisableSubtitles = onDisableSubtitles,
                        onRequestSubtitleFile = onRequestSubtitleFile,
                        onSubtitleDelayChange = onSubtitleDelayChange,
                        onSubtitleSpeedChange = onSubtitleSpeedChange,
                        secondarySubtitleTitle = secondarySubtitleTitle,
                        onSelectSecondarySubtitleTrack = onSelectSecondarySubtitleTrack,
                        onRequestSecondarySubtitleFile = onRequestSecondarySubtitleFile,
                        onClearSecondarySubtitle = onClearSecondarySubtitle,
                        onRequestCustomSubtitleFont = onRequestCustomSubtitleFont,
                        onClearCustomSubtitleFont = onClearCustomSubtitleFont,
                        onOpenOnlineSearch = onOpenOnlineSubtitleSearch
                    )
                    QuickSettingsTab.VIDEO -> VideoTabContent(
                        accentColor = accentColor,
                        onAccentColor = onAccentColor,
                        activeEngine = activeEngine,
                        onEngineSwitch = onEngineSwitch,
                        isHwDecoder = isHwDecoder,
                        decoderPriority = decoderPriority,
                        activeDecoderName = activeDecoderName,
                        onToggleDecoder = onToggleDecoder,
                        onDecoderPriorityChange = onDecoderPriorityChange,
                        aspectRatioMode = aspectRatioMode,
                        onAspectRatioChange = onAspectRatioChange,
                        zoomScale = zoomScale,
                        panOffsetX = panOffsetX,
                        panOffsetY = panOffsetY,
                        onZoomPanChange = onZoomPanChange,
                        videoTracks = videoTrackOptions,
                        onSelectVideoQualityTrack = onSelectVideoQualityTrack,
                        onResetVideoQualityAuto = onResetVideoQualityAuto,
                        smoothMotionEnabled = smoothMotionEnabled,
                        targetFps = targetFps,
                        onToggleSmoothMotion = onToggleSmoothMotion,
                        onFrameStep = onFrameStep,
                        codecName = codecName,
                        resolutionText = resolutionText,
                        hdrFormatText = hdrFormatText,
                        bitrateText = bitrateText,
                        detectedFps = detectedFps,
                        droppedFrames = droppedFrames
                    )
                    QuickSettingsTab.TOOLS -> ToolsTabContent(
                        accentColor = accentColor,
                        onAccentColor = onAccentColor,
                        currentSpeed = currentSpeed,
                        onSpeedChange = onSpeedChange,
                        abLoopStartMs = abLoopStartMs,
                        abLoopEndMs = abLoopEndMs,
                        abLoopActive = abLoopActive,
                        currentPositionMs = currentPositionMs,
                        durationMs = durationMs,
                        onSetAbStart = onSetAbStart,
                        onSetAbEnd = onSetAbEnd,
                        onToggleAbLoop = onToggleAbLoop,
                        onClearAbLoop = onClearAbLoop,
                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                        sleepTimerUntilEnd = sleepTimerUntilEnd,
                        onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                        onSetSleepTimerEndOfVideo = onSetSleepTimerEndOfVideo,
                        onCancelSleepTimer = onCancelSleepTimer,
                        chapters = chapters,
                        currentChapterIndex = currentChapterIndex,
                        onSeekToChapter = onSeekToChapter,
                        queueTitles = queueTitles,
                        currentQueueIndex = currentQueueIndex,
                        onSelectQueueIndex = onSelectQueueIndex,
                        isShuffleEnabled = isShuffleEnabled,
                        onToggleShuffle = onToggleShuffle,
                        repeatMode = repeatMode,
                        onRepeatModeCycle = onRepeatModeCycle,
                        isMirrored = isMirrored,
                        isFlippedVertical = isFlippedVertical,
                        onToggleMirror = onToggleMirror,
                        onToggleVerticalFlip = onToggleVerticalFlip,
                        ambientEnabled = ambientEnabled,
                        onToggleAmbient = onToggleAmbient,
                        bgPlaybackEnabled = bgPlaybackEnabled,
                        onToggleBackgroundPlayback = onToggleBackgroundPlayback,
                        onCaptureScreenshot = onCaptureScreenshot,
                        onPipClick = onPipClick
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 1: AUDIO & DSP
// -------------------------------------------------------------
@Composable
private fun AudioTabContent(
    accentColor: Color,
    onAccentColor: Color,
    audioTracks: List<PlayerTrackOption>,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onRequestExternalAudioFile: () -> Unit,
    onAudioDelayChange: (Int) -> Unit,
    onEqualizerPresetChange: (String) -> Unit,
    onCustomEqBandsChange: (List<Float>) -> Unit,
    onAudioChannelModeChange: (String) -> Unit
) {
    val audioDelayMs by AppSettings.audioDelayMs.collectAsState()
    val activeEqPreset by AppSettings.eqPreset.collectAsState()
    val customCsv by AppSettings.eqCustomBandsDb.collectAsState()
    val nightMode by AppSettings.nightModeCompressor.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Audio Tracks
        Text("Audio Tracks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        if (audioTracks.isEmpty()) {
            Text("Default Stereo Track", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                audioTracks.forEach { track ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (track.selected) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                        border = if (track.selected) BorderStroke(1.dp, accentColor) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAudioTrack(track.groupIndex, track.trackIndex) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (track.selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (track.selected) accentColor else Color.White
                            )
                            if (track.selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onRequestExternalAudioFile,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add External Audio Track", color = Color.White)
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Audio Sync Delay
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Audio Delay Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("${audioDelayMs} ms", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accentColor)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onAudioDelayChange(audioDelayMs - 50) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("-50 ms", color = Color.White) }

            OutlinedButton(
                onClick = { onAudioDelayChange(0) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("Reset", color = Color.White) }

            OutlinedButton(
                onClick = { onAudioDelayChange(audioDelayMs + 50) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("+50 ms", color = Color.White) }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Night Mode Compressor Toggle
        SheetToggleRow(
            label = "Night Mode (Dynamic Audio Compression)",
            checked = nightMode,
            accentColor = accentColor,
            onCheckedChange = { AppSettings.setNightModeCompressor(it) }
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Equalizer Presets
        Text("5-Band Equalizer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        val presets = listOf("Flat", "Bass Boost", "Vocal", "Rock", "Pop", "Classical", "Cinema")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = activeEqPreset.equals(preset, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { onEqualizerPresetChange(preset) },
                    label = { Text(preset) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = onAccentColor
                    )
                )
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 2: SUBTITLES & FONTS
// -------------------------------------------------------------
@Composable
private fun SubtitlesTabContent(
    accentColor: Color,
    onAccentColor: Color,
    subtitleTracks: List<PlayerTrackOption>,
    subtitlesDisabled: Boolean,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onRequestSubtitleFile: () -> Unit,
    onSubtitleDelayChange: (Int) -> Unit,
    onSubtitleSpeedChange: (Int) -> Unit,
    secondarySubtitleTitle: String,
    onSelectSecondarySubtitleTrack: (PlayerTrackOption) -> Unit,
    onRequestSecondarySubtitleFile: () -> Unit,
    onClearSecondarySubtitle: () -> Unit,
    onRequestCustomSubtitleFont: () -> Unit,
    onClearCustomSubtitleFont: () -> Unit,
    onOpenOnlineSearch: () -> Unit
) {
    val subtitleDelayMs by AppSettings.subtitleDelayMs.collectAsState()
    val subtitleFontSize by AppSettings.subtitleFontSize.collectAsState()
    val customFontName by AppSettings.subtitleCustomFontName.collectAsState()
    val bottomPadDp by AppSettings.subtitleBottomPaddingDp.collectAsState()
    val autoDownloadSubs by AppSettings.autoDownloadOnlineSubtitles.collectAsState()
    val autoFetchStreamSubs by AppSettings.autoFetchStreamSubtitles.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Subtitle Action Shortcuts: Online Search & Add Local File
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenOnlineSearch,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Search Online", color = Color.White, maxLines = 1, softWrap = false)
            }

            OutlinedButton(
                onClick = onRequestSubtitleFile,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Add Local File", color = Color.White, maxLines = 1, softWrap = false)
            }
        }

        // Auto-Download & Stream Subtitle Toggles
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-download online subtitles",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MpvxSwitch(
                    checked = autoDownloadSubs,
                    onCheckedChange = {
                        AppSettings.setAutoDownloadOnlineSubtitles(it)
                        if (it) AppSettings.setAutoFetchStreamSubtitles(true)
                    },
                    checkedThumbColor = onAccentColor,
                    checkedTrackColor = accentColor,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-fetch subtitles on streams",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MpvxSwitch(
                    checked = autoFetchStreamSubs,
                    onCheckedChange = { AppSettings.setAutoFetchStreamSubtitles(it) },
                    checkedThumbColor = onAccentColor,
                    checkedTrackColor = accentColor,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }
        }

        // Subtitle Track Selection
        Text("Primary Subtitle Track", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Option to disable subtitles
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (subtitlesDisabled) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                border = if (subtitlesDisabled) BorderStroke(1.dp, accentColor) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDisableSubtitles)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Disabled (None)", color = if (subtitlesDisabled) accentColor else Color.White)
                    if (subtitlesDisabled) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    }
                }
            }

            subtitleTracks.forEach { track ->
                val isSelected = !subtitlesDisabled && track.selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                    border = if (isSelected) BorderStroke(1.dp, accentColor) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSubtitleTrack(track.groupIndex, track.trackIndex) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = track.label,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) accentColor else Color.White
                        )
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Subtitle Sync Delay
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitle Delay Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                text = "${if (subtitleDelayMs >= 0) "+" else ""}${subtitleDelayMs} ms",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val shift: (Int) -> Unit = { delta ->
                onSubtitleDelayChange((subtitleDelayMs + delta).coerceIn(-60000, 60000))
            }
            OutlinedButton(
                onClick = { shift(-1000) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Text("-1s", color = Color.White, maxLines = 1) }

            OutlinedButton(
                onClick = { shift(-100) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Text("-100", color = Color.White, maxLines = 1) }

            OutlinedButton(
                onClick = { onSubtitleDelayChange(0) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Text("Reset", color = Color.White, maxLines = 1) }

            OutlinedButton(
                onClick = { shift(100) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Text("+100", color = Color.White, maxLines = 1) }

            OutlinedButton(
                onClick = { shift(1000) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Text("+1s", color = Color.White, maxLines = 1) }
        }
        Text(
            text = "Use the Subtitles sheet for ±5 s steps, speed matching and tap-to-sync.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f)
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Font Size & Vertical Position
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Font Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("${subtitleFontSize.roundToInt()} sp", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accentColor)
        }
        Slider(
            value = subtitleFontSize,
            onValueChange = { AppSettings.setSubtitleFontSize(it) },
            valueRange = 14f..42f,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Bottom Vertical Padding", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("${bottomPadDp} dp", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accentColor)
        }
        Slider(
            value = bottomPadDp.toFloat(),
            onValueChange = { AppSettings.setSubtitleBottomPaddingDp(it.roundToInt()) },
            valueRange = 8f..140f,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )

        // Custom Font Selection
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Custom Subtitle Font", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                Text(customFontName.ifBlank { "System Default" }, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onRequestCustomSubtitleFont, shape = RoundedCornerShape(8.dp)) {
                    Text("Browse", color = Color.White)
                }
                if (customFontName.isNotBlank() && customFontName != "System Default") {
                    OutlinedButton(onClick = onClearCustomSubtitleFont, shape = RoundedCornerShape(8.dp)) {
                        Text("Reset", color = Color.White)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 3: VIDEO & ENGINE
// -------------------------------------------------------------
@Composable
private fun VideoTabContent(
    accentColor: Color,
    onAccentColor: Color,
    activeEngine: String,
    onEngineSwitch: (String) -> Unit,
    isHwDecoder: Boolean,
    decoderPriority: String,
    activeDecoderName: String,
    onToggleDecoder: () -> Unit,
    onDecoderPriorityChange: (String) -> Unit,
    aspectRatioMode: String,
    onAspectRatioChange: (String) -> Unit,
    zoomScale: Float,
    panOffsetX: Float,
    panOffsetY: Float,
    onZoomPanChange: (Float, Float, Float) -> Unit,
    videoTracks: List<PlayerTrackOption>,
    onSelectVideoQualityTrack: (Int, Int) -> Unit,
    onResetVideoQualityAuto: () -> Unit,
    smoothMotionEnabled: Boolean,
    targetFps: Int,
    onToggleSmoothMotion: () -> Unit,
    onFrameStep: (Int) -> Unit,
    codecName: String,
    resolutionText: String,
    hdrFormatText: String,
    bitrateText: String,
    detectedFps: Float,
    droppedFrames: Int
) {
    val anime4k by AppSettings.anime4kMode.collectAsState()
    val mpvDeband by AppSettings.mpvDebanding.collectAsState()
    val isMpv = activeEngine.equals("MPV", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Playback Engine Switcher
        Text("Playback Engine", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("AUTO" to "Auto-Select", "MPV" to "libmpv Native", "NATIVE" to "Media3 ExoPlayer").forEach { (id, label) ->
                val isSelected = activeEngine.equals(id, ignoreCase = true)
                Surface(
                    onClick = { onEngineSwitch(id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accentColor else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) onAccentColor else Color.White
                        )
                    }
                }
            }
        }

        // Decoder Mode (HW / SW)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Hardware Decoder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    text = if (activeDecoderName.isNotBlank()) activeDecoderName else if (isHwDecoder) "Hardware Accelerated" else "Software Fallback",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            MpvxSwitch(
                checked = isHwDecoder,
                onCheckedChange = { onToggleDecoder() },
                checkedThumbColor = onAccentColor,
                checkedTrackColor = accentColor,
                uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                uncheckedThumbColor = Color(0xFFE2E8F0),
                uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Aspect Ratio
        Text("Aspect Ratio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        val aspects = listOf("Fit", "Fill", "16:9", "4:3", "2.35:1", "Stretch")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            aspects.forEach { aspect ->
                val isSelected = aspectRatioMode.equals(aspect, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { onAspectRatioChange(aspect) },
                    label = { Text(aspect) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = onAccentColor
                    )
                )
            }
        }

        // Frame Stepping
        Text("Frame-by-Frame Navigation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onFrameStep(-1) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("-1 Frame", color = Color.White) }

            OutlinedButton(
                onClick = { onFrameStep(1) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("+1 Frame", color = Color.White) }
        }

        // Stream Telemetry & Video Quality
        if (videoTracks.isNotEmpty()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Text("Video Quality Stream Tracks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onResetVideoQualityAuto)
                ) {
                    Text("Auto (Adaptive Bitrate)", color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
                videoTracks.forEach { track ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (track.selected) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                        border = if (track.selected) BorderStroke(1.dp, accentColor) else null,
                        modifier = Modifier.fillMaxWidth().clickable { onSelectVideoQualityTrack(track.groupIndex, track.trackIndex) }
                    ) {
                        Text(
                            track.label,
                            color = if (track.selected) accentColor else Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 4: TOOLS & MORE
// -------------------------------------------------------------
@Composable
private fun ToolsTabContent(
    accentColor: Color,
    onAccentColor: Color,
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    abLoopActive: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onSetAbStart: (Long) -> Unit,
    onSetAbEnd: (Long) -> Unit,
    onToggleAbLoop: (Boolean) -> Unit,
    onClearAbLoop: () -> Unit,
    sleepTimerRemainingMs: Long,
    sleepTimerUntilEnd: Boolean,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfVideo: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    chapters: List<VideoChapterItem>,
    currentChapterIndex: Int,
    onSeekToChapter: (Long) -> Unit,
    queueTitles: List<String>,
    currentQueueIndex: Int,
    onSelectQueueIndex: (Int) -> Unit,
    isShuffleEnabled: Boolean,
    onToggleShuffle: () -> Unit,
    repeatMode: String,
    onRepeatModeCycle: () -> Unit,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit,
    ambientEnabled: Boolean,
    onToggleAmbient: () -> Unit,
    bgPlaybackEnabled: Boolean,
    onToggleBackgroundPlayback: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onPipClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Playback Speed Slider & Quick Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Playback Speed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text(String.format(Locale.US, "%.2fx", currentSpeed), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accentColor)
        }

        Slider(
            value = currentSpeed,
            onValueChange = { onSpeedChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.25f..3.0f,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                val isSelected = abs(currentSpeed - spd) < 0.04f
                FilterChip(
                    selected = isSelected,
                    onClick = { onSpeedChange(spd) },
                    label = { Text("${spd}x") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = onAccentColor
                    )
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // A-B Segment Repeat Loop
        Text("A-B Segment Loop", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onSetAbStart(currentPositionMs) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (abLoopStartMs >= 0) "A: ${formatDuration(abLoopStartMs)}" else "Set Point A", color = Color.White)
            }

            OutlinedButton(
                onClick = { onSetAbEnd(currentPositionMs) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (abLoopEndMs >= 0) "B: ${formatDuration(abLoopEndMs)}" else "Set Point B", color = Color.White)
            }

            if (abLoopStartMs >= 0 || abLoopEndMs >= 0) {
                OutlinedButton(
                    onClick = onClearAbLoop,
                    modifier = Modifier.weight(0.7f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Clear", color = Color.White)
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Sleep Timer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sleep Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            if (sleepTimerRemainingMs > 0L) {
                Text(formatDuration(sleepTimerRemainingMs), color = accentColor, fontWeight = FontWeight.Bold)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(15, 30, 45, 60).forEach { mins ->
                FilterChip(
                    selected = false,
                    onClick = { onSetSleepTimerMinutes(mins) },
                    label = { Text("${mins}m") }
                )
            }
            FilterChip(
                selected = sleepTimerUntilEnd,
                onClick = onSetSleepTimerEndOfVideo,
                label = { Text("End of Video") }
            )
            if (sleepTimerRemainingMs > 0L || sleepTimerUntilEnd) {
                FilterChip(
                    selected = false,
                    onClick = onCancelSleepTimer,
                    label = { Text("Cancel") }
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Quick Player Utilities
        Text("Player Actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCaptureScreenshot,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Screenshot", color = Color.White)
            }

            OutlinedButton(
                onClick = onPipClick,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("PiP Window", color = Color.White)
            }
        }

        // Toggles
        SheetToggleRow("Mirror Video Horizontally", isMirrored, accentColor) { onToggleMirror() }
        SheetToggleRow("Vertical Flip", isFlippedVertical, accentColor) { onToggleVerticalFlip() }
        SheetToggleRow("Ambient Aura Lighting", ambientEnabled, accentColor) { onToggleAmbient() }
        SheetToggleRow("Background Audio Playback", bgPlaybackEnabled, accentColor) { onToggleBackgroundPlayback() }
        SheetToggleRow("Shuffle Playlist Queue", isShuffleEnabled, accentColor) { onToggleShuffle() }
    }
}

@Composable
private fun SheetToggleRow(
    label: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        MpvxSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            checkedThumbColor = Color.White,
            checkedTrackColor = accentColor,
            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
            uncheckedThumbColor = Color(0xFFE2E8F0),
            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
        )
    }
}
