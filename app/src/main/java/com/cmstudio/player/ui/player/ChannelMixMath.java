package com.cmstudio.player.ui.player;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * Pure 16-bit PCM channel routing helper for Audio Channels (AUTO, MONO, STEREO, REVERSE_STEREO).
 */
public final class ChannelMixMath {

    public static final String MODE_AUTO = "AUTO";
    public static final String MODE_MONO = "MONO";
    public static final String MODE_STEREO = "STEREO";
    public static final String MODE_REVERSE_STEREO = "REVERSE_STEREO";

    public static final ChannelMixMath INSTANCE = new ChannelMixMath();

    public ChannelMixMath() {}

    public static String normalizeMode(String mode) {
        if (mode == null) return MODE_AUTO;
        String m = mode.trim().toUpperCase();
        switch (m) {
            case MODE_MONO:
                return MODE_MONO;
            case MODE_STEREO:
                return MODE_STEREO;
            case MODE_REVERSE_STEREO:
                return MODE_REVERSE_STEREO;
            default:
                return MODE_AUTO;
        }
    }

    public static void processPcm16Samples(short[] samples, int sampleCount, int channelCount, String mode) {
        if (channelCount <= 1 || sampleCount <= 0) return;
        String normalized = normalizeMode(mode);
        if (MODE_AUTO.equals(normalized) || (MODE_STEREO.equals(normalized) && channelCount == 2)) return;

        int frames = sampleCount / channelCount;
        int idx = 0;
        for (int f = 0; f < frames; f++) {
            switch (normalized) {
                case MODE_MONO: {
                    int sum = 0;
                    for (int c = 0; c < channelCount; c++) {
                        sum += samples[idx + c];
                    }
                    int monoInt = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum / channelCount));
                    short mono = (short) monoInt;
                    for (int c = 0; c < channelCount; c++) {
                        samples[idx + c] = mono;
                    }
                    break;
                }
                case MODE_REVERSE_STEREO: {
                    short left = samples[idx];
                    short right = samples[idx + 1];
                    samples[idx] = right;
                    samples[idx + 1] = left;
                    break;
                }
                case MODE_STEREO: {
                    if (channelCount > 2) {
                        int center = (channelCount >= 3) ? samples[idx + 2] : 0;
                        int mixFactor = (center * 707) / 1000;
                        int l = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, samples[idx] + mixFactor));
                        int r = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, samples[idx + 1] + mixFactor));
                        samples[idx] = (short) l;
                        samples[idx + 1] = (short) r;
                    }
                    break;
                }
            }
            idx += channelCount;
        }
    }

    public static void processLittleEndianBuffer(
            ByteBuffer inputBuffer,
            ByteBuffer outputBuffer,
            int channelCount,
            String mode
    ) {
        String normalized = normalizeMode(mode);
        if (MODE_AUTO.equals(normalized) || channelCount <= 1 || (MODE_STEREO.equals(normalized) && channelCount == 2)) {
            outputBuffer.put(inputBuffer);
            return;
        }
        ByteBuffer inOrder = inputBuffer.order(ByteOrder.LITTLE_ENDIAN);
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN);
        int remainingShorts = inOrder.remaining() / 2;
        short[] scratch = new short[remainingShorts];
        inOrder.asShortBuffer().get(scratch);
        inOrder.position(inOrder.limit());
        processPcm16Samples(scratch, remainingShorts, channelCount, normalized);
        ShortBuffer outShort = outputBuffer.asShortBuffer();
        outShort.put(scratch);
        outputBuffer.position(outputBuffer.position() + remainingShorts * 2);
    }
}
