package com.cmstudio.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.isActive
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.ui.AppSettings
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Clickable and swipe-inward `<` mid-right edge handle pill to summon the 3-column drawer.
 */
@Composable
fun PlayerControlEdgeHandle(
    visible: Boolean,
    glassFill: Color,
    glassBorder: Color,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragAccumPx by remember { mutableFloatStateOf(0f) }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally { it / 2 },
        exit = fadeOut() + slideOutHorizontally { it / 2 },
        modifier = modifier
    ) {
        val isLightFrost = glassFill.luminance() > 0.45f
        val iconTint = if (isLightFrost) Color(0xFF1D1B20) else Color.White.copy(alpha = 0.9f)
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
            color = glassFill.copy(alpha = if (isLightFrost) 0.85f else 0.72f),
            border = BorderStroke(1.dp, glassBorder),
            shadowElevation = 4.dp,
            modifier = Modifier
                .width(20.dp)
                .height(46.dp)
                .pointerInput(Unit) {
                    var opened = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            opened = false
                            dragAccumPx = 0f
                        },
                        onDragEnd = { dragAccumPx = 0f },
                        onDragCancel = { dragAccumPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            if (dragAmount < 0f) {
                                change.consume()
                                dragAccumPx += -dragAmount
                                if (!opened && dragAccumPx > 24f) {
                                    opened = true
                                    onOpenDrawer()
                                }
                            }
                        }
                    )
                }
                .clickable(onClick = onOpenDrawer)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Open More Controls",
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private data class GridDrawerTileItem(
    val label: String,
    val icon: ImageVector,
    val active: Boolean = false,
    val badge: String = "",
    val onClick: () -> Unit
)

