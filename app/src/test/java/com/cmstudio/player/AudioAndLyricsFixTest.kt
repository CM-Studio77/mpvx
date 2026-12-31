package com.cmstudio.player

import com.cmstudio.player.lyrics.LrcParser
import com.cmstudio.player.lyrics.LyricsRepository
import com.cmstudio.player.lyrics.LyricsSearchCandidate
import com.cmstudio.player.lyrics.LyricsSourceType
import com.cmstudio.player.ui.music.AudioIntentHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AudioAndLyricsFixTest {

    @Test
    fun `audio intent helper routes local mp3 and audio mime types to music player`() {
        assertTrue(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "content://com.android.providers.downloads.documents/document/42",
                scheme = "content",
                mimeType = "audio/mpeg"
            )
        )
        assertTrue(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "file:///storage/emulated/0/Download/song.mp3",
                scheme = "file",
                mimeType = null
            )
        )
        assertTrue(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "content://media/external/file/101/my%20track.FLAC",
                scheme = "content",
                mimeType = "application/octet-stream"
            )
        )
        assertTrue(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "content://example/song.m4a?foo=1",
                scheme = "content",
                mimeType = "*/*"
            )
        )
        assertTrue(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "content://example/audio",
                scheme = "content",
                mimeType = "application/ogg"
            )
        )
    }

    @Test
    fun `audio intent helper keeps videos playlists streams and forced launches in video player`() {
        assertFalse(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "file:///storage/emulated/0/Movies/video.mp4",
                scheme = "file",
                mimeType = "video/mp4"
            )
        )
        assertFalse(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "https://example.com/stream.mp3",
                scheme = "https",
                mimeType = "audio/mpeg"
            )
        )
        assertFalse(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "file:///storage/emulated/0/Download/live.m3u8",
                scheme = "file",
                mimeType = "audio/x-mpegurl"
            )
        )
        assertFalse(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "file:///storage/emulated/0/Download/song.mp3",
                scheme = "file",
                mimeType = "audio/mpeg",
                forceVideoPlayer = true
            )
        )
        assertFalse(
            AudioIntentHelper.shouldRouteToMusicPlayer(
                uriString = "file:///storage/emulated/0/Download/song.mp3",
                scheme = "file",
                mimeType = "audio/mpeg",
                fromHome = true
            )
        )
    }

    @Test
    fun `lrc parser strips utf8 bom and parses synced lines`() {
        val raw = "\uFEFF[ti:Test Song]\n[00:05.50]First line\n[01:02.3]Second line"
        val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
        assertTrue(parsed.isSynced)
        assertEquals(2, parsed.synced.size)
        assertEquals(5500L, parsed.synced[0].timeMs)
        assertEquals("First line", parsed.synced[0].text)
        assertEquals(62300L, parsed.synced[1].timeMs)
        assertEquals("Second line", parsed.synced[1].text)

        val exported = LyricsRepository.formatAsLrc(parsed, "Test Song", "Artist")
        assertTrue(exported.contains("[ti:Test Song]"))
        assertTrue(exported.contains("[ar:Artist]"))
        assertTrue(exported.contains("[00:05.50]First line"))
    }

    @Test
    fun `lyrics normalization cleans noisy download filenames and unknown artist`() {
        val (t1, a1) = LyricsRepository.normalizeForSearch(
            "Kesariya - PagalWorld.com 320kbps.mp3",
            "Arijit Singh, Pritam"
        )
        assertEquals("Kesariya", t1)
        assertEquals("Arijit Singh", a1)

        val (t2, a2) = LyricsRepository.normalizeForSearch(
            "Tum Hi Ho | Aashiqui 2 | Official Video",
            "Unknown Artist"
        )
        assertEquals("Tum Hi Ho", t2)
        assertEquals("", a2)

        assertEquals(
            "Kesariya",
            LyricsRepository.cleanQueryForManualSearch("Kesariya (Official Audio).mp3", "<unknown>")
        )

        // Real-world YouTube download with channel name in ID3 artist tag + publisher credit
        val ytPairs = LyricsRepository.extractTitleArtistCandidates(
            "GUZARISH (गुज़ारिश) - SATINDER SARTAAJ | BHUSHAN KUMAR",
            "TrendTune"
        )
        assertTrue("Expected ('GUZARISH', 'SATINDER SARTAAJ') pair, got $ytPairs", ytPairs.any {
            it.first.equals("GUZARISH", ignoreCase = true) &&
                it.second.equals("SATINDER SARTAAJ", ignoreCase = true)
        })
        assertEquals(
            "GUZARISH SATINDER SARTAAJ",
            LyricsRepository.cleanQueryForManualSearch(
                "GUZARISH (गुज़ारिश) - SATINDER SARTAAJ | BHUSHAN KUMAR",
                "TrendTune"
            )
        )
    }

    @Test
    fun `pickBestCandidate prefers closest duration match`() {
        val shortCover = LyricsSearchCandidate(
            id = 1,
            trackName = "Song",
            artistName = "Cover",
            albumName = "",
            durationSec = 90.0,
            syncedLyrics = "[00:01.00]Wrong",
            plainLyrics = null
        )
        val exactMatch = LyricsSearchCandidate(
            id = 2,
            trackName = "Song",
            artistName = "Original",
            albumName = "Album",
            durationSec = 241.0,
            syncedLyrics = "[00:01.00]Right",
            plainLyrics = null
        )
        val picked = LyricsRepository.pickBestCandidate(listOf(shortCover, exactMatch), durationSec = 240)
        assertNotNull(picked)
        assertEquals(2, picked?.id)
    }

    @Test
    fun `manifest declares audio mime types mp3 extensions and safe http streaming filter`() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        val manifest = candidates.firstOrNull { it.isFile }?.readText(Charsets.UTF_8)
            ?: error("AndroidManifest.xml not found")

        assertTrue(manifest.contains("android:mimeType=\"audio/*\""))
        assertTrue(manifest.contains("android:mimeType=\"video/*\""))
        assertTrue(manifest.contains("android:mimeType=\"application/ogg\""))
        assertTrue(manifest.contains("android:mimeType=\"binary/octet-stream\""))
        assertTrue(manifest.contains("android:scheme=\"rtmp\""))
        assertTrue(manifest.contains("android:pathPattern=\".*\\\\.mp3\""))
        assertTrue(manifest.contains("android:pathPattern=\".*\\\\.MP3\""))
        assertTrue(manifest.contains("android:pathPattern=\".*\\\\.avi\""))
        assertTrue(manifest.contains("android:pathPattern=\".*\\\\.flv\""))
        assertTrue(manifest.contains("android:scheme=\"http\""))
        assertTrue(manifest.contains("android:scheme=\"https\""))
        assertFalse("Broken empty scheme=\"\" must be removed", manifest.contains("android:scheme=\"\""))

        val sendFilterRegex = Regex(
            """<intent-filter>[\s\S]*?android\.intent\.action\.SEND[\s\S]*?</intent-filter>"""
        )
        assertTrue(
            "Expected ACTION_SEND filter with video/* and audio/*",
            sendFilterRegex.findAll(manifest).any {
                it.value.contains("android:mimeType=\"video/*\"") &&
                    it.value.contains("android:mimeType=\"audio/*\"")
            }
        )

        val httpFilterRegex = Regex(
            """<intent-filter>[\s\S]*?android:scheme="https"[\s\S]*?</intent-filter>"""
        )
        val httpFilters = httpFilterRegex.findAll(manifest).map { it.value }.toList()
        assertTrue("Expected http/https streaming intent-filter", httpFilters.isNotEmpty())
        httpFilters.forEach { block ->
            assertFalse("http/https filter must not use host=\"*\"", block.contains("android:host=\"*\""))
            assertFalse("http/https filter must not use pathPattern", block.contains("android:pathPattern="))
        }
    }

    @Test
    fun `now playing overlay is wired at root level with dlna cast sheet connected`() {
        val mainScreen = listOf(
            File("src/main/java/com/cmstudio/player/ui/MainScreen.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/MainScreen.kt")
        ).firstOrNull { it.isFile }?.readText(Charsets.UTF_8) ?: error("MainScreen.kt not found")
        assertTrue(mainScreen.contains("onOpenNowPlaying = {"))
        assertTrue(mainScreen.contains("NowPlayingOverlaySheet("))

        val musicScreen = listOf(
            File("src/main/java/com/cmstudio/player/ui/music/MusicScreen.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/music/MusicScreen.kt")
        ).firstOrNull { it.isFile }?.readText(Charsets.UTF_8) ?: error("MusicScreen.kt not found")
        assertTrue(musicScreen.contains("NestedScrollConnection"))
        assertTrue(musicScreen.contains("getLyricsOffsetMs"))
        assertTrue(musicScreen.contains("setLyricsOffsetMs"))

        val sheets = listOf(
            File("src/main/java/com/cmstudio/player/ui/player/PlayerSecondaryModalSheets.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/player/PlayerSecondaryModalSheets.kt")
        ).firstOrNull { it.isFile }?.readText(Charsets.UTF_8) ?: error("PlayerSecondaryModalSheets.kt not found")
        assertTrue(sheets.contains("DlnaCastSheet("))
    }
}
