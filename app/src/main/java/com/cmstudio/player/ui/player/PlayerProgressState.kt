package com.cmstudio.player.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/**
 * Stable holder for high-frequency player progress state.
 * Prevents 180ms ExoPlayer polling / MPV demuxer tick events from triggering recomposition
 * across the entire HUD hierarchy. Only seekbars and time labels observe this state.
 */
@Stable
class PlayerProgressState(
    initialPositionMs: Long = 0L,
    initialDurationMs: Long = 0L,
    initialBufferedMs: Long = 0L
) {
    var positionMs by mutableLongStateOf(initialPositionMs)
    var durationMs by mutableLongStateOf(initialDurationMs)
    var bufferedMs by mutableLongStateOf(initialBufferedMs)

    fun update(pos: Long, dur: Long, buf: Long) {
        if (positionMs != pos) positionMs = pos
        if (durationMs != dur) durationMs = dur
        if (bufferedMs != buf) bufferedMs = buf
    }

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val bufferedFraction: Float
        get() = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val remainingMs: Long
        get() = (durationMs - positionMs).coerceAtLeast(0L)
}
