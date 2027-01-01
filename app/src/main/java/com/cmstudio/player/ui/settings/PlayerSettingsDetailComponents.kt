package com.cmstudio.player.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.cmstudio.player.ui.player.SubtitleFontDirectorySync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.ChannelMixMath
import com.cmstudio.player.ui.player.EqualizerPresetsCatalog
import com.cmstudio.player.ui.player.MpvxSeekbarCanvas
import com.cmstudio.player.ui.player.PlayerControlCatalog
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.theme.extendedColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Cinema-grade interactive seekbar preview stage with live scrubbing, animated playback simulation,
 * and a compact 2-column visual picker rendering all styles via the shared [MpvxSeekbarCanvas].
 */
@Composable
fun SeekbarStyleLivePreviewCard() {
    val activeStyle by AppSettings.seekbarStyle.collectAsState()
    val accent = MaterialTheme.colorScheme.primary
    val previewDurationMs = 250_000L // 04:10 sample clip
    var previewPlaying by remember { mutableStateOf(true) }
    var previewProgress by remember { mutableFloatStateOf(0.36f) }
    var isScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(previewPlaying, isScrubbing) {
        while (previewPlaying && !isScrubbing) {
            delay(65L)
            previewProgress = if (previewProgress >= 0.96f) 0.08f else (previewProgress + 0.0045f)
        }
    }

    val wavePhase by rememberInfiniteTransition(label = "settingsSeekPreview").animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "settingsWavePhase"
    )
    val sampleChapters = remember {
        listOf(
            VideoChapterItem("Intro", 38_000L, 112_000L),
            VideoChapterItem("Action", 112_000L, 190_000L),
            VideoChapterItem("Finale", 190_000L, 250_000L)
        )
    }
    val activeLabel = remember(activeStyle) {
        PlayerControlCatalog.SEEKBAR_STYLES.firstOrNull { it.first.equals(activeStyle, ignoreCase = true) }?.second
            ?: activeStyle
    }
    val bufferedFraction = (previewProgress + 0.24f).coerceIn(previewProgress, 0.98f)
    val curTimeText = remember(previewProgress) {
        val totalSec = ((previewProgress * previewDurationMs) / 1000L).toInt().coerceAtLeast(0)
        String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
    }

    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Seekbar Style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Drag the timeline to test scrub feel, or tap a style card below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Hero Mini Cinema Player Live Preview Stage
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF070C14),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0B1322),
                                Color(0xFF0D1729),
                                Color(0xFF060A11)
                            )
                        )
                    )
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(420f, 310f),
                            radius = 520f
                        )
                    )
            ) {
                // Top cinema preview badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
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
                                    .background(if (isScrubbing) Color(0xFFFACC15) else if (previewPlaying) accent else Color.White.copy(alpha = 0.5f))
                            )
                            Text(
                                text = if (isScrubbing) "SCRUBBING" else if (previewPlaying) "LIVE PREVIEW" else "PAUSED",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.92f),
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.42f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Text(
                            text = "1080p • HDR • A–B Loop",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Center Play/Pause toggle to pause or animate live preview
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 14.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { previewPlaying = !previewPlaying }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (previewPlaying) "Pause preview" else "Play preview",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Bottom frosted dock containing interactive seekbar + live timestamps
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isScrubbing) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val bubbleW = 54.dp
                            val targetPad = ((maxWidth - bubbleW) * previewProgress).coerceIn(0.dp, (maxWidth - bubbleW).coerceAtLeast(0.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent,
                                modifier = Modifier.padding(start = targetPad)
                            ) {
                                Text(
                                    text = curTimeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF04101C),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (size.width > 0) {
                                        previewProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        isScrubbing = true
                                        if (size.width > 0) {
                                            previewProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        }
                                    },
                                    onDragEnd = { isScrubbing = false },
                                    onDragCancel = { isScrubbing = false },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        if (size.width > 0) {
                                            previewProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        MpvxSeekbarCanvas(
                            seekbarStyle = activeStyle,
                            progressFraction = previewProgress,
                            bufferedFraction = bufferedFraction,
                            durationMs = previewDurationMs,
                            accentColor = accent,
                            wavePhase = wavePhase,
                            chapters = sampleChapters,
                            abLoopStartMs = 45_000L,
                            abLoopEndMs = 110_000L,
                            abLoopActive = true,
                            isScrubbing = isScrubbing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = curTimeText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "3 Chapters • Drag to scrub",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.56f)
                        )
                        Text(
                            text = "04:10",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact 2-column visual style picker grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerControlCatalog.SEEKBAR_STYLES.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (id, label) ->
                        val selected = activeStyle.equals(id, ignoreCase = true)
                        val borderColor by animateColorAsState(
                            targetValue = if (selected) accent else Color.White.copy(alpha = 0.12f),
                            animationSpec = tween(180),
                            label = "seekCardBorder"
                        )
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) Color(0xFF102033) else Color(0xFF0C121B),
                            animationSpec = tween(180),
                            label = "seekCardBg"
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bgColor,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { AppSettings.setSeekbarStyle(id) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent else Color.White.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                MpvxSeekbarCanvas(
                                    seekbarStyle = id,
                                    progressFraction = if (selected) previewProgress else 0.56f,
                                    bufferedFraction = if (selected) bufferedFraction else 0.78f,
                                    durationMs = previewDurationMs,
                                    accentColor = accent,
                                    wavePhase = wavePhase,
                                    chapters = sampleChapters,
                                    abLoopStartMs = -1L,
                                    abLoopEndMs = -1L,
                                    abLoopActive = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(18.dp)
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerHudAppearanceCard() {
    val hudTheme by AppSettings.playerControlsTheme.collectAsState()
    val hideBtnBg by AppSettings.hidePlayerButtonsBg.collectAsState()
    val forceDarkBg by AppSettings.forceDarkPlayerButtonsBg.collectAsState()
    val showSeekOuter by AppSettings.showSeekbarOuterContainer.collectAsState()
    val portraitPos by AppSettings.portraitControlsPosition.collectAsState()
    val clockFmt by AppSettings.playerClockFormat.collectAsState()
    val autoHideMs by AppSettings.hudAutoHideMs.collectAsState()
    val ctrlSize by AppSettings.playerControlSize.collectAsState()
    val customSkipSec by AppSettings.customSkipDurationSec.collectAsState()
    val showStatusBar by AppSettings.showSystemStatusBar.collectAsState()
    val showNavBar by AppSettings.showSystemNavBar.collectAsState()
    val safeArea by AppSettings.safeAreaWindow.collectAsState()
    val showLoading by AppSettings.showLoadingCircle.collectAsState()
    val telemetry by AppSettings.showHudTelemetry.collectAsState()

    SettingsCard {
        Text("HUD Visual Style", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("CLASSIC" to "Classic", "GLASS" to "Glass", "GLOSSY" to "Glossy", "DOCK" to "Unified Dock").forEach { (id, label) ->
                FilterChip(selected = hudTheme == id, onClick = { AppSettings.setPlayerControlsTheme(id) }, label = { Text(label) })
            }
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)

        Text("Button Size", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("COMPACT" to "Compact", "NORMAL" to "Balanced", "LARGE" to "Large").forEach { (id, label) ->
                FilterChip(selected = ctrlSize == id, onClick = { AppSettings.setPlayerControlSize(id) }, label = { Text(label) })
            }
        }

        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        SettingsSwitchRow("Hide Button Backgrounds", "Transparent floating icons cleanly over video", hideBtnBg) {
            AppSettings.setHidePlayerButtonsBg(it)
        }
        SettingsSwitchRow("Force Dark Button Capsules", "High-contrast dark pill fill regardless of light theme", forceDarkBg) {
            AppSettings.setForceDarkPlayerButtonsBg(it)
        }
        SettingsSwitchRow("Seekbar Outer Capsule", "Draw frosted pill container around seekbar & timestamps", showSeekOuter) {
            AppSettings.setShowSeekbarOuterContainer(it)
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)

        Text("Portrait Controls Placement", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("CENTER" to "Center Screen", "BELOW_SEEKBAR" to "Below Seekbar").forEach { (id, label) ->
                FilterChip(selected = portraitPos == id, onClick = { AppSettings.setPortraitControlsPosition(id) }, label = { Text(label) })
            }
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)

        Text("HUD Clock Format", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("SYSTEM" to "System", "12H" to "12-Hour", "24H" to "24-Hour").forEach { (id, label) ->
                FilterChip(selected = clockFmt == id, onClick = { AppSettings.setPlayerClockFormat(id) }, label = { Text(label) })
            }
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("HUD Auto-Hide Timeout", fontWeight = FontWeight.SemiBold)
            Text(String.format(Locale.US, "%.1fs", autoHideMs / 1000f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = autoHideMs.toFloat().coerceIn(1500f, 15000f),
            onValueChange = { AppSettings.setHudAutoHideMs(((it / 500f).roundToInt() * 500).coerceIn(1500, 15000)) },
            valueRange = 1500f..15000f
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Custom Skip Step (Intro/ED)", fontWeight = FontWeight.SemiBold)
            Text("+${customSkipSec}s", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = customSkipSec.toFloat().coerceIn(5f, 300f),
            onValueChange = { AppSettings.setCustomSkipDurationSec(((it / 5f).roundToInt() * 5).coerceIn(5, 300)) },
            valueRange = 5f..300f
        )

        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        SettingsSwitchRow("Runtime Telemetry Strip", "Show codec, resolution, HDR, FPS & dropped frames", telemetry) {
            AppSettings.setShowHudTelemetry(it)
        }
        SettingsSwitchRow("Show System Status Bar", "Keep top time/battery bar visible in player", showStatusBar) {
            AppSettings.setShowSystemStatusBar(it)
        }
        SettingsSwitchRow("Show Navigation Bar", "Keep bottom Android navigation bar visible in player", showNavBar) {
            AppSettings.setShowSystemNavBar(it)
        }
        SettingsSwitchRow("Extra Safe-Area Margins", "Inset HUD controls inside notched & curved edges", safeArea) {
            AppSettings.setSafeAreaWindow(it)
        }
        SettingsSwitchRow("Show Buffering Indicator", "Display spinner overlay when network buffering", showLoading) {
            AppSettings.setShowLoadingCircle(it)
        }
    }
}

/**
 * Visual Landscape & Portrait Control Layout summary cards for MPVX Player.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerControlsVisualSummaryCard(
    activeSlot: String,
    onSelectSlotToEdit: (String) -> Unit
) {
    val topRightCsv by AppSettings.topRightHudControls.collectAsState()
    val bottomLeftCsv by AppSettings.bottomLeftHudControls.collectAsState()
    val bottomRightCsv by AppSettings.bottomRightHudControls.collectAsState()
    val portraitCsv by AppSettings.portraitBottomHudControls.collectAsState()
    val activeSeekbarStyle by AppSettings.seekbarStyle.collectAsState()

    val previewChapters = remember {
        listOf(
            VideoChapterItem("Part A", 0L, 22_000L),
            VideoChapterItem("Part B", 22_000L, 48_000L),
            VideoChapterItem("Part C", 48_000L, 76_000L),
            VideoChapterItem("Part D", 76_000L, 100_000L)
        )
    }

    val landscapeSlots = listOf(
        Triple(PlayerControlCatalog.SLOT_TOP_RIGHT, "Top Right Controls", topRightCsv),
        Triple(PlayerControlCatalog.SLOT_BOTTOM_RIGHT, "Bottom Right Controls", bottomRightCsv),
        Triple(PlayerControlCatalog.SLOT_BOTTOM_LEFT, "Bottom Left Controls", bottomLeftCsv)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsSectionLabel("Landscape Controls")
        SettingsCard {
            landscapeSlots.forEachIndexed { index, (slotId, title, csv) ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder.copy(alpha = 0.65f))
                }
                val isSelected = activeSlot == slotId
                val tokens = PlayerControlCatalog.parseSlotCsv(csv)
                PlayerControlSlotIconSection(
                    title = title,
                    slotId = slotId,
                    tokens = tokens,
                    isSelected = isSelected,
                    showLeadingCastTile = slotId == PlayerControlCatalog.SLOT_TOP_RIGHT,
                    showTrimClipTileAfterScreenshot = slotId == PlayerControlCatalog.SLOT_BOTTOM_RIGHT,
                    onClick = { onSelectSlotToEdit(slotId) }
                )
            }
        }

        SettingsSectionLabel("Portrait Controls")
        SettingsCard {
            val pSelected = activeSlot == PlayerControlCatalog.SLOT_PORTRAIT_BOTTOM
            val pTokens = PlayerControlCatalog.parseSlotCsv(portraitCsv)
            PlayerControlSlotIconSection(
                title = "Portrait Bottom Controls",
                slotId = PlayerControlCatalog.SLOT_PORTRAIT_BOTTOM,
                tokens = pTokens,
                isSelected = pSelected,
                showLeadingCastTile = true,
                showTrimClipTileAfterScreenshot = true,
                onClick = { onSelectSlotToEdit(PlayerControlCatalog.SLOT_PORTRAIT_BOTTOM) }
            )
        }

        SettingsCard {
        Text("Player Layout Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "Matches the active translucent Glass player screen — tap any zone to customize",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A0F1A),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mini Top Bar (Back + Title + Spec Badges on Left | Chapter + Decoder + Actions on Right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0x6E181E2E),
                                border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color(0x6E181E2E),
                                border = BorderStroke(0.7.dp, Color(0x38FFFFFF))
                            ) {
                                Text(
                                    text = "Now Playing...",
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.padding(start = 27.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("1080P", "OPUS", "HEVC", "MKV").forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xA6131826),
                                    border = BorderStroke(0.6.dp, Color(0x33FFFFFF))
                                ) {
                                    Text(
                                        text = tag,
                                        color = Color.White,
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    val topSelected = activeSlot == PlayerControlCatalog.SLOT_TOP_RIGHT
                    Surface(
                        shape = CircleShape,
                        color = if (topSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent,
                        border = if (topSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectSlotToEdit(PlayerControlCatalog.SLOT_TOP_RIGHT) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            listOf(
                                Icons.Rounded.Cast,
                                Icons.Rounded.MusicNote,
                                Icons.Rounded.Subtitles,
                                Icons.Rounded.MoreVert
                            ).forEachIndexed { idx, ic ->
                                if (idx == 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0x6E181E2E),
                                        border = BorderStroke(0.7.dp, Color(0x38FFFFFF))
                                    ) {
                                        Text(
                                            text = "HW+",
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x6E181E2E),
                                    border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(ic, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Mini Center Transport (|<  Pause  >|)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x6E181E2E),
                        border = BorderStroke(0.8.dp, Color(0x3DFFFFFF)),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = Color(0x781B2233),
                        border = BorderStroke(1.dp, Color(0x47FFFFFF)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = Color(0x6E181E2E),
                        border = BorderStroke(0.8.dp, Color(0x3DFFFFFF)),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }

                // Mini Bottom Left & Bottom Right translucent circle clusters
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val blSelected = activeSlot == PlayerControlCatalog.SLOT_BOTTOM_LEFT
                    val blCount = PlayerControlCatalog.parseSlotCsv(bottomLeftCsv).size
                    Surface(
                        shape = CircleShape,
                        color = if (blSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent,
                        border = if (blSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectSlotToEdit(PlayerControlCatalog.SLOT_BOTTOM_LEFT) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(Icons.Rounded.Headphones, Icons.Rounded.Lock, Icons.Rounded.Speed).forEach { ic ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x6E181E2E),
                                    border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(ic, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                            Text(
                                text = "L($blCount)",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 3.dp)
                            )
                        }
                    }

                    val brSelected = activeSlot == PlayerControlCatalog.SLOT_BOTTOM_RIGHT
                    val brCount = PlayerControlCatalog.parseSlotCsv(bottomRightCsv).size
                    Surface(
                        shape = CircleShape,
                        color = if (brSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent,
                        border = if (brSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectSlotToEdit(PlayerControlCatalog.SLOT_BOTTOM_RIGHT) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "R($brCount)",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 3.dp)
                            )
                            listOf(Icons.Rounded.CameraAlt, Icons.Rounded.ZoomIn, Icons.Rounded.AspectRatio).forEach { ic ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x6E181E2E),
                                    border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(ic, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Synchronized Chapter-Split Glass Seekbar Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("15:29", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    MpvxSeekbarCanvas(
                        seekbarStyle = activeSeekbarStyle,
                        progressFraction = 0.64f,
                        bufferedFraction = 0.85f,
                        durationMs = 100_000L,
                        accentColor = Color.White,
                        wavePhase = 0f,
                        chapters = previewChapters,
                        modifier = Modifier
                            .weight(1f)
                            .height(18.dp)
                    )
                    Text("23:49", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
        }
    }
}

private fun playerControlIconFor(token: String): ImageVector = when (PlayerControlCatalog.canonicalToken(token)) {
    "DECODER" -> Icons.Rounded.DeveloperBoard
    "AUDIO_TRACK" -> Icons.Rounded.MusicNote
    "SUBTITLES" -> Icons.Rounded.Subtitles
    "BOOKMARKS_CHAPTERS", "CURRENT_CHAPTER" -> Icons.Rounded.Bookmarks
    "VIDEO_QUALITY" -> Icons.Rounded.HighQuality
    "EQUALIZER" -> Icons.Rounded.GraphicEq
    "TIME_NETWORK" -> Icons.Rounded.Schedule
    "AMBIENT_MODE" -> Icons.Rounded.AutoAwesome
    "BACKGROUND_PLAYBACK" -> Icons.Rounded.Headphones
    "MORE_OPTIONS" -> Icons.Rounded.MoreVert
    "LOCK_CONTROLS" -> Icons.Rounded.Lock
    "SCREEN_ROTATION" -> Icons.Rounded.ScreenRotation
    "PLAYBACK_SPEED" -> Icons.Rounded.Speed
    "REPEAT_MODE" -> Icons.Rounded.Repeat
    "SHUFFLE" -> Icons.Rounded.Shuffle
    "CUSTOM_SKIP" -> Icons.Rounded.FastForward
    "SLEEP_TIMER" -> Icons.Rounded.Bedtime
    "MIRROR" -> Icons.Rounded.Flip
    "VERTICAL_FLIP" -> Icons.Rounded.FlipCameraAndroid
    "FRAME_NAVIGATION" -> Icons.Rounded.Screenshot
    "ASPECT_RATIO" -> Icons.Rounded.AspectRatio
    "VIDEO_ZOOM" -> Icons.Rounded.ZoomIn
    "PICTURE_IN_PICTURE" -> Icons.Rounded.PictureInPictureAlt
    "CAST" -> Icons.Rounded.Cast
    "CLIP_TRIM" -> Icons.Rounded.ContentCut
    else -> Icons.Rounded.SpaceBar
}

@Composable
private fun AbLoopVennIcon(tint: Color) {
    Box(
        modifier = Modifier.size(width = 30.dp, height = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(18.dp)
                .border(1.2.dp, tint, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "A",
                color = tint,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 8.sp,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(18.dp)
                .border(1.2.dp, tint, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "B",
                color = tint,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 8.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun PlayerControlIconTile(
    token: String,
    tileColor: Color,
    iconTint: Color,
    borderColor: Color? = null,
    contentDescription: String? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tileColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = Modifier.size(50.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (PlayerControlCatalog.canonicalToken(token) == "AB_LOOP") {
                AbLoopVennIcon(tint = iconTint)
            } else {
                Icon(
                    imageVector = playerControlIconFor(token),
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerControlChapterPillTile(
    tileColor: Color,
    iconTint: Color,
    borderColor: Color? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tileColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = Modifier.height(50.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bookmarks,
                contentDescription = "Current Chapter",
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = "1:06 • Chapter 1",
                style = MaterialTheme.typography.bodyMedium,
                color = iconTint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerControlSlotIconSection(
    title: String,
    slotId: String,
    tokens: List<String>,
    isSelected: Boolean,
    showLeadingCastTile: Boolean,
    showTrimClipTileAfterScreenshot: Boolean,
    onClick: () -> Unit
) {
    val tileColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    }
    val iconTint = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.90f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    }
    val tileBorder = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.50f) else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit $title",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = if (slotId == PlayerControlCatalog.SLOT_TOP_RIGHT) 3 else 4,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (showLeadingCastTile) {
                PlayerControlIconTile(
                    token = "CAST",
                    tileColor = tileColor,
                    iconTint = iconTint,
                    borderColor = tileBorder,
                    contentDescription = "Cast"
                )
            }
            var trimInserted = false
            tokens.forEach { tok ->
                val spec = PlayerControlCatalog.ALL_CONTROLS.find { it.id == tok }
                if (slotId == PlayerControlCatalog.SLOT_TOP_RIGHT && tok == "CURRENT_CHAPTER") {
                    PlayerControlChapterPillTile(
                        tileColor = tileColor,
                        iconTint = iconTint,
                        borderColor = tileBorder
                    )
                } else {
                    PlayerControlIconTile(
                        token = tok,
                        tileColor = tileColor,
                        iconTint = iconTint,
                        borderColor = tileBorder,
                        contentDescription = spec?.label ?: tok
                    )
                }
                if (showTrimClipTileAfterScreenshot && !trimInserted && tok == "FRAME_NAVIGATION") {
                    trimInserted = true
                    PlayerControlIconTile(
                        token = "CLIP_TRIM",
                        tileColor = tileColor,
                        iconTint = iconTint,
                        borderColor = tileBorder,
                        contentDescription = "Trim Clip"
                    )
                }
            }
        }
    }
}

/**
 * Interactive 4-Slot Reorderable Control Layout Editor backed by `sh.calvin.reorderable`,
 * enforcing landscape cross-slot mutual exclusion, reset confirmation, and icons legend.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlLayoutEditorCard(
    activeSlot: String = PlayerControlCatalog.SLOT_TOP_RIGHT,
    onActiveSlotChange: ((String) -> Unit)? = null
) {
    val topRightCsv by AppSettings.topRightHudControls.collectAsState()
    val bottomLeftCsv by AppSettings.bottomLeftHudControls.collectAsState()
    val bottomRightCsv by AppSettings.bottomRightHudControls.collectAsState()
    val portraitCsv by AppSettings.portraitBottomHudControls.collectAsState()

    var internalSlot by remember(activeSlot) { mutableStateOf(activeSlot) }
    val resolvedSlot = if (onActiveSlotChange != null) activeSlot else internalSlot
    val selectSlot: (String) -> Unit = { s ->
        internalSlot = s
        onActiveSlotChange?.invoke(s)
    }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }

    val slotMeta = listOf(
        PlayerControlCatalog.SLOT_TOP_RIGHT to "Top Right",
        PlayerControlCatalog.SLOT_BOTTOM_LEFT to "Bottom Left",
        PlayerControlCatalog.SLOT_BOTTOM_RIGHT to "Bottom Right",
        PlayerControlCatalog.SLOT_PORTRAIT_BOTTOM to "Portrait"
    )
    val currentCsv = when (resolvedSlot) {
        PlayerControlCatalog.SLOT_TOP_RIGHT -> topRightCsv
        PlayerControlCatalog.SLOT_BOTTOM_LEFT -> bottomLeftCsv
        PlayerControlCatalog.SLOT_BOTTOM_RIGHT -> bottomRightCsv
        else -> portraitCsv
    }
    val activeTokens = remember(currentCsv) { PlayerControlCatalog.parseSlotCsv(currentCsv) }

    // Map buttons assigned in OTHER landscape slots to enforce cross-slot exclusivity
    val usedInOtherSlotMap = remember(resolvedSlot, topRightCsv, bottomLeftCsv, bottomRightCsv) {
        if (resolvedSlot == PlayerControlCatalog.SLOT_PORTRAIT_BOTTOM) {
            emptyMap()
        } else {
            val map = linkedMapOf<String, String>()
            val others = listOf(
                PlayerControlCatalog.SLOT_TOP_RIGHT to topRightCsv,
                PlayerControlCatalog.SLOT_BOTTOM_LEFT to bottomLeftCsv,
                PlayerControlCatalog.SLOT_BOTTOM_RIGHT to bottomRightCsv
            ).filter { it.first != resolvedSlot }
            others.forEach { (slotId, csv) ->
                val slotLabel = slotMeta.firstOrNull { it.first == slotId }?.second ?: slotId
                PlayerControlCatalog.parseSlotCsv(csv).forEach { tok -> map[tok] = slotLabel }
            }
            map
        }
    }

    val gridState = rememberLazyGridState()
    val reorderableGridState = rememberReorderableLazyGridState(gridState) { from, to ->
        val fromToken = from.key as? String ?: return@rememberReorderableLazyGridState
        val toToken = to.key as? String ?: return@rememberReorderableLazyGridState
        val list = activeTokens.toMutableList()
        val fromIdx = list.indexOf(fromToken)
        val toIdx = list.indexOf(toToken)
        if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
            val moved = list.removeAt(fromIdx)
            list.add(toIdx, moved)
            AppSettings.assignHudSlotControls(resolvedSlot, list, enforceLandscapeExclusivity = true)
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Control Layout?", fontWeight = FontWeight.Bold) },
            text = { Text("Restore default Top Right, Bottom Left, Bottom Right, and Portrait button slots?") },
            confirmButton = {
                Button(onClick = {
                    AppSettings.resetHudLayoutToDefault()
                    showResetConfirm = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Drag & Drop Control Layout", fontWeight = FontWeight.Bold)
                Text(
                    text = "Drag handle or use arrows; adding from another landscape slot moves it cleanly",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { showResetConfirm = true }) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset")
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            slotMeta.forEach { (id, label) ->
                FilterChip(selected = resolvedSlot == id, onClick = { selectSlot(id) }, label = { Text(label) })
            }
        }

        Text(
            "Active Order (${activeTokens.size}) • Drag to Reorder",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height((((activeTokens.size + 1) / 2).coerceAtLeast(1) * 54).coerceIn(72, 240).dp)
        ) {
            items(count = activeTokens.size, key = { idx -> activeTokens[idx] }) { idx ->
                val token = activeTokens[idx]
                val spec = PlayerControlCatalog.ALL_CONTROLS.find { it.id == token }
                ReorderableItem(reorderableGridState, key = token) { isDragging ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = if (isDragging) 6.dp else 0.dp,
                        border = if (isDragging) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .draggableHandle()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = "Drag",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = playerControlIconFor(token),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = spec?.shortLabel ?: token,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val list = activeTokens.toMutableList()
                                        val moved = list.removeAt(idx)
                                        list.add(idx - 1, moved)
                                        AppSettings.assignHudSlotControls(resolvedSlot, list, enforceLandscapeExclusivity = true)
                                    }
                                },
                                enabled = idx > 0,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move Left", modifier = Modifier.size(13.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (idx < activeTokens.lastIndex) {
                                        val list = activeTokens.toMutableList()
                                        val moved = list.removeAt(idx)
                                        list.add(idx + 1, moved)
                                        AppSettings.assignHudSlotControls(resolvedSlot, list, enforceLandscapeExclusivity = true)
                                    }
                                },
                                enabled = idx < activeTokens.lastIndex,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move Right", modifier = Modifier.size(13.dp))
                            }
                            IconButton(
                                onClick = { AppSettings.toggleHudControlToken(resolvedSlot, token) },
                                enabled = activeTokens.size > 1,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Available Buttons", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { showLegend = !showLegend }) {
                Text(if (showLegend) "Hide Legend" else "Icons Legend")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PlayerControlCatalog.ALL_CONTROLS
                .filter { resolvedSlot in it.slots && it.id !in activeTokens }
                .forEach { spec ->
                    val otherSlotName = usedInOtherSlotMap[spec.id]
                    OutlinedButton(
                        onClick = {
                            AppSettings.assignHudSlotControls(
                                slot = resolvedSlot,
                                tokens = activeTokens + spec.id,
                                enforceLandscapeExclusivity = true
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = playerControlIconFor(spec.id),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (otherSlotName != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (otherSlotName != null) "${spec.shortLabel} (in $otherSlotName)" else spec.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (otherSlotName != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
        }

        if (showLegend) {
            HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Control Token Legend", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                PlayerControlCatalog.ALL_CONTROLS.forEach { spec ->
                    Text(
                        text = "• ${spec.label} (${spec.id}) — Slots: ${spec.slots.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayAndScreenshotSettingsCards() {
    val showRotation by AppSettings.showScreenRotationOverlay.collectAsState()
    val showAspect by AppSettings.showAspectRatioOverlay.collectAsState()
    val showSpeed by AppSettings.showPlaybackSpeedOverlay.collectAsState()
    val showDecoder by AppSettings.showDecoderOverlay.collectAsState()
    val showShuffle by AppSettings.showShuffleOverlay.collectAsState()
    val showLoop by AppSettings.showLoopOverlay.collectAsState()
    val showPip by AppSettings.showPipOverlay.collectAsState()
    val showShot by AppSettings.showScreenshotOverlay.collectAsState()
    val showBgPlay by AppSettings.showBackgroundPlayOverlay.collectAsState()
    val showClock by AppSettings.showPlayerClock.collectAsState()
    val showRemainingDefault by AppSettings.showRemainingTimeByDefault.collectAsState()
    val controlsDrawerEnabled by AppSettings.controlsDrawerEnabled.collectAsState()
    val showSeekRipple by AppSettings.showSeekRipple.collectAsState()
    val showSeekTimeInHud by AppSettings.showSeekTimeInHud.collectAsState()
    val showBufferedRange by AppSettings.showBufferedRangeOnSeekbar.collectAsState()
    val showChapters by AppSettings.showChaptersOnSeekbar.collectAsState()
    val reducePlayerAnim by AppSettings.reducePlayerAnimation.collectAsState()
    val showHoldSpeedOv by AppSettings.showHoldSpeedOverlay.collectAsState()
    val showAspectOv by AppSettings.showAspectFeedbackOverlay.collectAsState()
    val showZoomOv by AppSettings.showZoomFeedbackOverlay.collectAsState()
    val showRepeatShuffleOv by AppSettings.showRepeatShuffleOverlay.collectAsState()
    val showActionPills by AppSettings.showActionFeedbackPills.collectAsState()
    val statsOverlayPage by AppSettings.statsOverlayPage.collectAsState()

    val shotFormat by AppSettings.screenshotFormat.collectAsState()
    val shotQuality by AppSettings.screenshotQuality.collectAsState()
    val shotFolder by AppSettings.screenshotFolder.collectAsState()
    val includeSubsInShot by AppSettings.includeSubtitlesInScreenshot.collectAsState()
    val pngCompression by AppSettings.pngCompressionLevel.collectAsState()
    val shotTemplate by AppSettings.screenshotFilenameTemplate.collectAsState()

    SettingsCard {
        Text("Player Overlay Control Toggles", fontWeight = FontWeight.Bold)
        Text("Enable or hide quick overlay triggers & seekbar elements", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsSwitchRow("Edge Controls Drawer Handle", "Show clickable & swipeable < drawer handle on right side", controlsDrawerEnabled) { AppSettings.setControlsDrawerEnabled(it) }
        SettingsSwitchRow("Double-Tap Seek Ripple Arc", "Animate circular arc ripple & counter when seeking", showSeekRipple) { AppSettings.setShowSeekRipple(it) }
        SettingsSwitchRow("Show Seek Timestamps", "Display elapsed & remaining timestamps flanking seekbar", showSeekTimeInHud) { AppSettings.setShowSeekTimeInHud(it) }
        SettingsSwitchRow("Show Clock While Playing", "Display current local time next to player timestamps", showClock) { AppSettings.setShowPlayerClock(it) }
        SettingsSwitchRow("Remaining Time by Default", "Show countdown (-00:45) instead of total video duration", showRemainingDefault) { AppSettings.setShowRemainingTimeByDefault(it) }
        SettingsSwitchRow("Buffered Range on Seekbar", "Render cached/buffered progress segment on seekbar", showBufferedRange) { AppSettings.setShowBufferedRangeOnSeekbar(it) }
        SettingsSwitchRow("Chapter Marks on Seekbar", "Draw chapter notches along timeline", showChapters) { AppSettings.setShowChaptersOnSeekbar(it) }
        SettingsSwitchRow("Reduce Player Animations", "Minimize HUD and ripple motion during playback", reducePlayerAnim) { AppSettings.setReducePlayerAnimation(it) }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        SettingsSwitchRow("Screen Rotation Overlay", "Show quick orientation cycle chip", showRotation) { AppSettings.setShowScreenRotationOverlay(it) }
        SettingsSwitchRow("Aspect Ratio Overlay", "Show Fit/Crop/16:9 ratio trigger", showAspect) { AppSettings.setShowAspectRatioOverlay(it) }
        SettingsSwitchRow("Playback Speed Overlay", "Show interactive speed multiplier pill", showSpeed) { AppSettings.setShowPlaybackSpeedOverlay(it) }
        SettingsSwitchRow("Decoder & Engine Badge", "Show active MPV/Exo HW badge trigger", showDecoder) { AppSettings.setShowDecoderOverlay(it) }
        SettingsSwitchRow("Shuffle Toggle Overlay", "Show queue shuffle button on player HUD", showShuffle) { AppSettings.setShowShuffleOverlay(it) }
        SettingsSwitchRow("Repeat / Loop Overlay", "Show Repeat One/All/A-B toggle button", showLoop) { AppSettings.setShowLoopOverlay(it) }
        SettingsSwitchRow("Picture-in-Picture Button", "Show floating PiP trigger on HUD", showPip) { AppSettings.setShowPipOverlay(it) }
        SettingsSwitchRow("Screenshot Camera Trigger", "Show instant frame capture button", showShot) { AppSettings.setShowScreenshotOverlay(it) }
        SettingsSwitchRow("Background Play Button", "Show headphones background-audio icon on player HUD", showBgPlay) { AppSettings.setShowBackgroundPlayOverlay(it) }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        SettingsSwitchRow("Hold Speed Feedback Pill", "Display speed pill during long-press fast forward", showHoldSpeedOv) { AppSettings.setShowHoldSpeedOverlay(it) }
        SettingsSwitchRow("Aspect Ratio Feedback Pill", "Display banner feedback when cycling aspect ratios", showAspectOv) { AppSettings.setShowAspectFeedbackOverlay(it) }
        SettingsSwitchRow("Zoom Level Feedback Pill", "Display live zoom percentage pill & reset", showZoomOv) { AppSettings.setShowZoomFeedbackOverlay(it) }
        SettingsSwitchRow("Repeat & Shuffle Feedback", "Display banner when toggling repeat or shuffle", showRepeatShuffleOv) { AppSettings.setShowRepeatShuffleOverlay(it) }
        SettingsSwitchRow("Action Feedback Pills", "Show subtle top toast pills (Ambience Mode ON/OFF, etc.)", showActionPills) { AppSettings.setShowActionFeedbackPills(it) }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        Text("Default Statistics Page (mpv stats)", fontWeight = FontWeight.SemiBold)
        Text(
            "Choose live telemetry page (Off, 1: Playback, 2: Frame Timing / Redraw, 3: Cache, 4: Shaders, 5: System)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0 to "Off",
                1 to "1 • Playback",
                2 to "2 • Timing",
                3 to "3 • Cache",
                4 to "4 • Shaders",
                5 to "5 • System"
            ).forEach { (idx, label) ->
                FilterChip(
                    selected = statsOverlayPage == idx,
                    onClick = { AppSettings.setStatsOverlayPage(idx) },
                    label = { Text(label) }
                )
            }
        }
    }

    SettingsCard {
        Text("Screenshot Capture Settings", fontWeight = FontWeight.Bold)
        SettingsSwitchRow("Include Subtitles in Screenshots", "Burn active captions into captured video frames cleanly", includeSubsInShot) {
            AppSettings.setIncludeSubtitlesInScreenshot(it)
        }
        Text("Image Format", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("PNG" to "PNG (Lossless)", "JPEG" to "JPEG (Compact)", "WEBP" to "WebP (Modern)").forEach { (fmt, lbl) ->
                FilterChip(selected = shotFormat == fmt, onClick = { AppSettings.setScreenshotFormat(fmt) }, label = { Text(lbl) })
            }
        }
        if (shotFormat == "PNG") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("PNG Compression Effort", fontWeight = FontWeight.Medium)
                Text("Level $pngCompression", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = pngCompression.toFloat().coerceIn(0f, 9f),
                onValueChange = { AppSettings.setPngCompressionLevel(it.roundToInt()) },
                valueRange = 0f..9f
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Compression Quality", fontWeight = FontWeight.Medium)
                Text("$shotQuality%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = shotQuality.toFloat().coerceIn(60f, 100f),
                onValueChange = { AppSettings.setScreenshotQuality(it.roundToInt()) },
                valueRange = 60f..100f
            )
        }
        OutlinedTextField(
            value = shotFolder,
            onValueChange = { AppSettings.setScreenshotFolder(it) },
            label = { Text("Pictures Subfolder Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = shotTemplate,
            onValueChange = { AppSettings.setScreenshotFilenameTemplate(it) },
            label = { Text("Filename Template ({title}, {time}, {date})") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdvancedAudioSettingsExtrasCard() {
    val eqPreset by AppSettings.eqPreset.collectAsState()
    val customBandsCsv by AppSettings.eqCustomBandsDb.collectAsState()
    val channelMode by AppSettings.audioChannelMode.collectAsState()
    val volumeNorm by AppSettings.volumeNormalization.collectAsState()
    val volumeCap by AppSettings.volumeBoostCapPct.collectAsState()
    val currentBands = remember(eqPreset, customBandsCsv) {
        EqualizerPresetsCatalog.bandsForPreset(eqPreset, customBandsCsv)
    }

    SettingsCard {
        Text("Volume Leveling & Cap (Both Engines)", fontWeight = FontWeight.Bold)
        SettingsSwitchRow(
            "Volume Normalization",
            "Automatically level quiet dialogue & loud action peaks across MPV and ExoPlayer",
            volumeNorm
        ) { AppSettings.setVolumeNormalization(it) }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Maximum Volume Boost Cap", fontWeight = FontWeight.Medium)
            Text("$volumeCap%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100, 125, 150, 175, 200).forEach { cap ->
                FilterChip(selected = volumeCap == cap, onClick = { AppSettings.setVolumeBoostCapPct(cap) }, label = { Text("${cap}%") })
            }
        }
    }

    SettingsCard {
        Text("11-Preset & 5-Band Equalizer", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            EqualizerPresetsCatalog.PRESETS.keys.forEach { preset ->
                FilterChip(selected = eqPreset == preset, onClick = { AppSettings.setEqualizerPreset(preset) }, label = { Text(preset) })
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        EqualizerPresetsCatalog.BAND_LABELS.forEachIndexed { idx, freq ->
            val db = currentBands.getOrElse(idx) { 0f }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(freq, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
                Slider(
                    value = db,
                    onValueChange = { v ->
                        val next = currentBands.toMutableList()
                        next[idx] = ((v * 2f).roundToInt() / 2f).coerceIn(-12f, 12f)
                        AppSettings.setEqCustomBandsDb(EqualizerPresetsCatalog.serializeBands(next))
                        AppSettings.setEqualizerPreset("Custom")
                    },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(1f)
                )
                Text("${if (db > 0f) "+" else ""}${db.roundToInt()}dB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(42.dp))
            }
        }

        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        Text("Audio Channel Output Mode", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ChannelMixMath.MODE_AUTO to "Auto",
                ChannelMixMath.MODE_MONO to "Mono",
                ChannelMixMath.MODE_STEREO to "Stereo",
                ChannelMixMath.MODE_REVERSE_STEREO to "Reverse Stereo"
            ).forEach { (id, label) ->
                FilterChip(selected = channelMode == id, onClick = { AppSettings.setAudioChannelMode(id) }, label = { Text(label) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdvancedSubtitleSettingsExtrasCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speedMilli by AppSettings.subtitleSpeedMilli.collectAsState()
    val dualSubs by AppSettings.dualSubtitles.collectAsState()
    val italic by AppSettings.subtitleItalic.collectAsState()
    val alignment by AppSettings.subtitleAlignment.collectAsState()
    val fontName by AppSettings.subtitleCustomFontName.collectAsState()
    val overrideAssMode by AppSettings.subOverrideAssMode.collectAsState()
    val scaleByWindow by AppSettings.subScaleByWindow.collectAsState()
    val fontsDirLabel by AppSettings.subFontsDirLabel.collectAsState()
    val fontsDirUri by AppSettings.subFontsDirUri.collectAsState()
    val holdDragMovesSubs by AppSettings.holdDragMovesSubtitles.collectAsState()
    val swipeSeekDialog by AppSettings.swipeSubtitlesToSeekDialog.collectAsState()
    val invertSwipeDialog by AppSettings.invertSwipeSubtitlesDirection.collectAsState()

    val fontsDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                SubtitleFontDirectorySync.syncFromTreeUri(context.applicationContext, uri)
            }
        }
    }

    SettingsCard {
        Text("ASS/SSA & Dual-Engine Caption Behavior", fontWeight = FontWeight.Bold)
        Text("Override ASS/SSA Subtitle Styles", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("SCALE" to "Scale", "NO" to "Original", "YES" to "Override", "FORCE" to "Force", "STRIP" to "Strip Tags").forEach { (id, lbl) ->
                FilterChip(selected = overrideAssMode == id, onClick = { AppSettings.setSubOverrideAssMode(id) }, label = { Text(lbl) })
            }
        }
        SettingsSwitchRow("Scale Subtitles by Window Size", "Keep caption size proportional across orientations", scaleByWindow) {
            AppSettings.setSubScaleByWindow(it)
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Custom Fonts Folder", fontWeight = FontWeight.SemiBold)
                Text(fontsDirLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    runCatching { fontsDirPicker.launch(null) }
                        .onFailure { Toast.makeText(context, "No folder picker available", Toast.LENGTH_SHORT).show() }
                }) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pick")
                }
                if (fontsDirUri.isNotBlank()) {
                    TextButton(onClick = {
                        scope.launch { SubtitleFontDirectorySync.clearFontsDirectory(context.applicationContext) }
                    }) {
                        Text("Clear")
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        SettingsSwitchRow("Drag Bottom Area to Move Subtitles", "Swipe vertically along bottom edge in player to reposition subs", holdDragMovesSubs) {
            AppSettings.setHoldDragMovesSubtitles(it)
        }
        SettingsSwitchRow("Swipe Subtitles to Seek Dialogue", "Swipe horizontally along subtitle strip to jump dialogue", swipeSeekDialog) {
            AppSettings.setSwipeSubtitlesToSeekDialog(it)
        }
        SettingsSwitchRow("Invert Dialogue Swipe Direction", "Reverse forward/backward direction of subtitle swipe seek", invertSwipeDialog) {
            AppSettings.setInvertSwipeSubtitlesDirection(it)
        }
    }

    SettingsCard {
        Text("Advanced Caption Timing & Dual Subtitles", fontWeight = FontWeight.Bold)
        SettingsSwitchRow("Enable Dual Subtitles Overlay", "Display a secondary .srt/.vtt/.ass file cleanly above primary captions", dualSubs) {
            AppSettings.setDualSubtitles(it)
        }
        SettingsSwitchRow("Italic Subtitle Style", "Render captions in italic emphasis", italic) {
            AppSettings.setSubtitleItalic(it)
        }
        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Default Subtitle Speed", fontWeight = FontWeight.SemiBold)
            Text(String.format(Locale.US, "%.2fx", speedMilli / 1000f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = speedMilli.toFloat().coerceIn(500f, 2000f),
            onValueChange = { AppSettings.setSubtitleSpeedMilli(((it / 50f).roundToInt() * 50).coerceIn(100, 10000)) },
            valueRange = 500f..2000f
        )
        Text("Text Alignment", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (id, label) ->
                FilterChip(selected = alignment == id, onClick = { AppSettings.setSubtitleAlignment(id) }, label = { Text(label) })
            }
        }
        Text("Active Font: $fontName (load custom .ttf inside Video Player Subtitle sheet)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MpvxSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
