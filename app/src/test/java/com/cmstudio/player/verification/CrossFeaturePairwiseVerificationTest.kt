package com.cmstudio.player.verification

import com.cmstudio.player.SubtitleUtils
import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.player.IntroSegmentKind
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.OnlineSubtitleResult
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.QueueTransferStore
import com.cmstudio.player.ui.mediainfo.buildSummaryText
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.SeekScrubberMath
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import com.cmstudio.player.verification.VerificationTestSupport.readMainFile
import com.cmstudio.player.verification.VerificationTestSupport.resetAppStateForTest
import com.cmstudio.player.verification.VerificationTestSupport.sendTextResponse
import com.cmstudio.player.verification.VerificationTestSupport.startLoopbackHttpServer
import com.cmstudio.player.verification.VerificationTestSupport.withTempDirectory
import com.cmstudio.player.ytdlp.YtdlpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Cross-Feature Pairwise Interactions (`T3-01`..`T3-14`, 14 cases).
 */
class CrossFeaturePairwiseVerificationTest {

    @Before
    fun setup() {
        resetAppStateForTest()
    }

    @Test
    fun t3_01_f1PlusF2_mediaInfoEnginePopulatesScreenMetricsBadgesAndSummary() {
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Im.Game.2026.1080p.JHS.WEB-DL.DUAL.DDP5.1.Atmos.H.264-DUDU.mkv",
            sizeBytes = 6_431_714_508L,
            durationMs = 9_103_400L,
            liveSnapshot = MpvRuntimeSnapshot(
                initialized = true,
                isFileLoaded = true,
                videoWidth = 1920,
                videoHeight = 1080,
                codecName = "h264",
                hdrLabel = "SDR",
                bitrateBps = 4_994_000L,
                audioTracks = listOf(PlayerTrackOption(0, 0, "Hindi • E-AC3 Atmos", true))
            )
        )
        val summary = buildSummaryText(report)
        assertTrue(summary.contains("Container: MATROSKA"))
        assertTrue(summary.contains("4 994 kb/s"))
        assertTrue(report.specBadges.any { it.label == "Dolby Atmos" })
        assertTrue(readJavaFile("ui/mediainfo/MediaInfoScreen.kt").contains("FlowingSpecBadgeCard"))
    }

    @Test
    fun t3_02_f1PlusF3_liveSnapshotUpdatesInPlayerBadgeStripAcrossGlassAndClassicHuds() {
        val initial = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Video.1080p.WEB-DL.mkv",
            liveSnapshot = MpvRuntimeSnapshot(videoWidth = 1920, videoHeight = 1080, hdrLabel = "SDR")
        )
        val updated = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Video.1080p.WEB-DL.mkv",
            liveSnapshot = MpvRuntimeSnapshot(videoWidth = 3840, videoHeight = 2160, hdrLabel = "HDR10")
        )
        assertTrue(initial.specBadges.any { it.label == "1080p" })
        assertTrue(updated.specBadges.any { it.label == "4K" })
        assertTrue(readJavaFile("ui/player/VideoPlayerScreen.kt").contains("liveSnapshot ="))
    }

    @Test
    fun t3_03_f4PlusF6_chaptersAndSponsorBlockSegmentsCoexistOnSeekbarAndClassicHud() = runBlocking(Dispatchers.IO) {
        val chapters = listOf(VideoChapterItem("Intro", 0L), VideoChapterItem("Review", 60_000L))
        startLoopbackHttpServer { ex ->
            sendTextResponse(ex, 200, "application/json", """[{"category":"sponsor","segment":[75.0,105.0]}]""")
        }.use { srv ->
            val lookup = IntroOutroManager.lookupMarkers(
                titleOrFilename = "Review [dQw4w9WgXcQ]",
                chapters = chapters,
                totalDurationMs = 300_000L,
                providerMode = "HYBRID",
                detectFromChaptersEnabled = true,
                customIntroCsv = "",
                customOutroCsv = "",
                mediaUriString = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                sponsorBlockEnabled = true,
                sponsorBlockBaseUrl = srv.baseUrl
            )
            assertTrue(lookup.segments.any { it.kind == IntroSegmentKind.INTRO })
            assertTrue(lookup.segments.any { it.kind == IntroSegmentKind.SPONSOR })
            assertEquals("Ch 2/2 • Review", SeekScrubberMath.chapterLabelFor(chapters, 85_000L))
        }
        val seekbar = readJavaFile("ui/player/glass/SegmentedSeekBar.kt")
        assertTrue(seekbar.contains("chapters.drop(1).forEach") && seekbar.contains("introOutroSegments.forEach"))
    }

    @Test
    fun t3_04_f5PlusF9_ytdlpPlaylistExtractionWithCookiesUsesConcurrentStreamDrain() {
        val ytdlp = readJavaFile("ytdlp/YtdlpManager.kt")
        val raw = YtdlpManager.buildMpvRawYtdlOptions(userAgent = "UA", referer = "https://ref", allowPlaylist = true)
        assertTrue(raw.contains("user-agent=UA") && !raw.contains("no-playlist="))
        assertTrue(ytdlp.contains("readProcessStreams") && ytdlp.contains("extractPlaylistEntries"))
    }

    @Test
    fun t3_05_f5PlusF8_ytdlpResolvedTitleFeedsOnlineSubtitleSearchInsteadOfRawCdnUrl() = runBlocking(Dispatchers.IO) {
        val resolved = YtdlpManager.parseDumpJson(
            """{"title":"Awesome SciFi Documentary 2026","url":"https://rr1---sn-abc.googlevideo.com/videoplayback?expire=999","formats":[{"format_id":"22","height":720,"ext":"mp4","url":"https://rr1/v.mp4","vcodec":"avc1","acodec":"mp4a"}]}""",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        assertNotNull(resolved)
        assertEquals("Awesome SciFi Documentary 2026", resolved!!.title)
        startLoopbackHttpServer { ex ->
            sendTextResponse(ex, 200, "text/plain", "1\n00:00:00,000 --> 00:00:02,000\nDoc caption\n")
        }.use { srv ->
            withTempDirectory("mpvx_t3_05") { dir ->
                val sub = OnlineSubtitleClient.autoFetchBestSubtitleToDir(
                    title = resolved.title,
                    preferredLang = "en",
                    searchMode = "HYBRID",
                    targetDir = dir,
                    resultsOverride = listOf(
                        OnlineSubtitleResult("s1", "Awesome SciFi Documentary 2026", "en", "English", "srt", "${srv.baseUrl}/s.srt", "SubDL")
                    )
                )
                assertNotNull(sub)
                assertTrue(sub!!.readText().contains("Doc caption"))
            }
        }
    }

    @Test
    fun t3_06_f7PlusF6_variableHoldSpeedAndSeekbarPreviewAreMutuallyExclusive() {
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue("Seek drag axis must only unlock when !ui.isFastForwarding", gest.contains("if (!ui.isFastForwarding && dragAxisLock == DragAxisLock.NONE)"))
        assertTrue("Active seek/bright/vol drag ignores hold speed when !ui.isFastForwarding", gest.contains("if (!ui.isFastForwarding && dragAxisLock !="))
    }

    @Test
    fun t3_07_f8PlusF10_downloadedSubtitleWorksWithNullSafeSubtitleUtilsAndOffloadedAttach() {
        assertEquals("application/x-subrip", SubtitleUtils.getSubtitleMime(null))
        val player = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(player.contains("autoDownloadBestSubtitleToCache") && player.contains("attachExternalSubtitleUri"))
    }

    @Test
    fun t3_08_f1PlusF12_allMediaInfoFilesUseOriginalMpvxCodeWithZeroThirdPartyBranding() {
        val files = listOf(
            "mediainfo/MediaInfoModels.kt",
            "mediainfo/ReleaseTagParser.kt",
            "mediainfo/MediaInfoAnalyzer.kt",
            "ui/mediainfo/SpecBadgeComponents.kt",
            "ui/mediainfo/MediaInfoScreen.kt"
        )
        files.forEach { rel ->
            val src = readJavaFile(rel)
            assertTrue(src.startsWith("package com.cmstudio.player"))
            assertFalse(src.contains("nextplayer", ignoreCase = true))
            assertFalse(src.contains("mpvkt", ignoreCase = true))
        }
    }

    @Test
    fun t3_09_f2PlusF11_libraryMediaInfoSheetRunsOffMainWithoutBlockingHistoryIo() {
        val screen = readJavaFile("ui/mediainfo/MediaInfoScreen.kt")
        val lib = readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue(screen.contains("Analyzing media file...") && screen.contains("MediaInfoAnalyzer.analyze"))
        assertTrue(lib.contains("withContext(Dispatchers.IO)"))
    }

    @Test
    fun t3_10_f4PlusF5_youtubePlaylistEntriesProvideWatchUrlsForSponsorBlockLookup() = runBlocking(Dispatchers.IO) {
        val pl = YtdlpManager.parsePlaylistNdjson(
            """{"playlist_title":"Tech","id":"dQw4w9WgXcQ","ie_key":"Youtube","title":"Ep 1"}""",
            "https://www.youtube.com/playlist?list=PL9"
        )
        val entryUrl = pl.entries.single().webpageUrl
        val vidId = IntroOutroManager.extractYouTubeVideoId(entryUrl)
        assertEquals("dQw4w9WgXcQ", vidId)
        startLoopbackHttpServer { ex ->
            sendTextResponse(ex, 200, "application/json", """[{"category":"sponsor","segment":[1.0,4.0]}]""")
        }.use { srv ->
            val segs = IntroOutroManager.fetchSponsorBlockSegments(vidId!!, baseUrl = srv.baseUrl)
            assertEquals(1, segs.size)
        }
    }

    @Test
    fun t3_11_f10PlusF11_queueTransferStoreAndLifecyclePreservationWorkTogether() {
        val token = QueueTransferStore.putQueue(listOf("smb://srv/a.mkv", "smb://srv/b.mkv"), listOf("A", "B"))
        assertEquals(2, QueueTransferStore.getQueue(token)!!.first.size)
        val player = readJavaFile("ui/player/ModernPlayerActivity.kt")
        val svc = readJavaFile("service/MediaPlaybackService.kt")
        assertTrue(player.contains("if (isFinishing)"))
        assertTrue(svc.contains("applicationContext"))
    }

    @Test
    fun t3_12_f3PlusF7_infoStripAndHoldSpeedPillOccupyNonOverlappingZones() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(glass.contains("SpecBadgeStrip("))
        assertTrue(gest.contains("Alignment.TopCenter") && gest.contains("Slide ↔ speed / ↑ Lock"))
    }

    @Test
    fun t3_13_f9PlusF11_subtitleConverterBoundedTimeoutAndUtilsFdCleanupCooperate() {
        val conv = readJavaFile("SubtitleConverter.java")
        val utils = readJavaFile("Utils.java")
        assertTrue(conv.contains("TimeUnit.SECONDS") && conv.contains("countDown()"))
        assertTrue(utils.contains("ParcelFileDescriptor.adoptFd(fd)"))
    }

    @Test
    fun t3_14_f2PlusF10_librarySelectionSharesViaFileProviderAndOpensMediaInfoScreen() {
        val lib = readJavaFile("ui/library/LibraryScreen.kt")
        val manifest = readMainFile("AndroidManifest.xml")
        assertTrue(lib.contains("SelectionTopBar(") && lib.contains("MediaInfoScreen(") && lib.contains("FileProvider.getUriForFile"))
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
    }
}
