package com.cmstudio.player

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
}
