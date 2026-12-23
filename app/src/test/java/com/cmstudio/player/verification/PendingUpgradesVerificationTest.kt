package com.cmstudio.player.verification

import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.player.IntroOutroSegment
import com.cmstudio.player.player.IntroSegmentKind
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.engine.PlaybackEngineResolver
import com.cmstudio.player.mediainfo.AudioTrackInfo
import com.cmstudio.player.mediainfo.ChapterInfoItem
import com.cmstudio.player.mediainfo.ContainerMetadataParser
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.mediainfo.SubtitleTrackInfo
import com.cmstudio.player.mediainfo.VideoTrackInfo
import com.cmstudio.player.net.MpvxHttpHeaderHelper
import com.cmstudio.player.net.MpvxOkHttpDataSource
import com.cmstudio.player.net.StreamProbeClient
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.OnlineSubtitleResult
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.SeekScrubberMath
import java.util.concurrent.atomic.AtomicInteger
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.player.computeVariableHoldSpeed
import com.cmstudio.player.ui.player.formatDurationPreview
import com.cmstudio.player.ui.player.shouldLockHoldSpeed
import com.cmstudio.player.verification.VerificationTestSupport.createSingleEntryZip
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import com.cmstudio.player.verification.VerificationTestSupport.resetAppStateForTest
import com.cmstudio.player.verification.VerificationTestSupport.resolveJavaExecutable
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream

/**
 * Pending Upgrades Verification (`F4` SponsorBlock, `F5` yt-dlp Playlist/Cookies,
 * `F6` Scrubber Polish, `F7` Variable Hold Speed & Music Spectrum, `F8` Auto-Download Subs — 60 cases).
 */
class PendingUpgradesVerificationTest {

    @Before
    fun setup() {
        resetAppStateForTest()
    }

    // ── F4 Tier 1: SponsorBlock Integration ──────────────────────────────────

