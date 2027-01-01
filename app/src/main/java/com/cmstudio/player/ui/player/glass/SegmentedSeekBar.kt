package com.cmstudio.player.ui.player.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cmstudio.player.player.IntroOutroSegment
import com.cmstudio.player.player.IntroSegmentKind
import com.cmstudio.player.ui.player.PlayerProgressState
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.theme.CinematicGlassColors

/**
 * Frosted glass video player seekbar supporting chapter-split capsule pills + vertical playhead bar
 * (`NORMAL` / `SEGMENTED`) as well as classic (`STANDARD`, `SLIM`, `THICK`, `WAVY`, `EXPRESSIVE`,
 * `DUAL_GLOW`, `PULSE_BAR`) styles, buffered ranges, chapter notches, and A-B loop overlays.
 */
@Composable
fun SegmentedSeekBar(
    progressState: PlayerProgressState,
    onSeekCommitted: (Long) -> Unit,
    modifier: Modifier = Modifier,
    seekbarStyle: String = "NORMAL",
    wavePhase: Float = 0f,
    segmentCount: Int = 16,
    segmentGap: Dp = 4.dp,
    barHeight: Dp = 10.dp,
    cornerRadius: Dp = 5.dp,
    playedColorTop: Color = Color(0xFFFFFFFF),
    playedColorBottom: Color = Color(0xFFF1F5F9),
    bufferedColor: Color = CinematicGlassColors.FrostedSeekTrackBuffered,
    unplayedColor: Color = CinematicGlassColors.FrostedSeekTrackUnplayed,
    unplayedBorderColor: Color = Color(0x33FFFFFF),
    cursorGlowColor: Color = CinematicGlassColors.FrostedSeekbarAccent,
    chapters: List<VideoChapterItem> = emptyList(),
    introOutroSegments: List<IntroOutroSegment> = emptyList(),
    onPreviewPositionChange: ((Long?) -> Unit)? = null,
    onScrubbingChange: ((Boolean) -> Unit)? = null,
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L
) {
    val haptic = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction = if (isDragging) dragFraction else progressState.progressFraction
    val bufferedFraction = progressState.bufferedFraction

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.28f else 1.0f,
        animationSpec = tween(durationMillis = 150),
        label = "thumbScale"
    )
    val trackScale by animateFloatAsState(
        targetValue = if (isDragging) 1.22f else 1.0f,
        animationSpec = tween(durationMillis = 150),
        label = "trackScale"
    )

    val latestOnSeekCommitted by androidx.compose.runtime.rememberUpdatedState(onSeekCommitted)
    val latestOnScrubbingChange by androidx.compose.runtime.rememberUpdatedState(onScrubbingChange)
    val latestOnPreviewPositionChange by androidx.compose.runtime.rememberUpdatedState(onPreviewPositionChange)
    val latestProgressState by androidx.compose.runtime.rememberUpdatedState(progressState)

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            if (isDragging) {
                isDragging = false
                latestOnScrubbingChange?.invoke(false)
                latestOnPreviewPositionChange?.invoke(null)
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val dur = latestProgressState.durationMs.coerceAtLeast(0L)
                    if (dur <= 0L) return@detectTapGestures
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val frac = (offset.x / w).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnSeekCommitted((frac * dur).toLong())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val dur = latestProgressState.durationMs.coerceAtLeast(0L)
                        if (dur <= 0L) return@detectHorizontalDragGestures
                        isDragging = true
                        latestOnScrubbingChange?.invoke(true)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragFraction = (offset.x / w).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnPreviewPositionChange?.invoke((dragFraction * dur).toLong())
                    },
                    onDragEnd = {
                        val wasDragging = isDragging
                        isDragging = false
                        latestOnScrubbingChange?.invoke(false)
                        latestOnPreviewPositionChange?.invoke(null)
                        if (!wasDragging) return@detectHorizontalDragGestures
                        val dur = latestProgressState.durationMs.coerceAtLeast(0L)
                        if (dur > 0L) {
                            latestOnSeekCommitted((dragFraction * dur).toLong())
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnScrubbingChange?.invoke(false)
                        latestOnPreviewPositionChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        val dur = latestProgressState.durationMs.coerceAtLeast(0L)
                        if (dur <= 0L || !isDragging) return@detectHorizontalDragGestures
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                        latestOnPreviewPositionChange?.invoke((dragFraction * dur).toLong())
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val centerY = h / 2f
        val normStyle = seekbarStyle.trim().uppercase()
        val dur = progressState.durationMs
        val activeEndX = (w * activeFraction.coerceIn(0f, 1f)).coerceIn(0f, w)
        val bufferedEndX = (w * bufferedFraction.coerceIn(0f, 1f)).coerceIn(0f, w)

        val isCapsuleStyle = normStyle == "NORMAL" || normStyle == "SEGMENTED"

        if (isCapsuleStyle) {
            val capsuleHeight = barHeight.coerceIn(8.dp, 13.dp).toPx() * trackScale
            val topY = centerY - capsuleHeight / 2f
            val crPx = minOf(cornerRadius.toPx(), capsuleHeight * 0.44f)
            val cornerRad = CornerRadius(crPx, crPx)
            val gapPx = segmentGap.coerceIn(2.dp, 8.dp).toPx()

            // Build chapter-aligned rounded capsules (or uniform blocks for SEGMENTED without chapters)
            val chapterBoundsPx: List<Pair<Float, Float>> = if (dur > 0L && chapters.size > 1) {
                val sortedStarts = chapters.drop(1)
                    .mapNotNull { ch -> if (ch.startMs in 1L until dur) (ch.startMs.toFloat() / dur.toFloat()) * w else null }
                    .distinct()
                    .sorted()
                val pts = listOf(0f) + sortedStarts + listOf(w)
                pts.zipWithNext { a, b ->
                    val halfGap = gapPx / 2f
                    val sx = if (a <= 0f) 0f else a + halfGap
                    val ex = if (b >= w) w else b - halfGap
                    sx to ex.coerceAtLeast(sx + 4f)
                }
            } else if (normStyle == "SEGMENTED") {
                val count = segmentCount.coerceIn(6, 20)
                val segW = ((w - gapPx * (count - 1)) / count).coerceAtLeast(3f)
                (0 until count).map { i ->
                    val sx = i * (segW + gapPx)
                    sx to (sx + segW).coerceAtMost(w)
                }
            } else {
                listOf(0f to w)
            }

            chapterBoundsPx.forEach { (sx, ex) ->
                val segW = (ex - sx).coerceAtLeast(2f)
                val segPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = sx,
                            top = topY,
                            right = ex,
                            bottom = topY + capsuleHeight,
                            cornerRadius = cornerRad
                        )
                    )
                }
                // Unplayed translucent frosted glass pill
                drawPath(path = segPath, color = unplayedColor)
                // Buffered range inside pill
                if (bufferedEndX > sx) {
                    val bufW = (minOf(ex, bufferedEndX) - sx).coerceAtLeast(0f)
                    clipPath(segPath) {
                        drawRect(
                            color = bufferedColor,
                            topLeft = Offset(sx, topY),
                            size = Size(bufW, capsuleHeight)
                        )
                    }
                }
                // Played bright white glass fill inside pill
                if (activeEndX > sx) {
                    val fillW = (minOf(ex, activeEndX) - sx).coerceAtLeast(0f)
                    clipPath(segPath) {
                        drawRect(
                            brush = Brush.verticalGradient(listOf(playedColorTop, playedColorBottom)),
                            topLeft = Offset(sx, topY),
                            size = Size(fillW, capsuleHeight)
                        )
                    }
                }
                // Subtle glass rim around capsule
                drawRoundRect(
                    color = unplayedBorderColor,
                    topLeft = Offset(sx, topY),
                    size = Size(segW, capsuleHeight),
                    cornerRadius = cornerRad,
                    style = Stroke(width = 0.85.dp.toPx())
                )
            }

            // Optional SponsorBlock / Intro-Outro segment accent bars above track
            if (dur > 0L && introOutroSegments.isNotEmpty()) {
                introOutroSegments.forEach { seg ->
                    val sx = w * (seg.startMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    val ex = w * (seg.endMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    if (ex > sx + 2f) {
                        val segColor = when (seg.kind) {
                            IntroSegmentKind.SPONSOR -> Color(0xFFF59E0B)
                            IntroSegmentKind.SELF_PROMO -> Color(0xFFFB7185)
                            IntroSegmentKind.INTERACTION -> Color(0xFFC084FC)
                            IntroSegmentKind.OUTRO, IntroSegmentKind.PREVIEW -> Color(0xFF38BDF8)
                            else -> Color(0xFF10B981)
                        }
                        drawLine(
                            color = segColor.copy(alpha = 0.9f),
                            start = Offset(sx, topY - 3.dp.toPx()),
                            end = Offset(ex, topY - 3.dp.toPx()),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Optional A-B loop range markers
            if (dur > 0L && (abLoopStartMs >= 0L || abLoopEndMs >= 0L)) {
                val loopColor = Color(0xFFFFB300)
                val startPx = if (abLoopStartMs >= 0L) w * (abLoopStartMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else null
                val endPx = if (abLoopEndMs >= 0L) w * (abLoopEndMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else null
                if (startPx != null && endPx != null && endPx > startPx) {
                    drawRect(
                        color = loopColor.copy(alpha = 0.26f),
                        topLeft = Offset(startPx, topY),
                        size = Size(endPx - startPx, capsuleHeight)
                    )
                }
                startPx?.let { sx ->
                    drawLine(
                        color = loopColor,
                        start = Offset(sx, centerY - capsuleHeight * 0.7f),
                        end = Offset(sx, centerY + capsuleHeight * 0.7f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                endPx?.let { ex ->
                    drawLine(
                        color = loopColor,
                        start = Offset(ex, centerY - capsuleHeight * 0.7f),
                        end = Offset(ex, centerY + capsuleHeight * 0.7f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Chapter tick notches (kept clean at chapter splits)
            if (dur > 0L && chapters.size > 1) {
                chapters.drop(1).forEach { ch ->
                    if (ch.startMs in 1L until dur) {
                        val cx = w * (ch.startMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        drawLine(
                            color = Color.Black.copy(alpha = 0.25f),
                            start = Offset(cx, centerY - 2.dp.toPx()),
                            end = Offset(cx, centerY + 2.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }

            // Vertical Capsule Playhead Scrubber Bar (matching high-contrast reference handle)
            val pillW = (4.dp * thumbScale).toPx()
            val pillH = (capsuleHeight * 1.72f).coerceAtLeast(16.dp.toPx())
            val pillX = activeEndX.coerceIn(pillW / 2f, (w - pillW / 2f).coerceAtLeast(pillW / 2f))
            val pillLeft = pillX - pillW / 2f
            val pillTop = centerY - pillH / 2f
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = Offset(pillLeft - 1.dp.toPx(), pillTop - 1.dp.toPx()),
                size = Size(pillW + 2.dp.toPx(), pillH + 2.dp.toPx()),
                cornerRadius = CornerRadius((pillW + 2.dp.toPx()) / 2f, (pillW + 2.dp.toPx()) / 2f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
            )
            return@Canvas
        }

        // Line-based styles: STANDARD, SLIM, THICK, WAVY, EXPRESSIVE, DUAL_GLOW, PULSE_BAR
        if (normStyle == "PULSE_BAR") {
            if (w <= 0f || h <= 0f) return@Canvas
            val barCount = 44
            val step = w / barCount.toFloat()
            val barW = (step * 0.56f).coerceAtLeast(2f)
            val maxBarH = (h * 0.85f).coerceAtLeast(1f)
            val minBarH = 4f.coerceAtMost(maxBarH)
            for (i in 0 until barCount) {
                val frac = i / barCount.toFloat()
                val amp = 0.32f + 0.65f * kotlin.math.abs(kotlin.math.sin(frac * 14f + wavePhase * 0.45f))
                val barH = (h * 0.72f * amp).coerceIn(minBarH, maxBarH)
                val x = i * step + (step - barW) / 2f
                val c = when {
                    x <= activeEndX -> playedColorTop
                    x <= bufferedEndX -> bufferedColor
                    else -> unplayedColor
                }
                drawRoundRect(
                    color = c,
                    topLeft = Offset(x, centerY - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        } else {
            val baseThickness = when (normStyle) {
                "SLIM" -> 2.5.dp.toPx()
                "THICK" -> 9.dp.toPx()
                "EXPRESSIVE" -> 6.dp.toPx()
                else -> 4.dp.toPx()
            }
            val trackThickness = baseThickness * trackScale

            drawLine(
                color = unplayedColor,
                start = Offset(0f, centerY),
                end = Offset(w, centerY),
                strokeWidth = trackThickness,
                cap = StrokeCap.Round
            )
            if (bufferedEndX > 0f) {
                drawLine(
                    color = bufferedColor,
                    start = Offset(0f, centerY),
                    end = Offset(bufferedEndX, centerY),
                    strokeWidth = trackThickness,
                    cap = StrokeCap.Round
                )
            }
            if (activeEndX > 0f) {
                if (normStyle == "DUAL_GLOW") {
                    drawLine(
                        color = cursorGlowColor.copy(alpha = 0.35f),
                        start = Offset(0f, centerY),
                        end = Offset(activeEndX, centerY),
                        strokeWidth = trackThickness * 2.4f,
                        cap = StrokeCap.Round
                    )
                }
                if ((normStyle == "WAVY" || normStyle == "EXPRESSIVE") && activeEndX > 4f) {
                    val wavePath = Path()
                    val amp = if (normStyle == "WAVY") 3.4.dp.toPx() else 2.2.dp.toPx()
                    wavePath.moveTo(0f, centerY)
                    var x = 0f
                    while (x <= activeEndX) {
                        wavePath.lineTo(x, centerY + kotlin.math.sin((x * 0.085f) + wavePhase) * amp)
                        x += 3f
                    }
                    drawPath(
                        path = wavePath,
                        brush = Brush.linearGradient(listOf(playedColorTop, playedColorBottom)),
                        style = Stroke(width = trackThickness, cap = StrokeCap.Round)
                    )
                } else {
                    drawLine(
                        brush = Brush.linearGradient(listOf(playedColorTop, playedColorBottom)),
                        start = Offset(0f, centerY),
                        end = Offset(activeEndX, centerY),
                        strokeWidth = trackThickness,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        if (dur > 0L && introOutroSegments.isNotEmpty()) {
            introOutroSegments.forEach { seg ->
                val sx = w * (seg.startMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                val ex = w * (seg.endMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                if (ex > sx + 2f) {
                    val segColor = when (seg.kind) {
                        IntroSegmentKind.SPONSOR -> Color(0xFFF59E0B)
                        IntroSegmentKind.SELF_PROMO -> Color(0xFFFB7185)
                        IntroSegmentKind.INTERACTION -> Color(0xFFC084FC)
                        IntroSegmentKind.OUTRO, IntroSegmentKind.PREVIEW -> Color(0xFF38BDF8)
                        else -> Color(0xFF10B981)
                    }
                    drawLine(
                        color = segColor.copy(alpha = 0.85f),
                        start = Offset(sx, centerY - 6.dp.toPx()),
                        end = Offset(ex, centerY - 6.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        if (dur > 0L && (abLoopStartMs >= 0L || abLoopEndMs >= 0L)) {
            val loopColor = Color(0xFFFFB300)
            val startPx = if (abLoopStartMs >= 0L) w * (abLoopStartMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else null
            val endPx = if (abLoopEndMs >= 0L) w * (abLoopEndMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else null
            startPx?.let { sx ->
                drawLine(loopColor, Offset(sx, centerY - 5.dp.toPx()), Offset(sx, centerY + 5.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
            endPx?.let { ex ->
                drawLine(loopColor, Offset(ex, centerY - 5.dp.toPx()), Offset(ex, centerY + 5.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        if (dur > 0L && chapters.size > 1) {
            chapters.drop(1).forEach { ch ->
                if (ch.startMs in 1L until dur) {
                    val cx = w * (ch.startMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    drawLine(
                        color = Color.Black.copy(alpha = 0.55f),
                        start = Offset(cx, centerY - 3.5.dp.toPx()),
                        end = Offset(cx, centerY + 3.5.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
        }

        val thumbRadius = 6.dp.toPx() * thumbScale
        drawCircle(
            color = cursorGlowColor.copy(alpha = 0.30f),
            radius = thumbRadius * 1.45f,
            center = Offset(activeEndX, centerY)
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(activeEndX, centerY)
        )
        drawCircle(
            color = playedColorBottom,
            radius = thumbRadius * 0.45f,
            center = Offset(activeEndX, centerY)
        )
    }
}
