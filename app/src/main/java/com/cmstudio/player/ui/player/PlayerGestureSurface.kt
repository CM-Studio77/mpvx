package com.cmstudio.player.ui.player

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Locked drag axis for player pointer disambiguation.
 */
enum class DragAxisLock {
    NONE,
    HORIZONTAL_SEEK,
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME,
    SUB_SEEK_H,
    SUB_MOVE_V,
    EDGE_DRAWER,
    CENTER_UP,
    UP_QUEUE,
    IGNORED
}

/**
 * Exclusive visibility state for transient drag HUDs so horizontal seek and vertical
 * brightness/volume indicators never appear simultaneously.
 */
data class GestureHudVisibility(
    val showBrightnessHud: Boolean,
    val showVolumeHud: Boolean,
    val showSeekPreviewHud: Boolean
)

fun resolvePrimaryDragAxis(
    dx: Float,
    dy: Float,
    minThresholdPx: Float = 24f,
    dominanceRatio: Float = 1.4f
): String? {
    val absDx = abs(dx)
    val absDy = abs(dy)
    return when {
        absDx > minThresholdPx && absDx > absDy * dominanceRatio -> "H"
        absDy > minThresholdPx && absDy > absDx * dominanceRatio -> "V"
        else -> null
    }
}

fun resolveVerticalGestureSideLock(
    startX: Float,
    screenWidth: Float,
    volumeOnRight: Boolean,
    brightnessEnabled: Boolean,
    volumeEnabled: Boolean
): DragAxisLock {
    val isLeftHalf = startX < (screenWidth * 0.5f)
    val isVolumeSide = if (volumeOnRight) !isLeftHalf else isLeftHalf
    return if (isVolumeSide) {
        if (volumeEnabled) DragAxisLock.VERTICAL_VOLUME else DragAxisLock.IGNORED
    } else {
        if (brightnessEnabled) DragAxisLock.VERTICAL_BRIGHTNESS else DragAxisLock.IGNORED
    }
}

fun resolveExclusiveHudVisibility(
    axisLock: DragAxisLock,
    showVbHudPref: Boolean,
    showSeekHudPref: Boolean
): GestureHudVisibility = when (axisLock) {
    DragAxisLock.VERTICAL_BRIGHTNESS -> GestureHudVisibility(
        showBrightnessHud = showVbHudPref,
        showVolumeHud = false,
        showSeekPreviewHud = false
    )
    DragAxisLock.VERTICAL_VOLUME -> GestureHudVisibility(
        showBrightnessHud = false,
        showVolumeHud = showVbHudPref,
        showSeekPreviewHud = false
    )
    DragAxisLock.HORIZONTAL_SEEK -> GestureHudVisibility(
        showBrightnessHud = false,
        showVolumeHud = false,
        showSeekPreviewHud = showSeekHudPref
    )
    else -> GestureHudVisibility(
        showBrightnessHud = false,
        showVolumeHud = false,
        showSeekPreviewHud = false
    )
}

/**
 * Modern Cinema Player Gesture Surface.
 *
 * Implements 280ms debounced gesture disambiguation so single-tap HUD toggles never clash
 * with double-tap seeks. Handles strict axis-locked vertical swipes (Brightness & Volume
 * respecting [volumeOnRight] with dead-zones), horizontal scrubbing, pinch-to-zoom,
 * hold fast-forward, and an edge exclusion slop (24dp) to respect Android system gestures.
 */
