package com.cmstudio.player

import com.cmstudio.player.catalog.ManifestCatalogEngine
import com.cmstudio.player.catalog.ManifestCatalogSource
import com.cmstudio.player.catalog.ManifestStreamOption
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.torrent.MpvxHttpByteRange
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.ui.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MpvxTorrentAndTranslationTest {

    @Before
    fun resetState() {
        AppSettings.resetPreferencesOnly()
    }

    @Test
    fun parseByteRangeHandlesStandardOpenSuffixClampedAndRejectsInvalid() {
        assertEquals(
            MpvxHttpByteRange(start = 0L, endInclusive = 99L),
            MpvxTorrentRangeMath.parseByteRange("bytes=0-99", 1000L)
        )
        assertEquals(
            MpvxHttpByteRange(start = 500L, endInclusive = 999L),
            MpvxTorrentRangeMath.parseByteRange("bytes=500-", 1000L)
        )
        assertEquals(
            MpvxHttpByteRange(start = 800L, endInclusive = 999L),
            MpvxTorrentRangeMath.parseByteRange("bytes=-200", 1000L)
        )
        assertEquals(
            MpvxHttpByteRange(start = 0L, endInclusive = 999L),
            MpvxTorrentRangeMath.parseByteRange("bytes=0-5000", 1000L)
        )
        assertEquals(
            MpvxHttpByteRange(start = 0L, endInclusive = 999L),
            MpvxTorrentRangeMath.parseByteRange("bytes=-5000", 1000L)
        )

        assertNull(MpvxTorrentRangeMath.parseByteRange(null, 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("items=0-10", 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("bytes=0-10,20-30", 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("bytes=200-100", 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("bytes=1000-1100", 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("bytes=-0", 1000L))
        assertNull(MpvxTorrentRangeMath.parseByteRange("bytes=0-10", 0L))
    }

    @Test
    fun inferMimeTypeAndPathTraversalGuardsBehaveSafely() {
        assertEquals("video/x-matroska", MpvxTorrentRangeMath.inferMimeType("Movie.2026.1080p.MKV"))
        assertEquals("video/mp4", MpvxTorrentRangeMath.inferMimeType("folder/clip.mp4"))
        assertEquals("audio/flac", MpvxTorrentRangeMath.inferMimeType("track.flac"))
        assertNull(MpvxTorrentRangeMath.inferMimeType("readme.txt"))

        assertTrue(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("Season 1/Episode 01.mkv"))
        assertTrue(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("sample.mp4"))

        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath(""))
        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("../secret.mkv"))
        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("a/../b.mkv"))
        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("/etc/passwd"))
        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("C:\\video.mkv"))
        assertFalse(MpvxTorrentRangeMath.isSafeRelativeTorrentPath("bad\u0000name.mkv"))
    }

    @Test
    fun builtInStreamUrlDetectionMatchesLoopbackTokenOnly() {
        assertTrue(MpvxTorrentEngine.isBuiltInStreamUrl("http://127.0.0.1:43210/mpvx-torrent/abc123"))
        assertFalse(MpvxTorrentEngine.isBuiltInStreamUrl("http://192.168.1.50:8090/stream?link=xyz"))
        assertFalse(MpvxTorrentEngine.isBuiltInStreamUrl("https://127.0.0.1/other/path.mp4"))
        assertFalse(MpvxTorrentEngine.isBuiltInStreamUrl(null))
    }

    @Test
    fun sanitizeSubtitleCueStripsAssHtmlAndDecodesEntities() {
        val cleaned = OnlineSubtitleClient.sanitizeSubtitleCue(
            "{\\an8}{\\pos(320,40)}<i>Hello\\hworld!</i>\\NNext &amp; &quot;final&quot; line"
        )
        assertFalse(cleaned.contains("{\\an8}"))
        assertFalse(cleaned.contains("{\\pos"))
        assertFalse(cleaned.contains("<i>"))
        assertFalse(cleaned.contains("\\h"))
        assertFalse(cleaned.contains("\\N"))
        assertFalse(cleaned.contains("&amp;"))
        assertFalse(cleaned.contains("&quot;"))
        assertTrue(cleaned.contains("Hello"))
        assertTrue(cleaned.contains("world!"))
        assertTrue(cleaned.contains("Next & \"final\" line"))

        assertEquals("", OnlineSubtitleClient.sanitizeSubtitleCue("   {\\an5}  "))
        assertTrue(OnlineSubtitleClient.TRANSLATION_LANGUAGES.any { it.first == "hi" })
        assertTrue(OnlineSubtitleClient.TRANSLATION_LANGUAGES.size >= 15)
    }

    @Test
    fun appSettingsNavTorrentAndSubtitleAiPrefsPersistAndReset() {
        assertEquals("BUILTIN", AppSettings.torrentEngineMode.value)
        AppSettings.setTorrentEngineMode("torrserver")
        assertEquals("TORRSERVER", AppSettings.torrentEngineMode.value)
        AppSettings.setTorrentEngineMode("unknown_mode")
        assertEquals("BUILTIN", AppSettings.torrentEngineMode.value)

        AppSettings.setTorrentEngineMode("TORRSERVER")
        AppSettings.resetNetworkPreferences()
        assertEquals("BUILTIN", AppSettings.torrentEngineMode.value)

        assertEquals("SLIDE", AppSettings.navTransitionStyle.value)
        assertFalse(AppSettings.navAutoCollapseLabels.value)
        assertTrue(AppSettings.navPillDragEnabled.value)

        AppSettings.setNavTransitionStyle("depth")
        AppSettings.setNavAutoCollapseLabels(true)
        AppSettings.setNavPillDragEnabled(false)
        assertEquals("DEPTH", AppSettings.navTransitionStyle.value)
        assertTrue(AppSettings.navAutoCollapseLabels.value)
        assertFalse(AppSettings.navPillDragEnabled.value)

        AppSettings.resetNavigationPreferences()
        assertEquals("SLIDE", AppSettings.navTransitionStyle.value)
        assertFalse(AppSettings.navAutoCollapseLabels.value)
        assertTrue(AppSettings.navPillDragEnabled.value)

        AppSettings.setTranslateSubtitlesEnabled(true)
        AppSettings.setTranslateSubtitlesLang("ja")
        AppSettings.setSubtitleAiEnabled(false)
        AppSettings.setSubtitleAiEndpoint("https://example.invalid/v1/chat/completions")
        AppSettings.setSubtitleAiModel("custom-model")
        assertTrue(AppSettings.translateSubtitlesEnabled.value)
        assertEquals("ja", AppSettings.translateSubtitlesLang.value)
        assertFalse(AppSettings.subtitleAiEnabled.value)
        assertEquals("https://example.invalid/v1/chat/completions", AppSettings.subtitleAiEndpoint.value)
        assertEquals("custom-model", AppSettings.subtitleAiModel.value)

        AppSettings.resetSubtitlePreferences()
        assertFalse(AppSettings.translateSubtitlesEnabled.value)
        assertEquals("hi", AppSettings.translateSubtitlesLang.value)
        assertTrue(AppSettings.subtitleAiEnabled.value)
        assertEquals("https://api.openai.com/v1/chat/completions", AppSettings.subtitleAiEndpoint.value)
        assertEquals("gpt-4o-mini", AppSettings.subtitleAiModel.value)
    }

    @Test
    fun trackerFallbackPolicyPreservesExplicitPrivateTrackersAndFormatsRates() {
        val fallbacks = listOf("udp://a.example:6969/announce", "udp://b.example:80/announce")
        assertTrue(
            MpvxTorrentRangeMath.selectFallbackTrackers(
                explicitTrackers = listOf("https://private.tracker/announce"),
                fallbackTrackers = fallbacks
            ).isEmpty()
        )
        assertEquals(
            fallbacks,
            MpvxTorrentRangeMath.selectFallbackTrackers(
                explicitTrackers = emptyList(),
                fallbackTrackers = fallbacks + fallbacks.first()
            )
        )
        assertEquals("0 B/s", MpvxTorrentRangeMath.formatRateBytesPerSec(-10L))
        assertEquals("512 B/s", MpvxTorrentRangeMath.formatRateBytesPerSec(512L))
        assertEquals("2 KB/s", MpvxTorrentRangeMath.formatRateBytesPerSec(2048L))
        assertEquals("2.5 MB/s", MpvxTorrentRangeMath.formatRateBytesPerSec((2.5 * 1_048_576).toLong()))
    }

    @Test
    fun manifestResolverSerializationAuthHeadersAndRankingBehaveCorrectly() {
        val srcB = ManifestCatalogSource(
            id = "b",
            name = "Backup Resolver",
            manifestUrl = "https://backup.example/manifest.json",
            hasStream = true,
            priority = 2,
            requiresAuth = false
        )
        val srcA = ManifestCatalogSource(
            id = "a",
            name = "Primary Resolver",
            manifestUrl = "https://primary.example/manifest.json",
            hasStream = true,
            priority = 0,
            requiresAuth = true
        )
        val json = ManifestCatalogEngine.serializeSources(listOf(srcB, srcA))
        val parsed = ManifestCatalogEngine.deserializeSources(json)
        assertEquals(listOf("a", "b"), parsed.map { it.id })
        assertTrue(parsed.first().requiresAuth)
        assertFalse(parsed.last().requiresAuth)

        assertTrue(ManifestCatalogEngine.buildAuthHeaders("").isEmpty())
        assertTrue(ManifestCatalogEngine.buildAuthHeaders(null).isEmpty())
        assertEquals(
            mapOf("Authorization" to "Bearer secret-123"),
            ManifestCatalogEngine.buildAuthHeaders("  secret-123 ")
        )

        val streams = listOf(
            ManifestStreamOption(
                url = "magnet:?xt=urn:btih:1111111111111111111111111111111111111111",
                title = "1080p Backup",
                isDirectHttp = false,
                qualityRank = 1080,
                seeders = 50,
                sourceLabel = "Backup Resolver"
            ),
            ManifestStreamOption(
                url = "https://cdn.example/video-sdr.mp4",
                title = "2160p SDR",
                isDirectHttp = true,
                qualityRank = 2160,
                videoCodec = "H.264",
                sourceLabel = "Backup Resolver"
            ),
            ManifestStreamOption(
                url = "https://cdn.example/video-dv.mkv",
                title = "2160p DV Atmos",
                isDirectHttp = true,
                qualityRank = 2160,
                videoCodec = "DV HEVC",
                audioCodec = "Atmos",
                sourceLabel = "Primary Resolver"
            )
        )
        val ranked = ManifestCatalogEngine.rankStreams(
            streams,
            sourcePriorityByName = mapOf("Primary Resolver" to 0, "Backup Resolver" to 2)
        )
        assertEquals("https://cdn.example/video-dv.mkv", ranked.first().url)
        assertEquals("https://cdn.example/video-sdr.mp4", ranked[1].url)
        assertEquals("magnet:?xt=urn:btih:1111111111111111111111111111111111111111", ranked.last().url)
    }

    @Test
    fun largeTorrentReadAheadBudgetsTimeoutCacheAndDirectLaunchHelpersWork() {
        val mib = 1024L * 1024L
        assertEquals(32L * mib, MpvxTorrentRangeMath.calculateReadAheadBytes(256 * 1024))
        assertEquals(32L * mib, MpvxTorrentRangeMath.calculateReadAheadBytes(4 * 1024 * 1024))
        assertEquals(32L * mib, MpvxTorrentRangeMath.calculateReadAheadBytes(8 * 1024 * 1024))
        assertEquals(64L * mib, MpvxTorrentRangeMath.calculateReadAheadBytes(16 * 1024 * 1024))

        assertEquals(16, MpvxTorrentRangeMath.calculateInitialHeadPieceCount(512 * 1024))
        assertEquals(6, MpvxTorrentRangeMath.calculateInitialHeadPieceCount(4 * 1024 * 1024))
        assertEquals(2, MpvxTorrentRangeMath.calculateInitialHeadPieceCount(16 * 1024 * 1024))

        assertEquals(6, MpvxTorrentRangeMath.calculateInitialTailPieceCount(512 * 1024))
        assertEquals(3, MpvxTorrentRangeMath.calculateInitialTailPieceCount(4 * 1024 * 1024))
        assertEquals(1, MpvxTorrentRangeMath.calculateInitialTailPieceCount(16 * 1024 * 1024))

        assertEquals(120, MpvxTorrentRangeMath.calculateSafeNetworkTimeoutSec(isBuiltInTorrent = true, userTimeoutSec = 20))
        assertEquals(25, MpvxTorrentRangeMath.calculateSafeNetworkTimeoutSec(isBuiltInTorrent = false, userTimeoutSec = 25))

        assertTrue(MpvxTorrentRangeMath.shouldPreferExternalCache(internalFreeBytes = 1_000L, externalFreeBytes = 5_000L))
        assertFalse(MpvxTorrentRangeMath.shouldPreferExternalCache(internalFreeBytes = 5_000L, externalFreeBytes = 1_000L))
        assertFalse(MpvxTorrentRangeMath.shouldPreferExternalCache(internalFreeBytes = 5_000L, externalFreeBytes = 0L))

        val built = MpvxTorrentRangeMath.buildDirectTorrentLaunchUri("magnet:?xt=urn:btih:abc", fileIndex = 3)
        assertEquals("magnet:?xt=urn:btih:abc#mpvx_file_idx=3", built)
        assertEquals(3, MpvxTorrentRangeMath.parseDirectTorrentFileIndex(built))
        assertEquals("magnet:?xt=urn:btih:abc", MpvxTorrentRangeMath.stripTorrentFileIndexFragment(built))
        assertNull(MpvxTorrentRangeMath.parseDirectTorrentFileIndex("magnet:?xt=urn:btih:abc"))
    }
}
