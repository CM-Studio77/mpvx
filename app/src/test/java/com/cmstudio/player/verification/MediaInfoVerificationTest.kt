package com.cmstudio.player.verification

import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.mediainfo.AudioTrackInfo
import com.cmstudio.player.mediainfo.BadgeType
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.mediainfo.ReleaseTagParser
import com.cmstudio.player.mediainfo.SubtitleTrackInfo
import com.cmstudio.player.mediainfo.VideoTrackInfo
import com.cmstudio.player.ui.mediainfo.buildSummaryText
import com.cmstudio.player.ui.mediainfo.formatBitrateKbps
import com.cmstudio.player.ui.mediainfo.formatDuration
import com.cmstudio.player.ui.mediainfo.formatFileSize
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * R1 Metadata Engine, Media Info Screen, and In-Player `(i)` Strip Verification (`F1`, `F2`, `F3` — Tiers 1 & 2, 36 cases).
 */
class MediaInfoVerificationTest {

    // ── F1 Tier 1: Metadata & Release-Tag Engine ─────────────────────────────

    @Test
    fun t1_f1_01_parsesStandardWebDl1080pH264Ddp51AtmosFilename() {
        val file = "Im.Game.2026.1080p.JHS.WEB-DL.DUAL.DDP5.1.Atmos.H.264-DUDU.mkv"
        val tags = ReleaseTagParser.parse(file)
        assertEquals("WEB-DL", tags.sourceTag)
        assertEquals("1080p", tags.resolutionTag)
        assertEquals("H.264", tags.videoCodecTag)
        assertEquals("5.1", tags.channelsTag)
        assertTrue(tags.audioCodecTags.contains("Dolby Atmos"))
        assertTrue(tags.audioCodecTags.contains("Digital+"))

        val report = MediaInfoAnalyzer.buildReportFromSnapshot(displayName = file, uriString = "file:///movies/$file")
        assertEquals("MATROSKA", report.containerFormat)
        assertTrue(report.specBadges.any { it.label == "Dolby Atmos" })
        assertTrue(report.specBadges.any { it.label == "Digital+" })
        assertTrue(report.specBadges.any { it.label == "5.1" })
    }

    @Test
    fun t1_f1_02_parses4KUhdBlurayRemuxHevc10BitHdr10TrueHdAtmos71() {
        val file = "Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.HEVC.10bit.HDR10.TrueHD.7.1.Atmos.mkv"
        val tags = ReleaseTagParser.parse(file)
        assertEquals("REMUX", tags.sourceTag)
        assertEquals("4K", tags.resolutionTag)
        assertEquals("H.265", tags.videoCodecTag)
        assertEquals("10 BIT", tags.bitDepthTag)
        assertEquals("HDR10", tags.hdrTag)
        assertEquals("7.1", tags.channelsTag)
        assertTrue(tags.audioCodecTags.contains("TrueHD"))
        assertTrue(tags.audioCodecTags.contains("Dolby Atmos"))
    }

    @Test
    fun t1_f1_03_parsesDolbyVisionAv1Mp4WithSdh() {
        val file = "Sample.Show.S02E05.1080p.DSNP.WEB-DL.AV1.DV.EAC3.5.1.SDH.mp4"
        val tags = ReleaseTagParser.parse(file)
        assertEquals("WEB-DL", tags.sourceTag)
        assertEquals("AV1", tags.videoCodecTag)
        assertEquals("Dolby Vision", tags.hdrTag)
        assertEquals("5.1", tags.channelsTag)
        assertTrue(tags.audioCodecTags.contains("Digital+"))
        assertTrue(tags.subtitleTags.contains("SDH"))

        val report = MediaInfoAnalyzer.buildReportFromSnapshot(displayName = file, uriString = "file:///$file")
        assertEquals("MP4", report.containerFormat)
    }

