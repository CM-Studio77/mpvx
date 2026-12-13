package com.cmstudio.player.ui.player

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure 16-bit PCM channel routing helper for Audio Channels (AUTO, MONO, STEREO, REVERSE_STEREO).
 */
object ChannelMixMath {

    const val MODE_AUTO: String = "AUTO"
    const val MODE_MONO: String = "MONO"
    const val MODE_STEREO: String = "STEREO"
    const val MODE_REVERSE_STEREO: String = "REVERSE_STEREO"

    @JvmStatic
    fun normalizeMode(mode: String?): String {
        if (mode == null) return MODE_AUTO
        val m = mode.trim().uppercase()
        return when (m) {
            MODE_MONO -> MODE_MONO
            MODE_STEREO -> MODE_STEREO
            MODE_REVERSE_STEREO -> MODE_REVERSE_STEREO
            else -> MODE_AUTO
        }
    }

    @JvmStatic
    fun processPcm16Samples(samples: ShortArray, sampleCount: Int, channelCount: Int, mode: String?) {
        if (channelCount <= 1 || sampleCount <= 0) return
        val normalized = normalizeMode(mode)
        if (MODE_AUTO == normalized || (MODE_STEREO == normalized && channelCount == 2)) return

        val frames = sampleCount / channelCount
        var idx = 0
        for (f in 0 until frames) {
            when (normalized) {
                MODE_MONO -> {
                    var sum = 0
                    for (c in 0 until channelCount) {
                        sum += samples[idx + c]
                    }
                    val monoInt = Math.max(Short.MIN_VALUE.toInt(), Math.min(Short.MAX_VALUE.toInt(), sum / channelCount))
                    val mono = monoInt.toShort()
                    for (c in 0 until channelCount) {
                        samples[idx + c] = mono
                    }
                }
                MODE_REVERSE_STEREO -> {
                    val left = samples[idx]
                    val right = samples[idx + 1]
                    samples[idx] = right
                    samples[idx + 1] = left
                }
                MODE_STEREO -> {
                    if (channelCount > 2) {
                        val center = if (channelCount >= 3) samples[idx + 2].toInt() else 0
                        val mixFactor = (center * 707) / 1000
                        val l = Math.max(Short.MIN_VALUE.toInt(), Math.min(Short.MAX_VALUE.toInt(), samples[idx] + mixFactor))
                        val r = Math.max(Short.MIN_VALUE.toInt(), Math.min(Short.MAX_VALUE.toInt(), samples[idx + 1] + mixFactor))
                        samples[idx] = l.toShort()
                        samples[idx + 1] = r.toShort()
                    }
                }
            }
            idx += channelCount
        }
    }

    @JvmStatic
    fun processLittleEndianBuffer(
        inputBuffer: ByteBuffer,
        outputBuffer: ByteBuffer,
        channelCount: Int,
        mode: String?
    ) {
        val normalized = normalizeMode(mode)
        if (MODE_AUTO == normalized || channelCount <= 1 || (MODE_STEREO == normalized && channelCount == 2)) {
            outputBuffer.put(inputBuffer)
            return
        }
        val inOrder = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val remainingShorts = inOrder.remaining() / 2
        val scratch = ShortArray(remainingShorts)
        inOrder.asShortBuffer().get(scratch)
        inOrder.position(inOrder.limit())
        processPcm16Samples(scratch, remainingShorts, channelCount, normalized)
        val outShort = outputBuffer.asShortBuffer()
        outShort.put(scratch)
        outputBuffer.position(outputBuffer.position() + remainingShorts * 2)
    }
}
