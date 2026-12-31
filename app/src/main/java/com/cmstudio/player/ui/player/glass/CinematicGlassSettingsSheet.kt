package com.cmstudio.player.ui.player.glass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.PlayerProgressState
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.theme.CinematicGlassColors
import com.cmstudio.player.ui.theme.GlassProgressBar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 6 Primary Screens matching the master prompt specification:
 * 01. Main Cinematic HUD
 * 02. Advanced Controls
 * 03. Audio & Subtitles
 * 04. Segmented Seekbar
 * 05. Gesture Controls
 * 06. HUD Customization
 */
enum class CinematicHudScreen(val label: String, val icon: ImageVector) {
    MAIN_HUD("01. Main HUD", Icons.Rounded.Tune),
    ADVANCED_CONTROLS("02. Advanced", Icons.Rounded.Speed),
    AUDIO_SUBTITLES("03. Audio & Subs", Icons.Rounded.GraphicEq),
    SEGMENTED_SEEKBAR("04. Seekbar", Icons.Rounded.LinearScale),
    GESTURE_CONTROLS("05. Gestures", Icons.Rounded.TouchApp),
    HUD_CUSTOMIZATION("06. Customize", Icons.Rounded.ColorLens)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinematicGlassSettingsSheet(
    initialScreen: CinematicHudScreen = CinematicHudScreen.MAIN_HUD,
    onDismissRequest: () -> Unit,
    accentColor: Color = CinematicGlassColors.Cyan,
    // Playback state
    videoTitle: String = "",
    activeEngine: String = "Native",
    isHwDecoder: Boolean = true,
    activeDecoderName: String = "",
    resolutionText: String = "",
    codecName: String = "",
    currentFps: Float = 0f,
    currentSpeed: Float = 1.0f,
    repeatMode: String = "OFF",
    abLoopActive: Boolean = false,
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L,
    aspectRatioMode: String = "Fit",
    isLocked: Boolean = false,
    isBackgroundAudio: Boolean = false,
    // Tracks
    audioTracks: List<PlayerTrackOption> = emptyList(),
    subtitleTracks: List<PlayerTrackOption> = emptyList(),
    subtitlesDisabled: Boolean = false,
    subtitleDelayMs: Int = 0,
    chapters: List<VideoChapterItem> = emptyList(),
    // Actions
    onSelectAudioTrack: (Int, Int) -> Unit = { _, _ -> },
    onSelectSubtitleTrack: (Int, Int) -> Unit = { _, _ -> },
    onDisableSubtitles: () -> Unit = {},
    onSubtitleDelayChange: (Int) -> Unit = {},
    onRequestSubtitleFile: () -> Unit = {},
    onSpeedChange: (Float) -> Unit = {},
    onRepeatCycle: () -> Unit = {},
    onSetAbLoopPoint: (Boolean) -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    onToggleLock: () -> Unit = {},
    onToggleOrientation: () -> Unit = {},
    onToggleBackgroundAudio: () -> Unit = {},
    onCaptureScreenshot: () -> Unit = {},
    onPipClick: () -> Unit = {},
    onCycleAspectRatio: () -> Unit = {},
    onOpenEngineSheet: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {}
) {
    var activeScreen by remember { mutableStateOf(initialScreen) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color(0xF207162C),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            // Header with Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cinematic HUD Controls",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                IconButton(onClick = onDismissRequest) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            // 6-Tab Navigation Rail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CinematicHudScreen.values().forEach { screen ->
                    val isSelected = activeScreen == screen
                    FilterChip(
                        selected = isSelected,
                        onClick = { activeScreen = screen },
                        leadingIcon = {
                            Icon(
                                screen.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isSelected) Color(0xFF00363F) else Color.White
                            )
                        },
                        label = {
                            Text(
                                text = screen.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinematicGlassColors.Cyan,
                            selectedLabelColor = Color(0xFF00363F),
                            containerColor = Color(0x331E3A66),
                            labelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = Color.White.copy(alpha = 0.2f),
                            selectedBorderColor = CinematicGlassColors.Cyan
                        )
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(bottom = 12.dp))

            // Sub-Screen Content Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
            ) {
                when (activeScreen) {
                    CinematicHudScreen.MAIN_HUD -> MainHudOverviewTab(
                        videoTitle = videoTitle,
                        activeEngine = activeEngine,
                        isHwDecoder = isHwDecoder,
                        activeDecoderName = activeDecoderName,
                        resolutionText = resolutionText,
                        codecName = codecName,
                        currentFps = currentFps,
                        isLocked = isLocked,
                        isBackgroundAudio = isBackgroundAudio,
                        chapters = chapters,
                        onToggleLock = onToggleLock,
                        onToggleOrientation = onToggleOrientation,
                        onToggleBackgroundAudio = onToggleBackgroundAudio,
                        onCaptureScreenshot = onCaptureScreenshot,
                        onPipClick = onPipClick,
                        onCycleAspectRatio = onCycleAspectRatio,
                        onOpenEngineSheet = onOpenEngineSheet,
                        onSeekTo = onSeekTo
                    )
                    CinematicHudScreen.ADVANCED_CONTROLS -> AdvancedControlsTab(
                        currentSpeed = currentSpeed,
                        repeatMode = repeatMode,
                        abLoopActive = abLoopActive,
                        abLoopStartMs = abLoopStartMs,
                        abLoopEndMs = abLoopEndMs,
                        aspectRatioMode = aspectRatioMode,
                        onSpeedChange = onSpeedChange,
                        onRepeatCycle = onRepeatCycle,
                        onSetAbLoopPoint = onSetAbLoopPoint,
                        onClearAbLoop = onClearAbLoop,
                        onCycleAspectRatio = onCycleAspectRatio,
                        onCaptureScreenshot = onCaptureScreenshot
                    )
                    CinematicHudScreen.AUDIO_SUBTITLES -> AudioSubtitlesTab(
                        audioTracks = audioTracks,
                        subtitleTracks = subtitleTracks,
                        subtitlesDisabled = subtitlesDisabled,
                        subtitleDelayMs = subtitleDelayMs,
                        onSelectAudioTrack = onSelectAudioTrack,
                        onSelectSubtitleTrack = onSelectSubtitleTrack,
                        onDisableSubtitles = onDisableSubtitles,
                        onSubtitleDelayChange = onSubtitleDelayChange,
                        onRequestSubtitleFile = onRequestSubtitleFile,
                        onDismissSheet = onDismissRequest
                    )
                    CinematicHudScreen.SEGMENTED_SEEKBAR -> SegmentedSeekbarSettingsTab()
                    CinematicHudScreen.GESTURE_CONTROLS -> GestureControlsSettingsTab()
                    CinematicHudScreen.HUD_CUSTOMIZATION -> HudCustomizationSettingsTab()
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 01. MAIN CINEMATIC HUD TAB
// -------------------------------------------------------------
@Composable
private fun MainHudOverviewTab(
    videoTitle: String,
    activeEngine: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    resolutionText: String,
    codecName: String,
    currentFps: Float,
    isLocked: Boolean,
    isBackgroundAudio: Boolean,
    chapters: List<VideoChapterItem>,
    onToggleLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onPipClick: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onOpenEngineSheet: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Video Specs Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0x66162D50),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = videoTitle.ifBlank { "Media Stream" }, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BadgeChip(text = activeEngine, color = CinematicGlassColors.IceBlue, onClick = onOpenEngineSheet)
                    if (codecName.isNotBlank()) BadgeChip(text = codecName, color = Color(0xFF64B5F6))
                    if (resolutionText.isNotBlank()) BadgeChip(text = resolutionText, color = Color(0xFF81C784))
                    if (currentFps > 1f) BadgeChip(text = "${currentFps.roundToInt()} FPS", color = CinematicGlassColors.Cyan)
                }
                if (activeDecoderName.isNotBlank()) {
                    val prettyDecoder = if (activeDecoderName.equals("no", ignoreCase = true)) "Software (FFmpeg)" else activeDecoderName
                    Text(
                        text = "Decoder: ${if (isHwDecoder) "HW" else "SW"} ($prettyDecoder)",
                        fontSize = 12.sp,
                        color = CinematicGlassColors.TextBlueGrey
                    )
                }
            }
        }