@Composable
fun PlayerGestureSurface(
    modifier: Modifier = Modifier,
    isLocked: Boolean = false,
    isAnySheetOpen: Boolean = false,
    allowGesturesInPanels: Boolean = false,
    volumeGestureEnabled: Boolean = true,
    brightnessGestureEnabled: Boolean = true,
    volumeOnRight: Boolean = true,
    seekGestureEnabled: Boolean = true,
    pinchToZoomEnabled: Boolean = true,
    longPressFastForwardEnabled: Boolean = true,
    doubleTapSeekSeconds: Int = 10,
    doubleTapCenterPlayPause: Boolean = false,
    singleTapPlayPause: Boolean = false,
    volumeBoostCap: Int = 200,
    currentVolume: Float = 100f,
    currentBrightness: Float = 0.7f,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    zoomScale: Float = 1.0f,
    panOffsetX: Float = 0f,
    panOffsetY: Float = 0f,
    fastForwardSpeed: Float = 2.0f,
    normalSpeed: Float = 1.0f,
    onToggleControls: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onDoubleTapSeek: (isForward: Boolean, deltaSec: Int) -> Unit,
    onSeekCommitted: (Long) -> Unit,
    onSeekPreview: (deltaMs: Long, targetMs: Long) -> Unit,
    onDismissSeekPreview: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onShowVolumeHud: (Boolean) -> Unit,
    onShowBrightnessHud: (Boolean) -> Unit,
    onZoomPanChange: (Float, Float, Float) -> Unit,
    onFastForwardChange: (isFastForwarding: Boolean, targetSpeed: Float) -> Unit,
    onOpenQueueSheet: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val edgeSlopPx = with(density) { 24.dp.toPx() }
    val topDeadZonePx = with(density) { 44.dp.toPx() }
    val bottomDeadZonePx = with(density) { 36.dp.toPx() }

    val latestLocked by rememberUpdatedState(isLocked)
    val latestSheetOpen by rememberUpdatedState(isAnySheetOpen)
    val latestAllowPanels by rememberUpdatedState(allowGesturesInPanels)
    val latestVolEnabled by rememberUpdatedState(volumeGestureEnabled)
    val latestBrightEnabled by rememberUpdatedState(brightnessGestureEnabled)
    val latestVolOnRight by rememberUpdatedState(volumeOnRight)
    val latestSeekEnabled by rememberUpdatedState(seekGestureEnabled)
    val latestPinchEnabled by rememberUpdatedState(pinchToZoomEnabled)
    val latestLongPressEnabled by rememberUpdatedState(longPressFastForwardEnabled)
    val latestSeekSec by rememberUpdatedState(doubleTapSeekSeconds)
    val latestCenterPP by rememberUpdatedState(doubleTapCenterPlayPause)
    val latestSingleTapPP by rememberUpdatedState(singleTapPlayPause)
    val latestVolCap by rememberUpdatedState(volumeBoostCap)
    val latestCurrentVol by rememberUpdatedState(currentVolume)
    val latestCurrentBright by rememberUpdatedState(currentBrightness)
    val latestPosMs by rememberUpdatedState(currentPositionMs)
    val latestDurMs by rememberUpdatedState(durationMs)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPanX by rememberUpdatedState(panOffsetX)
    val latestPanY by rememberUpdatedState(panOffsetY)
    val latestFfSpeed by rememberUpdatedState(fastForwardSpeed)
    val latestNormSpeed by rememberUpdatedState(normalSpeed)

    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }
    var lastTapUpTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var lastSeekTimeMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier.pointerInput(isLocked, isAnySheetOpen, allowGesturesInPanels) {
            if (latestLocked) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Main)
                    down.consume()
                    val downTime = SystemClock.uptimeMillis()
                    while (true) {
                        val ev = awaitPointerEvent(pass = PointerEventPass.Main)
                        val active = ev.changes.filter { it.pressed }
                        ev.changes.forEach { it.consume() }
                        if (active.isEmpty()) break
                    }
                    if (SystemClock.uptimeMillis() - downTime < 300L) {
                        onToggleControls()
                    }
                }
                return@pointerInput
            }

            if (latestSheetOpen && !latestAllowPanels) {
                return@pointerInput
            }

            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Main)
                val downTime = SystemClock.uptimeMillis()
                val startPos = down.position
                val screenWidth = size.width.toFloat().coerceAtLeast(1f)
                val screenHeight = size.height.toFloat().coerceAtLeast(1f)

                val isInSideEdgeSlop = startPos.x < edgeSlopPx || startPos.x > (screenWidth - edgeSlopPx)
                val isInVerticalDeadZone = startPos.y < topDeadZonePx || startPos.y > (screenHeight - bottomDeadZonePx)

                val timeSinceLastUp = downTime - lastTapUpTimeMs
                val timeSinceLastSeek = downTime - lastSeekTimeMs
                val dxFromLastTap = startPos.x - lastTapPos.x
                val dyFromLastTap = startPos.y - lastTapPos.y
                val distFromLastTap = sqrt(dxFromLastTap * dxFromLastTap + dyFromLastTap * dyFromLastTap)

                var isConsecutiveTapCandidate = (pendingSingleTapJob != null && timeSinceLastUp < 280L && distFromLastTap < 220f) ||
                    (timeSinceLastSeek < 450L && distFromLastTap < 220f)

                if (isConsecutiveTapCandidate) {
                    pendingSingleTapJob?.cancel()
                    pendingSingleTapJob = null
                }

                var isDragging = false
                var isZooming = false
                var isFastForwarding = false
                var dragAxisLock = DragAxisLock.NONE
                var currentPos = startPos

                var localZoom = latestZoom
                var localPanX = latestPanX
                var localPanY = latestPanY

                val initialBright = latestCurrentBright
                val initialVol = latestCurrentVol
                val initialPos = latestPosMs
                var scrubTargetMs = initialPos

                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Main)
                    val activePointers = event.changes.filter { it.pressed }

                    if (activePointers.isEmpty()) {
                        if (isFastForwarding) {
                            isFastForwarding = false
                            onFastForwardChange(false, latestNormSpeed)
                        }

                        when (dragAxisLock) {
                            DragAxisLock.VERTICAL_BRIGHTNESS -> onShowBrightnessHud(false)
                            DragAxisLock.VERTICAL_VOLUME -> onShowVolumeHud(false)
                            DragAxisLock.HORIZONTAL_SEEK -> {
                                onSeekCommitted(scrubTargetMs)
                                onDismissSeekPreview()
                            }
                            DragAxisLock.UP_QUEUE -> {
                                if (onOpenQueueSheet != null && (startPos.y - currentPos.y) > 60f) {
                                    onOpenQueueSheet()
                                }
                            }
                            else -> Unit
                        }

                        val totalDx = currentPos.x - startPos.x
                        val totalDy = currentPos.y - startPos.y
                        val totalDist = sqrt(totalDx * totalDx + totalDy * totalDy)
                        val isTrueTap = !isDragging && !isZooming && !isFastForwarding && totalDist < 24f && !isInSideEdgeSlop

                        if (isTrueTap) {
                            val elapsed = SystemClock.uptimeMillis() - downTime
                            if (elapsed < 300L) {
                                val now = SystemClock.uptimeMillis()

                                if (isConsecutiveTapCandidate) {
                                    lastSeekTimeMs = now
                                    lastTapUpTimeMs = 0L
                                    lastTapPos = currentPos
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                    val isLeftThird = currentPos.x < (screenWidth * 0.38f)
                                    val isRightThird = currentPos.x > (screenWidth * 0.62f)

                                    if (isLeftThird) {
                                        onDoubleTapSeek(false, latestSeekSec)
                                    } else if (isRightThird) {
                                        onDoubleTapSeek(true, latestSeekSec)
                                    } else {
                                        if (latestCenterPP) onPlayPauseClick() else onToggleControls()
                                    }
                                } else {
                                    lastTapUpTimeMs = now
                                    lastTapPos = currentPos

                                    pendingSingleTapJob = scope.launch {
                                        delay(280L)
                                        pendingSingleTapJob = null
                                        if (latestSingleTapPP) onPlayPauseClick() else onToggleControls()
                                    }
                                }
                            }
                        }
                        break
                    }

                    if (activePointers.size >= 2 && latestPinchEnabled) {
                        if (!isZooming) {
                            isZooming = true
                            isConsecutiveTapCandidate = false
                            pendingSingleTapJob?.cancel()
                            pendingSingleTapJob = null
                            dragAxisLock = DragAxisLock.NONE
                            isDragging = false
                            onShowBrightnessHud(false)
                            onShowVolumeHud(false)
                            onDismissSeekPreview()
                        }

                        val zoomFactor = event.calculateZoom()
                        val pan = event.calculatePan()
                        localZoom = (localZoom * zoomFactor).coerceIn(0.5f, 4.0f)
                        if (localZoom > 1.0f) {
                            val maxPanX = screenWidth * (localZoom - 1f) * 0.5f
                            val maxPanY = screenHeight * (localZoom - 1f) * 0.5f
                            localPanX = (localPanX + pan.x).coerceIn(-maxPanX, maxPanX)
                            localPanY = (localPanY + pan.y).coerceIn(-maxPanY, maxPanY)
                        } else {
                            localPanX = 0f
                            localPanY = 0f
                        }
                        onZoomPanChange(localZoom, localPanX, localPanY)
                        event.changes.forEach { it.consume() }
                    } else if (activePointers.size == 1 && !isZooming) {
                        val change = activePointers[0]
                        currentPos = change.position
                        val dx = currentPos.x - startPos.x
                        val dy = currentPos.y - startPos.y
                        val dist = sqrt(dx * dx + dy * dy)

                        if (dist > 18f) {
                            isConsecutiveTapCandidate = false
                            pendingSingleTapJob?.cancel()
                            pendingSingleTapJob = null
                        }

                        val holdTime = SystemClock.uptimeMillis() - downTime
                        if (latestLongPressEnabled && dist < 24f && holdTime > 400L && !isFastForwarding && !isDragging) {
                            isFastForwarding = true
                            isConsecutiveTapCandidate = false
                            pendingSingleTapJob?.cancel()
                            pendingSingleTapJob = null
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onFastForwardChange(true, latestFfSpeed)
                        }

                        if (!isFastForwarding && !isInSideEdgeSlop && dragAxisLock == DragAxisLock.NONE) {
                            val axis = resolvePrimaryDragAxis(dx = dx, dy = dy, minThresholdPx = 22f, dominanceRatio = 1.4f)
                            if (axis == "H") {
                                dragAxisLock = if (latestSeekEnabled) DragAxisLock.HORIZONTAL_SEEK else DragAxisLock.IGNORED
                            } else if (axis == "V") {
                                dragAxisLock = when {
                                    isInVerticalDeadZone -> DragAxisLock.IGNORED
                                    startPos.y > screenHeight * 0.65f && dy < -22f && onOpenQueueSheet != null -> DragAxisLock.UP_QUEUE
                                    else -> resolveVerticalGestureSideLock(
                                        startX = startPos.x,
                                        screenWidth = screenWidth,
                                        volumeOnRight = latestVolOnRight,
                                        brightnessEnabled = latestBrightEnabled,
                                        volumeEnabled = latestVolEnabled
                                    )
                                }
                            }
                            if (dragAxisLock != DragAxisLock.NONE) {
                                isDragging = true
                                val hud = resolveExclusiveHudVisibility(
                                    axisLock = dragAxisLock,
                                    showVbHudPref = true,
                                    showSeekHudPref = true
                                )
                                if (!hud.showBrightnessHud) onShowBrightnessHud(false)
                                if (!hud.showVolumeHud) onShowVolumeHud(false)
                                if (!hud.showSeekPreviewHud) onDismissSeekPreview()
                            }
                        }

                        if (!isFastForwarding && dragAxisLock != DragAxisLock.NONE && dragAxisLock != DragAxisLock.IGNORED) {
                            when (dragAxisLock) {
                                DragAxisLock.VERTICAL_BRIGHTNESS -> {
                                    val deltaRatio = (startPos.y - currentPos.y) / (screenHeight * 0.75f)
                                    val newBright = (initialBright + deltaRatio).coerceIn(0.01f, 1.0f)
                                    onBrightnessChange(newBright)
                                    onShowVolumeHud(false)
                                    onDismissSeekPreview()
                                    onShowBrightnessHud(true)
                                    change.consume()
                                }
                                DragAxisLock.VERTICAL_VOLUME -> {
                                    val maxCap = latestVolCap.toFloat().coerceAtLeast(100f)
                                    val deltaRatio = (startPos.y - currentPos.y) / (screenHeight * 0.75f)
                                    val newVol = (initialVol + deltaRatio * 100f).coerceIn(0f, maxCap)
                                    onVolumeChange(newVol)
                                    onShowBrightnessHud(false)
                                    onDismissSeekPreview()
                                    onShowVolumeHud(true)
                                    change.consume()
                                }
                                DragAxisLock.HORIZONTAL_SEEK -> {
                                    val dragRatio = dx / screenWidth
                                    val scrubWindowMs = if (latestDurMs > 0L) (latestDurMs * 0.25f).toLong().coerceIn(30_000L, 300_000L) else 60_000L
                                    val deltaMs = (dragRatio * scrubWindowMs).toLong()
                                    val maxDur = if (latestDurMs > 0L) latestDurMs else Long.MAX_VALUE
                                    scrubTargetMs = (initialPos + deltaMs).coerceIn(0L, maxDur)
                                    onShowBrightnessHud(false)
                                    onShowVolumeHud(false)
                                    onSeekPreview(deltaMs, scrubTargetMs)
                                    change.consume()
                                }
                                DragAxisLock.UP_QUEUE -> change.consume()
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    )
}