/**
 * Translucent dark/frosted 3-column right-side rounded square grid drawer (`More`) with
 * swipe-right dismiss, 24 quick actions, and expandable HUD overlay switches.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerControlGridDrawer(
    visible: Boolean,
    accent: Color,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    isShuffleEnabled: Boolean,
    customSkipSec: Int,
    sleepTimerRemainingMs: Long,
    activeEngineLabel: String,
    aspectRatioMode: String,
    currentSpeed: Float,
    repeatMode: String,
    zoomScale: Float,
    abLoopActive: Boolean,
    subtitlesDisabled: Boolean,
    ambientEnabled: Boolean,
    bgPlaybackEnabled: Boolean,
    controlsDrawerEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenEngine: () -> Unit,
    onOpenAspect: () -> Unit,
    onOpenSpeed: () -> Unit,
    onCycleRotation: () -> Unit,
    onOpenFrameNav: () -> Unit,
    onOpenZoomReset: () -> Unit,
    onOpenPip: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenQuality: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit,
    onOpenAbLoop: () -> Unit,
    onCustomSkipForward: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onToggleAmbient: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenVideoFilters: () -> Unit = {},
    onOpenSyncplay: () -> Unit = {},
    onDownloadStream: () -> Unit = {},
    autoCropActive: Boolean = false,
    onAutoCropClick: () -> Unit = {},
    onOpenClipTrimmer: () -> Unit = {},
    onRunCustomButton: (CustomPlayerButton) -> Unit = {}
) {
    val showRotOv by AppSettings.showScreenRotationOverlay.collectAsState()
    val showAspectOv by AppSettings.showAspectRatioOverlay.collectAsState()
    val showSpeedOv by AppSettings.showPlaybackSpeedOverlay.collectAsState()
    val showDecoderOv by AppSettings.showDecoderOverlay.collectAsState()
    val showShuffleOv by AppSettings.showShuffleOverlay.collectAsState()
    val showLoopOv by AppSettings.showLoopOverlay.collectAsState()
    val showPipOv by AppSettings.showPipOverlay.collectAsState()
    val showShotOv by AppSettings.showScreenshotOverlay.collectAsState()
    val showSeekRipple by AppSettings.showSeekRipple.collectAsState()
    val customButtonsJson by AppSettings.customPlayerButtonsJson.collectAsState()
    val customButtons = remember(customButtonsJson) {
        CustomPlayerButtonCatalog.deserialize(customButtonsJson).filter { it.enabled }
    }
    var showOverlayToggles by remember { mutableStateOf(false) }

    val tiles = listOf(
        GridDrawerTileItem("Playback\nSpeed", Icons.Rounded.Speed, abs(currentSpeed - 1f) > 0.02f, String.format(Locale.US, "%.2gx", currentSpeed)) { onDismiss(); onOpenSpeed() },
        GridDrawerTileItem("Decoder", Icons.Rounded.Memory, true, activeEngineLabel) { onDismiss(); onOpenEngine() },
        GridDrawerTileItem("Rotation", Icons.Rounded.ScreenRotation, false) { onCycleRotation() },
        GridDrawerTileItem("Frame\nNavigation", Icons.Rounded.FastForward, false) { onDismiss(); onOpenFrameNav() },
        GridDrawerTileItem("Video Zoom", Icons.Rounded.ZoomIn, abs(zoomScale - 1f) > 0.03f, "${((zoomScale - 1f) * 100f).roundToInt()}%") { onOpenZoomReset() },
        GridDrawerTileItem("Picture in\nPicture", Icons.Rounded.PictureInPictureAlt, false) { onDismiss(); onOpenPip() },
        GridDrawerTileItem("Aspect Ratio", Icons.Rounded.AspectRatio, aspectRatioMode != "Fit", aspectRatioMode) { onDismiss(); onOpenAspect() },
        GridDrawerTileItem("Lock\nControls", Icons.Rounded.Lock, false) { onDismiss(); onToggleLock() },
        GridDrawerTileItem("Audio Track", Icons.Rounded.Audiotrack, false) { onDismiss(); onOpenAudio() },
        GridDrawerTileItem("Subtitles", Icons.Rounded.Subtitles, !subtitlesDisabled) { onDismiss(); onOpenSubtitles() },
        GridDrawerTileItem("Repeat Mode", if (repeatMode == "ONE") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, repeatMode != "OFF", repeatMode) { onCycleRepeat() },
        GridDrawerTileItem("Shuffle", Icons.Rounded.Shuffle, isShuffleEnabled) { onToggleShuffle() },
        GridDrawerTileItem("Chapters", Icons.Rounded.Bookmarks, false) { onDismiss(); onOpenChapters() },
        GridDrawerTileItem("Quality", Icons.Rounded.HighQuality, false) { onDismiss(); onOpenQuality() },
        GridDrawerTileItem("Mirror", Icons.Rounded.Flip, isMirrored) { onToggleMirror() },
        GridDrawerTileItem("Vertical Flip", Icons.Rounded.FlipCameraAndroid, isFlippedVertical) { onToggleVerticalFlip() },
        GridDrawerTileItem("A-B Loop", Icons.Rounded.Loop, abLoopActive) { onDismiss(); onOpenAbLoop() },
        GridDrawerTileItem("Clip Video", Icons.Rounded.ContentCut, false) { onDismiss(); onOpenClipTrimmer() },
        GridDrawerTileItem("Auto-Crop", Icons.Rounded.Crop, autoCropActive, if (autoCropActive) "ON" else "") { onAutoCropClick() },
        GridDrawerTileItem("Custom\nSkip", Icons.Rounded.Forward10, false, "+${customSkipSec}s") { onCustomSkipForward() },
        GridDrawerTileItem("Background\nPlay", Icons.Rounded.Headphones, bgPlaybackEnabled) { onToggleBackgroundPlay() },
        GridDrawerTileItem("Ambience\nMode", Icons.Rounded.AutoAwesome, ambientEnabled) { onToggleAmbient() },
        GridDrawerTileItem("Equalizer", Icons.Rounded.GraphicEq, false) { onDismiss(); onOpenEqualizer() },
        GridDrawerTileItem("Video\nFilters", Icons.Rounded.Tune, false) { onDismiss(); onOpenVideoFilters() },
        GridDrawerTileItem("Syncplay", Icons.Rounded.Cast, false) { onDismiss(); onOpenSyncplay() },
        GridDrawerTileItem("Sleep Timer", Icons.Rounded.Bedtime, sleepTimerRemainingMs > 0L) { onDismiss(); onOpenSleepTimer() },
        GridDrawerTileItem("Screenshot", Icons.Rounded.CameraAlt, false) { onDismiss(); onCaptureScreenshot() },
        GridDrawerTileItem("Download\nStream", Icons.Rounded.Download, false) { onDismiss(); onDownloadStream() },
        GridDrawerTileItem("Cast", Icons.Rounded.Cast, false) { onDismiss(); onOpenCast() }
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally { it / 2 },
        exit = fadeOut() + slideOutHorizontally { it / 2 }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp),
                color = Color(0xCC0D1118),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 356.dp)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                    .padding(vertical = 8.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .pointerInput(Unit) {
                        var dragOut = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragOut = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount > 0f) {
                                    change.consume()
                                    dragOut += dragAmount
                                    if (dragOut > 72f) onDismiss()
                                }
                            }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("More", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val gap = 8.dp
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            tiles.chunked(3).forEach { rowTiles ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gap)
                                ) {
                                    rowTiles.forEach { tile ->
                                        Surface(
                                            onClick = tile.onClick,
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (tile.active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
                                            border = BorderStroke(
                                                width = if (tile.active) 1.2.dp else 0.7.dp,
                                                color = if (tile.active) accent else Color.White.copy(alpha = 0.14f)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(74.dp)
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                                if (tile.badge.isNotBlank()) {
                                                    Text(
                                                        text = tile.badge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (tile.active) accent else Color.White.copy(alpha = 0.75f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.align(Alignment.TopEnd)
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier.align(Alignment.Center),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = tile.icon,
                                                        contentDescription = tile.label.replace("\n", " "),
                                                        tint = if (tile.active) accent else Color.White,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Text(
                                                        text = tile.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 11.sp,
                                                        color = Color.White,
                                                        maxLines = 2,
                                                        lineHeight = 13.sp,
                                                        textAlign = TextAlign.Center,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    repeat(3 - rowTiles.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (customButtons.isNotEmpty()) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                            Text("Custom Buttons", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                customButtons.take(4).forEach { btn ->
                                    Surface(
                                        onClick = { onDismiss(); onRunCustomButton(btn) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = accent.copy(alpha = 0.22f),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = btn.title,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        Surface(
                            onClick = { showOverlayToggles = !showOverlayToggles },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("HUD Overlay Toggles", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accent)
                                Icon(
                                    imageVector = if (showOverlayToggles) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                        }

                        if (showOverlayToggles) {
                            GridDrawerSwitchRow("Screen Rotation", showRotOv, accent) { AppSettings.setShowScreenRotationOverlay(it) }
                            GridDrawerSwitchRow("Aspect Ratio", showAspectOv, accent) { AppSettings.setShowAspectRatioOverlay(it) }
                            GridDrawerSwitchRow("Playback Speed", showSpeedOv, accent) { AppSettings.setShowPlaybackSpeedOverlay(it) }
                            GridDrawerSwitchRow("Decoder Badge", showDecoderOv, accent) { AppSettings.setShowDecoderOverlay(it) }
                            GridDrawerSwitchRow("Shuffle Button", showShuffleOv, accent) { AppSettings.setShowShuffleOverlay(it) }
                            GridDrawerSwitchRow("Loop Button", showLoopOv, accent) { AppSettings.setShowLoopOverlay(it) }
                            GridDrawerSwitchRow("PiP Button", showPipOv, accent) { AppSettings.setShowPipOverlay(it) }
                            GridDrawerSwitchRow("Screenshot Button", showShotOv, accent) { AppSettings.setShowScreenshotOverlay(it) }
                            GridDrawerSwitchRow("Seek Ripple Arc", showSeekRipple, accent) { AppSettings.setShowSeekRipple(it) }
                            GridDrawerSwitchRow("Edge Drawer Handle", controlsDrawerEnabled, accent) { AppSettings.setControlsDrawerEnabled(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridDrawerSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
        MpvxSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            checkedTrackColor = accent,
            checkedThumbColor = Color.White,
            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
            uncheckedThumbColor = Color(0xFFE2E8F0),
            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
        )
    }
}

/**
 * Animated 3-arrow sequencing indicator for double-tap seek feedback (MPVX style).
 */