        // Quick Action Grid
        Text("Quick Toggles", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 13.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ActionTile(icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.Lock, label = if (isLocked) "Unlock" else "Lock", isActive = isLocked, onClick = onToggleLock)
            ActionTile(icon = Icons.Rounded.ScreenRotation, label = "Rotate", onClick = onToggleOrientation)
            ActionTile(icon = Icons.Rounded.Headphones, label = "Audio Bg", isActive = isBackgroundAudio, onClick = onToggleBackgroundAudio)
            ActionTile(icon = Icons.Rounded.CameraAlt, label = "Snapshot", onClick = onCaptureScreenshot)
            ActionTile(icon = Icons.Rounded.PictureInPictureAlt, label = "PiP", onClick = onPipClick)
        }

        // Chapters List
        if (chapters.isNotEmpty()) {
            Text("Chapters (${chapters.size})", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 13.sp)
            chapters.forEach { ch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSeekTo(ch.startMs) }
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ch.title, color = Color.White, fontSize = 13.sp)
                    Text(
                        formatDurationMs(ch.startMs),
                        color = CinematicGlassColors.IceBlue,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 02. ADVANCED CONTROLS TAB
// -------------------------------------------------------------
@Composable
private fun AdvancedControlsTab(
    currentSpeed: Float,
    repeatMode: String,
    abLoopActive: Boolean,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    aspectRatioMode: String,
    onSpeedChange: (Float) -> Unit,
    onRepeatCycle: () -> Unit,
    onSetAbLoopPoint: (Boolean) -> Unit,
    onClearAbLoop: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCaptureScreenshot: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Playback Speed Slider & Presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Playback Speed", fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("${String.format(Locale.ROOT, "%.2f", currentSpeed)}x", color = CinematicGlassColors.Cyan, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = currentSpeed,
                onValueChange = onSpeedChange,
                valueRange = 0.25f..3.0f,
                steps = 10,
                colors = SliderDefaults.colors(
                    thumbColor = CinematicGlassColors.Cyan,
                    activeTrackColor = CinematicGlassColors.Cyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                    FilterChip(
                        selected = currentSpeed == spd,
                        onClick = { onSpeedChange(spd) },
                        label = { Text("${spd}x", fontSize = 11.sp) }
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Repeat & A-B Loop
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Repeat & A-B Looping", fontWeight = FontWeight.SemiBold, color = Color.White)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onRepeatCycle,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                ) {
                    Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (repeatMode == "OFF") "Repeat Off" else if (repeatMode == "ONE") "Repeat One" else "Repeat All", color = Color.White)
                }
                OutlinedButton(
                    onClick = { onSetAbLoopPoint(true) },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, if (abLoopStartMs >= 0) CinematicGlassColors.Cyan else Color.White.copy(alpha = 0.3f))
                ) {
                    Text(if (abLoopStartMs >= 0) "A: ${formatDurationMs(abLoopStartMs)}" else "Set A Point", color = Color.White)
                }
                OutlinedButton(
                    onClick = { onSetAbLoopPoint(false) },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, if (abLoopEndMs >= 0) CinematicGlassColors.Cyan else Color.White.copy(alpha = 0.3f))
                ) {
                    Text(if (abLoopEndMs >= 0) "B: ${formatDurationMs(abLoopEndMs)}" else "Set B Point", color = Color.White)
                }
            }
            if (abLoopActive) {
                Text(
                    text = "A-B Loop Active (${formatDurationMs(abLoopStartMs)} ⥄ ${formatDurationMs(abLoopEndMs)})",
                    color = CinematicGlassColors.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = onClearAbLoop) {
                    Text("Clear Loop", color = Color(0xFFFFB74D))
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Aspect Ratio
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Aspect Ratio Mode: $aspectRatioMode", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onCycleAspectRatio) {
                Text("Cycle Mode", color = CinematicGlassColors.IceBlue)
            }
        }
    }
}

