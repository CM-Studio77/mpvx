package com.cmstudio.player.engine

import androidx.media3.common.Effect
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import kotlin.math.abs

/**
 * Translates MpvX's mpv-style video filter sliders (all expressed in the same
 * -100..100 / -5..5 ranges used by the filter sheet) into Media3 [Effect]s so the
 * Exo engine can render the same colour adjustments as the mpv engine.
 *
 * Notes on Media3 ranges (they are NOT mpv ranges):
 * - [Contrast] expects [-1, 1] where 0 is identity.
 * - [Brightness] expects an additive [-1, 1] where 0 is identity.
 * - [HslAdjustment] saturation / lightness expect a delta in [-100, 100]
 *   percentage points, with 0 being identity.
 * - mpv's `gamma` has no exact linear equivalent; it is folded into a lightness
 *   adjustment so the slider still produces a visible, directionally correct
 *   change.
 * - mpv's `sharpen` has no Media3 equivalent; it stays mpv-only.
 */
object ExoVideoFilterEffects {

    fun build(
        contrast: Int,
        brightness: Int,
        saturation: Int,
        gamma: Int,
        hue: Int,
        @Suppress("UNUSED_PARAMETER") sharpness: Int
    ): List<Effect> {
        val effects = ArrayList<Effect>(3)

        val safeContrast = contrast.coerceIn(-100, 100)
        val safeBrightness = brightness.coerceIn(-100, 100)
        val safeSaturation = saturation.coerceIn(-100, 100)
        val safeGamma = gamma.coerceIn(-100, 100)
        val safeHue = hue.coerceIn(-100, 100)

        // mpv contrast -100..100 maps directly onto Media3's -1..1 interval.
        if (safeContrast != 0) {
            effects += Contrast(safeContrast / 100f)
        }

        // Saturation / hue / gamma are all handled by one HSL pass. Media3 takes
        // percentage-point deltas here, so the raw slider values are used as-is.
        val hueDegrees = safeHue / 100f * 180f
        val lightnessAdjust = safeGamma / 100f * 40f
        if (safeSaturation != 0 || abs(hueDegrees) > 0.5f || abs(lightnessAdjust) > 0.5f) {
            effects += HslAdjustment.Builder()
                .adjustSaturation(safeSaturation.toFloat())
                .adjustHue(hueDegrees)
                .adjustLightness(lightnessAdjust)
                .build()
        }

        // Brightness is additive in Media3 and expects [-1, 1]. Scale the slider
        // down so ±100 stays a usable amount rather than a solid white/black frame.
        val brightnessAdjust = safeBrightness / 100f * 0.5f
        if (abs(brightnessAdjust) > 0.005f) {
            effects += Brightness(brightnessAdjust)
        }

        return effects
    }
}
