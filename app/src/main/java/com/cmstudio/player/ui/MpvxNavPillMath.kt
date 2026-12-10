package com.cmstudio.player.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.round

/**
 * Pure geometry and gesture math for the floating expandable bottom navigation pill.
 */
internal object MpvxNavPillMath {

    enum class DragSlopDecision { UNDECIDED, HORIZONTAL, VERTICAL }

    fun classifyDragSlop(absDx: Float, absDy: Float, touchSlopPx: Float): DragSlopDecision {
        if (!absDx.isFinite() || !absDy.isFinite()) return DragSlopDecision.VERTICAL
        val slop = touchSlopPx.coerceAtLeast(1f)
        return when {
            absDx >= slop && absDx > absDy -> DragSlopDecision.HORIZONTAL
            absDy >= slop -> DragSlopDecision.VERTICAL
            else -> DragSlopDecision.UNDECIDED
        }
    }

    fun contentXFromViewport(
        viewportX: Float,
        scrollOffsetPx: Float,
        viewportSizePx: Float,
        isRtl: Boolean
    ): Float {
        if (!viewportX.isFinite()) return 0f
        val scroll = scrollOffsetPx.takeIf { it.isFinite() } ?: 0f
        val viewport = viewportSizePx.takeIf { it.isFinite() } ?: 0f
        val logicalX = if (isRtl) viewport - viewportX else viewportX
        return logicalX + scroll
    }

    fun fractionalTabIndexAtX(x: Float, tabCenters: List<Float>, isRtl: Boolean = false): Float {
        if (tabCenters.size <= 1) return 0f
        val query = if (isRtl) tabCenters.first() + tabCenters.last() - x else x
        if (query <= tabCenters.first()) return 0f
        if (query >= tabCenters.last()) return tabCenters.lastIndex.toFloat()
        val upper = tabCenters.indexOfFirst { it >= query }.coerceAtLeast(1)
        val span = (tabCenters[upper] - tabCenters[upper - 1]).coerceAtLeast(0.001f)
        return (upper - 1) + ((query - tabCenters[upper - 1]) / span).coerceIn(0f, 1f)
    }

    fun nearestTabIndex(position: Float, tabCount: Int): Int {
        if (tabCount <= 1) return 0
        return position.takeIf { it.isFinite() }?.let { round(it).toInt() }?.coerceIn(0, tabCount - 1) ?: 0
    }

    fun flingTargetIndex(
        position: Float,
        velocityPxPerSec: Float,
        tabCount: Int,
        isRtl: Boolean = false,
        thresholdPxPerSec: Float = 360f
    ): Int {
        val nearest = nearestTabIndex(position, tabCount)
        if (!velocityPxPerSec.isFinite() || abs(velocityPxPerSec) < thresholdPxPerSec) return nearest
        val dir = if (isRtl) -velocityPxPerSec else velocityPxPerSec
        return (nearest + if (dir > 0f) 1 else -1).coerceIn(0, (tabCount - 1).coerceAtLeast(0))
    }

    fun autoScrollDelta(lensCenterPx: Float, scrollPx: Float, viewportPx: Float, marginPx: Float): Float {
        if (viewportPx <= 0f || !lensCenterPx.isFinite()) return 0f
        val margin = marginPx.coerceAtMost(viewportPx / 2f)
        val left = scrollPx + margin
        val right = scrollPx + viewportPx - margin
        return when {
            lensCenterPx > right -> lensCenterPx - right
            lensCenterPx < left -> lensCenterPx - left
            else -> 0f
        }
    }
}

/**
 * Attaches horizontal drag-to-switch gesture handling on [PointerEventPass.Initial] so dragging
 * across the bottom pill slides the selection lens directly under the finger before switching tabs.
 */