    @Test
    fun t1_f4_01_extractsYouTubeVideoIdFromAllStandardUrlAndFilenamePatterns() {
        val inputs = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ",
            "Music Video [dQw4w9WgXcQ].mkv"
        )
        inputs.forEach { raw ->
            assertEquals("Failed for input: $raw", "dQw4w9WgXcQ", IntroOutroManager.extractYouTubeVideoId(raw))
        }
    }

    @Test
    fun t1_f4_02_parsesSponsorBlockSkipSegmentsJsonAcrossAllSupportedCategories() {
        val json = """
            [
              {"category":"sponsor","segment":[12.5, 45.0]},
              {"category":"selfpromo","segment":[50.0, 62.5]},
              {"category":"interaction","segment":[70.0, 75.0]},
              {"category":"intro","segment":[0.0, 10.0]},
              {"category":"outro","segment":[180.0, 200.0]},
              {"category":"preview","segment":[200.0, 210.0]}
            ]
        """.trimIndent()
        val parsed = IntroOutroManager.parseSponsorBlockJson(json)
        assertEquals(6, parsed.size)
        assertEquals(
            listOf(
                IntroSegmentKind.SPONSOR,
                IntroSegmentKind.SELF_PROMO,
                IntroSegmentKind.INTERACTION,
                IntroSegmentKind.INTRO,
                IntroSegmentKind.OUTRO,
                IntroSegmentKind.PREVIEW
            ),
            parsed.map { it.kind }
        )
        assertEquals(12_500L, parsed[0].startMs)
        assertEquals(45_000L, parsed[0].endMs)
        assertTrue(parsed.all { it.source == "SponsorBlock" })
    }

    @Test
    fun t1_f4_03_fetchSponsorBlockSegmentsSucceedsAgainstLoopbackServer() = runBlocking(Dispatchers.IO) {
        var seenPath = ""
        var seenVideoId = ""
        var seenUserAgent = ""
        startLoopbackHttpServer { ex ->
            seenPath = ex.requestURI.path
            seenVideoId = ex.requestURI.rawQuery.orEmpty()
            seenUserAgent = ex.requestHeaders.getFirst("User-Agent").orEmpty()
            sendTextResponse(
                ex,
                200,
                "application/json",
                """[{"category":"sponsor","segment":[10.0,25.5]}]"""
            )
        }.use { srv ->
            val segments = IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "dQw4w9WgXcQ",
                categories = setOf("sponsor", "intro"),
                baseUrl = srv.baseUrl
            )
            assertEquals("/skipSegments", seenPath)
            assertTrue(seenVideoId.contains("videoID=dQw4w9WgXcQ"))
            assertTrue("Expected MPVX User-Agent, got $seenUserAgent", seenUserAgent.startsWith("MPVXPlayer/"))
            assertEquals(1, segments.size)
            assertEquals(IntroSegmentKind.SPONSOR, segments.first().kind)
            assertEquals(10_000L, segments.first().startMs)
            assertEquals(25_500L, segments.first().endMs)
        }
    }

    @Test
    fun t1_f4_04_appSettingsPersistsSponsorBlockProviderCategoriesAndAutoSkip() {
        val prefs = resetAppStateForTest()
        AppSettings.setIntroProvider("sponsorblock")
        assertEquals("SPONSORBLOCK", AppSettings.introProvider.value)

        AppSettings.setSponsorBlockCategories(setOf("sponsor", "intro"))
        assertEquals(setOf("sponsor", "intro"), AppSettings.sponsorBlockCategories.value)
        AppSettings.setAutoSkipSponsor(true)
        assertTrue(AppSettings.autoSkipSponsor.value)

        AppSettings.initWithPrefsForTest(prefs)
        assertEquals("SPONSORBLOCK", AppSettings.introProvider.value)
        assertTrue(AppSettings.autoSkipSponsor.value)

        val settingsSrc = readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settingsSrc.contains("SponsorBlock"))
    }

    @Test
    fun t1_f4_05_videoPlayerScreenPassesMediaUriToIntroOutroLookupMarkers() {
        val src = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue("lookupMarkers must receive mediaUriString", src.contains("mediaUriString = mediaUri?.toString()"))
        assertTrue(src.contains("sponsorBlockEnabled = sponsorBlockEnabled"))
        assertTrue(src.contains("autoSkipSponsor = autoSkipSponsor"))
    }

    @Test
    fun t1_f4_06_glassAndClassicHudsAndSeekbarRenderSponsorBlockMarkersAndSkipPill() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val seekbar = readJavaFile("ui/player/glass/SegmentedSeekBar.kt")
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        val sheets = readJavaFile("ui/player/PlayerAdvancedSheets.kt")
        assertTrue(seekbar.contains("introOutroSegments"))
        assertTrue(glass.contains("introOutroSegments") && glass.contains("onSkipSegment") && glass.contains("autoSkipSponsor"))
        assertTrue(classic.contains("introOutroSegments") && classic.contains("autoSkipSponsor"))
        assertTrue(sheets.contains("segmentBarColor(seg.kind)"))
    }

    // ── F4 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f4_01_nonYouTubeAndMalformedIdsReturnNullWithoutFalseSponsorBlockMatch() {
        listOf(
            null,
            "",
            "   ",
            "https://vimeo.com/12345678",
            "https://youtube.com/watch?v=tooShort",
            "https://example.com/movie.mkv"
        ).forEach { input ->
            assertNull("Expected null for $input", IntroOutroManager.extractYouTubeVideoId(input))
        }
    }

    @Test
    fun t2_f4_02_fetchSponsorBlockReturnsEmptyListGracefullyOn404And500AndConnectionError() = runBlocking(Dispatchers.IO) {
        startLoopbackHttpServer { ex ->
            val q = ex.requestURI.rawQuery.orEmpty()
            if ("NOTFOUND404" in q) {
                sendTextResponse(ex, 404, "text/plain", "Not Found")
            } else {
                sendTextResponse(ex, 500, "text/plain", "Server Error")
            }
        }.use { srv ->
            assertTrue(IntroOutroManager.fetchSponsorBlockSegments("NOTFOUND404", baseUrl = srv.baseUrl).isEmpty())
            assertTrue(IntroOutroManager.fetchSponsorBlockSegments("ERR500TEST1", baseUrl = srv.baseUrl).isEmpty())
        }
        assertTrue(
            "Unreachable port must degrade to emptyList cleanly",
            IntroOutroManager.fetchSponsorBlockSegments("dQw4w9WgXcQ", baseUrl = "http://127.0.0.1:1").isEmpty()
        )
    }

    @Test
    fun t2_f4_03_parseSponsorBlockJsonFiltersNegativeOrInvertedIntervals() {
        val malformed = """
            [
              {"category":"sponsor","segment":[30.0, 10.0]},
              {"category":"intro","segment":[-5.0, 5.0]},
              {"category":"outro"},
              {"category":"sponsor","segment":[5.0, 15.0]}
            ]
        """.trimIndent()
        val parsed = IntroOutroManager.parseSponsorBlockJson(malformed)
        assertEquals(1, parsed.size)
        assertEquals(5_000L, parsed.first().startMs)
        assertEquals(15_000L, parsed.first().endMs)
    }

    @Test
    fun t2_f4_04_unknownSponsorBlockCategoryHandledWithoutException() {
        val parsed = IntroOutroManager.parseSponsorBlockJson("""[{"category":"unknown_future_tag","segment":[5.0,15.0]}]""")
        assertEquals(1, parsed.size)
        assertEquals(IntroSegmentKind.SPONSOR, parsed.first().kind)
    }

    @Test
    fun t2_f4_05_segmentContainsUsesHalfOpenIntervalBoundaries() {
        val seg = IntroOutroSegment(IntroSegmentKind.SPONSOR, 10_000L, 25_000L, "Sponsor", "SponsorBlock")
        assertFalse(seg.contains(9_999L))
        assertTrue(seg.contains(10_000L))
        assertTrue(seg.contains(24_999L))
        assertFalse("End boundary must be exclusive [start, end)", seg.contains(25_000L))
    }

    @Test
    fun t2_f4_06_duplicateAutoSkipDedupGuardsBothGlassAndClassicHuds() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue(glass.contains("autoSkippedKeys") && glass.contains("segKey !in autoSkippedKeys.value"))
        assertTrue(classic.contains("autoSkippedSegmentKeys") && classic.contains("segKey !in autoSkippedSegmentKeys.value"))
    }

    // ── F5 Tier 1: yt-dlp Playlist Queue & Cookies/Headers ───────────────────

    @Test
    fun t1_f5_01_parsePlaylistNdjsonParsesMultiEntryPlaylistPreservingOrder() {
        val ndjson = """
            {"playlist_title":"Synthwave Mix","id":"abc12345678","ie_key":"Youtube","title":"Track One","duration":185,"uploader":"Artist A"}
            {"playlist_title":"Synthwave Mix","id":"def98765432","ie_key":"Youtube","title":"Track Two","duration":240,"channel":"Artist B"}
            {"playlist_title":"Synthwave Mix","webpage_url":"https://www.youtube.com/watch?v=ghi55555555","title":"Track Three","duration":310,"uploader":"Artist C"}
        """.trimIndent()
        val parsed = YtdlpManager.parsePlaylistNdjson(ndjson, "https://www.youtube.com/playlist?list=PL123")
        assertEquals("Synthwave Mix", parsed.playlistTitle)
        assertEquals(3, parsed.entries.size)
        assertEquals(listOf("Track One", "Track Two", "Track Three"), parsed.entries.map { it.title })
        assertEquals("https://www.youtube.com/watch?v=abc12345678", parsed.entries[0].webpageUrl)
        assertEquals("Artist B", parsed.entries[1].uploader)
    }

    @Test
    fun t1_f5_02_isPlaylistUrlDetectsYouTubePlaylistsSetsAndPlaylistPaths() {
        assertTrue(YtdlpManager.isPlaylistUrl("https://www.youtube.com/playlist?list=PLtest"))
        assertTrue(YtdlpManager.isPlaylistUrl("https://www.youtube.com/watch?v=abc12345678&list=PLmix"))
        assertTrue(YtdlpManager.isPlaylistUrl("https://soundcloud.com/artist/sets/top-tracks"))
        assertFalse(YtdlpManager.isPlaylistUrl("https://www.youtube.com/watch?v=abc12345678"))
    }

    @Test
    fun t1_f5_03_buildMpvRawYtdlOptionsFormatsCookiesHeadersAndPlaylistFlagWithoutContext() {
        withTempDirectory("mpvx_cookies") { dir ->
            val cookieFile = File(dir, "cookies.txt").apply { writeText("# Netscape HTTP Cookie File\n") }
            val optsSingle = YtdlpManager.buildMpvRawYtdlOptions(
                cookiesPath = cookieFile.absolutePath,
                userAgent = "Mozilla/5.0,Custom",
                referer = "https://site.example/watch",
                allowPlaylist = false
            )
            assertTrue(optsSingle.contains("no-playlist="))
            assertTrue(optsSingle.contains("cookies=${cookieFile.absolutePath.replace("\\", "\\\\")}"))
            assertTrue(optsSingle.contains("user-agent=Mozilla/5.0\\,Custom"))
            assertTrue(optsSingle.contains("referer=https://site.example/watch"))

            val optsPlaylist = YtdlpManager.buildMpvRawYtdlOptions(allowPlaylist = true)
            assertFalse("Playlist mode must omit no-playlist=", optsPlaylist.contains("no-playlist="))
        }
    }

    @Test
    fun t1_f5_04_appSettingsPersistsAndResetsYtdlpCookiesAndCustomHeaders() {
        resetAppStateForTest()
        AppSettings.setYtdlCookiesPath("/sdcard/Download/cookies.txt")
        AppSettings.setYtdlCustomUserAgent("MPVX-Custom/1.0")
        AppSettings.setYtdlCustomReferer("https://stream.example.com")
        assertEquals("/sdcard/Download/cookies.txt", AppSettings.ytdlCookiesPath.value)
        assertEquals("MPVX-Custom/1.0", AppSettings.ytdlCustomUserAgent.value)
        assertEquals("https://stream.example.com", AppSettings.ytdlCustomReferer.value)

        AppSettings.resetNetworkPreferences()
        assertEquals("", AppSettings.ytdlCookiesPath.value)
        assertEquals("", AppSettings.ytdlCustomUserAgent.value)
        assertEquals("", AppSettings.ytdlCustomReferer.value)
    }

    @Test
    fun t1_f5_05_ytdlpStreamResolverSheetExposesCookiesHeadersAndPlaylistQueueUi() {
        val sheetSrc = readJavaFile("ui/streams/YtdlpStreamResolverSheet.kt")
        assertTrue(sheetSrc.contains("Cookies & Headers"))
        assertTrue(sheetSrc.contains("extractPlaylistEntries"))
        assertTrue(sheetSrc.contains("onPlayPlaylist"))
        assertTrue(sheetSrc.contains("Queue All"))
    }

    @Test
    fun t1_f5_06_mainScreenAndHomeActivityLaunchResolvedPlaylistViaQueueTransferStore() {
        val mainSrc = readJavaFile("ui/MainScreen.kt")
        val homeSrc = readJavaFile("ui/ModernHomeActivity.kt")
        assertTrue(mainSrc.contains("onPlayPlaylist = onPlayResolvedQueue"))
        assertTrue(homeSrc.contains("onPlayResolvedQueue =") && homeSrc.contains("playVideo"))
    }

    // ── F5 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f5_01_isYtdlCandidateUrlRejectsBlankFtpAndDirectMediaExtensions() {
        assertFalse(YtdlpManager.isYtdlCandidateUrl(null))
        assertFalse(YtdlpManager.isYtdlCandidateUrl(""))
        assertFalse(YtdlpManager.isYtdlCandidateUrl("ftp://host/file.mp4"))
        assertFalse(YtdlpManager.isYtdlCandidateUrl("https://cdn.example.com/movie.mkv"))
        assertFalse(YtdlpManager.isYtdlCandidateUrl("https://cdn.example.com/master.m3u8"))
        assertTrue(YtdlpManager.isYtdlCandidateUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun t2_f5_02_parsePlaylistNdjsonAndDumpJsonHandleEmptyNullAndWrappedSafely() {
        val emptyPl = YtdlpManager.parsePlaylistNdjson("\nnot-json\n{}\n{\"title\":\"NoUrl\"}\n", "https://youtube.com")
        assertTrue(emptyPl.entries.isEmpty())
        assertNull(YtdlpManager.parseDumpJson("""{"title":"Empty","entries":[null,{}]}""", "https://youtube.com"))
    }

    @Test
    fun t2_f5_03_nonExistentOrDirectoryCookiesPathOmittedFromRawYtdlOptions() {
        withTempDirectory("mpvx_dir_not_file") { dir ->
            val opts = YtdlpManager.buildMpvRawYtdlOptions(cookiesPath = dir.absolutePath)
            assertFalse("Directory path must not emit cookies=", opts.contains("cookies="))
        }
        val missing = YtdlpManager.buildMpvRawYtdlOptions(cookiesPath = "/nonexistent/missing_cookies.txt")
        assertFalse(missing.contains("cookies="))
    }

    @Test
    fun t2_f5_04_crlfCharactersAreStrippedFromYtdlpUserAgentAndReferer() {
        val raw = YtdlpManager.buildMpvRawYtdlOptions(
            userAgent = "UA/1.0\r\nX-Injected: evil",
            referer = "https://a.example\nLocation: evil"
        )
        assertFalse(raw.contains('\r'))
        assertFalse(raw.contains('\n'))
        assertEquals("UA/1.0 X-Injected: evil", YtdlpManager.sanitizeHeaderParam("UA/1.0\r\nX-Injected: evil"))
    }

    @Test
    fun t2_f5_05_ytdlpReadProcessStreamsHandlesHeavyConcurrentStderrWithoutDeadlock() = runBlocking(Dispatchers.IO) {
        withTempDirectory("mpvx_heavy_stderr") { dir ->
            val javaFile = File(dir, "StderrHeavy.java")
            javaFile.writeText(
                """
                public class StderrHeavy {
                    public static void main(String[] args) {
                        StringBuilder pad = new StringBuilder();
                        for (int i = 0; i < 200; i++) pad.append("WARNING_LINE_").append(i).append(';');
                        String errLine = pad.toString();
                        for (int i = 0; i < 40; i++) System.err.println(errLine);
                        System.out.println("{\"title\":\"OK\",\"url\":\"https://cdn.example/v.mp4\",\"formats\":[]}");
                    }
                }
                """.trimIndent()
            )
            val process = ProcessBuilder(resolveJavaExecutable(), javaFile.absolutePath).directory(dir).start()
            val out = YtdlpManager.readProcessStreams(process, timeoutSec = 15L)
            assertTrue(out.completed)
            assertTrue(out.stderr.length > 100_000)
            assertTrue(out.stdout.contains("\"OK\""))
        }
    }

    @Test
    fun t2_f5_06_parsePlaylistNdjsonFiltersUnplayableNullUrlEntriesAndKeepsPlayableOnes() {
        val ndjson = """
            {"id":"a1","ie_key":"Youtube","title":"Playable 1"}
            {"title":"Missing everything"}
            {"url":"https://cdn.example/item2","title":"Playable 2"}
            {"url":"","title":"Blank Url"}
            {"webpage_url":"https://cdn.example/item3","title":"Playable 3"}
        """.trimIndent()
        val pl = YtdlpManager.parsePlaylistNdjson(ndjson, "https://youtube.com/playlist?list=1")
        assertEquals(3, pl.entries.size)
        assertEquals(listOf("Playable 1", "Playable 2", "Playable 3"), pl.entries.map { it.title })
    }

    // ── F6 Tier 1: Seekbar Chapter/Keyframe Scrubber Polish ──────────────────

    @Test
    fun t1_f6_01_chapterLabelForResolvesActiveIndexTotalCountAndTitle() {
        val chapters = listOf(
            VideoChapterItem(title = "Prologue", startMs = 0L),
            VideoChapterItem(title = "Main Act", startMs = 60_000L),
            VideoChapterItem(title = "Epilogue", startMs = 180_000L)
        )
        assertEquals("Ch 2/3 • Main Act", SeekScrubberMath.chapterLabelFor(chapters, 95_000L))
        assertEquals("Ch 1/3 • Prologue", SeekScrubberMath.chapterLabelFor(chapters, 0L))
        assertEquals("Ch 3/3 • Epilogue", SeekScrubberMath.chapterLabelFor(chapters, 200_000L))
    }

    @Test
    fun t1_f6_02_clampedOffsetDpKeepsScrubBubbleWithinViewportBounds() {
        assertEquals(0f, SeekScrubberMath.clampedOffsetDp(1000f, 144f, 0L, 100_000L), 0.01f)
        assertEquals(428f, SeekScrubberMath.clampedOffsetDp(1000f, 144f, 50_000L, 100_000L), 0.01f)
        assertEquals(856f, SeekScrubberMath.clampedOffsetDp(1000f, 144f, 100_000L, 100_000L), 0.01f)
    }

    @Test
    fun t1_f6_03_segmentedSeekBarDrawsHighContrastChapterTicks() {
        val src = readJavaFile("ui/player/glass/SegmentedSeekBar.kt")
        assertTrue(src.contains("chapters.drop(1).forEach"))
        assertTrue(src.contains("drawLine("))
    }

    @Test
    fun t1_f6_04_seekThumbnailPreviewBubbleUsesMutexAndGuardsRecycledBitmap() {
        val src = readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(src.contains("extractMutex.withLock"))
        assertTrue(src.contains("!bmp.isRecycled"))
        assertTrue(src.contains("retriever.release()"))
    }

    @Test
    fun t1_f6_05_cinematicGlassHudAnchorsPreviewBubbleInColumnWithoutSeekbarJump() {
        val glass = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        assertTrue(glass.contains("SeekThumbnailPreviewBubble("))
        assertTrue(glass.contains("liveScrubPreviewMs"))
        assertTrue(glass.contains("SeekScrubberMath.chapterLabelFor"))
    }

    @Test
    fun t1_f6_06_classicHudPropagatesChapterAndThumbnailPreviewOnScrub() {
        val classic = readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        assertTrue(classic.contains("SeekThumbnailPreviewBubble("))
        assertTrue(classic.contains("SeekScrubberMath.chapterLabelFor"))
    }

    // ── F6 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f6_01_seekBubbleStaysHiddenAndSafeWhenDurationZeroOrNegative() {
        assertEquals(0f, SeekScrubberMath.clampedOffsetDp(800f, 144f, 5_000L, 0L), 0.01f)
        val src = readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(src.contains("visible && durationMs > 0L"))
    }

    @Test
    fun t2_f6_02_outOfRangePositionClampsStrictlyToZeroThroughMaxOffset() {
        assertEquals(0f, SeekScrubberMath.clampedOffsetDp(1000f, 144f, -50_000L, 100_000L), 0.01f)
        assertEquals(856f, SeekScrubberMath.clampedOffsetDp(1000f, 144f, 999_999L, 100_000L), 0.01f)
        assertEquals("00:00", formatDurationPreview(-5000L))
    }

    @Test
    fun t2_f6_03_remoteUriCheckFallsBackCleanlyToTimestampAndChapterPill() {
        val src = readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(src.contains("SeekFramePreviewCache.isThumbnailable"))
        assertTrue(src.contains("if (canExtractFrame)"))
        assertFalse(SeekScrubberMath.isThumbnailableUri("https", "cdn.example.com", "/live/master.m3u8", "https://cdn.example.com/live/master.m3u8"))
        assertFalse(SeekScrubberMath.isThumbnailableUri("rtmp", "live.example.com", "/app/stream", "rtmp://live.example.com/app/stream"))
    }

    @Test
    fun t2_f6_04_handlesZeroAnd120DenseChaptersAccurately() {
        assertNull(SeekScrubberMath.chapterLabelFor(emptyList(), 30_000L))
        val dense = (0 until 120).map { i -> VideoChapterItem("Ch $i", i * 10_000L) }
        assertEquals("Ch 76/120 • Ch 75", SeekScrubberMath.chapterLabelFor(dense, 755_000L))
    }

    @Test
    fun t2_f6_05_recycledBitmapGuardedBeforeAsImageBitmap() {
        val src = readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(src.contains("if (bmp != null && !bmp.isRecycled)"))
        assertTrue(src.contains("cached != null && !cached.isRecycled"))
    }

    @Test
    fun t2_f6_06_quantizeBucketMsBoundariesGroupWithin1500MsBucket() {
        assertEquals(0L, SeekScrubberMath.quantizeBucketMs(1_499L))
        assertEquals(1_500L, SeekScrubberMath.quantizeBucketMs(1_500L))
        assertEquals(1_500L, SeekScrubberMath.quantizeBucketMs(2_999L))
        assertEquals(3_000L, SeekScrubberMath.quantizeBucketMs(3_000L))
    }

    // ── F7 Tier 1: Variable Hold Speed & Music Spectrum Polish ───────────────

    @Test
    fun t1_f7_01_computeVariableHoldSpeedMapsHorizontalDragAcross05xTo40x() {
        val left = computeVariableHoldSpeed(startSpeedMult = 2.0f, dx = -400f, screenWidth = 1000f, enabled = true)
        val right = computeVariableHoldSpeed(startSpeedMult = 2.0f, dx = +400f, screenWidth = 1000f, enabled = true)
        assertTrue("Left drag must slow down from 2.0x, got $left", left < 2.0f && left >= 0.5f)
        assertTrue("Right drag must speed up from 2.0x, got $right", right > 2.0f && right <= 4.0f)
    }

    @Test
    fun t1_f7_02_shouldLockHoldSpeedLocksOnUpwardSwipeBeyondThreshold() {
        assertTrue(shouldLockHoldSpeed(isFastForwarding = true, isSpeedLocked = false, dy = -120f))
        assertFalse(shouldLockHoldSpeed(isFastForwarding = true, isSpeedLocked = false, dy = -40f))
    }

    @Test
    fun t1_f7_03_videoPlayerScreenWiresLongPressSpeedVariableIntoGestureLayer() {
        val vp = readJavaFile("ui/player/VideoPlayerScreen.kt")
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(vp.contains("AppSettings.longPressSpeedVariable.collectAsState()"))
        assertTrue(vp.contains("isLongPressSpeedVarEnabled = isLongPressSpeedVarEnabled"))
        assertTrue(gest.contains("latestLongPressSpeedVar by rememberUpdatedState(isLongPressSpeedVarEnabled)"))
    }

    @Test
    fun t1_f7_04_holdSpeedPillDisplaysSlideSpeedAndLockCueWhenVariableEnabled() {
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gest.contains("Slide ↔ speed / ↑ Lock"))
    }

    @Test
    fun t1_f7_05_settingsScreenSubtitleDescribesHorizontalHoldSpeedAndSwipeUpLock() {
        val settings = readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settings.contains("Variable Hold Speed Slide"))
        assertTrue(settings.contains("Slide horizontally while holding to vary 0.5x–4.0x speed dynamically; swipe up to lock"))
    }

    @Test
    fun t1_f7_06_musicScreenWiresLiveVisualizerWithBarsWaveAndRingModes() {
        val music = readJavaFile("ui/music/MusicScreen.kt")
        val viz = readJavaFile("ui/music/MusicAudioVisualizers.kt")
        assertTrue(music.contains("android.media.audiofx.Visualizer"))
        assertTrue(music.contains("onFftDataCapture"))
        assertTrue(music.contains("MusicAudioVisualizerCanvas("))
        assertTrue(viz.contains("\"BARS\""))
        assertTrue(viz.contains("\"RING\""))
        assertTrue(viz.contains("\"ONEUI_WAVE\""))
        assertTrue(viz.contains("when (normStyle)"))
    }

    // ── F7 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f7_01_extremeHorizontalDragClampsWithin05xAnd40x() {
        assertEquals(0.5f, computeVariableHoldSpeed(2.0f, -5000f, 1000f, true), 0.001f)
        assertEquals(4.0f, computeVariableHoldSpeed(2.0f, +5000f, 1000f, true), 0.001f)
    }

    @Test
    fun t2_f7_02_disabledVariableHoldSpeedKeepsBaseHoldSpeedFixed() {
        assertEquals(2.0f, computeVariableHoldSpeed(2.0f, +300f, 1000f, enabled = false), 0.001f)
        assertEquals(2.0f, computeVariableHoldSpeed(2.0f, -300f, 1000f, enabled = false), 0.001f)
    }

    @Test
    fun t2_f7_03_disabledLongPress2xNeverEntersFastForwardHoldMode() {
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gest.contains("if (latestLongPress2x && distance < 22f && holdDuration > 450L"))
    }

    @Test
    fun t2_f7_04_releasingFingerPreservesLockedSpeedAndRestoresUnlockedSpeed() {
        val gest = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gest.contains("if (ui.isFastForwarding)") && gest.contains("!ui.isSpeedLocked"))
        assertTrue(gest.contains("onSpeedChange(ui.speedBeforeHold)"))
    }

    @Test
    fun t2_f7_05_musicVisualizerOffDisablesCaptureAndSkipsDrawing() {
        val music = readJavaFile("ui/music/MusicScreen.kt")
        assertTrue(music.contains("if (visualizerStyle == \"OFF\" || !isPlaying"))
        assertTrue(music.contains("if (visualizerStyle != \"OFF\")"))
    }

    @Test
    fun t2_f7_06_musicVisualizerHandlesInvalidCaptureAndPermissionFallbackCleanly() {
        val music = readJavaFile("ui/music/MusicScreen.kt")
        assertTrue(music.contains("RECORD_AUDIO"))
        assertTrue(music.contains("runCatching") && music.contains("visualizer?.release()"))
    }

    // ── F8 Tier 1: Per-Title Auto-Download Preferred Online Subtitles ────────

    @Test
    fun t1_f8_01_rankSubtitleResultsPrefersExactPreferredLangAndNonHiOverHi() {
        val hiHigherDl = OnlineSubtitleResult("1", "Movie.2026.1080p", "en", "English", "srt", "http://x/1", "SubDL", isHearingImpaired = true, downloadCount = 50_000)
        val nonHiLowerDl = OnlineSubtitleResult("2", "Movie.2026.1080p", "en", "English", "srt", "http://x/2", "SubDL", isHearingImpaired = false, downloadCount = 100)
        val spanish = OnlineSubtitleResult("3", "Movie.2026.1080p", "es", "Spanish", "srt", "http://x/3", "SubDL", isHearingImpaired = false, downloadCount = 99_000)

        val ranked = OnlineSubtitleClient.rankSubtitleResults(
            results = listOf(spanish, hiHigherDl, nonHiLowerDl),
            preferredLang = "en",
            releaseTitleHint = "Movie.2026.1080p"
        )
        assertEquals("2", ranked.first().id)
        assertEquals("1", ranked[1].id)
        assertEquals("3", ranked.last().id)
    }

    @Test
    fun t1_f8_02_rankSubtitleResultsBoostsMatchingReleaseTagsAndSeasonEpisode() {
        val generic = OnlineSubtitleResult("g", "Show.WEB", "en", "English", "srt", "http://x/g", "SubDL", false, 1000)
        val exactMatch = OnlineSubtitleResult("m", "Show.S02E05.1080p.WEB-DL.DUDU", "en", "English", "srt", "http://x/m", "SubDL", false, 50)
        val ranked = OnlineSubtitleClient.rankSubtitleResults(
            results = listOf(generic, exactMatch),
            preferredLang = "en",
            releaseTitleHint = "Show.S02E05.1080p.WEB-DL.DUDU.mkv"
        )
        assertEquals("m", ranked.first().id)
    }

    @Test
    fun t1_f8_03_autoFetchBestSubtitleToDirDownloadsUnpacksZipAndWritesUtf8File() = runBlocking(Dispatchers.IO) {
        val srtBody = "1\n00:00:01,000 --> 00:00:03,000\nHello MPVX\n"
        val zipBytes = createSingleEntryZip("movie.en.srt", srtBody.toByteArray(StandardCharsets.UTF_8))
        startLoopbackHttpServer { ex ->
            sendBytesResponse(ex, 200, "application/zip", zipBytes)
        }.use { srv ->
            withTempDirectory("mpvx_sub_zip") { cacheDir ->
                val item = OnlineSubtitleClient.rankSubtitleResults(
                    listOf(
                        OnlineSubtitleResult("sub1", "Sample.Movie.2026", "en", "English", "srt", "${srv.baseUrl}/sub.zip", "SubDL", false, 500)
                    ),
                    "en",
                    "Sample.Movie.2026"
                )
                val outFile = OnlineSubtitleClient.autoFetchBestSubtitleToDir(
                    title = "Sample.Movie.2026",
                    preferredLang = "en",
                    searchMode = "HYBRID",
                    targetDir = cacheDir,
                    resultsOverride = item
                )
                assertNotNull(outFile)
                assertTrue(outFile!!.isFile)
                assertEquals("srt", outFile.extension)
                assertTrue(outFile.readText(StandardCharsets.UTF_8).contains("Hello MPVX"))
            }
        }
    }

    @Test
    fun t1_f8_04_appSettingsAutoDownloadFlagAndPerTitleDedupPersistAndReset() {
        val prefs = resetAppStateForTest()
        AppSettings.setAutoDownloadOnlineSubtitles(true)
        assertTrue(AppSettings.autoDownloadOnlineSubtitles.value)

        assertFalse(AppSettings.hasAttemptedAutoSubDownload("Inception 2010", "en"))
        AppSettings.markAutoSubDownloadAttempted("Inception 2010", "en")
        assertTrue(AppSettings.hasAttemptedAutoSubDownload("  inception 2010 ", "EN"))
        assertFalse(AppSettings.hasAttemptedAutoSubDownload("Inception 2010", "es"))
        assertFalse(AppSettings.hasAttemptedAutoSubDownload("Interstellar 2014", "en"))

        AppSettings.initWithPrefsForTest(prefs)
        assertTrue(AppSettings.hasAttemptedAutoSubDownload("Inception 2010", "en"))

        AppSettings.resetSubtitlePreferences()
        assertFalse(AppSettings.autoDownloadOnlineSubtitles.value)
    }

    @Test
    fun t1_f8_05_modernPlayerActivityTriggersAutoDownloadOnlyWhenPreferredTrackMissing() {
        val player = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(player.contains("autoDownloadOnlineSubs"))
        assertTrue(player.contains("hasAttemptedAutoSubDownload"))
        assertTrue(player.contains("markAutoSubDownloadAttempted"))
        assertTrue(player.contains("OnlineSubtitleClient.autoDownloadBestSubtitleToCache"))
        assertTrue(player.contains("attachExternalSubtitleUri(downloadedUri)"))
    }

    @Test
    fun t1_f8_06_settingsScreenBindsAutoDownloadPreferredOnlineSubtitlesToggle() {
        val settings = readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settings.contains("Auto-Download Preferred Online Subtitles"))
        assertTrue(settings.contains("AppSettings.setAutoDownloadOnlineSubtitles"))
    }

    // ── F8 Tier 2 ────────────────────────────────────────────────────────────

    @Test
    fun t2_f8_01_autoFetchReturnsNullCleanlyWhenResultsAreEmpty() = runBlocking(Dispatchers.IO) {
        assertTrue(OnlineSubtitleClient.rankSubtitleResults(emptyList(), "en", "Movie").isEmpty())
        withTempDirectory("mpvx_sub_empty") { dir ->
            val fetched = OnlineSubtitleClient.autoFetchBestSubtitleToDir(
                title = "Movie",
                preferredLang = "en",
                searchMode = "HYBRID",
                targetDir = dir,
                resultsOverride = emptyList()
            )
            assertNull(fetched)
        }
    }

    @Test
    fun t2_f8_02_onlyHearingImpairedAvailableRanksCleanlyWithoutCrash() {
        val hiOnly = listOf(
            OnlineSubtitleResult("hi1", "Show.1080p", "en", "English", "srt", "http://x/1", "SubDL", isHearingImpaired = true, downloadCount = 200)
        )
        val ranked = OnlineSubtitleClient.rankSubtitleResults(hiOnly, "en", "Show.1080p")
        assertEquals(1, ranked.size)
        assertEquals("hi1", ranked.first().id)
    }

    @Test
    fun t2_f8_03_corruptedOrNonSubtitleZipArchiveFailsCleanlyLeavingNoPartialFile() = runBlocking(Dispatchers.IO) {
        val badZip = createSingleEntryZip("readme.txt", "Not a subtitle".toByteArray(StandardCharsets.UTF_8))
        startLoopbackHttpServer { ex ->
            sendBytesResponse(ex, 200, "application/zip", badZip)
        }.use { srv ->
            withTempDirectory("mpvx_sub_badzip") { dir ->
                val item = OnlineSubtitleResult("b1", "Bad", "en", "English", "zip", "${srv.baseUrl}/bad.zip", "SubDL")
                val res = OnlineSubtitleClient.downloadSubtitleToDirectory(item, dir)
                assertTrue(res.isFailure)
                assertEquals(0, dir.listFiles()?.size ?: 0)
            }
        }
    }

    @Test
    fun t2_f8_04_latin1AndGzipSubtitleNormalizesToUtf8OnDownload() = runBlocking(Dispatchers.IO) {
        val latin1Text = "1\n00:00:01,000 --> 00:00:03,000\nCafé résumé naïve\n"
        val rawLatin1 = latin1Text.toByteArray(Charset.forName("windows-1252"))
        val gzipped = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(rawLatin1) }
        }.toByteArray()

        startLoopbackHttpServer { ex ->
            sendBytesResponse(ex, 200, "application/gzip", gzipped)
        }.use { srv ->
            withTempDirectory("mpvx_sub_latin1") { dir ->
                val item = OnlineSubtitleResult("g1", "Amelie", "fr", "French", "srt", "${srv.baseUrl}/sub.gz", "SubDL")
                val file = OnlineSubtitleClient.downloadSubtitleToDirectory(item, dir).getOrThrow()
                val text = file.readText(StandardCharsets.UTF_8)
                assertTrue("Decoded UTF-8 text missing accented word: $text", text.contains("Caf") && text.contains("na"))
                assertFalse("Should not contain U+FFFD replacement char", text.contains('\uFFFD'))
            }
        }
    }

    @Test
    fun t2_f8_05_perTitleDedupEvictsCleanlyAbove200CapAndSkipsReFetch() {
        resetAppStateForTest()
        AppSettings.markAutoSubDownloadAttempted("FirstMovie", "en")
        for (i in 1..205) {
            AppSettings.markAutoSubDownloadAttempted("Movie_$i", "en")
        }
        assertTrue(AppSettings.hasAttemptedAutoSubDownload("Movie_205", "en"))
        assertFalse("Oldest entry beyond 200 cap should evict", AppSettings.hasAttemptedAutoSubDownload("FirstMovie", "en"))
    }

    @Test
    fun t2_f8_06_modernPlayerSkipsAutoDownloadWhenMatchingTrackAlreadyPresent() {
        val src = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(src.contains("val hasMatchingTrack = subtitleTrackOptionsState.any"))
        assertTrue(src.contains("if (hasMatchingTrack) return@LaunchedEffect"))
    }

    // ── P1-A Offline SponsorBlock Cache & Custom Mirror URL ───────────────────

    @Test
    fun t1_p1_01_sponsorBlockOfflineCacheServesHitWithoutSecondHttpCallAndRespectsTtl() = runBlocking(Dispatchers.IO) {
        val hits = AtomicInteger(0)
        startLoopbackHttpServer { ex ->
            hits.incrementAndGet()
            sendTextResponse(
                ex,
                200,
                "application/json",
                """[{"category":"sponsor","segment":[15.0,30.0]}]"""
            )
        }.use { srv ->
            val cats = setOf("sponsor")
            val t0 = 1_000_000L
            val first = IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "dQw4w9WgXcQ",
                categories = cats,
                baseUrl = srv.baseUrl,
                nowMs = t0
            )
            assertEquals(1, hits.get())
            assertEquals(1, first.size)

            val second = IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "dQw4w9WgXcQ",
                categories = cats,
                baseUrl = srv.baseUrl,
                nowMs = t0 + 60_000L
            )
            assertEquals("Cached SponsorBlock hit should skip second HTTP call", 1, hits.get())
            assertEquals(15_000L, second.first().startMs)

            IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "dQw4w9WgXcQ",
                categories = cats,
                baseUrl = srv.baseUrl,
                nowMs = t0 + IntroOutroManager.DEFAULT_SPONSORBLOCK_CACHE_TTL_MS + 1_000L
            )
            assertEquals("Expired TTL should trigger fresh HTTP fetch", 2, hits.get())

            IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "dQw4w9WgXcQ",
                categories = cats,
                baseUrl = srv.baseUrl,
                nowMs = t0 + IntroOutroManager.DEFAULT_SPONSORBLOCK_CACHE_TTL_MS + 2_000L,
                forceRefresh = true
            )
            assertEquals("forceRefresh should bypass fresh cache", 3, hits.get())
        }
    }

    @Test
    fun t1_p1_02_sponsorBlockExpiredCacheFallsBackOnHttpErrorAndPersistsAcrossRestart() = runBlocking(Dispatchers.IO) {
        val prefs = resetAppStateForTest()
        val cats = setOf("sponsor")
        val seeded = listOf(IntroOutroSegment(IntroSegmentKind.SPONSOR, 12_000L, 42_000L, "Sponsor", "SponsorBlock"))
        IntroOutroManager.putCachedSponsorBlockSegments("abc123XYZ01", cats, seeded, nowMs = 1_000L, prefs = prefs)

        // Simulate process restart by wiping memory only (null prefs), then re-binding serialized prefs
        IntroOutroManager.clearSponsorBlockCache(null)
        assertEquals(0, IntroOutroManager.cachedSponsorBlockEntryCount())
        IntroOutroManager.bindCachePrefs(prefs)
        assertEquals(1, IntroOutroManager.cachedSponsorBlockEntryCount())

        startLoopbackHttpServer { ex ->
            sendTextResponse(ex, 503, "text/plain", "Service Unavailable")
        }.use { srv ->
            val fallback = IntroOutroManager.fetchSponsorBlockSegments(
                videoId = "abc123XYZ01",
                categories = cats,
                baseUrl = srv.baseUrl,
                nowMs = 1_000L + IntroOutroManager.DEFAULT_SPONSORBLOCK_CACHE_TTL_MS + 10_000L
            )
            assertEquals("HTTP 5xx should fall back to expired offline SponsorBlock cache", 1, fallback.size)
            assertEquals(12_000L, fallback.first().startMs)
            assertEquals(42_000L, fallback.first().endMs)
        }

        assertEquals(IntroOutroManager.SPONSORBLOCK_API_BASE, IntroOutroManager.sanitizeSponsorBlockBaseUrl(""))
        assertEquals(IntroOutroManager.SPONSORBLOCK_API_BASE, IntroOutroManager.sanitizeSponsorBlockBaseUrl("ftp://invalid.mirror"))
        assertEquals("https://sb.mirror.local/api", IntroOutroManager.sanitizeSponsorBlockBaseUrl("https://sb.mirror.local/api/"))
    }

    @Test
    fun t1_p1_03_appSettingsAndUiWireCustomSponsorBlockMirrorAndClearCache() {
        val prefs = resetAppStateForTest()
        assertEquals(IntroOutroManager.SPONSORBLOCK_API_BASE, AppSettings.sponsorBlockApiUrl.value)

        AppSettings.setSponsorBlockApiUrl("https://mirror.sb.example/api///")
        assertEquals("https://mirror.sb.example/api", AppSettings.sponsorBlockApiUrl.value)

        AppSettings.initWithPrefsForTest(prefs)
        assertEquals("https://mirror.sb.example/api", AppSettings.sponsorBlockApiUrl.value)

        AppSettings.resetPlaybackAndPlayerPreferences()
        assertEquals(IntroOutroManager.SPONSORBLOCK_API_BASE, AppSettings.sponsorBlockApiUrl.value)

        val settingsSrc = readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settingsSrc.contains("SponsorBlock Server / Mirror URL"))
        assertTrue(settingsSrc.contains("Clear Cache ("))
        val playerSrc = readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue(playerSrc.contains("sponsorBlockBaseUrl = sponsorBlockApiUrl"))
    }

    // ── P1-B libmpv Frame Scrubber & URI Filtering ────────────────────────────

    @Test
    fun t1_p1_04_seekScrubberMathAndMpvSourceSpecFilterUnseekableAndYtdlUris() {
        assertTrue(SeekScrubberMath.isThumbnailableUri("file", "", "/storage/emulated/0/movie.mkv", null))
        assertTrue(SeekScrubberMath.isThumbnailableUri("http", "127.0.0.1", "/stream.mp4", "http://127.0.0.1:8080/stream.mp4"))
        assertFalse(SeekScrubberMath.isThumbnailableUri("https", "www.youtube.com", "/watch", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(SeekScrubberMath.isThumbnailableUri("https", "cdn.example.com", "/live/master.m3u8", "https://cdn.example.com/live/master.m3u8"))

        assertEquals("/sdcard/a b.mkv", MpvEngineController.resolveThumbnailSourceSpec("file:///sdcard/a%20b.mkv", "file", "/sdcard/a b.mkv"))
        assertNull(MpvEngineController.resolveThumbnailSourceSpec("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https", "/watch"))
        assertEquals(
            "https://cdn.example.com/video.mp4",
            MpvEngineController.resolveThumbnailSourceSpec("https://cdn.example.com/video.mp4", "https", "/video.mp4")
        )

        assertTrue(MpvEngineController.isRemoteStreamUriString("https://cdn.example.com/video.mp4"))
        assertTrue(MpvEngineController.isRemoteStreamUriString("smb://nas.local/Movies/film.mkv"))
        assertFalse(MpvEngineController.isRemoteStreamUriString("file:///sdcard/film.mkv"))
        assertFalse(MpvEngineController.isRemoteStreamUriString("content://media/external/video/media/42"))
    }

    @Test
    fun t1_p1_05_mpvEngineAndScrubberBubbleWireLibmpvThumbnailGrabAndCleanup() {
        val mpvSrc = readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("MPVLib.setThumbnailJavaVM("))
        assertTrue(mpvSrc.contains("MPVLib.grabThumbnailFast("))
        assertTrue(mpvSrc.contains("MPVLib.clearThumbnailCache()"))
        assertTrue(mpvSrc.contains("clearSeekThumbnailCache()"))

        val bubbleSrc = readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(bubbleSrc.contains("grabSeekThumbnailAsync("))
        assertTrue(bubbleSrc.contains("SeekFramePreviewCache.isThumbnailable("))
    }

    // ── Online Streaming & Buffering Across Native + MPV ──────────────────────

    @Test
    fun t1_stream_01_mpvxHttpHeaderHelperBuildsByteRangesAndSanitizesCaseInsensitiveHeaders() {
        assertNull(MpvxHttpHeaderHelper.buildRangeHeader(0L, C.LENGTH_UNSET.toLong()))
        assertEquals("bytes=1024-", MpvxHttpHeaderHelper.buildRangeHeader(1024L, C.LENGTH_UNSET.toLong()))
        assertEquals("bytes=100-149", MpvxHttpHeaderHelper.buildRangeHeader(100L, 50L))

        val merged = MpvxHttpHeaderHelper.mergeHeaders(
            factoryDefaults = mapOf("User-Agent" to "DefaultAgent"),
            perUriDynamic = mapOf("Referer" to "https://origin.example/\r\nX-Inject: bad"),
            instanceProps = mapOf("user-agent" to "OverrideAgent"),
            dataSpecHeaders = mapOf("Authorization" to "Bearer tok"),
            defaultUserAgent = "FallbackUA"
        )
        assertEquals("OverrideAgent", merged["user-agent"])
        assertNull(merged["User-Agent"])
        assertEquals("https://origin.example/ X-Inject: bad", merged["Referer"])
        assertEquals("Bearer tok", merged["Authorization"])

        val fallbackOnly = MpvxHttpHeaderHelper.mergeHeaders(
            factoryDefaults = emptyMap(),
            perUriDynamic = emptyMap(),
            instanceProps = emptyMap(),
            dataSpecHeaders = emptyMap(),
            defaultUserAgent = "MPVX-Fallback"
        )
        assertEquals("MPVX-Fallback", fallbackOnly["User-Agent"])
    }

    @Test
    fun t1_stream_02_playbackEngineResolverInfersStreamingMimeTypesAccurately() {
        assertEquals(MimeTypes.APPLICATION_M3U8, PlaybackEngineResolver.inferStreamingMimeType("https://cdn.example.com/stream/playlist.m3u8?token=abc"))
        assertEquals(MimeTypes.APPLICATION_M3U8, PlaybackEngineResolver.inferStreamingMimeType("https://manifest.googlevideo.com/api/manifest/hls_playlist/expire/123"))
        assertEquals(MimeTypes.APPLICATION_MPD, PlaybackEngineResolver.inferStreamingMimeType("https://cdn.example.com/video/manifest.mpd?v=2"))
        assertEquals(MimeTypes.APPLICATION_MPD, PlaybackEngineResolver.inferStreamingMimeType("https://cdn.example.com/manifest/dash/id/1"))
        assertEquals(MimeTypes.APPLICATION_SS, PlaybackEngineResolver.inferStreamingMimeType("https://cdn.example.com/vod.ism/Manifest"))
        assertNull(PlaybackEngineResolver.inferStreamingMimeType("https://cdn.example.com/movie.mp4"))
        assertNull(PlaybackEngineResolver.inferStreamingMimeType(null))
    }

    @Test
    fun t1_stream_03_modernPlayerUsesOkHttpMergingSyncAndAutoFallbackToMpv() {
        val playerSrc = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("MpvxOkHttpDataSource.Factory"))
        assertTrue(playerSrc.contains("MergingMediaSource(true, true,"))
        assertTrue(playerSrc.contains("nativeFallbackAttemptedForUri"))
        assertTrue(playerSrc.contains("resolvingYtdlpForUri != null"))
        assertTrue(playerSrc.contains("http_headers_json"))
    }

    @Test
    fun t1_stream_04_mpvEngineConfiguresTlsFallbackNetworkReconnectAndBufferingSignals() {
        val mpvSrc = readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("MPVLib.setOptionString(\"tls-verify\", \"no\")"))
        assertTrue(mpvSrc.contains("\"stream-lavf-o\""))
        assertTrue(mpvSrc.contains("reconnect=1"))
        assertTrue(mpvSrc.contains("\"core-idle\""))
        assertTrue(mpvSrc.contains("\"paused-for-cache\""))
        assertTrue(mpvSrc.contains("MPV_EVENT_FILE_LOADED"))
    }

    @Test
    fun t1_stream_05_bufferingSpinnerAvoidsGlassOrbOverlapAndOffersEngineSwitch() {
        val overlaySrc = readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        val glassSrc = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        assertTrue(overlaySrc.contains("GlowingCircularBufferIndicator"))
        assertTrue(overlaySrc.contains("playbackErrorMessage.isNullOrBlank() && !isGlassHudActive"))
        assertTrue(glassSrc.contains("if (!visible && isBuffering && !isLocked)"))
        assertTrue(glassSrc.contains("contentDescription = \"Rewind 10s\""))
        assertTrue(glassSrc.contains("contentDescription = \"Forward 10s\""))
        assertTrue(overlaySrc.contains("onSwitchEngineAndRetry"))
        assertTrue(overlaySrc.contains("\"Try MPV\""))
        assertTrue(overlaySrc.contains("\"Try Native\""))
    }

    @Test
    fun t1_stream_06_streamTitleResolverCleansOpaqueTokensChannelTagsAndContentDisposition() {
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("AgAawgX7w1801491"))
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("BQACAgUAAx0C12345678"))
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("1234567890"))
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("stream"))
        assertFalse(StreamTitleResolver.isOpaqueStreamToken("Dune Part Two 2024 1080p.mkv"))
        assertFalse(StreamTitleResolver.isOpaqueStreamToken("Miss.Delhi.S01E01"))

        assertEquals(
            "Miss.Delhi.2025.1080p.mkv",
            StreamTitleResolver.parseContentDispositionFilename("attachment; filename=\"Miss.Delhi.2025.1080p.mkv\"")
        )
        assertEquals(
            "[@skyse] Kalki 2898 AD.mp4",
            StreamTitleResolver.parseContentDispositionFilename("inline; filename*=UTF-8''%5B%40skyse%5D%20Kalki%202898%20AD.mp4")
        )
        assertEquals(
            "Miss.Delhi.2025.1080p.mkv",
            StreamTitleResolver.cleanDisplayTitle("[@skyse] Miss.Delhi.2025.1080p.mkv")
        )
        assertEquals(
            "Interstellar 2014",
            StreamTitleResolver.cleanDisplayTitle("@ChannelName - Interstellar 2014")
        )
        assertEquals("", StreamTitleResolver.cleanSubtitleSearchQuery("AgAawgX7w1801491"))
        assertEquals(
            "Miss.Delhi.2025.mkv",
            StreamTitleResolver.resolveBestTitle(
                explicitTitle = "AgAawgX7w1801491",
                uriString = "https://cdn.example.com/dl/AgAawgX7w1801491",
                contentDisposition = "attachment; filename=\"[@skyse] Miss.Delhi.2025.mkv\""
            )
        )
        assertEquals(
            "Inception 2010.mp4",
            StreamTitleResolver.resolveBestTitle(
                explicitTitle = null,
                uriString = "https://cdn.example.com/stream?token=xyz&filename=%5B%40tg%5D%20Inception%202010.mp4",
                contentDisposition = null
            )
        )
    }

    @Test
    fun t1_stream_07_streamProbeClientDetectsContainersAndDispositionsOverLoopback() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            StreamProbeClient.sniffContainerMime("#EXTM3U\n#EXT-X-VERSION:3".toByteArray(), "text/plain", "https://cdn.example.com/play")
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            StreamProbeClient.sniffContainerMime("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\">".toByteArray(), "application/octet-stream", "https://cdn.example.com/play")
        )
        assertEquals(
            MimeTypes.APPLICATION_MATROSKA,
            StreamProbeClient.sniffContainerMime(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01), "application/octet-stream", "https://cdn.example.com/AgAawgX7w1801491")
        )
        assertEquals(
            MimeTypes.VIDEO_MP4,
            StreamProbeClient.sniffContainerMime(byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()), "application/octet-stream", "https://cdn.example.com/stream")
        )

        var capturedRangeHeader: String? = null
        val server = startLoopbackHttpServer { ex ->
            capturedRangeHeader = ex.requestHeaders.getFirst("Range")
            ex.responseHeaders.set("Content-Disposition", "attachment; filename=\"[@skyse] Miss.Delhi.S01E01.mkv\"")
            ex.responseHeaders.set("Accept-Ranges", "bytes")
            val mkvHead = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte())
            sendBytesResponse(ex, 206, "application/octet-stream", mkvHead)
        }
        try {
            val probed = runBlocking(Dispatchers.IO) {
                StreamProbeClient.probeHttpStream("${server.baseUrl}/AgAawgX7w1801491")
            }
            assertNotNull(probed)
            assertEquals("bytes=0-63", capturedRangeHeader)
            assertEquals("[@skyse] Miss.Delhi.S01E01.mkv", probed!!.suggestedFilename)
            assertEquals(MimeTypes.APPLICATION_MATROSKA, probed.inferredMimeType)
            assertTrue(probed.supportsByteRanges)
        } finally {
            server.close()
        }
    }

    @Test
    fun t1_stream_08_unseekableRangeGuardAndMetadataCallbackContracts() {
        val dataSourceSrc = readJavaFile("net/MpvxOkHttpDataSource.kt")
        assertTrue(dataSourceSrc.contains("MAX_UNSEEKABLE_SKIP_BYTES"))
        assertTrue(dataSourceSrc.contains("dataSpec.position > MAX_UNSEEKABLE_SKIP_BYTES"))
        assertTrue(dataSourceSrc.contains("ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE"))
        assertTrue(dataSourceSrc.contains("onResponseMetadata"))
        assertTrue(MpvxOkHttpDataSource.MAX_UNSEEKABLE_SKIP_BYTES <= 1024L * 1024L)
    }

    @Test
    fun t1_stream_09_orientationStickyAutoFallbackAndSubtitleAutoFetchContracts() {
        val playerSrc = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("lastResolvedIsLandscape"))
        assertTrue(playerSrc.contains("StreamProbeClient.probeHttpStream"))
        assertTrue(playerSrc.contains("setConstantBitrateSeekingEnabled(true)"))
        assertTrue(playerSrc.contains("STALL_FALLBACK"))
        assertTrue(playerSrc.contains("delay(8500L)"))
        assertTrue(playerSrc.contains("StreamTitleResolver.cleanSubtitleSearchQuery"))
        assertTrue(AppSettings.autoFetchStreamSubtitles.value)
        AppSettings.setAutoFetchStreamSubtitles(false)
        assertFalse(AppSettings.autoFetchStreamSubtitles.value)
        AppSettings.resetSubtitlePreferences()
        assertTrue(AppSettings.autoFetchStreamSubtitles.value)
        assertFalse(AppSettings.autoDownloadOnlineSubtitles.value)
    }

    @Test
    fun t1_ui_10_nonWrappingTextAndLivePreviewLayoutContracts() {
        val homeBars = readJavaFile("ui/library/HomeBrowserComponents.kt")
        val extraScreens = readJavaFile("ui/settings/SettingsExtraScreens.kt")
        val mainScreen = readJavaFile("ui/MainScreen.kt")
        val advSheets = readJavaFile("ui/player/PlayerAdvancedSheets.kt")
        val specBadges = readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")
        val settingsDetail = readJavaFile("ui/settings/PlayerSettingsDetailComponents.kt")
        val mediaSheets = readJavaFile("ui/player/PlayerMediaSheets.kt")
        val quickSheet = readJavaFile("ui/player/UnifiedQuickSettingsSheet.kt")

        val glassDesign = readJavaFile("ui/theme/GlassDesignSystem.kt")
        val seekbarSrc = readJavaFile("ui/player/glass/SegmentedSeekBar.kt")
        val glassHud = readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        assertTrue(homeBars.contains("softWrap = false"))
        assertTrue(extraScreens.contains("FlowRow(") && extraScreens.contains("softWrap = false"))
        assertTrue(mainScreen.contains("contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)"))
        assertTrue(advSheets.contains("softWrap = false"))
        assertTrue(specBadges.contains("Color(0xA6131826)") && specBadges.contains("softWrap = false"))
        assertTrue(settingsDetail.contains("Player Layout Preview") && settingsDetail.contains("MpvxSeekbarCanvas"))
        assertTrue(mediaSheets.contains("Auto-download online subtitles"))
        assertTrue(quickSheet.contains("Auto-download online subtitles"))
        assertTrue(glassDesign.contains("Color(0x6B121622)") && glassDesign.contains("FrostedDarkInk = Color(0xFFFFFFFF)"))
        assertTrue(seekbarSrc.contains("chapterBoundsPx") && seekbarSrc.contains("pillH"))
        assertTrue(glassHud.contains("chapterPillText") && glassHud.contains("seekbarStyle"))
        AppSettings.setSeekbarStyle("DUAL_GLOW")
        assertEquals("DUAL_GLOW", AppSettings.seekbarStyle.value)
        AppSettings.setSeekbarStyle("PULSE_BAR")
        assertEquals("PULSE_BAR", AppSettings.seekbarStyle.value)
        AppSettings.resetHudLayoutToDefault()
        assertEquals("NORMAL", AppSettings.seekbarStyle.value)
    }

    // ── M2: MediaInfo EBML/Container Metadata, 6-Tab UI, Adaptive Badges & Verbose Logging ──

    private fun ebmlVintSize(length: Int): ByteArray = when {
        length < 127 -> byteArrayOf((0x80 or length).toByte())
        length < 16383 -> {
            val v = 0x4000 or length
            byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())
        }
        else -> {
            val v = 0x200000 or length
            byteArrayOf(
                ((v ushr 16) and 0xFF).toByte(),
                ((v ushr 8) and 0xFF).toByte(),
                (v and 0xFF).toByte()
            )
        }
    }

    private fun ebmlEl(id: ByteArray, content: ByteArray): ByteArray {
        val size = ebmlVintSize(content.size)
        return ByteArray(id.size + size.size + content.size).apply {
            System.arraycopy(id, 0, this, 0, id.size)
            System.arraycopy(size, 0, this, id.size, size.size)
            System.arraycopy(content, 0, this, id.size + size.size, content.size)
        }
    }

    private fun ebmlConcat(vararg parts: ByteArray): ByteArray {
        val total = parts.sumOf { it.size }
        return ByteArray(total).also { dst ->
            var offset = 0
            parts.forEach { part ->
                System.arraycopy(part, 0, dst, offset, part.size)
                offset += part.size
            }
        }
    }

    private fun ebmlUInt(value: Long): ByteArray {
        if (value == 0L) return byteArrayOf(0)
        val raw = java.nio.ByteBuffer.allocate(8).putLong(value).array()
        var firstNonZero = 0
        while (firstNonZero < raw.size - 1 && raw[firstNonZero].toInt() == 0) firstNonZero++
        return raw.copyOfRange(firstNonZero, raw.size)
    }

    private fun ebmlFloat64(value: Double): ByteArray =
        java.nio.ByteBuffer.allocate(8).putDouble(value).array()

    @Test
    fun t1_f2_07_containerMetadataParserExtractsEbmlInfoTracksChaptersAndRawText() {
        val ebmlHeader = ebmlEl(
            byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0x42, 0x82.toByte()), "matroska".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x42, 0x87.toByte()), ebmlUInt(4))
            )
        )
        val segUid = ByteArray(16) { idx -> (idx + 1).toByte() }
        val infoEl = ebmlEl(
            byteArrayOf(0x15, 0x49, 0xA9.toByte(), 0x66),
            ebmlConcat(
                ebmlEl(byteArrayOf(0x73, 0xA4.toByte()), segUid),
                ebmlEl(byteArrayOf(0x2A, 0xD7.toByte(), 0xB1.toByte()), ebmlUInt(1_000_000L)),
                ebmlEl(byteArrayOf(0x44, 0x89.toByte()), ebmlFloat64(5_400_000.0)),
                ebmlEl(byteArrayOf(0x4D, 0x80.toByte()), "libebml v1.4.4".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x57, 0x41), "mkvmerge v82.0".toByteArray(StandardCharsets.UTF_8))
            )
        )
        val colourEl = ebmlEl(
            byteArrayOf(0x55, 0xB0.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0x55, 0xB1.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x55, 0xB9.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x55, 0xBA.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x55, 0xBB.toByte()), ebmlUInt(1))
            )
        )
        val videoTrackEl = ebmlEl(
            byteArrayOf(0xAE.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0xD7.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x83.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x88.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x22, 0xB5.toByte(), 0x9C.toByte()), "eng".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x86.toByte()), "V_MPEG4/ISO/AVC".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(
                    byteArrayOf(0xE0.toByte()),
                    ebmlConcat(
                        ebmlEl(byteArrayOf(0xB0.toByte()), ebmlUInt(1920)),
                        ebmlEl(byteArrayOf(0xBA.toByte()), ebmlUInt(1080)),
                        colourEl
                    )
                )
            )
        )
        val audioTrackEl = ebmlEl(
            byteArrayOf(0xAE.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0xD7.toByte()), ebmlUInt(2)),
                ebmlEl(byteArrayOf(0x83.toByte()), ebmlUInt(2)),
                ebmlEl(byteArrayOf(0x88.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x53, 0x6E), "Hindi DDP 5.1 Atmos".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x22, 0xB5.toByte(), 0x9C.toByte()), "hin".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x86.toByte()), "A_EAC3".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(
                    byteArrayOf(0xE1.toByte()),
                    ebmlConcat(
                        ebmlEl(byteArrayOf(0xB5.toByte()), ebmlFloat64(48000.0)),
                        ebmlEl(byteArrayOf(0x9F.toByte()), ebmlUInt(6))
                    )
                )
            )
        )
        val subtitleTrackEl = ebmlEl(
            byteArrayOf(0xAE.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0xD7.toByte()), ebmlUInt(3)),
                ebmlEl(byteArrayOf(0x83.toByte()), ebmlUInt(17)),
                ebmlEl(byteArrayOf(0x88.toByte()), ebmlUInt(1)),
                ebmlEl(byteArrayOf(0x53, 0x6E), "English SDH".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x22, 0xB5.toByte(), 0x9C.toByte()), "eng".toByteArray(StandardCharsets.UTF_8)),
                ebmlEl(byteArrayOf(0x86.toByte()), "S_TEXT/UTF8".toByteArray(StandardCharsets.UTF_8))
            )
        )
        val tracksEl = ebmlEl(
            byteArrayOf(0x16, 0x54, 0xAE.toByte(), 0x6B),
            ebmlConcat(videoTrackEl, audioTrackEl, subtitleTrackEl)
        )
        val chapter1 = ebmlEl(
            byteArrayOf(0xB6.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0x91.toByte()), ebmlUInt(0L)),
                ebmlEl(
                    byteArrayOf(0x80.toByte()),
                    ebmlEl(byteArrayOf(0x85.toByte()), "Intro".toByteArray(StandardCharsets.UTF_8))
                )
            )
        )
        val chapter2 = ebmlEl(
            byteArrayOf(0xB6.toByte()),
            ebmlConcat(
                ebmlEl(byteArrayOf(0x91.toByte()), ebmlUInt(90_000_000_000L)),
                ebmlEl(
                    byteArrayOf(0x80.toByte()),
                    ebmlEl(byteArrayOf(0x85.toByte()), "Act One".toByteArray(StandardCharsets.UTF_8))
                )
            )
        )
        val chaptersEl = ebmlEl(
            byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70),
            ebmlEl(byteArrayOf(0x45, 0xB9.toByte()), ebmlConcat(chapter1, chapter2))
        )
        val segmentEl = ebmlEl(
            byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67),
            ebmlConcat(infoEl, tracksEl, chaptersEl)
        )
        val mkvBytes = ebmlConcat(ebmlHeader, segmentEl)

        val parsed = ContainerMetadataParser.parseBytes(mkvBytes)
        assertNotNull("Expected EBML Matroska bytes to parse cleanly", parsed)
        assertTrue(parsed!!.formatName.contains("Matroska", ignoreCase = true))
        assertTrue("Expected Unique ID from SegmentUID", parsed.uniqueId.isNotBlank())
        assertTrue(parsed.writingApplication.contains("mkvmerge"))
        assertTrue(parsed.writingLibrary.contains("libebml"))
        assertTrue(parsed.durationMs >= 5_399_000L)
        assertEquals(3, parsed.tracks.size)
        assertEquals(2, parsed.chapters.size)

        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Movie.2026.1080p.WEB-DL.DDP5.1.Atmos.H.264.mkv",
            uriString = "file:///movies/Movie.2026.1080p.WEB-DL.DDP5.1.Atmos.H.264.mkv",
            sizeBytes = 6_431_721_472L,
            durationMs = parsed.durationMs,
            width = 1920,
            height = 1080,
            videoTracks = listOf(VideoTrackInfo(0, "H.264", 1920, 1080, 23.976f, 4_994_000L, "BT.709", "SDR", 8, "High", "4.0")),
            audioTracks = listOf(AudioTrackInfo(0, "Digital+", "hi", 6, 48000, 768_000L, true, "Hindi DDP 5.1 Atmos")),
            subtitleTracks = listOf(SubtitleTrackInfo(0, "en", "SRT", true, false, true, "English SDH")),
            uniqueId = parsed.uniqueId,
            formatVersion = parsed.formatVersion,
            writingApplication = parsed.writingApplication,
            writingLibrary = parsed.writingLibrary,
            chapters = parsed.chapters
        )
        assertEquals(parsed.uniqueId, report.uniqueId)
        assertEquals(2, report.chapters.size)
        assertTrue(report.rawMediaInfoText.contains("General"))
        assertTrue(report.rawMediaInfoText.contains("Unique ID"))
        assertTrue(report.rawMediaInfoText.contains("Writing application"))
        assertTrue(report.rawMediaInfoText.contains("mkvmerge v82.0"))
        assertTrue(report.rawMediaInfoText.contains("Video"))
        assertTrue(report.rawMediaInfoText.contains("Audio"))
        assertTrue(report.rawMediaInfoText.contains("Text #1"))
        assertTrue(report.rawMediaInfoText.contains("Menu"))
        assertTrue(report.rawMediaInfoText.contains("Act One"))
    }

    @Test
    fun t1_f2_08_mediaInfoScreenSixTabsTimeoutGuardAndAdaptiveSpecBadges() {
        val screenSrc = readJavaFile("ui/mediainfo/MediaInfoScreen.kt")
        val analyzerSrc = readJavaFile("mediainfo/MediaInfoAnalyzer.kt")
        val badgeSrc = readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")

        listOf("Overview", "Video", "Audio", "Subtitles", "Chapters", "Raw", "Container Metadata", "Encoding settings", "Copy all").forEach { token ->
            assertTrue("Expected MediaInfoScreen.kt to include '$token'", screenSrc.contains(token))
        }
        assertTrue(analyzerSrc.contains("probeDone.await(2200L"))
        assertTrue(analyzerSrc.contains("ContainerMetadataParser.parseUri"))
        assertTrue(badgeSrc.contains("luminance() < 0.5f"))
        assertTrue(badgeSrc.contains("darkContent = !isDarkTheme"))
    }

    @Test
    fun t1_f12_verboseLoggingCrashCaptureAndExportContracts() {
        resetAppStateForTest()
        PlaybackDiagnosticsLog.clear()
        PlaybackDiagnosticsLog.setVerboseEnabled(false)

        assertFalse("Verbose logging must default to false", AppSettings.verboseLogging.value)
        assertFalse(PlaybackDiagnosticsLog.verboseEnabled)

        PlaybackDiagnosticsLog.verbose("MPV", "TEST", "ignored-when-disabled")
        assertTrue(
            "Verbose entry should be dropped when verbose logging is off",
            PlaybackDiagnosticsLog.entries.value.none { it.message.contains("ignored-when-disabled") }
        )

        AppSettings.setVerboseLogging(true)
        assertTrue(AppSettings.verboseLogging.value)
        assertTrue(PlaybackDiagnosticsLog.verboseEnabled)

        PlaybackDiagnosticsLog.verbose("MPV", "TEST", "verbose-captured-ok")
        assertTrue(
            "Verbose entry must be recorded when verbose logging is on",
            PlaybackDiagnosticsLog.entries.value.any { it.message.contains("verbose-captured-ok") }
        )

        PlaybackDiagnosticsLog.recordCrashSync(null, "player-worker-1", IllegalStateException("simulated-boom"))
        val report = PlaybackDiagnosticsLog.formatReport()
        assertTrue(report.contains("simulated-boom"))
        assertTrue(report.contains("player-worker-1"))

        AppSettings.resetPreferencesOnly()
        assertFalse(AppSettings.verboseLogging.value)
        assertFalse(PlaybackDiagnosticsLog.verboseEnabled)

        val settingsSrc = readJavaFile("ui/settings/SettingsScreen.kt")
        val searchSrc = readJavaFile("ui/settings/DeepSettingsSearchIndex.kt")
        val appSrc = readJavaFile("App.java")

        listOf("Verbose logging", "Dump logs", "mpvx_logs.txt", "FileProvider.getUriForFile").forEach { token ->
            assertTrue("Expected SettingsScreen.kt to include '$token'", settingsSrc.contains(token))
        }
        assertTrue(searchSrc.contains("Verbose Logging & Dump Logs"))
        assertTrue(appSrc.contains("recordCrashSync"))
    }
}