// -------------------------------------------------------------
// 03. AUDIO & SUBTITLES TAB
// -------------------------------------------------------------
@Composable
private fun AudioSubtitlesTab(
    audioTracks: List<PlayerTrackOption>,
    subtitleTracks: List<PlayerTrackOption>,
    subtitlesDisabled: Boolean,
    subtitleDelayMs: Int,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSubtitleDelayChange: (Int) -> Unit,
    onRequestSubtitleFile: () -> Unit,
    onDismissSheet: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Audio Tracks
        Text("Audio Tracks (${audioTracks.size})", fontWeight = FontWeight.SemiBold, color = Color.White)
        if (audioTracks.isEmpty()) {
            Text("Single Default Audio Track", color = CinematicGlassColors.TextBlueGrey, fontSize = 13.sp)
        } else {
            audioTracks.forEach { track ->
                TrackSelectRow(
                    title = track.label.ifBlank { "Track ${track.trackIndex}" },
                    isSelected = track.selected,
                    onClick = { onSelectAudioTrack(track.groupIndex, track.trackIndex) }
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Subtitles Tracks
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Subtitles (${subtitleTracks.size})", fontWeight = FontWeight.SemiBold, color = Color.White)
            FilterChip(
                selected = subtitlesDisabled,
                onClick = onDisableSubtitles,
                label = { Text("Disable Subs", fontSize = 11.sp) }
            )
        }
        if (subtitleTracks.isEmpty()) {
            Text("No Embedded Subtitle Tracks", color = CinematicGlassColors.TextBlueGrey, fontSize = 13.sp)
        } else {
            subtitleTracks.forEach { track ->
                TrackSelectRow(
                    title = track.label.ifBlank { "Sub ${track.trackIndex}" },
                    isSelected = !subtitlesDisabled && track.selected,
                    onClick = { onSelectSubtitleTrack(track.groupIndex, track.trackIndex) }
                )
            }
        }

        OutlinedButton(
            onClick = {
                onDismissSheet()
                onRequestSubtitleFile()
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ Add External Subtitle", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Subtitle Timer Sync
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtitle Timer Sync", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 14.sp)
                val syncLabel = when {
                    subtitleDelayMs > 0 -> "+${subtitleDelayMs} ms"
                    subtitleDelayMs < 0 -> "${subtitleDelayMs} ms"
                    else -> "0 ms"
                }
                Text(
                    syncLabel,
                    fontWeight = FontWeight.Bold,
                    color = if (subtitleDelayMs == 0) CinematicGlassColors.TextBlueGrey else CinematicGlassColors.Cyan,
                    fontSize = 13.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "-1s" to -1000,
                    "-250ms" to -250,
                    "Reset" to 0,
                    "+250ms" to 250,
                    "+1s" to 1000
                ).forEach { (label, deltaMs) ->
                    Surface(
                        onClick = {
                            if (deltaMs == 0) onSubtitleDelayChange(0)
                            else onSubtitleDelayChange(subtitleDelayMs + deltaMs)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("-100ms" to -100, "+100ms" to 100).forEach { (label, deltaMs) ->
                    Surface(
                        onClick = { onSubtitleDelayChange(subtitleDelayMs + deltaMs) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = CinematicGlassColors.TextBlueGrey,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// -------------------------------------------------------------
// 04. SEGMENTED SEEKBAR TAB
// -------------------------------------------------------------
@Composable
private fun SegmentedSeekbarSettingsTab() {
    val segCount by AppSettings.segmentedSeekbarCount.collectAsState()
    val segGap by AppSettings.segmentedSeekbarGap.collectAsState()
    val segRadius by AppSettings.segmentedSeekbarRadius.collectAsState()
    val segThickness by AppSettings.segmentedSeekbarThickness.collectAsState()
    val accentToken by AppSettings.hudAccentColor.collectAsState()
    val showChapters by AppSettings.showChaptersOnSeekbar.collectAsState()
    val showBuffered by AppSettings.showBufferedRangeOnSeekbar.collectAsState()

    val accentColor = CinematicGlassColors.accentColorForToken(accentToken)
    val dummyProgress = remember {
        PlayerProgressState(initialPositionMs = 45_000L, initialDurationMs = 120_000L, initialBufferedMs = 80_000L)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Seekbar Appearance & Live Preview", fontWeight = FontWeight.SemiBold, color = Color.White)

        // Cinema-grade live preview stage for the segmented seekbar
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF070C14),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0B1322), Color(0xFF0A1220), Color(0xFF050910))
                        )
                    )
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(320f, 180f),
                            radius = 440f
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Text(
                                    text = "LIVE PREVIEW",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "$segCount blocks • ${segGap.roundToInt()}dp gap",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    GlassProgressBar(
                        progressState = dummyProgress,
                        onSeekCommitted = { dummyProgress.update(it, 120_000L, 80_000L) },
                        segmentCount = segCount,
                        segmentGap = segGap.dp,
                        cornerRadius = segRadius.dp,
                        barHeight = segThickness.dp,
                        playedColorBottom = accentColor,
                        cursorGlowColor = accentColor
                    )
                    val curSec = (dummyProgress.positionMs / 1000L).toInt().coerceAtLeast(0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", curSec / 60, curSec % 60),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Drag to test blocks",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.56f)
                        )
                        Text(
                            text = "02:00",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        // Segment Count Slider
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Segment Count", color = Color.White, fontSize = 13.sp)
                Text("$segCount blocks", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = segCount.toFloat(),
                onValueChange = { AppSettings.setSegmentedSeekbarCount(it.roundToInt()) },
                valueRange = 8f..36f,
                steps = 13,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        // Segment Spacing Gap
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Segment Spacing", color = Color.White, fontSize = 13.sp)
                Text("${segGap.roundToInt()} dp", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = segGap,
                onValueChange = { AppSettings.setSegmentedSeekbarGap(it) },
                valueRange = 1f..12f,
                steps = 10,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        // Corner Radius
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Segment Corner Radius", color = Color.White, fontSize = 13.sp)
                Text("${segRadius.roundToInt()} dp", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = segRadius,
                onValueChange = { AppSettings.setSegmentedSeekbarRadius(it) },
                valueRange = 1f..10f,
                steps = 8,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        // Seekbar Thickness / Height
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Seekbar Thickness", color = Color.White, fontSize = 13.sp)
                Text("${segThickness.roundToInt()} dp", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = segThickness,
                onValueChange = { AppSettings.setSegmentedSeekbarThickness(it) },
                valueRange = 4f..18f,
                steps = 13,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Toggle Chapter Markers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Show Chapter Markers on Seekbar", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showChapters,
                onCheckedChange = { AppSettings.setShowChaptersOnSeekbar(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Toggle Buffered Range
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Show Buffered Progress on Seekbar", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showBuffered,
                onCheckedChange = { AppSettings.setShowBufferedRangeOnSeekbar(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
    }
}

// -------------------------------------------------------------
// 05. GESTURE CONTROLS TAB
// -------------------------------------------------------------
@Composable
private fun GestureControlsSettingsTab() {
    val doubleTapSec by AppSettings.doubleTapSeconds.collectAsState()
    val singleTapPause by AppSettings.useSingleTapToPause.collectAsState()
    val pinchZoom by AppSettings.pinchZoomEnabled.collectAsState()
    val rememberPinchZoom by AppSettings.rememberPinchZoom.collectAsState()
    val showSeekRipple by AppSettings.showSeekRipple.collectAsState()
    val swipeSens by AppSettings.horizontalSwipeSensitivity.collectAsState()
    val volGesture by AppSettings.volumeGesture.collectAsState()
    val brightGesture by AppSettings.brightnessGesture.collectAsState()
    val longPress2x by AppSettings.longPress2x.collectAsState()
    val accentToken by AppSettings.hudAccentColor.collectAsState()
    val accentColor = CinematicGlassColors.accentColorForToken(accentToken)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Gesture Customization", fontWeight = FontWeight.SemiBold, color = Color.White)

        // Double-Tap Seek Interval
        Column {
            Text("Double-Tap Seek Seconds: ${doubleTapSec}s", color = Color.White, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(5, 10, 15, 20, 30).forEach { sec ->
                    FilterChip(
                        selected = doubleTapSec == sec,
                        onClick = { AppSettings.setSeekIntervalSeconds(sec) },
                        label = { Text("${sec}s", fontSize = 11.sp) }
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Single Tap Action
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Single Tap to Play/Pause", color = Color.White, fontSize = 13.sp)
                Text("Default is Show/Hide HUD", color = CinematicGlassColors.TextBlueGrey, fontSize = 11.sp)
            }
            Switch(
                checked = singleTapPause,
                onCheckedChange = { AppSettings.setUseSingleTapToPause(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Pinch to Zoom
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pinch-to-Zoom Gesture", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = pinchZoom,
                onCheckedChange = { AppSettings.setPinchZoomEnabled(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Remember Pinch-to-Zoom across videos
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Remember Pinch-to-Zoom Level", color = Color.White, fontSize = 13.sp)
                Text("Keep zoom scale across new videos", color = CinematicGlassColors.TextBlueGrey, fontSize = 11.sp)
            }
            Switch(
                checked = rememberPinchZoom,
                onCheckedChange = { AppSettings.setRememberPinchZoom(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Double-Tap Seek Ripples
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Double-Tap Seek Ripples", color = Color.White, fontSize = 13.sp)
                Text("Off hides ripples and shows 10+ / 20+ skip time", color = CinematicGlassColors.TextBlueGrey, fontSize = 11.sp)
            }
            Switch(
                checked = showSeekRipple,
                onCheckedChange = { AppSettings.setShowSeekRipple(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Volume Swipe
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Vertical Swipe Volume Gesture", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = volGesture,
                onCheckedChange = { AppSettings.setVolumeGesture(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Brightness Swipe
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Vertical Swipe Brightness Gesture", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = brightGesture,
                onCheckedChange = { AppSettings.setBrightnessGesture(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Long Press 2x Speed
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Long-Press Hold 2x Speed Gesture", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = longPress2x,
                onCheckedChange = { AppSettings.setLongPress2x(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        // Swipe Sensitivity Slider
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Horizontal Seek Sensitivity", color = Color.White, fontSize = 13.sp)
                Text("${String.format(Locale.ROOT, "%.1f", swipeSens)}x", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = swipeSens,
                onValueChange = { AppSettings.setHorizontalSwipeSensitivity(it) },
                valueRange = 0.5f..2.0f,
                steps = 5,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }
    }
}

// -------------------------------------------------------------
// 06. HUD CUSTOMIZATION TAB
// -------------------------------------------------------------
@Composable
private fun HudCustomizationSettingsTab() {
    val autoHideMs by AppSettings.hudAutoHideMs.collectAsState()
    val frostOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val hudTheme by AppSettings.playerControlsTheme.collectAsState()
    val accentToken by AppSettings.hudAccentColor.collectAsState()
    val showTelemetry by AppSettings.showHudTelemetry.collectAsState()
    val portraitCtrlPos by AppSettings.portraitControlsPosition.collectAsState()

    // Button visibilities
    val showRotation by AppSettings.showScreenRotationOverlay.collectAsState()
    val showAspect by AppSettings.showAspectRatioOverlay.collectAsState()
    val showSpeed by AppSettings.showPlaybackSpeedOverlay.collectAsState()
    val showPip by AppSettings.showPipOverlay.collectAsState()
    val showScreenshot by AppSettings.showScreenshotOverlay.collectAsState()
    val showLoop by AppSettings.showLoopOverlay.collectAsState()

    val accentColor = CinematicGlassColors.accentColorForToken(accentToken)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Glass HUD Styling & Behavior", fontWeight = FontWeight.SemiBold, color = Color.White)

        // Theme Preset
        Column {
            Text("HUD Style Preset: $hudTheme", color = Color.White, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("GLASS" to "Cinematic Glass", "GLOSSY" to "Glossy Tint", "CLASSIC" to "Classic Opaque", "DOCK" to "Unified Dock").forEach { (thm, lbl) ->
                    FilterChip(
                        selected = hudTheme == thm,
                        onClick = { AppSettings.setPlayerControlsTheme(thm) },
                        label = { Text(lbl, fontSize = 11.sp) }
                    )
                }
            }
        }

        // Accent Color Selection
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Glass HUD Accent Color: $accentToken", color = Color.White, fontSize = 13.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ICE_BLUE" to "Ice Blue",
                    "CYAN" to "Cyan",
                    "EMERALD" to "Emerald",
                    "AMBER" to "Amber",
                    "VIOLET" to "Violet"
                ).forEach { (token, label) ->
                    val color = CinematicGlassColors.accentColorForToken(token)
                    FilterChip(
                        selected = accentToken == token,
                        onClick = { AppSettings.setHudAccentColor(token) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    )
                }
            }
        }

        // Auto-Hide Timeout
        Column {
            Text("Auto-Hide Timeout: ${autoHideMs / 1000} seconds", color = Color.White, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(2000, 3000, 4000, 6000, 10000).forEach { ms ->
                    FilterChip(
                        selected = autoHideMs == ms,
                        onClick = { AppSettings.setHudAutoHideMs(ms) },
                        label = { Text("${ms / 1000}s", fontSize = 11.sp) }
                    )
                }
            }
        }

        // Glass Frost Opacity Slider
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Glass Frost Opacity", color = Color.White, fontSize = 13.sp)
                Text("${(frostOpacity * 100).toInt()}%", color = accentColor, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = frostOpacity,
                onValueChange = { AppSettings.setGlassFrostOpacity(it) },
                valueRange = 0.35f..0.98f,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        // Show FPS telemetry
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Show Real-time Playback FPS", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showTelemetry,
                onCheckedChange = { AppSettings.setShowHudTelemetry(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Button Visibility Section
        Text("Floating Button Visibility", fontWeight = FontWeight.SemiBold, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Screen Rotation Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showRotation,
                onCheckedChange = { AppSettings.setShowScreenRotationOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Aspect Ratio Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showAspect,
                onCheckedChange = { AppSettings.setShowAspectRatioOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Playback Speed Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showSpeed,
                onCheckedChange = { AppSettings.setShowPlaybackSpeedOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Picture-in-Picture Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showPip,
                onCheckedChange = { AppSettings.setShowPipOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Screenshot Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showScreenshot,
                onCheckedChange = { AppSettings.setShowScreenshotOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Repeat / Loop Button", color = Color.White, fontSize = 13.sp)
            Switch(
                checked = showLoop,
                onCheckedChange = { AppSettings.setShowLoopOverlay(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = accentColor)
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // Reset HUD to Defaults
        OutlinedButton(
            onClick = { AppSettings.resetHudLayoutToDefault() },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, Color(0xFFFF7043))
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFFFF7043), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset HUD to Defaults", color = Color(0xFFFF7043))
        }
    }
}

@Composable
private fun BadgeChip(text: String, color: Color, onClick: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, isActive: Boolean = false, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) CinematicGlassColors.Cyan.copy(alpha = 0.25f) else Color(0x331E3A66),
            border = BorderStroke(1.dp, if (isActive) CinematicGlassColors.Cyan else Color.White.copy(alpha = 0.2f)),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = if (isActive) CinematicGlassColors.Cyan else Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f))
    }
}

@Composable
private fun TrackSelectRow(title: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) CinematicGlassColors.Cyan.copy(alpha = 0.15f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = if (isSelected) CinematicGlassColors.Cyan else Color.White, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
        if (isSelected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = CinematicGlassColors.Cyan, modifier = Modifier.size(18.dp))
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    val h = sec / 3600L
    val m = (sec % 3600L) / 60L
    val s = sec % 60L
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%02d:%02d", m, s)
}
