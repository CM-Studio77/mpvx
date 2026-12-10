package com.cmstudio.player.ui.player;

/**
 * Pure subtitle delay and speed scaling helper.
 */
public final class SubtitleTimingMath {

    public static final SubtitleTimingMath INSTANCE = new SubtitleTimingMath();

    public SubtitleTimingMath() {}

    public static int clampSpeedMilli(int speedMilli) {
        return Math.max(100, Math.min(10000, speedMilli));
    }

    public static long adjustedPositionUs(long positionUs, int delayMs, int speedMilli) {
        int clampedSpeed = clampSpeedMilli(speedMilli);
        long scaledUs = (positionUs * (long) clampedSpeed) / 1000L;
        return scaledUs - ((long) delayMs * 1000L);
    }
}
