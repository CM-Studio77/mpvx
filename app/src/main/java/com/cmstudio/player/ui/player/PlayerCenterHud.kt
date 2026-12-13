package com.cmstudio.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.ui.theme.LiquidGlassBorder
import com.cmstudio.player.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Modern Center HUD overlay for playback gestures and quick visual indicators.
 * Hosts volume & brightness vertical meters, horizontal scrub card, double-tap seek arcs,
 * fast-forward pulses, and zoom level pills.
 */
@Composable
fun PlayerCenterHud(
    modifier: Modifier = Modifier,
    accentColor: Color,
    onAccentColor: Color,
    // Gesture feedback visibility
    showBrightnessHud: Boolean,
    brightness: Float,
    showVolumeHud: Boolean,
    volume: Float,
    volumeBoostCap: Int = 200,
    showSeekPreviewHud: Boolean,
    seekPreviewDeltaMs: Long,
    seekPreviewTargetMs: Long,
    durationMs: Long,
    doubleTapRippleSide: String?,
    accumulatedDoubleTapSec: Int,
    zoomScale: Float,
    showZoomFeedback: Boolean,
    isFastForwarding: Boolean,
    fastForwardSpeed: Float,
    actionFeedbackText: String? = null,
    // Optional center transport (for portrait center controls mode)
    showCenterTransport: Boolean = false,
    isPlaying: Boolean = false,
    hasPreviousTrack: Boolean = false,
    hasNextTrack: Boolean = false,
    hudGlassFill: Color = Color(0x8C13141F),
    hudGlassBorder: Color = Color(0x6628293D),
    onPlayPauseClick: () -> Unit = {},
    onPreviousTrack: () -> Unit = {},
    onNextTrack: () -> Unit = {},
    onResetZoom: () -> Unit = {}
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 1. Left Vertical Pill: Brightness Indicator (matches Volume capsule 0..200%)
        if (showBrightnessHud) {
            val safeBright = brightness.coerceIn(0.01f, 2.0f)
            val isBrightBoost = safeBright > 1.0f
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 28.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xD80E121B), RoundedCornerShape(22.dp))
                    .border(1.dp, LiquidGlassBorder, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .padding(horizontal = 8.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${(safeBright * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isBrightBoost) Color(0xFFFBBF24) else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val brightFraction by animateFloatAsState(
                        targetValue = safeBright.coerceIn(0.04f, 1f),
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
                        label = "brightPillHeight"
                    )
                    val brightBoostFraction by animateFloatAsState(
                        targetValue = if (isBrightBoost) (safeBright - 1f).coerceIn(0f, 1f) else 0f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
                        label = "brightBoostPillHeight"
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(126.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(brightFraction)
                                .clip(RoundedCornerShape(17.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFFFFE082), Color(0xFFFFA000))
                                    )
                                )
                        )
                        if (isBrightBoost) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(brightBoostFraction)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFFFF9800), Color(0xFFFF5722))
                                        )
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Icon(
                        Icons.Rounded.WbSunny,
                        contentDescription = "Brightness",
                        tint = if (isBrightBoost) Color(0xFFFF9800) else Color(0xFFFCD34D),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Right Vertical Pill: Volume Indicator (symmetrical with Brightness capsule)
        if (showVolumeHud) {
            val isBoost = volume > 100f
            val volColor = if (isBoost) Color(0xFFFF5722) else accentColor
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 28.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xD80E121B), RoundedCornerShape(22.dp))
                    .border(1.dp, LiquidGlassBorder, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .padding(horizontal = 8.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${volume.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isBoost) Color(0xFFFF7A00) else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val normalVolFraction by animateFloatAsState(
                        targetValue = (volume.coerceIn(0f, 100f) / 100f).coerceAtLeast(0.04f),
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
                        label = "volPillHeight"
                    )
                    val maxBoost = (volumeBoostCap - 100).toFloat().coerceAtLeast(1f)
                    val boostFraction by animateFloatAsState(
                        targetValue = if (isBoost) ((volume - 100f) / maxBoost).coerceIn(0f, 1f) else 0f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
                        label = "boostPillHeight"
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(126.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(normalVolFraction)
                                .clip(RoundedCornerShape(17.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(accentColor.copy(alpha = 0.75f), accentColor)
                                    )
                                )
                        )
                        if (isBoost) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(boostFraction)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFFFF9800), Color(0xFFFF5722))
                                        )
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Icon(
                        imageVector = when {
                            volume <= 0f -> Icons.AutoMirrored.Rounded.VolumeMute
                            isBoost -> Icons.Rounded.Bolt
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = "Volume",
                        tint = volColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 3. Center Horizontal Scrub Numbers — clean floating numerals only (no shaded popup box)
        if (showSeekPreviewHud) {
            val outlineShadow = Shadow(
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
                    text = formatDuration(seekPreviewTargetMs),
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        shadow = outlineShadow
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "[ ${if (seekPreviewDeltaMs >= 0) "+" else ""}${seekPreviewDeltaMs / 1000}s ]",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        shadow = outlineShadow
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 4. Double-Tap Arc Ripple Overlay
        if (doubleTapRippleSide != null) {
            DoubleTapSeekArcOverlay(
                side = doubleTapRippleSide,
                accumulatedSec = accumulatedDoubleTapSec,
                modifier = Modifier.align(if (doubleTapRippleSide == "LEFT") Alignment.CenterStart else Alignment.CenterEnd)
            )
        }

        // 5. Active Zoom Indicator Pill
        if (abs(zoomScale - 1.0f) > 0.04f && showZoomFeedback) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = accentColor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 76.dp)
                    .clickable(onClick = onResetZoom)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = "Reset Zoom",
                        tint = onAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Zoom: ${(zoomScale * 100).roundToInt()}% • Reset",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onAccentColor
                    )
                }
            }
        }

        // 6. Hold Fast-Forward Indicator Pill
        AnimatedVisibility(
            visible = isFastForwarding,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 76.dp)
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
                    Text(
                        text = "${String.format(Locale.US, "%.1fX", fastForwardSpeed)} FAST-FORWARD >>",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // 7. Action Feedback Pill (e.g. "Skip +10s", "Subtitles Off", etc.)
        if (!actionFeedbackText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = LiquidGlassSurface,
                border = BorderStroke(1.dp, LiquidGlassBorder),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 72.dp)
            ) {
                Text(
                    text = actionFeedbackText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // 8. Portrait Center Transport Controls (Optional fallback cluster)
        if (showCenterTransport) {
            var playScaleTarget by remember { mutableFloatStateOf(1f) }
            val playScale by animateFloatAsState(
                targetValue = playScaleTarget,
                animationSpec = spring(stiffness = 500f),
                label = "centerPlayScale"
            )

            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasPreviousTrack) {
                    Surface(
                        onClick = onPreviousTrack,
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Video", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                Surface(
                    onClick = {
                        playScaleTarget = 0.88f
                        onPlayPauseClick()
                    },
                    shape = CircleShape,
                    color = hudGlassFill,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .size(68.dp)
                        .scale(playScale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                LaunchedEffect(playScaleTarget) {
                    if (playScaleTarget != 1f) {
                        delay(120L)
                        playScaleTarget = 1f
                    }
                }

                if (hasNextTrack) {
                    Surface(
                        onClick = onNextTrack,
                        shape = CircleShape,
                        color = hudGlassFill,
                        border = BorderStroke(1.dp, hudGlassBorder),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next Video", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}
