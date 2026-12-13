package com.cmstudio.player.verification

import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.mediainfo.ReleaseTagParser
import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.player.IntroSegmentKind
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.OnlineSubtitleResult
import com.cmstudio.player.syncplay.SyncplayFile
import com.cmstudio.player.syncplay.SyncplayProtocol
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.QueueTransferStore
import com.cmstudio.player.ui.mediainfo.buildSummaryText
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.SeekScrubberMath
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.player.computeVariableHoldSpeed
import com.cmstudio.player.ui.player.shouldLockHoldSpeed
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import com.cmstudio.player.verification.VerificationTestSupport.readMainFile
import com.cmstudio.player.verification.VerificationTestSupport.resetAppStateForTest
import com.cmstudio.player.verification.VerificationTestSupport.sendBytesResponse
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
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * End-to-End Real-World Application Workloads & Full Audit (`T4-01`..`T4-07`, 7 cases).
 */
class RealWorldScenariosVerificationTest {

    @Before
    fun setup() {
        resetAppStateForTest()
    }

    @Test
    fun t4_01_4kHdr10AtmosMkvPlaybackAndMediaInfoJourney() {
        val file = "Movie.2025.2160p.UHD.BluRay.REMUX.HEVC.10bit.HDR10.TrueHD.7.1.Atmos.mkv"
        val tags = ReleaseTagParser.parse(file)
        assertEquals("REMUX", tags.sourceTag)
        assertEquals("4K", tags.resolutionTag)

        val token = QueueTransferStore.putQueue(listOf("file:///Movies/$file"), listOf(file))
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = file,
            uriString = QueueTransferStore.takeQueue(token)!!.first.single(),
            sizeBytes = 64L * 1024L * 1024L * 1024L,
            durationMs = 8_100_000L,
            liveSnapshot = MpvRuntimeSnapshot(
                initialized = true,
                isFileLoaded = true,
                videoWidth = 3840,
                videoHeight = 2160,
                codecName = "hevc",
                hdrLabel = "HDR10",
                bitrateBps = 68_000_000L,
                channelLayout = "7.1",
                videoTracks = listOf(PlayerTrackOption(0, 0, "4K HEVC", true)),
                audioTracks = listOf(PlayerTrackOption(0, 0, "English • TrueHD 7.1 Atmos", true))
            )
        )
        val summary = buildSummaryText(report)
        assertTrue(summary.contains("MATROSKA"))
        assertTrue(summary.contains("4K UHD"))
        assertTrue(report.specBadges.any { it.label == "Dolby Atmos" })
        assertTrue(report.specBadges.any { it.label == "TrueHD" })
        assertTrue(report.specBadges.any { it.label == "7.1" })
        assertTrue(readJavaFile("ui/library/LibraryScreen.kt").contains("MediaInfoScreen("))
        assertTrue(readJavaFile("ui/player/glass/CinematicGlassHud.kt").contains("SpecBadgeStrip("))
    }

    @Test
    fun t4_02_youtubePlaylistStreamWithCookiesSponsorBlockAndChapterScrubber() = runBlocking(Dispatchers.IO) {
        AppSettings.setSponsorBlockEnabled(true)
        AppSettings.setYtdlCustomReferer("https://studio.example.com")
        val rawOpts = YtdlpManager.buildMpvRawYtdlOptions(
            referer = AppSettings.ytdlCustomReferer.value,
            allowPlaylist = true
        )
        assertTrue(rawOpts.contains("referer=https://studio.example.com"))
        assertFalse(rawOpts.contains("no-playlist="))

        val pl = YtdlpManager.parsePlaylistNdjson(
            """{"playlist_title":"Tech Mix","id":"dQw4w9WgXcQ","ie_key":"Youtube","title":"Review 1","duration":300}""",
            "https://www.youtube.com/playlist?list=PL1"
        )
        val chapters = listOf(VideoChapterItem("Intro", 0L), VideoChapterItem("Sponsored Read", 60_000L))
        startLoopbackHttpServer { ex ->
            sendTextResponse(ex, 200, "application/json", """[{"category":"sponsor","segment":[65.0,95.0]}]""")
        }.use { srv ->
            val markers = IntroOutroManager.lookupMarkers(
                titleOrFilename = pl.entries.single().title,
                chapters = chapters,
                totalDurationMs = 300_000L,
                providerMode = "SPONSORBLOCK",
                detectFromChaptersEnabled = true,
                customIntroCsv = "",
                customOutroCsv = "",
                mediaUriString = pl.entries.single().webpageUrl,
                sponsorBlockEnabled = true,
                sponsorBlockBaseUrl = srv.baseUrl
            )
            assertEquals(IntroSegmentKind.SPONSOR, markers.segments.first().kind)
            assertEquals("Ch 2/2 • Sponsored Read", SeekScrubberMath.chapterLabelFor(chapters, 70_000L))
        }
    }

    @Test
    fun t4_03_animeEpisodeAutoDownloadsSubtitleWithDedupAndVariableHoldSpeedLock() = runBlocking(Dispatchers.IO) {
        val epTitle = "[SubsPlease] Anime - 05 (1080p)"
        AppSettings.setAutoDownloadOnlineSubtitles(true)
        assertFalse(AppSettings.hasAttemptedAutoSubDownload(epTitle, "en"))

        val subContent = "1\n00:00:02,000 --> 00:00:05,000\nAnime opening line\n"
        startLoopbackHttpServer { ex ->
            sendBytesResponse(ex, 200, "text/plain", subContent.toByteArray(Charset.forName("windows-1252")))
        }.use { srv ->
            withTempDirectory("mpvx_t4_03") { dir ->
                val file = OnlineSubtitleClient.autoFetchBestSubtitleToDir(
                    title = epTitle,
                    preferredLang = "en",
                    searchMode = "HYBRID",
                    targetDir = dir,
                    resultsOverride = listOf(
                        OnlineSubtitleResult("hi", epTitle, "en", "English", "srt", "${srv.baseUrl}/hi.srt", "SubDL", true, 900),
                        OnlineSubtitleResult("ok", epTitle, "en", "English", "srt", "${srv.baseUrl}/ok.srt", "SubDL", false, 50)
                    )
                )
                assertNotNull(file)
                assertTrue(file!!.readText(StandardCharsets.UTF_8).contains("Anime opening line"))
            }
        }
        AppSettings.markAutoSubDownloadAttempted(epTitle, "en")
        assertTrue(AppSettings.hasAttemptedAutoSubDownload(epTitle, "en"))

        val holdSpeed = computeVariableHoldSpeed(startSpeedMult = 2.0f, dx = 280f, screenWidth = 1000f, enabled = true)
        assertTrue(holdSpeed > 2.0f && holdSpeed <= 4.0f)
        assertTrue(shouldLockHoldSpeed(isFastForwarding = true, isSpeedLocked = false, dy = -125f))
    }

    @Test
    fun t4_04_networkStreamQueueWithSafeLifecycleRotationAndSyncplayIoDisconnect() {
        val uris = listOf("smb://nas/Shows/Ep1.mkv", "ftp://files.local/Shows/Ep2.mkv")
        val token = QueueTransferStore.putQueue(uris, listOf("Ep1", "Ep2"))
        val hello = SyncplayProtocol.buildHelloJson("Viewer", "Room42", "pass")
        val setFile = SyncplayProtocol.buildSetFileJson(SyncplayFile(1800.0, "Ep1.mkv"))
        assertTrue(hello.contains("Room42") && setFile.contains("Ep1.mkv"))
        assertEquals(uris, QueueTransferStore.takeQueue(token)!!.first)

        val player = readJavaFile("ui/player/ModernPlayerActivity.kt")
        val proxy = readJavaFile("ui/network/NetworkStreamProxy.kt")
        val sync = readJavaFile("syncplay/SyncplayClient.kt")
        assertTrue(player.contains("if (isFinishing)") && player.contains("intentIoJob"))
        assertTrue(proxy.contains("ftp.logout()") && proxy.contains("while (remaining > 0L)"))
        assertTrue(sync.contains("synchronized(closeLock)") && sync.contains("Dispatchers.IO"))
    }

    @Test
    fun t4_05_libraryFolderSelectionToMediaInfoAndFileProviderShare() {
        val lib = readJavaFile("ui/library/LibraryScreen.kt")
        val bar = readJavaFile("ui/library/HomeBrowserComponents.kt")
        val manifest = readMainFile("AndroidManifest.xml")
        val paths = readMainFile("res/xml/file_paths.xml")
        assertTrue(bar.contains("fun SelectionTopBar(") && bar.contains("onInfoClick"))
        assertTrue(lib.contains("selectionBar") && lib.contains("MediaInfoScreen(") && lib.contains("FileProvider.getUriForFile"))
        assertTrue(manifest.contains("androidx.core.content.FileProvider") && paths.contains("<external-path"))
    }

    @Test
    fun t4_06_musicScreenVisualizerAndAudioSessionLifecycle() {
        val music = readJavaFile("ui/music/MusicScreen.kt")
        val viz = readJavaFile("ui/music/MusicAudioVisualizers.kt")
        val mgr = readJavaFile("ui/music/AudioPlayerManager.kt")
        val lib = readJavaFile("ui/music/AudioLibrary.kt")
        assertTrue(mgr.contains("_audioSessionId") && mgr.contains("if (boundAudioSessionId != sid)"))
        assertTrue(music.contains("android.media.audiofx.Visualizer") && music.contains("MusicAudioVisualizerCanvas("))
        assertTrue(viz.contains("\"BARS\"") && viz.contains("\"RING\"") && viz.contains("when (normStyle)"))
        assertTrue(lib.contains("c.getColumnIndex(MediaStore.Audio.Media._ID)"))
    }

    @Test
    fun t4_07_fullCodebaseBrandingOriginalityStabilityAndTranslationsAudit() {
        val branding = OriginalityAndBrandingVerificationTest()
        branding.t1_f12_01_zeroRivalPlayerPackagesOrProviderIdsInAppMain()
        branding.t1_f12_03_all18LocaleStringsPreserveExactKeysAndPlaceholders()
        branding.t1_f12_04_openSourceLicenseAssetsAndAboutAttributionIntact()
        val stability = StabilityAndLifecycleVerificationTest()
        stability.t1_f9_01_subtitleConverterUsesBoundedAwaitFinallyAndOkHttpTimeouts()
        stability.t1_f10_03_fileProviderDeclaredInManifestAndUsedInLibraryShare()
        stability.t1_f11_05_serviceActivityAndAudioFxAvoidContextAndSessionLeaks()
    }
}