@Composable
fun DoubleTapSeekTriangles(
    isForward: Boolean,
    modifier: Modifier = Modifier
) {
    val animationDuration = 650L
    val stepDuration = (animationDuration / 4).toInt()

    val alpha1 = remember { Animatable(0.2f) }
    val alpha2 = remember { Animatable(0.2f) }
    val alpha3 = remember { Animatable(0.2f) }
    val tweenIn = remember(stepDuration) { tween<Float>(stepDuration) }
    val tweenOut = remember(stepDuration) { tween<Float>(stepDuration) }

    LaunchedEffect(animationDuration) {
        while (isActive) {
            alpha1.animateTo(1f, animationSpec = tweenIn)
            alpha2.animateTo(1f, animationSpec = tweenIn)
            alpha3.animateTo(1f, animationSpec = tweenIn)
            alpha1.animateTo(0.2f, animationSpec = tweenOut)
            alpha2.animateTo(0.2f, animationSpec = tweenOut)
            alpha3.animateTo(0.2f, animationSpec = tweenOut)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-4).dp),
        modifier = if (isForward) modifier else modifier.scale(scaleX = -1f, scaleY = 1f)
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(26.dp).graphicsLayer { alpha = alpha1.value },
            tint = Color.White
        )
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(26.dp).graphicsLayer { alpha = alpha2.value },
            tint = Color.White
        )
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(26.dp).graphicsLayer { alpha = alpha3.value },
            tint = Color.White
        )
    }
}

/**
 * Circular semi-transparent arc ripple displayed on Left/Right double-tap seeks (`-10s` / `+20s`).
 */
@Composable
fun DoubleTapSeekArcOverlay(
    side: String,
    accumulatedSec: Int,
    modifier: Modifier = Modifier
) {
    val isLeft = side == "LEFT"
    val shape = if (isLeft) {
        RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    } else {
        RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.42f)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DoubleTapSeekTriangles(isForward = !isLeft)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isLeft) "-${accumulatedSec}s" else "+${accumulatedSec}s",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

/**
 * Clean floating skip badge displayed without arc ripples when `showSeekRipple = false`
 * (shows cumulative skip time as `10+`, `20+`, etc. on forward and `10-`, `20-` on rewind).
 */
@Composable
fun DoubleTapCompactSeekPill(
    side: String,
    accumulatedSec: Int,
    modifier: Modifier = Modifier
) {
    val isLeft = side == "LEFT"
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.62f),
        modifier = modifier
    ) {
        Text(
            text = if (isLeft) "${accumulatedSec}-" else "${accumulatedSec}+",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
