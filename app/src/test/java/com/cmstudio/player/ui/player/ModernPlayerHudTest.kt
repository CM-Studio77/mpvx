package com.cmstudio.player.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernPlayerHudTest {

    @Test
    fun playerProgressStateCalculatesFractionsCorrectly() {
        val state = PlayerProgressState(
            initialPositionMs = 30_000L,
            initialDurationMs = 120_000L,
            initialBufferedMs = 60_000L
        )

        assertEquals(30_000L, state.positionMs)
        assertEquals(120_000L, state.durationMs)
        assertEquals(60_000L, state.bufferedMs)
        assertEquals(0.25f, state.progressFraction, 0.001f)
        assertEquals(0.50f, state.bufferedFraction, 0.001f)
        assertEquals(90_000L, state.remainingMs)

        // Update with new values
        state.update(60_000L, 120_000L, 90_000L)
        assertEquals(60_000L, state.positionMs)
        assertEquals(0.50f, state.progressFraction, 0.001f)
        assertEquals(0.75f, state.bufferedFraction, 0.001f)
        assertEquals(60_000L, state.remainingMs)
    }

    @Test
    fun playerProgressStateHandlesZeroAndEdgeCaseDurations() {
        val state = PlayerProgressState(
            initialPositionMs = 5000L,
            initialDurationMs = 0L,
            initialBufferedMs = 0L
        )

        // Division by zero safeguard
        assertEquals(0f, state.progressFraction, 0.001f)
        assertEquals(0f, state.bufferedFraction, 0.001f)
        assertEquals(0L, state.remainingMs)

        // Over-progress clamping
        state.update(150_000L, 100_000L, 120_000L)
        assertEquals(1.0f, state.progressFraction, 0.001f)
        assertEquals(1.0f, state.bufferedFraction, 0.001f)
        assertEquals(0L, state.remainingMs)
    }

    @Test
    fun quickSettingsTabsAreAllPresent() {
        val tabs = QuickSettingsTab.values()
        assertEquals(4, tabs.size)
        assertTrue(tabs.contains(QuickSettingsTab.AUDIO))
        assertTrue(tabs.contains(QuickSettingsTab.SUBTITLES))
        assertTrue(tabs.contains(QuickSettingsTab.VIDEO))
        assertTrue(tabs.contains(QuickSettingsTab.TOOLS))

        assertEquals("Audio & DSP", QuickSettingsTab.AUDIO.label)
        assertEquals("Subtitles", QuickSettingsTab.SUBTITLES.label)
        assertEquals("Video & Engine", QuickSettingsTab.VIDEO.label)
        assertEquals("Tools & More", QuickSettingsTab.TOOLS.label)
    }

    @Test
    fun formatDurationFormatsStandardAndHoursTimes() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("00:45", formatDuration(45_000L))
        assertEquals("02:15", formatDuration(135_000L))
        assertEquals("1:01:05", formatDuration(3665_000L))
        assertEquals("00:00", formatDuration(-5000L)) // Negative safeguard
    }

    @Test
    fun formatSpeedLabelFormatsStandardAndFractionalSpeedsCleanly() {
        assertEquals("1x", formatSpeedLabel(1.0f))
        assertEquals("2x", formatSpeedLabel(2.0f))
        assertEquals("3x", formatSpeedLabel(3.0f))
        assertEquals("1.25x", formatSpeedLabel(1.25f))
        assertEquals("1.5x", formatSpeedLabel(1.5f))
        assertEquals("1.75x", formatSpeedLabel(1.75f))
        assertEquals("0.5x", formatSpeedLabel(0.5f))
        assertEquals("0.75x", formatSpeedLabel(0.75f))
    }

    @Test
    fun volumeGaugeRatioHandlesCapSafely() {
        val cap100 = 100
        val cap200 = 200

        // At 100 volume with cap 100, fill fraction should be 1.0f (100%)
        val fracCap100 = (100f / cap100.toFloat().coerceAtLeast(100f)).coerceIn(0f, 1f)
        assertEquals(1.0f, fracCap100, 0.001f)

        // At 100 volume with cap 200, fill fraction should be 0.5f (50%)
        val fracCap200 = (100f / cap200.toFloat().coerceAtLeast(100f)).coerceIn(0f, 1f)
        assertEquals(0.5f, fracCap200, 0.001f)

        // At 200 volume with cap 200, fill fraction should be 1.0f (100% Boost)
        val fracBoost = (200f / cap200.toFloat().coerceAtLeast(100f)).coerceIn(0f, 1f)
        assertEquals(1.0f, fracBoost, 0.001f)
    }

    @Test
    fun slideToUnlockDragCalculationsSafeguards() {
        val trackWidthPx = 240f
        val thumbWidthPx = 46f
        val maxDragPx = (trackWidthPx - thumbWidthPx).coerceAtLeast(1f)
        assertEquals(194f, maxDragPx, 0.001f)

        // Minimum threshold to unlock is 75%
        val unlockThresholdPx = maxDragPx * 0.75f
        assertEquals(145.5f, unlockThresholdPx, 0.001f)

        // Below threshold does not unlock
        val dragBelow = 140f
        assertFalse(dragBelow > unlockThresholdPx)

        // Above threshold unlocks
        val dragAbove = 150f
        assertTrue(dragAbove > unlockThresholdPx)
    }

    @Test
    fun cinematicHudScreenTabsAreAllPresent() {
        val screens = com.cmstudio.player.ui.player.glass.CinematicHudScreen.values()
        assertEquals(6, screens.size)
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.MAIN_HUD))
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.ADVANCED_CONTROLS))
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.AUDIO_SUBTITLES))
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.SEGMENTED_SEEKBAR))
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.GESTURE_CONTROLS))
        assertTrue(screens.contains(com.cmstudio.player.ui.player.glass.CinematicHudScreen.HUD_CUSTOMIZATION))
    }

    @Test
    fun segmentedSeekbarMathComputesCorrectGeometry() {
        val totalWidth = 1000f
        val segmentCount = 16
        val gapPx = 5f
        val totalGaps = gapPx * (segmentCount - 1)
        assertEquals(75f, totalGaps, 0.001f)

        val segWidth = (totalWidth - totalGaps) / segmentCount
        assertEquals(57.8125f, segWidth, 0.001f)

        // Progress playhead at 25% (250px)
        val playHeadX = totalWidth * 0.25f
        assertEquals(250f, playHeadX, 0.001f)

        // Count how many segments are fully played at 25%
        var fullPlayedCount = 0
        for (i in 0 until segmentCount) {
            val left = i * (segWidth + gapPx)
            val right = left + segWidth
            if (right <= playHeadX) fullPlayedCount++
        }
        // At 250px: segment 0 (0..57.8), 1 (62.8..120.6), 2 (125.6..183.4), 3 (188.4..246.2) are fully played
        assertEquals(4, fullPlayedCount)
    }

    @Test
    fun cinematicGlassTokensMatchVisualDesign() {
        val colors = com.cmstudio.player.ui.theme.CinematicGlassColors
        assertEquals(androidx.compose.ui.graphics.Color(0x990A192F), colors.DeepNavy)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF80C8D4), colors.IceBlue)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF00E5FF), colors.Cyan)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), colors.TextWhite)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFBAC7D5), colors.TextBlueGrey)
    }

    @Test
    fun reliableFpsFilteringSuppressesZeroAndFakeFps() {
        val reliableFilter: (Float) -> Boolean = { fps -> fps > 1f }

        assertFalse(reliableFilter(0f))
        assertFalse(reliableFilter(-1f))
        assertFalse(reliableFilter(0.8f))
        assertTrue(reliableFilter(24f))
        assertTrue(reliableFilter(60f))
        assertTrue(reliableFilter(120f))
    }

    @Test
    fun appSettingsSegmentedSeekbarClamping() {
        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarCount(4)
        assertEquals(8, com.cmstudio.player.ui.AppSettings.segmentedSeekbarCount.value)

        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarCount(45)
        assertEquals(36, com.cmstudio.player.ui.AppSettings.segmentedSeekbarCount.value)

        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarCount(20)
        assertEquals(20, com.cmstudio.player.ui.AppSettings.segmentedSeekbarCount.value)

        // Reset
        com.cmstudio.player.ui.AppSettings.resetHudLayoutToDefault()
        assertEquals(16, com.cmstudio.player.ui.AppSettings.segmentedSeekbarCount.value)
    }

    @Test
    fun appSettingsSegmentedSeekbarThicknessAndRadiusClamping() {
        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarThickness(2f)
        assertEquals(4f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarThickness.value, 0.001f)

        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarThickness(25f)
        assertEquals(18f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarThickness.value, 0.001f)

        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarRadius(0.2f)
        assertEquals(1f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarRadius.value, 0.001f)

        com.cmstudio.player.ui.AppSettings.setSegmentedSeekbarRadius(15f)
        assertEquals(10f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarRadius.value, 0.001f)

        // Reset
        com.cmstudio.player.ui.AppSettings.resetHudLayoutToDefault()
        assertEquals(9f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarThickness.value, 0.001f)
        assertEquals(4f, com.cmstudio.player.ui.AppSettings.segmentedSeekbarRadius.value, 0.001f)
    }

    @Test
    fun accentColorTokenResolutionMatchesExpectedValues() {
        val colors = com.cmstudio.player.ui.theme.CinematicGlassColors
        assertEquals(colors.IceBlue, colors.accentColorForToken("ICE_BLUE"))
        assertEquals(colors.Cyan, colors.accentColorForToken("CYAN"))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF00E676), colors.accentColorForToken("EMERALD"))
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFB74D), colors.accentColorForToken("AMBER"))
        assertEquals(androidx.compose.ui.graphics.Color(0xFFB388FF), colors.accentColorForToken("VIOLET"))
        // Fallback for unknown token
        assertEquals(colors.IceBlue, colors.accentColorForToken("UNKNOWN_TOKEN"))
        assertEquals(colors.IceBlue, colors.accentColorForToken(""))
    }

    @Test
    fun autoHideInactivityConditionRespectsScrubbing() {
        val canAutoHide: (Boolean, Boolean, Boolean, Boolean, Boolean) -> Boolean =
            { controlsVisible, isPlaying, isAnySheetOpen, isLocked, isScrubbing ->
                controlsVisible && isPlaying && !isAnySheetOpen && !isLocked && !isScrubbing
            }

        // Active playback with HUD visible -> should auto-hide
        assertTrue(canAutoHide(true, true, false, false, false))

        // Paused -> should NOT auto-hide
        assertFalse(canAutoHide(true, false, false, false, false))

        // Sheet open -> should NOT auto-hide
        assertFalse(canAutoHide(true, true, true, false, false))

        // Screen locked -> main auto-hide loop should NOT fire (handled by lock timeout)
        assertFalse(canAutoHide(true, true, false, true, false))

        // User is scrubbing seekbar -> MUST PAUSE auto-hide
        assertFalse(canAutoHide(true, true, false, false, true))
    }

    @Test
    fun engineSwitchingLabelsAndModesAreAccurate() {
        assertEquals("MPV", com.cmstudio.player.engine.PlaybackEngineMode.MPV.shortLabel)
        assertEquals("Exo", com.cmstudio.player.engine.PlaybackEngineMode.NATIVE.shortLabel)
        assertEquals("Native (ExoPlayer)", com.cmstudio.player.engine.PlaybackEngineMode.NATIVE.title)
        assertEquals("Auto", com.cmstudio.player.engine.PlaybackEngineMode.AUTO.shortLabel)
    }

    @Test
    fun aspectRatioKeepAspectRulesMapCorrectly() {
        val keepAspect: (String) -> String = { mode ->
            if (mode.equals("Stretch", ignoreCase = true)) "no" else "yes"
        }
        assertEquals("no", keepAspect("Stretch"))
        assertEquals("yes", keepAspect("Fit"))
        assertEquals("yes", keepAspect("Fill"))
        assertEquals("yes", keepAspect("Zoom"))
        assertEquals("yes", keepAspect("Crop"))
        assertEquals("yes", keepAspect("Original"))
    }

    @Test
    fun folderAndVideoMetadataCombineCleanlyWithoutVerticalWrap() {
        val formatMeta: (List<String>) -> String = { parts ->
            parts.filter { it.isNotBlank() }.joinToString(" • ")
        }

        val folderMeta = formatMeta(listOf("12 Videos", "1.4 GB", "Oct 24, 2026"))
        assertEquals("12 Videos • 1.4 GB • Oct 24, 2026", folderMeta)

        val videoMeta = formatMeta(listOf("45.2 MB", "Nov 17, 2026"))
        assertEquals("45.2 MB • Nov 17, 2026", videoMeta)
    }

    @Test
    fun orientationDetectorAccuratelyResolvesPortraitAndLandscape() {
        val detectOrientation: (Int, Int) -> String = { width, height ->
            when {
                height > width -> "PORTRAIT"
                width > height -> "LANDSCAPE"
                else -> "UNSPECIFIED"
            }
        }

        // Standard Landscape (1920x1080)
        assertEquals("LANDSCAPE", detectOrientation(1920, 1080))

        // Standard Portrait (1080x1920)
        assertEquals("PORTRAIT", detectOrientation(1080, 1920))

        // 90° rotated Landscape (probed as 1080x1920 display)
        val (dispW90, dispH90) = PlayerControlCatalog.resolveDisplayDimensions(1920, 1080, 90)
        assertEquals("PORTRAIT", detectOrientation(dispW90, dispH90))

        // 270° rotated Landscape (probed as 1080x1920 display)
        val (dispW270, dispH270) = PlayerControlCatalog.resolveDisplayDimensions(1920, 1080, 270)
        assertEquals("PORTRAIT", detectOrientation(dispW270, dispH270))

        // Square video (1080x1080)
        assertEquals("UNSPECIFIED", detectOrientation(1080, 1080))
    }

    @Test
    fun gestureAxisLockAndExclusiveHudVisibilityPreventVolBrightnessOverlap() {
        // Vertical vs horizontal primary axis disambiguation
        assertEquals("H", resolvePrimaryDragAxis(dx = 60f, dy = 12f))
        assertEquals("V", resolvePrimaryDragAxis(dx = 10f, dy = -55f))
        assertEquals(null, resolvePrimaryDragAxis(dx = 30f, dy = 30f))
        assertEquals(null, resolvePrimaryDragAxis(dx = 8f, dy = 5f))

        // Vertical side lock with volumeOnRight = true
        assertEquals(
            DragAxisLock.VERTICAL_BRIGHTNESS,
            resolveVerticalGestureSideLock(
                startX = 200f,
                screenWidth = 1000f,
                volumeOnRight = true,
                brightnessEnabled = true,
                volumeEnabled = true
            )
        )
        assertEquals(
            DragAxisLock.VERTICAL_VOLUME,
            resolveVerticalGestureSideLock(
                startX = 800f,
                screenWidth = 1000f,
                volumeOnRight = true,
                brightnessEnabled = true,
                volumeEnabled = true
            )
        )

        // Vertical side lock flipped when volumeOnRight = false
        assertEquals(
            DragAxisLock.VERTICAL_VOLUME,
            resolveVerticalGestureSideLock(
                startX = 200f,
                screenWidth = 1000f,
                volumeOnRight = false,
                brightnessEnabled = true,
                volumeEnabled = true
            )
        )

        // Mutual exclusivity: brightness, volume, and seek preview never show simultaneously
        val brightVis = resolveExclusiveHudVisibility(
            DragAxisLock.VERTICAL_BRIGHTNESS,
            showVbHudPref = true,
            showSeekHudPref = true
        )
        assertTrue(brightVis.showBrightnessHud)
        assertFalse(brightVis.showVolumeHud)
        assertFalse(brightVis.showSeekPreviewHud)

        val volVis = resolveExclusiveHudVisibility(
            DragAxisLock.VERTICAL_VOLUME,
            showVbHudPref = true,
            showSeekHudPref = true
        )
        assertFalse(volVis.showBrightnessHud)
        assertTrue(volVis.showVolumeHud)
        assertFalse(volVis.showSeekPreviewHud)

        val seekVis = resolveExclusiveHudVisibility(
            DragAxisLock.HORIZONTAL_SEEK,
            showVbHudPref = true,
            showSeekHudPref = true
        )
        assertFalse(seekVis.showBrightnessHud)
        assertFalse(seekVis.showVolumeHud)
        assertTrue(seekVis.showSeekPreviewHud)
    }

    @Test
    fun dualEngineGeometryParityMatchesBetweenMpvAndExoPlayer() {
        // Explicit ratios in Native ExoPlayer must use FIT + target aspect ratio (never FILL_STRETCH)
        val spec16x9 = com.cmstudio.player.engine.PlayerGeometryMath.resolveExoFrameSpec("16:9", 2.39f)
        assertEquals(com.cmstudio.player.engine.ExoResizeBehavior.FIT, spec16x9.resizeBehavior)
        assertEquals(16f / 9f, spec16x9.aspectRatio, 0.001f)

        val spec4x3 = com.cmstudio.player.engine.PlayerGeometryMath.resolveExoFrameSpec("4:3", 16f / 9f)
        assertEquals(com.cmstudio.player.engine.ExoResizeBehavior.FIT, spec4x3.resizeBehavior)
        assertEquals(4f / 3f, spec4x3.aspectRatio, 0.001f)

        val specCrop = com.cmstudio.player.engine.PlayerGeometryMath.resolveExoFrameSpec("Crop", 16f / 9f)
        assertEquals(com.cmstudio.player.engine.ExoResizeBehavior.ZOOM_CROP, specCrop.resizeBehavior)

        val specStretch = com.cmstudio.player.engine.PlayerGeometryMath.resolveExoFrameSpec("Stretch", 16f / 9f)
        assertEquals(com.cmstudio.player.engine.ExoResizeBehavior.FILL_STRETCH, specStretch.resizeBehavior)

        // Pre-rotated MediaCodec portrait video (unappliedRotationDegrees == 0) must NOT double-rotate
        val (preRotW, preRotH, preRotAspect) =
            com.cmstudio.player.engine.PlayerGeometryMath.resolveExoVideoSizeDisplayAspect(
                width = 1080,
                height = 1920,
                unappliedRotationDegrees = 0,
                pixelWidthHeightRatio = 1f
            )
        assertEquals(1080, preRotW)
        assertEquals(1920, preRotH)
        assertEquals(1080f / 1920f, preRotAspect, 0.001f)

        // Unapplied 90° rotation swaps storage dimensions accurately
        val (unappW, unappH, unappAspect) =
            com.cmstudio.player.engine.PlayerGeometryMath.resolveExoVideoSizeDisplayAspect(
                width = 1920,
                height = 1080,
                unappliedRotationDegrees = 90,
                pixelWidthHeightRatio = 1f
            )
        assertEquals(1080, unappW)
        assertEquals(1920, unappH)
        assertEquals(1080f / 1920f, unappAspect, 0.001f)

        // "Original" 1:1 pixel zoom matches identically between MPV and Native in portrait & landscape
        val originalPortraitScale = com.cmstudio.player.engine.PlayerGeometryMath.resolveEffectiveZoomScale(
            aspectMode = "Original",
            zoomScale = 1.0f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            viewportW = 1080,
            viewportH = 2400,
            naturalVideoAspect = 16f / 9f
        )
        // Fitted 16:9 inside 1080x2400 is 1080x607.5 -> 1080 / 607.5 = 1.7778
        assertEquals(16f / 9f, originalPortraitScale, 0.01f)

        // Pan translation never reveals asymmetrical black margins when zoomed frame < viewport width
        val (clampedX, clampedY) = com.cmstudio.player.engine.PlayerGeometryMath.computeClampedPanTranslation(
            panX = 250f,
            panY = 250f,
            renderedW = 2208f, // 1920 * 1.15 < 2400 viewport width
            renderedH = 1242f, // 1080 * 1.15 > 1080 viewport height -> (1242-1080)/2 = 81
            viewportW = 2400f,
            viewportH = 1080f
        )
        assertEquals(0f, clampedX, 0.01f)
        assertEquals(81f, clampedY, 0.01f)
    }

    @Test
    fun aspectRatioDirectCycleOrderAndNativeZoomNoSideBorderPlan() {
        val first = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode("Fit")
        val second = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(first)
        val third = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(second)
        val fourth = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(third)
        val fifth = com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode(fourth)
        assertEquals("Fill", first)
        assertEquals("Zoom", second)
        assertEquals("Stretch", third)
        assertEquals("Original", fourth)
        assertEquals("Fit", fifth)
        assertEquals("Fill", com.cmstudio.player.engine.PlayerGeometryMath.nextCycleAspectMode("16:9"))

        // Zoom mode increases effective scale above Fill so both engines visibly differentiate Zoom vs Fill
        val zoomModeScale = com.cmstudio.player.engine.PlayerGeometryMath.resolveEffectiveZoomScale(
            aspectMode = "Zoom",
            zoomScale = 1.0f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            viewportW = 2400,
            viewportH = 1080,
            naturalVideoAspect = 16f / 9f
        )
        assertEquals(1.15f, zoomModeScale, 0.01f)

        // At 400% zoom on a 2400x1080 screen playing 16:9 video, ExoPlayer container promotes to ZOOM_CROP
        // with residualScale = 4.0 / 1.25 = 3.2x so SurfaceView fills edge-to-edge without black side borders.
        val zoom400Plan = com.cmstudio.player.engine.PlayerGeometryMath.resolveNativeZoomRenderPlan(
            aspectMode = "Fit",
            effectiveScale = 4.0f,
            viewportW = 2400,
            viewportH = 1080,
            naturalVideoAspect = 16f / 9f
        )
        assertEquals(com.cmstudio.player.engine.ExoResizeBehavior.ZOOM_CROP, zoom400Plan.resizeBehavior)
        assertEquals(3.2f, zoom400Plan.residualSurfaceScale, 0.01f)
    }

    @Test
    fun ytdlpManagerDetectsUrlsBuildsSelectorsAndParsesFormats() {
        assertTrue(com.cmstudio.player.ytdlp.YtdlpManager.isYtdlCandidateUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(com.cmstudio.player.ytdlp.YtdlpManager.isYtdlCandidateUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(com.cmstudio.player.ytdlp.YtdlpManager.isYtdlCandidateUrl("https://cdn.example.com/movie/master.m3u8"))
        assertFalse(com.cmstudio.player.ytdlp.YtdlpManager.isYtdlCandidateUrl("https://cdn.example.com/clip.mp4?token=123"))

        val sel1080 = com.cmstudio.player.ytdlp.YtdlpManager.buildYtdlFormatSelector(1080, "AV1")
        assertTrue(sel1080.contains("av01"))
        assertTrue(sel1080.contains("1080"))

        val sampleJson = """
            {
              "title": "Sample 4K Stream",
              "uploader": "MPVX Studio",
              "duration": 185,
              "http_headers": {"User-Agent": "TestAgent/1.0", "Referer": "https://www.youtube.com/"},
              "formats": [
                {"format_id": "140", "ext": "m4a", "vcodec": "none", "acodec": "mp4a.40.2", "abr": 128, "url": "https://cdn.example.com/audio.m4a"},
                {"format_id": "22", "ext": "mp4", "height": 720, "fps": 30, "vcodec": "avc1", "acodec": "mp4a.40.2", "url": "https://cdn.example.com/720.mp4"},
                {"format_id": "137", "ext": "mp4", "height": 1080, "fps": 60, "vcodec": "avc1", "acodec": "none", "url": "https://cdn.example.com/1080.mp4"}
              ]
            }
        """.trimIndent()
        val parsed = com.cmstudio.player.ytdlp.YtdlpManager.parseDumpJson(sampleJson, "https://youtu.be/abc")
        assertTrue(parsed != null)
        assertEquals("Sample 4K Stream", parsed!!.title)
        assertEquals(185L, parsed.durationSec)
        assertEquals("TestAgent/1.0", parsed.httpHeaders["User-Agent"])
        val top1080 = parsed.formats.firstOrNull { it.height == 1080 }
        assertTrue(top1080 != null)
        assertEquals("https://cdn.example.com/1080.mp4", top1080!!.streamUrl)
        assertEquals("https://cdn.example.com/audio.m4a", top1080.pairedAudioUrl)
    }
}
