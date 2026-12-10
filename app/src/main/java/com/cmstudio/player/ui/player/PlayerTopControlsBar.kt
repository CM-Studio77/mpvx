package com.cmstudio.player.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Modern Minimal Cinema HUD Top Controls Bar.
 *
 * Provides a clean, modern navigation bar with back button, playlist queue toggle,
 * video title with inspector shortcut, decoder pill (HW/SW/MPV), aspect ratio toggle,
 * Quick Settings trigger, and optional runtime telemetry chips.
 */
@Composable
fun PlayerTopControlsBar(
    modifier: Modifier = Modifier,
    videoTitle: String,
    activeEngine: String = "Media3",
    isHwDecoder: Boolean = true,
    activeDecoderName: String = "",
    aspectRatioMode: String = "Fit",
    codecName: String = "",
    resolutionText: String = "",
    hdrFormatText: String = "",
    bitrateText: String = "",
    detectedFps: Float = 0f,
    droppedFrames: Int = 0,
    showHudTelemetry: Boolean = true,
    hudGlassFill: Color = Color(0x8C13141F),
    hudGlassBorder: Color = Color(0x6628293D),
    accentColor: Color = Color(0xFF8B5CF6),
    onAccentColor: Color = Color.White,
    btnSizeDp: Dp = 44.dp,
    btnIconSizeDp: Dp = 20.dp,
    isCompactWidth: Boolean = false,
    safeAreaWindow: Boolean = false,
    hideBtnBg: Boolean = false,
    topRightActions: List<String> = emptyList(),
    onBackClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenCodecInspector: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenDecoderEngine: () -> Unit = {},
    onOpenAspectRatio: () -> Unit = {},
    onActionToken: (String) -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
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
            // 1. Back Button
            Surface(
                onClick = onBackClick,
                shape = CircleShape,
                color = hudGlassFill,
                border = BorderStroke(1.dp, hudGlassBorder),
                modifier = Modifier.size(btnSizeDp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(btnIconSizeDp)
                    )
                }
            }

            // 2. Playlist / Queue Button
            Surface(
                onClick = onOpenQueue,
                shape = CircleShape,
                color = hudGlassFill,
                border = BorderStroke(1.dp, hudGlassBorder),
                modifier = Modifier.size(btnSizeDp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Playlist",
                        tint = Color.White,
                        modifier = Modifier.size(btnIconSizeDp)
                    )
                }
            }

            // 3. Video Title (Clickable for Codec & Stream Inspector)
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
                        .clickable(onClick = onOpenCodecInspector)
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
                        .clickable(onClick = onOpenCodecInspector)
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

            // 4. Quick Action Cluster: Decoder Pill, Aspect Pill, Quick Settings Gear
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 5.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Decoder Pill: HW / SW / MPV
                val isMpv = activeEngine.equals("MPV", ignoreCase = true)
                val decoderLabel = when {
                    isMpv -> "MPV"
                    isHwDecoder -> "HW"
                    else -> "SW"
                }
                Surface(
                    shape = CircleShape,
                    color = if (isMpv) accentColor.copy(alpha = 0.28f) else hudGlassFill,
                    border = BorderStroke(1.dp, if (isMpv) accentColor else hudGlassBorder),
                    modifier = Modifier
                        .height(btnSizeDp)
                        .clickable(onClick = onOpenDecoderEngine)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = "Decoder",
                            tint = if (isMpv) accentColor else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = decoderLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isMpv) accentColor else Color.White
                        )
                    }
                }

                // Aspect Ratio Pill (Fit / Fill / 16:9 / 4:3)
                Surface(
                    shape = CircleShape,
                    color = if (aspectRatioMode != "Fit") accentColor.copy(alpha = 0.22f) else hudGlassFill,
                    border = BorderStroke(1.dp, if (aspectRatioMode != "Fit") accentColor else hudGlassBorder),
                    modifier = Modifier
                        .height(btnSizeDp)
                        .clickable(onClick = onOpenAspectRatio)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = "Aspect Ratio",
                            tint = if (aspectRatioMode != "Fit") accentColor else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        if (!isCompactWidth) {
                            Text(
                                text = aspectRatioMode,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (aspectRatioMode != "Fit") accentColor else Color.White
                            )
                        }
                    }
                }

                // User-configured Top Right Quick Action Tokens (e.g. PiP, Screenshot, Rotation)
                val customTokens = topRightActions.filter { tok ->
                    val canonical = PlayerControlCatalog.canonicalToken(tok)
                    canonical !in setOf("DECODER", "ASPECT_RATIO", "MORE_OPTIONS", "NONE", "")
                }
                customTokens.forEach { token ->
                    val canonical = PlayerControlCatalog.canonicalToken(token)
                    val iconVector = when (canonical) {
                        "PICTURE_IN_PICTURE" -> Icons.Rounded.PictureInPictureAlt
                        "FRAME_NAVIGATION" -> Icons.Rounded.CameraAlt
                        "SCREEN_ROTATION" -> Icons.Rounded.ScreenRotation
                        "AUDIO_TRACK" -> Icons.Rounded.Audiotrack
                        "SUBTITLES" -> Icons.Rounded.Subtitles
                        "SHUFFLE" -> Icons.Rounded.Shuffle
                        "REPEAT_MODE" -> Icons.Rounded.Repeat
                        "AB_LOOP" -> Icons.Rounded.Loop
                        "SLEEP_TIMER" -> Icons.Rounded.Bedtime
                        else -> null
                    }
                    if (iconVector != null) {
                        Surface(
                            onClick = { onActionToken(token) },
                            shape = CircleShape,
                            color = hudGlassFill,
                            border = BorderStroke(1.dp, hudGlassBorder),
                            modifier = Modifier.size(btnSizeDp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = canonical,
                                    tint = Color.White,
                                    modifier = Modifier.size(btnIconSizeDp)
                                )
                            }
                        }
                    }
                }

                // Quick Settings Gear (Unified Sheet entry point)
                Surface(
                    onClick = onOpenQuickSettings,
                    shape = CircleShape,
                    color = hudGlassFill,
                    border = BorderStroke(1.dp, hudGlassBorder),
                    modifier = Modifier.size(btnSizeDp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Quick Settings",
                            tint = Color.White,
                            modifier = Modifier.size(btnIconSizeDp)
                        )
                    }
                }
            }
        }

        // 5. Runtime Telemetry Strip (Real Media3 AnalyticsListener & MPV stats)
        if (showHudTelemetry && codecName.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 8.dp, end = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryChip(text = codecName, borderColor = accentColor.copy(alpha = 0.6f), fillColor = hudGlassFill)
                if (resolutionText.isNotBlank()) {
                    TelemetryChip(text = resolutionText, borderColor = Color(0xFF0284C7).copy(alpha = 0.65f), fillColor = hudGlassFill)
                }
                if (hdrFormatText.isNotBlank() && hdrFormatText != "SDR") {
                    TelemetryChip(text = hdrFormatText, borderColor = Color(0xFFF59E0B).copy(alpha = 0.7f), fillColor = hudGlassFill)
                }
                if (activeDecoderName.isNotBlank()) {
                    TelemetryChip(
                        text = "${if (isHwDecoder) "HW" else "SW"}: $activeDecoderName",
                        borderColor = hudGlassBorder,
                        fillColor = hudGlassFill,
                        onClick = onOpenDecoderEngine
                    )
                }
                if (bitrateText.isNotBlank()) {
                    TelemetryChip(text = bitrateText, borderColor = hudGlassBorder, fillColor = hudGlassFill)
                }
                if (detectedFps > 1f) {
                    TelemetryChip(
                        text = "${detectedFps.roundToInt()} FPS • Drops: $droppedFrames",
                        borderColor = Color(0xFF10B981).copy(alpha = 0.65f),
                        fillColor = hudGlassFill
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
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
