package com.cmstudio.player.ui.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

object MusicVisualizerCatalog {
    val styles: List<Pair<String, String>> = listOf(
        "WAVE" to "Wave",
        "ONEUI_WAVE" to "OneUI Ribbon",
        "BARS" to "Bars",
        "RING" to "Pulse Ring",
        "BLOB" to "Blob",
        "GALAXY" to "Galaxy",
        "CUBOID" to "Cuboid",
        "PARTICLES" to "Particles",
        "OFF" to "Off"
    )

    val validIds: Set<String> = styles.map { it.first }.toSet()

    fun normalizeStyle(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validIds) upper else "WAVE"
    }
}

/**
 * Compact 3-4 bar equalizer indicator for active track rows and mini-player strips.
 */
@Composable
fun MiniAudioVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    barCount: Int = 3,
    barWidth: Dp = 2.5.dp,
    barSpacing: Dp = 2.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mini_audio_visualizer")
    val b1Target by if (isPlaying) {
        infiniteTransition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
            label = "b1"
        )
    } else remember { mutableFloatStateOf(0.28f) }
    val b2Target by if (isPlaying) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(610, easing = LinearEasing), RepeatMode.Reverse),
            label = "b2"
        )
    } else remember { mutableFloatStateOf(0.58f) }
    val b3Target by if (isPlaying) {
        infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.86f,
            animationSpec = infiniteRepeatable(tween(390, easing = LinearEasing), RepeatMode.Reverse),
            label = "b3"
        )
    } else remember { mutableFloatStateOf(0.26f) }
    val b4Target by if (isPlaying) {
        infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
            label = "b4"
        )
    } else remember { mutableFloatStateOf(0.42f) }

    val heights = listOf(
        animateFloatAsState(b1Target, label = "h1").value,
        animateFloatAsState(b2Target, label = "h2").value,
        animateFloatAsState(b3Target, label = "h3").value,
        animateFloatAsState(b4Target, label = "h4").value
    )

    Canvas(modifier = modifier) {
        val count = barCount.coerceIn(2, 4)
        val widthPx = barWidth.toPx()
        val gapPx = barSpacing.toPx()
        val totalW = count * widthPx + (count - 1) * gapPx
        val startX = (size.width - totalW) / 2f
        val radius = CornerRadius(widthPx / 2f, widthPx / 2f)
        for (i in 0 until count) {
            val frac = heights[i % heights.size].coerceIn(0.16f, 1f)
            val barH = size.height * frac
            drawRoundRect(
                color = color,
                topLeft = Offset(startX + i * (widthPx + gapPx), size.height - barH),
                size = Size(widthPx, barH),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Multi-style canvas spectrum & harmonic audio visualizer for the Music Now Playing screen.
 */
@Composable
fun MusicAudioVisualizerCanvas(
    style: String,
    isPlaying: Boolean,
    wavePhase: Float,
    spectrumBands: FloatArray,
    modifier: Modifier = Modifier
) {
    val normStyle = MusicVisualizerCatalog.normalizeStyle(style)
    if (normStyle == "OFF") return

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val hasLiveFft = spectrumBands.isNotEmpty() && spectrumBands.any { it > 0.02f }
    val lowEnd = (spectrumBands.size / 4).coerceAtLeast(1)
    val midEnd = ((spectrumBands.size * 5) / 8).coerceAtLeast(lowEnd)
    fun avgRange(from: Int, toExclusive: Int): Float {
        val safeEnd = toExclusive.coerceAtMost(spectrumBands.size)
        if (from >= safeEnd) return 0f
        var sum = 0f
        for (i in from until safeEnd) sum += spectrumBands[i]
        return sum / (safeEnd - from)
    }
    val lowEnergy = if (hasLiveFft) avgRange(0, lowEnd) else 0.45f
    val midEnergy = if (hasLiveFft && lowEnd < spectrumBands.size) avgRange(lowEnd, midEnd) else 0.40f
    val highEnergy = if (hasLiveFft && midEnd < spectrumBands.size) avgRange(midEnd, spectrumBands.size) else 0.35f
    val liveEnergy = if (hasLiveFft) avgRange(0, spectrumBands.size) else 0f

    val targetHeight = when (normStyle) {
        "GALAXY", "BLOB", "CUBOID", "PARTICLES" -> 58.dp
        else -> 44.dp
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(targetHeight)
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        when (normStyle) {
            "BARS" -> {
                val bars = 24
                val step = w / bars
                for (i in 0 until bars) {
                    val amp = if (isPlaying) {
                        val sim = 0.22f + 0.65f * abs(
                            sin(wavePhase + i * 0.45f) * 0.7f + cos(wavePhase * 1.3f - i * 0.28f) * 0.3f
                        )
                        val band = if (hasLiveFft) spectrumBands[i.coerceIn(0, spectrumBands.lastIndex)] else sim
                        (0.18f + 0.80f * band).coerceIn(0.14f, 0.98f)
                    } else 0.14f
                    val barH = h * amp
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(primaryColor, secondaryColor)),
                        topLeft = Offset(i * step + step * 0.2f, cy - barH / 2f),
                        size = Size(step * 0.56f, barH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }

            "RING" -> {
                val pulseBoost = if (liveEnergy > 0.01f) liveEnergy * 7f else 3.2f
                for (r in 1..4) {
                    val rad = (10f + r * 5f) + if (isPlaying) pulseBoost * sin(wavePhase + r) else 0f
                    drawCircle(
                        color = primaryColor.copy(alpha = (0.72f - r * 0.12f).coerceIn(0.16f, 0.85f)),
                        radius = rad.coerceAtLeast(4f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.6f)
                    )
                }
            }

            "ONEUI_WAVE" -> {
                val layers = listOf(
                    Triple(secondaryColor.copy(alpha = 0.42f), 1.0f + lowEnergy * 0.45f, 0f),
                    Triple(tertiaryColor.copy(alpha = 0.45f), 0.9f + midEnergy * 0.42f, 1.7f),
                    Triple(primaryColor.copy(alpha = 0.72f), 0.8f + highEnergy * 0.40f, 3.4f)
                )
                val pts = 44
                layers.forEachIndexed { idx, (tone, gain, offset) ->
                    val path = Path()
                    val baseLine = h * 0.86f
                    path.moveTo(0f, baseLine)
                    for (i in 0..pts) {
                        val t = i / pts.toFloat()
                        val x = t * w
                        val env = sin(t * PI).toFloat()
                        val mod = if (isPlaying) {
                            (0.45f + 0.55f * abs(sin(wavePhase * (1.2f + idx * 0.22f) + t * 7.2f + offset))) * gain
                        } else 0.14f
                        val peak = (h * 0.68f) * env * mod.coerceIn(0.12f, 1.0f)
                        path.lineTo(x, (baseLine - peak).coerceAtLeast(2f))
                    }
                    path.lineTo(w, baseLine)
                    path.close()
                    drawPath(path = path, color = tone)
                }
            }

            "BLOB" -> {
                val path = Path()
                val vertices = 40
                val baseR = minOf(w, h) * 0.34f
                val pulse = if (isPlaying) (1f + lowEnergy * 0.38f + 0.12f * sin(wavePhase * 1.4f)) else 0.9f
                for (i in 0..vertices) {
                    val angle = (i.toFloat() / vertices) * (2f * PI.toFloat())
                    val band = if (spectrumBands.isNotEmpty()) spectrumBands[(i * spectrumBands.size / vertices).coerceIn(0, spectrumBands.lastIndex)] else 0f
                    val ripple = if (isPlaying) {
                        sin(angle * 3f + wavePhase * 1.8f) * (3.5f + band * 9f) +
                            cos(angle * 5f - wavePhase * 1.1f) * (2.2f + midEnergy * 6f)
                    } else 0f
                    val r = (baseR * pulse + ripple).coerceIn(6f, h * 0.48f)
                    val px = cx + cos(angle) * r * 1.45f
                    val py = cy + sin(angle) * r
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.65f), secondaryColor.copy(alpha = 0.25f)),
                        center = Offset(cx, cy),
                        radius = baseR * 2f
                    )
                )
                drawPath(path = path, color = primaryColor, style = Stroke(width = 2.6f))
            }

            "GALAXY" -> {
                val stars = 48
                val arms = 3
                val spreadX = w * 0.42f
                val spreadY = h * 0.42f
                for (i in 0 until stars) {
                    val frac = i / stars.toFloat()
                    val armAngle = (i % arms) * ((2f * PI.toFloat()) / arms)
                    val spin = if (isPlaying) wavePhase * (0.65f + lowEnergy * 0.55f) else 0.4f
                    val theta = armAngle + frac * 5.2f + spin
                    val radial = (0.14f + frac * 0.86f)
                    val sx = cx + cos(theta) * spreadX * radial
                    val sy = cy + sin(theta) * spreadY * radial * 0.72f
                    val band = if (spectrumBands.isNotEmpty()) spectrumBands[i % spectrumBands.size] else 0f
                    val dotR = (1.6f + (if (hasLiveFft) band else midEnergy) * 3.4f).coerceIn(1.4f, 5.2f)
                    val dotColor = when (i % 3) {
                        0 -> primaryColor
                        1 -> secondaryColor
                        else -> tertiaryColor
                    }
                    drawCircle(
                        color = dotColor.copy(alpha = (0.45f + (1f - frac) * 0.50f).coerceIn(0.25f, 0.95f)),
                        radius = dotR,
                        center = Offset(sx, sy)
                    )
                }
            }

            "CUBOID" -> {
                val cols = 12
                val blockW = (w / cols) * 0.52f
                val step = w / cols
                for (i in 0 until cols) {
                    val idx = (i * 2).coerceIn(0, spectrumBands.lastIndex)
                    val amp = if (isPlaying) {
                        val sim = 0.30f + 0.60f * abs(sin(wavePhase * 1.2f + i * 0.55f))
                        val v = if (hasLiveFft) spectrumBands[idx] else sim
                        v.coerceIn(0.18f, 0.96f)
                    } else 0.20f
                    val cubeH = (h * 0.72f) * amp
                    val x = i * step + (step - blockW) * 0.35f
                    val topY = h - 6f - cubeH
                    val depth = 6f
                    drawRect(
                        color = primaryColor.copy(alpha = 0.88f),
                        topLeft = Offset(x, topY),
                        size = Size(blockW, cubeH)
                    )
                    val sidePath = Path().apply {
                        moveTo(x + blockW, topY)
                        lineTo(x + blockW + depth, topY - depth)
                        lineTo(x + blockW + depth, topY + cubeH - depth)
                        lineTo(x + blockW, topY + cubeH)
                        close()
                    }
                    drawPath(sidePath, color = secondaryColor.copy(alpha = 0.68f))
                    val capPath = Path().apply {
                        moveTo(x, topY)
                        lineTo(x + depth, topY - depth)
                        lineTo(x + blockW + depth, topY - depth)
                        lineTo(x + blockW, topY)
                        close()
                    }
                    drawPath(capPath, color = tertiaryColor.copy(alpha = 0.82f))
                }
            }

            "PARTICLES" -> {
                val count = 28
                for (i in 0 until count) {
                    val seed = i / count.toFloat()
                    val t = if (isPlaying) ((wavePhase * 0.28f + seed * 3.1f) % 1f) else seed
                    val angle = (seed * 2f * PI.toFloat()) + (if (isPlaying) sin(wavePhase + i) * 0.25f else 0f)
                    val burst = exp(-t * 1.1) * (1f + highEnergy * 0.9f)
                    val dist = t * (w * 0.44f)
                    val px = cx + cos(angle) * dist
                    val py = cy + sin(angle) * (h * 0.40f) * t
                    val pSize = (2.0f + burst.toFloat() * 3.0f).coerceIn(1.4f, 5.5f)
                    val alpha = ((1f - t) * 0.9f).coerceIn(0.08f, 0.92f)
                    drawCircle(
                        color = (if (i % 2 == 0) primaryColor else secondaryColor).copy(alpha = alpha),
                        radius = pSize,
                        center = Offset(px, py)
                    )
                }
            }

            else -> {
                val path = Path()
                val pts = 48
                val gain = if (liveEnergy > 0.01f) (0.35f + liveEnergy * 0.45f).coerceAtMost(0.48f) else 0.40f
                for (i in 0..pts) {
                    val x = (i / pts.toFloat()) * w
                    val env = sin((i / pts.toFloat()) * PI).toFloat()
                    val fftMod = spectrumBands[(i / 2).coerceIn(0, spectrumBands.lastIndex)]
                    val ampScale = if (fftMod > 0.02f) (0.5f + fftMod) else 1.0f
                    val y = cy + (if (isPlaying) sin(wavePhase * 1.5f + i * 0.35f) * (h * gain) * env * ampScale else 0f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = primaryColor,
                    style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