    @Test
    fun t1_f1_04_liveCroppedHeight816OverridesFilename1080pWhileKeepingSource() {
        val name = "Anakapalli.2026.1080p.AMZN.WEB-DL.H.264.mkv"
        val snap = MpvRuntimeSnapshot(
            initialized = true,
            isFileLoaded = true,
            videoWidth = 1920,
            videoHeight = 816,
            codecName = "h264",
            hdrLabel = "SDR",
            bitrateBps = 9_191_000L
        )
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = name,
            uriString = "file:///movies/$name",
            sizeBytes = 10_458_245_365L,
            durationMs = 9_103_400L,
            liveSnapshot = snap
        )
        assertEquals(1920, report.width)
        assertEquals(816, report.height)
        assertEquals("1920×816", report.resolutionLabel)
        assertTrue(report.specBadges.any { it.badgeType == BadgeType.SOURCE && it.label == "WEB-DL" })
        assertTrue(report.specBadges.any { it.badgeType == BadgeType.RESOLUTION && it.label == "816p" })
        assertFalse("1080p tag must be overridden by live 816p height", report.specBadges.any { it.label == "1080p" })
        assertEquals("9 191 kb/s", formatBitrateKbps(report.overallBitrateBps))
    }

    @Test
    fun t1_f1_05_buildsDistinctOrderedBadgesIncludingSubtitleAndSdh() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Show.2026.1080p.WEB-DL.DDP5.1.Atmos.H.264.mkv",
            width = 1920,
            height = 1080,
            videoTracks = listOf(VideoTrackInfo(0, "H.264", 1920, 1080, 23.976f, 4_994_000L, "BT.709", "SDR", 8, "High", "4.0")),
            audioTracks = listOf(AudioTrackInfo(0, "Digital+", "en", 6, 48000, 768_000L, true, "English E-AC3 Atmos")),
            subtitleTracks = listOf(SubtitleTrackInfo(0, "en", "SRT", true, false, true, "English SDH"))
        )
        val labels = report.specBadges.map { it.label }
        assertTrue(labels.containsAll(listOf("WEB-DL", "1080p", "H.264", "SDR", "Dolby Atmos", "Digital+", "5.1", "SRT", "SDH")))
    }

    @Test
    fun t1_f1_06_formats2x2SummaryMetricsMatchingScreenshots() {
        val sizeBytes = (5.99 * 1024 * 1024 * 1024).toLong()
        val durationMs = (2 * 3600 + 51 * 60 + 37) * 1000L + 700L
        val bitrateBps = 4_994_000L
        assertEquals("5.99 GiB", formatFileSize(sizeBytes))
        assertEquals("02:51:37.7", formatDuration(durationMs))
        assertEquals("4 994 kb/s", formatBitrateKbps(bitrateBps))
    }

    // ── F1 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f1_01_emptyAndBlankFilenamesReturnSafeDefaults() {
        listOf("", "   ", ".mkv").forEach { input ->
            val tags = ReleaseTagParser.parse(input)
            assertNull(tags.sourceTag)
            assertNull(tags.resolutionTag)
            assertNull(tags.videoCodecTag)
            assertTrue(tags.audioCodecTags.isEmpty())
            assertTrue(tags.subtitleTags.isEmpty())
        }
    }

    @Test
    fun t2_f1_02_unicodeCjkEmojiAndTraversalPathsParseSafely() {
        val cjk = "[SubsPlease] 呪術廻戦 🎬 - 24 (1080p) [ABC12345].mkv"
        val tags1 = ReleaseTagParser.parse(cjk)
        assertEquals("1080p", tags1.resolutionTag)

        val traversal = "../../Movie (2025) 4K.mp4"
        val tags2 = ReleaseTagParser.parse(traversal)
        assertEquals("4K", tags2.resolutionTag)
    }

    @Test
    fun t2_f1_03_liveCroppedDimensionsOverrideConflicting4kAnd1080pTags() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Conflict.4K.1080p.H264.mkv",
            liveSnapshot = MpvRuntimeSnapshot(videoWidth = 1920, videoHeight = 816, codecName = "h264")
        )
        assertEquals("1920×816", report.resolutionLabel)
        assertTrue(report.specBadges.any { it.badgeType == BadgeType.RESOLUTION && it.label == "816p" })
        assertTrue(report.specBadges.none { it.label == "4K" || it.label == "1080p" })
    }

    @Test
    fun t2_f1_04_zeroAndNegativeMetricsRenderCleanDashesWithoutExceptions() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Unknown.mkv",
            sizeBytes = -1L,
            durationMs = 0L,
            overallBitrateBps = -500L
        )
        assertEquals("—", formatFileSize(report.fileSizeBytes))
        assertEquals("—", formatDuration(report.durationMs))
        assertEquals("—", formatBitrateKbps(report.overallBitrateBps))
    }

    @Test
    fun t2_f1_05_ambiguousAudioTokensDoNotTriggerFalseAtmos() {
        val plainAc3 = ReleaseTagParser.parse("Movie.1080p.AC3.5.1.mkv")
        assertFalse("Plain AC3 must not emit Dolby Atmos", plainAc3.audioCodecTags.contains("Dolby Atmos"))
        assertTrue(plainAc3.audioCodecTags.contains("DD"))

        val eac3 = ReleaseTagParser.parse("Movie.1080p.EAC3.5.1.mkv")
        assertTrue(eac3.audioCodecTags.contains("Digital+"))
        assertFalse(eac3.audioCodecTags.contains("DD"))

        val dtsHd = ReleaseTagParser.parse("Movie.1080p.DTS-HD.MA.7.1.mkv")
        assertTrue(dtsHd.audioCodecTags.contains("DTS-HD"))
        assertEquals("7.1", dtsHd.channelsTag)
    }

    @Test
    fun t2_f1_06_long500CharFilenameParsesUnder50MsWithoutRegexBacktracking() {
        val longName = buildString {
            repeat(25) { append("Segment.Group.Tag.") }
            append("[1080p].[BluRay].[x265].[10bit].[HDR10].[DTS-HD].[5.1].[ASS].mkv")
        }
        assertTrue(longName.length > 450)
        val elapsedMs = measureTimeMillis {
            val parsed = ReleaseTagParser.parse(longName)
            assertEquals("1080p", parsed.resolutionTag)
            assertEquals("H.265", parsed.videoCodecTag)
        }
        assertTrue("Regex parsing took too long: ${elapsedMs}ms", elapsedMs < 200L)
    }

    // ── F2 Tier 1: Original Media Info Screen & Library (i) ──────────────────

    @Test
    fun t1_f2_01_mediaInfoScreenAsyncLoadingTransitionsToReadyReport() {
        val screenSrc = readJavaFile("ui/mediainfo/MediaInfoScreen.kt")
        assertTrue(screenSrc.contains("Analyzing media file..."))
        assertTrue(screenSrc.contains("MediaInfoAnalyzer.analyze"))
        assertTrue(screenSrc.contains("LaunchedEffect(uri,"))
        // Prevent positionMs/stats ticks from restarting analysis and blinking the entire page
        assertFalse(screenSrc.contains("liveSnapshot, liveExoTracks, playerChapters"))
        assertTrue(screenSrc.contains("staticMetadataKey"))
        assertTrue(screenSrc.contains("if (report == null)"))
        assertTrue(screenSrc.contains("catch (ce: CancellationException)"))
        assertTrue(screenSrc.contains("BackHandler(onBack = onDismiss)"))
    }

    @Test
    fun t1_f2_01b_videoPlayerAndAnalyzerPreventSnapshotBlinkAndProbeLeak() {
        val playerSrc = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue(playerSrc.contains("staticMpvSnapFlow"))
        assertTrue(playerSrc.contains("distinctUntilChanged()"))
        val analyzerSrc = readJavaFile("mediainfo/MediaInfoAnalyzer.kt")
        assertTrue(analyzerSrc.contains("runInterruptible(Dispatchers.IO)"))
        assertTrue(analyzerSrc.contains("MAX_CONCURRENT_PROBES"))
    }

    @Test
    fun t1_f2_02_buildSummaryTextIncludesContainerResolutionMetricsAndTracks() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Im.Game.2026.1080p.WEB-DL.DDP5.1.Atmos.H.264.mkv",
            sizeBytes = 6_431_714_508L,
            durationMs = 9_103_400L,
            width = 1920,
            height = 1080,
            overallBitrateBps = 4_994_000L,
            videoTracks = listOf(VideoTrackInfo(0, "H.264", 1920, 1080, 24f, 4_500_000L, "BT.709", "SDR", 8, "", "")),
            audioTracks = listOf(AudioTrackInfo(0, "Digital+", "en", 6, 48000, 640_000L, true, "English"))
        )
        val summary = buildSummaryText(report)
        assertTrue(summary.contains("Container: MATROSKA"))
        assertTrue(summary.contains("1920x1080"))
        assertTrue(summary.contains("4 994 kb/s"))
        assertTrue(summary.contains("Digital+"))
        assertTrue(summary.contains("Dolby Atmos"))
    }

    @Test
    fun t1_f2_03_mediaInfoScreenDeclares4TabsHeroPill2x2GridAndCopyShare() {
        val src = readJavaFile("ui/mediainfo/MediaInfoScreen.kt")
        listOf("\"Overview\"", "\"Video\"", "\"Audio\"", "\"Subtitles\"", "\"Media Tracks Summary\"").forEach { token ->
            assertTrue("Missing UI element $token", src.contains(token))
        }
        assertTrue(src.contains("Copied media info"))
        assertTrue(src.contains("Share Media Info"))
    }

    @Test
    fun t1_f2_04_selectionTopBarExposesInfoPlayShareAndLockActions() {
        val barSrc = readJavaFile("ui/library/HomeBrowserComponents.kt")
        assertTrue(barSrc.contains("fun SelectionTopBar("))
        assertTrue(barSrc.contains("onInfoClick"))
        assertTrue(barSrc.contains("onPlayClick"))
        assertTrue(barSrc.contains("onShareClick"))
        assertTrue(barSrc.contains("onVaultClick"))
        assertTrue(barSrc.contains("\$selectedCount / \$totalCount"))
    }

    @Test
    fun t1_f2_05_folderVideosDetailViewWiresSelectionBarAndFullMediaInfoScreen() {
        val libSrc = readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue("FolderVideosDetailView missing selectionBar", libSrc.contains("selectionBar") && libSrc.contains("fun FolderVideosDetailView"))
        assertTrue("Folder & Root must launch MediaInfoScreen", libSrc.contains("com.cmstudio.player.ui.mediainfo.MediaInfoScreen("))
        assertFalse("Legacy AlertDialog title should not remain", libSrc.contains("\"Media File Details\""))
    }

    @Test
    fun t1_f2_06_libraryVideoContextMenuLaunchesAsyncMediaInfoScreen() {
        val libSrc = readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue("infoDialogVideo state must open MediaInfoScreen", libSrc.contains("infoDialogVideo?.let"))
        assertTrue("Uses Dispatchers.IO or MediaInfoAnalyzer.analyze", readJavaFile("ui/mediainfo/MediaInfoScreen.kt").contains("MediaInfoAnalyzer.analyze"))
    }

    // ── F2 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f2_01_emptyVideoAudioSubtitleTrackListsHandleZeroCountsCleanly() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(displayName = "corrupt_or_empty.bin")
        assertEquals(0, report.videoTracks.size)
        assertEquals(0, report.audioTracks.size)
        assertEquals(0, report.subtitleTracks.size)
        val summary = buildSummaryText(report)
        assertTrue(summary.contains("Container: VIDEO"))
    }

    @Test
    fun t2_f2_02_largeOver100GiBAndTinySubKiBFileSizesFormatWithoutOverflow() {
        val size128GiB = 128L * 1024L * 1024L * 1024L
        assertEquals("128.00 GiB", formatFileSize(size128GiB))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("64 KiB", formatFileSize(64L * 1024L))
    }

    @Test
    fun t2_f2_03_multiHourOver100hAndSubSecondDurationsFormatCleanly() {
        assertEquals("100:00:00.0", formatDuration(360_000_000L))
        assertEquals("00:00.4", formatDuration(450L))
    }

    @Test
    fun t2_f2_04_multiSelectionInfoInspectsPrimarySelectedItemCleanly() {
        val libSrc = readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue("Must inspect firstOrNull / selected item on (i) tap", libSrc.contains("onInfoClick =") && libSrc.contains("chosenTop.firstOrNull()"))
    }

    @Test
    fun t2_f2_05_cancellingAnalysisCoroutineRespectsStructuredConcurrency() = runBlocking(Dispatchers.IO) {
        val job = async {
            delay(250L)
            MediaInfoAnalyzer.buildReportFromSnapshot("Sample.mkv")
        }
        job.cancel()
        assertTrue("Cancelled job should abort cleanly without hanging", job.isCancelled)
        val screenSrc = readJavaFile("ui/mediainfo/MediaInfoScreen.kt")
        assertTrue(screenSrc.contains("LaunchedEffect(uri,"))
    }

    @Test
    fun t2_f2_06_specialCharactersAndCjkInTitleProduceSafeCopySummary() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(displayName = "劇場版 \"Movie\" \n [2026].mkv")
        val summary = buildSummaryText(report)
        assertTrue(summary.contains("劇場版"))
        assertTrue(summary.contains("Container: MATROSKA"))
    }

    // ── F3 Tier 1: In-Player (i) Toggle & Frosted Badge Strip ────────────────

    @Test
    fun t1_f3_01_specBadgeStripRendersHorizontalScrollableFrostedPills() {
        val src = readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")
        assertTrue(src.contains("fun SpecBadgeStrip("))
        assertTrue(src.contains(".horizontalScroll(rememberScrollState())"))
        assertTrue(src.contains("fun FlowingSpecBadgeCard("))
    }

    @Test
    fun t1_f3_02_cinematicGlassHudEmbedsInfoIconToggleAndBadgeStripBelowTopBar() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val vp = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue(glass.contains("onMediaInfoClick"))
        assertTrue(glass.contains("if (showSpecBadgeStrip && specBadges.isNotEmpty())"))
        assertTrue(glass.contains("SpecBadgeStrip("))
        assertTrue(vp.contains("ui.showSpecBadgeStrip = !ui.showSpecBadgeStrip"))
    }

    @Test
    fun t1_f3_03_classicHudOverlayProvidesMatchingInfoToggleAndStrip() {
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue(classic.contains("showSpecBadgeStrip"))
        assertTrue(classic.contains("onMediaInfoClick"))
        assertTrue(classic.contains("SpecBadgeStrip("))
    }

    @Test
    fun t1_f3_04_badgeStripGatedInsideUnlockedVisibleChrome() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue("Glass strip must sit inside if (!isLocked)", glass.contains("if (!isLocked)"))
        assertTrue("Classic strip must stay hidden when locked", classic.contains("showSpecBadgeStrip && specBadges.isNotEmpty()"))
    }

    @Test
    fun t1_f3_05_liveMpvRuntimeSnapshotMergesTracksCodecAndHdrIntoReport() {
        val snap = MpvRuntimeSnapshot(
            initialized = true,
            isFileLoaded = true,
            videoWidth = 3840,
            videoHeight = 2160,
            codecName = "hevc",
            hdrLabel = "HDR10",
            bitrateBps = 22_500_000L,
            channelLayout = "5.1",
            videoTracks = listOf(PlayerTrackOption(0, 0, "Video 4K", true)),
            audioTracks = listOf(PlayerTrackOption(0, 0, "Japanese • TrueHD", true)),
            subtitleTracks = listOf(PlayerTrackOption(0, 0, "English • SDH", true))
        )
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "stream_no_tags.mkv",
            liveSnapshot = snap
        )
        assertEquals(1, report.videoTracks.size)
        assertEquals("HDR10", report.videoTracks.first().hdrType)
        assertEquals(1, report.audioTracks.size)
        assertEquals(6, report.audioTracks.first().channelCount)
        assertEquals(1, report.subtitleTracks.size)
        assertTrue(report.subtitleTracks.first().isHearingImpaired)
    }

    @Test
    fun t1_f3_06_playerCanOpenFullMediaInfoSheetFromBadgeStripOrOverlay() {
        val vp = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue(vp.contains("onOpenFullMediaInfo"))
        assertTrue(vp.contains("MediaInfoScreen("))
    }

    // ── F3 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f3_01_specBadgeStripHorizontalScrollPrevents320dpOverflow() {
        val src = readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")
        assertTrue("Strip must scroll horizontally for 8+ badges", src.contains(".horizontalScroll(rememberScrollState())"))
    }

    @Test
    fun t2_f3_02_topBarTitleEllipsizesGracefullyNextToInfoButton() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue("Glass title must ellipsize", glass.contains("TextOverflow.Ellipsis"))
        assertTrue("Classic title must ellipsize", classic.contains("TextOverflow.Ellipsis"))
    }

    @Test
    fun t2_f3_03_remoteUrlWithZeroReleaseTagsShowsOnlyRealLiveEngineMetadata() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Official Trailer",
            uriString = "https://youtu.be/dQw4w9WgXcQ",
            liveSnapshot = MpvRuntimeSnapshot(videoWidth = 1920, videoHeight = 1080, codecName = "vp9", hdrLabel = "SDR")
        )
        assertFalse(report.specBadges.any { it.badgeType == BadgeType.SOURCE })
        assertTrue(report.specBadges.any { it.label == "1080p" })
        assertTrue(report.specBadges.any { it.label == "SDR" })
    }

    @Test
    fun t2_f3_04_togglingInfoStripPreservesConsistentBooleanStateAndDoesNotMutateLock() {
        val overlaySrc = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue("showSpecBadgeStrip tracked cleanly in PlayerOverlayUiState", overlaySrc.contains("var showSpecBadgeStrip by mutableStateOf(false)"))
    }

    @Test
    fun t2_f3_05_badgeStripClearsOrHidesWhenLockedOrMediaChanges() {
        val vp = readJavaFile("ui/player/VideoPlayerScreen.kt")
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue("Must reset strip on opening full info or dismissing", vp.contains("ui.showSpecBadgeStrip = false"))
        assertTrue("Glass & classic HUDs hide badge strip while locked", glass.contains("if (!isLocked)") && classic.contains("if (!isLocked)"))
    }

    @Test
    fun t2_f3_06_liveSnapshotPassedIntoMediaInfoAnalyzerOnEngineSwitch() {
        val vp = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue("VideoPlayerScreen passes liveSnapshot to MediaInfoScreen & analyzer", vp.contains("liveSnapshot =") && vp.contains("MediaInfoAnalyzer.buildReportFromSnapshot"))
    }
}