internal fun Modifier.mpvxNavPillDragGesture(
    tabCount: Int,
    selectedIndex: Int,
    isRtl: Boolean,
    tabCenters: () -> List<Float>,
    scrollState: ScrollState? = null,
    onDragPosition: (Float?) -> Unit,
    onHoverChanged: (Int) -> Unit,
    onRelease: (Int) -> Unit
): Modifier = pointerInput(tabCount, selectedIndex, isRtl) {
    if (tabCount <= 1) return@pointerInput
    val flingThresholdPx = 300.dp.toPx()
    val autoScrollMarginPx = 56.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val centers = tabCenters()
        val startScroll = scrollState?.value?.toFloat() ?: 0f
        val startCenter = MpvxNavPillMath.contentXFromViewport(
            viewportX = down.position.x,
            scrollOffsetPx = startScroll,
            viewportSizePx = scrollState?.viewportSize?.toFloat() ?: 0f,
            isRtl = isRtl
        )
        var lastScroll = startScroll
        val slop = viewConfiguration.touchSlop
        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        var hovered = selectedIndex
        var totalDelta = 0f

        fun updateLens(deltaX: Float) {
            val curScroll = scrollState?.value?.toFloat() ?: lastScroll
            totalDelta += (if (isRtl) -deltaX else deltaX) + (curScroll - lastScroll)
            lastScroll = curScroll
            // startCenter + totalDelta is already in logical [tab0 .. tabLast] content coordinates.
            var pos = MpvxNavPillMath.fractionalTabIndexAtX(startCenter + totalDelta, centers, isRtl = false)
            onDragPosition(pos)
            keepPillLensVisible(scrollState, pos, centers, autoScrollMarginPx)
            val afterScroll = scrollState?.value?.toFloat() ?: lastScroll
            val scrollDiff = afterScroll - lastScroll
            if (scrollDiff != 0f) {
                totalDelta += scrollDiff
                lastScroll = afterScroll
                pos = MpvxNavPillMath.fractionalTabIndexAtX(startCenter + totalDelta, centers, isRtl = false)
                onDragPosition(pos)
            }
            val now = MpvxNavPillMath.nearestTabIndex(pos, tabCount)
            if (now != hovered) {
                hovered = now
                onHoverChanged(now)
            }
        }

        var dragging = false
        while (!dragging) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!change.pressed || change.isConsumed) return@awaitEachGesture
            tracker.addPosition(change.uptimeMillis, change.position)
            val dx = change.position.x - down.position.x
            val dy = change.position.y - down.position.y
            when (MpvxNavPillMath.classifyDragSlop(abs(dx), abs(dy), slop)) {
                MpvxNavPillMath.DragSlopDecision.UNDECIDED -> Unit
                MpvxNavPillMath.DragSlopDecision.VERTICAL -> return@awaitEachGesture
                MpvxNavPillMath.DragSlopDecision.HORIZONTAL -> {
                    dragging = true
                    change.consume()
                    updateLens(dx - if (dx > 0f) slop else -slop)
                }
            }
        }

        var released = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    change.consume()
                    released = true
                    break
                }
                val deltaX = change.positionChange().x
                change.consume()
                if (deltaX != 0f) updateLens(deltaX)
            }
        } finally {
            val velocityX = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
            val finalScroll = scrollState?.value?.toFloat() ?: lastScroll
            val finalDelta = totalDelta + (finalScroll - lastScroll)
            val releasePos = MpvxNavPillMath.fractionalTabIndexAtX(startCenter + finalDelta, centers, isRtl = false)
            onDragPosition(null)
            if (released) {
                val target = MpvxNavPillMath.flingTargetIndex(
                    position = releasePos,
                    velocityPxPerSec = velocityX,
                    tabCount = tabCount,
                    isRtl = isRtl,
                    thresholdPxPerSec = flingThresholdPx
                )
                onHoverChanged(target)
                onRelease(target)
            } else {
                onHoverChanged(selectedIndex)
            }
        }
    }
}

private fun keepPillLensVisible(
    scrollState: ScrollState?,
    position: Float,
    centers: List<Float>,
    marginPx: Float
) {
    if (scrollState == null || scrollState.maxValue <= 0 || centers.isEmpty()) return
    val floor = position.toInt().coerceIn(0, centers.lastIndex)
    val ceil = (floor + 1).coerceAtMost(centers.lastIndex)
    val fraction = (position - floor).coerceIn(0f, 1f)
    val lensCenter = centers[floor] + (centers[ceil] - centers[floor]) * fraction
    val shift = MpvxNavPillMath.autoScrollDelta(
        lensCenterPx = lensCenter,
        scrollPx = scrollState.value.toFloat(),
        viewportPx = scrollState.viewportSize.toFloat(),
        marginPx = marginPx
    )
    if (shift != 0f) scrollState.dispatchRawDelta(shift)
}
