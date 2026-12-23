package com.cmstudio.player.engine

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.HslAdjustment
import kotlin.math.abs

/**
 * Translates MpvX's mpv-style video filter sliders (all expressed in the same
 * -100..100 / -5..5 ranges used by the filter sheet) into Media3 [Effect]s so the
 * Exo engine can render the same colour and sharpening adjustments as the mpv engine.
 *
 * Notes on Media3 ranges (they are NOT mpv ranges):
 * - [Contrast] expects [-1, 1] where 0 is identity.
 * - [Brightness] expects an additive [-1, 1] where 0 is identity.
 * - [HslAdjustment] saturation / lightness expect a delta in [-100, 100]
 *   percentage points, with 0 being identity.
 * - mpv's `gamma` has no exact linear equivalent; it is folded into a lightness
 *   adjustment so the slider still produces a visible, directionally correct
 *   change.
 * - mpv's `sharpen` (-5..5) maps onto a lightweight 3x3 unsharp-mask [GlEffect].
 */
@UnstableApi
object ExoVideoFilterEffects {

    fun build(
        contrast: Int,
        brightness: Int,
        saturation: Int,
        gamma: Int,
        hue: Int,
        sharpness: Int
    ): List<Effect> {
        val effects = ArrayList<Effect>(4)

        val safeContrast = contrast.coerceIn(-100, 100)
        val safeBrightness = brightness.coerceIn(-100, 100)
        val safeSaturation = saturation.coerceIn(-100, 100)
        val safeGamma = gamma.coerceIn(-100, 100)
        val safeHue = hue.coerceIn(-100, 100)
        val safeSharpness = sharpness.coerceIn(-5, 5)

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

        if (safeSharpness != 0) {
            effects += SharpenGlEffect(amount = safeSharpness * 0.35f)
        }

        return effects
    }
}

@UnstableApi
private class SharpenGlEffect(private val amount: Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return SharpenShaderProgram(amount, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = abs(amount) < 0.01f

    override fun equals(other: Any?): Boolean = other is SharpenGlEffect && abs(other.amount - amount) < 0.001f
    override fun hashCode(): Int = amount.hashCode()
}

@UnstableApi
private class SharpenShaderProgram(
    private val amount: Float,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram
    private var texelStepX: Float = 1f / 1920f
    private var texelStepY: Float = 1f / 1080f

    init {
        val vertexShader = """
            #version 100
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """.trimIndent()
        val clampLine = if (useHdr) {
            "vec3 sharpened = max(center.rgb + (center.rgb - blur) * uSharpness, vec3(0.0));"
        } else {
            "vec3 sharpened = clamp(center.rgb + (center.rgb - blur) * uSharpness, 0.0, 1.0);"
        }
        val fragmentShader = """
            #version 100
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelStep;
            uniform float uSharpness;
            varying vec2 vTexSamplingCoord;
            void main() {
                vec4 center = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 blur = (
                    texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexelStep.x, 0.0)).rgb +
                    texture2D(uTexSampler, vTexSamplingCoord + vec2(uTexelStep.x, 0.0)).rgb +
                    texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, -uTexelStep.y)).rgb +
                    texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, uTexelStep.y)).rgb
                ) * 0.25;
                $clampLine
                gl_FragColor = vec4(sharpened, center.a);
            }
        """.trimIndent()
        try {
            glProgram = GlProgram(vertexShader, fragmentShader)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.use()
            glProgram.setFloatUniform("uSharpness", amount)
            glProgram.setFloatsUniform("uTexelStep", floatArrayOf(texelStepX, texelStepY))
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val w = inputWidth.coerceAtLeast(1)
        val h = inputHeight.coerceAtLeast(1)
        texelStepX = 1f / w.toFloat()
        texelStepY = 1f / h.toFloat()
        runCatching {
            glProgram.use()
            glProgram.setFloatsUniform("uTexelStep", floatArrayOf(texelStepX, texelStepY))
            glProgram.setFloatUniform("uSharpness", amount)
        }
        return Size(w, h)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uTexelStep", floatArrayOf(texelStepX, texelStepY))
            glProgram.setFloatUniform("uSharpness", amount)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }
}
