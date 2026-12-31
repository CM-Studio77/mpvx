package com.cmstudio.player

import com.cmstudio.player.net.DlnaCastBridge
import com.cmstudio.player.torrent.BuiltInTorrentFile
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.torrent.TorrentCacheManager
import com.cmstudio.player.torrent.TorrentLanRelayServer
import com.cmstudio.player.torrent.TorrentPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.net.Inet4Address

class TorrentEnhancementsTest {

    @Test
    fun quantizePieceMapHandlesNormalHugePartialAndInvalidInputs() {
        val full = MpvxTorrentRangeMath.quantizePieceMap(0, 3, bucketCount = 4) { p -> p in listOf(0, 2) }
        assertEquals(listOf(1f, 0f, 1f, 0f), full)

        val partial = MpvxTorrentRangeMath.quantizePieceMap(0, 9, bucketCount = 5) { p -> p in listOf(0, 2, 3) }
        assertEquals(0.5f, partial[0], 0.001f)
        assertEquals(1.0f, partial[1], 0.001f)
        assertEquals(0.0f, partial[2], 0.001f)

        val huge = MpvxTorrentRangeMath.quantizePieceMap(0, 4999, bucketCount = 96) { p -> p < 2500 }
        assertEquals(96, huge.size)
        assertEquals(1.0f, huge.first(), 0.001f)
        assertEquals(0.0f, huge.last(), 0.001f)

        assertTrue(MpvxTorrentRangeMath.quantizePieceMap(10, 5, bucketCount = 96) { true }.isEmpty())
        assertTrue(MpvxTorrentRangeMath.quantizePieceMap(0, 5, bucketCount = 0) { true }.isEmpty())
    }

    @Test
    fun cacheEvictionProtectsActiveHashExpiresOldAndAppliesLruOrder() {
        val now = 10_000_000L
        val entries = listOf(
            TorrentCacheManager.CacheEntry(File("a"), sizeBytes = 400L, lastModifiedMs = now - 5_000_000L, key = "aaa"), // expired
            TorrentCacheManager.CacheEntry(File("b"), sizeBytes = 500L, lastModifiedMs = now - 10_000L, key = "bbb"),    // protected + expired
            TorrentCacheManager.CacheEntry(File("c"), sizeBytes = 600L, lastModifiedMs = now - 3_000L, key = "ccc"),     // oldest unprot
            TorrentCacheManager.CacheEntry(File("d"), sizeBytes = 400L, lastModifiedMs = now - 1_000L, key = "ddd")      // newest
        )
        val evicted = TorrentCacheManager.selectDirsToEvict(
            entries = entries,
            maxTotalBytes = 900L,
            maxAgeMs = 4_000_000L,
            nowMs = now,
            protectedKey = "BBB"
        )
        assertEquals(listOf("aaa", "ccc"), evicted.map { it.key })

        // Zero cap evicts everything except protected hash
        val allEvicted = TorrentCacheManager.selectDirsToEvict(
            entries = entries,
            maxTotalBytes = 0L,
            maxAgeMs = Long.MAX_VALUE,
            nowMs = now,
            protectedKey = "bbb"
        )
        assertEquals(3, allEvicted.size)
        assertFalse(allEvicted.any { it.key == "bbb" })
    }

    @Test
    fun sanitizeInfoHashStripsPathTraversalAndNonHex() {
        assertEquals("abcdef0123", TorrentCacheManager.sanitizeInfoHash("../ABCDEF-0123/!"))
        assertEquals("", TorrentCacheManager.sanitizeInfoHash("../../.."))
    }

    @Test
    fun nextEpisodeLookupConnectionLimitAndPrefetchTriggerBehaveProperly() {
        val files = listOf(
            BuiltInTorrentFile(0, "Season/Ep01.mkv", "Ep01.mkv", 1000L, "video/x-matroska"),
            BuiltInTorrentFile(1, "Season/Readme.txt", "Readme.txt", 10L, ""),
            BuiltInTorrentFile(2, "Season/Ep02.mkv", "Ep02.mkv", 1000L, "video/x-matroska")
        )
        assertEquals(2, MpvxTorrentRangeMath.findNextPlayableEpisode(files, 0)?.index)
        assertNull(MpvxTorrentRangeMath.findNextPlayableEpisode(files, 2))

        assertEquals(60, MpvxTorrentRangeMath.effectiveConnectionLimit(batteryFriendly = true))
        assertEquals(200, MpvxTorrentRangeMath.effectiveConnectionLimit(batteryFriendly = false))

        assertFalse(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(0.84f, true, false, true))
        assertTrue(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(0.85f, true, false, true))
        assertFalse(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(0.95f, false, false, true))
        assertFalse(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(0.95f, true, true, true))
        assertFalse(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(0.95f, true, false, false))
        assertFalse(MpvxTorrentRangeMath.shouldTriggerNextPrefetch(Float.NaN, true, false, true))
    }

    @Test
    fun lanRelayBlocksSsrfAndPrefersWifiRfc1918() {
        assertNotNull(TorrentLanRelayServer.parseAllowedLoopbackUri("http://127.0.0.1:43210/mpvx-torrent/deadbeef"))
        assertNotNull(TorrentLanRelayServer.parseAllowedLoopbackUri("http://localhost:8080/mpvx-torrent/abc"))

        // Strict SSRF rejections
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri("http://192.168.1.5:8080/mpvx-torrent/abc"))
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri("https://127.0.0.1:443/mpvx-torrent/abc"))
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri("http://user:pass@127.0.0.1:8080/mpvx-torrent/abc"))
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri("file:///etc/passwd"))
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri("http://169.254.169.254/latest/meta-data"))
        assertNull(TorrentLanRelayServer.parseAllowedLoopbackUri(null))

        val lan192 = Inet4Address.getByName("192.168.31.9") as Inet4Address
        val lan10 = Inet4Address.getByName("10.0.0.5") as Inet4Address
        val loop = Inet4Address.getByName("127.0.0.1") as Inet4Address
        val chosen = TorrentLanRelayServer.selectPreferredLanIpv4(
            listOf(
                "lo" to loop,
                "tun0" to lan10,
                "rmnet0" to lan10,
                "wlan0" to lan192
            )
        )
        assertEquals("192.168.31.9", chosen)
    }

    @Test
    fun dlnaCastBridgeResolvesLoopbackTorrentViaRelayAndFailsCleanlyWithoutWifi() {
        var relayStopped = false
        val relayed = DlnaCastBridge.resolveCastStreamUrl(
            rawUrl = "http://127.0.0.1:50000/mpvx-torrent/abc123",
            mimeType = "video/x-matroska",
            isLoopbackTorrent = { true },
            startRelay = { _, mime -> "http://192.168.31.9:51234/mpvx-cast/tok?m=$mime" },
            stopRelay = { relayStopped = true }
        )
        assertTrue(relayed.startsWith("http://192.168.31.9:51234/mpvx-cast/"))
        assertFalse(relayStopped)

        // Switching to a regular HTTP stream stops any active relay
        val direct = DlnaCastBridge.resolveCastStreamUrl(
            rawUrl = "https://example.org/movie.mp4",
            isLoopbackTorrent = { false },
            startRelay = { _, _ -> error("Should not start relay for remote URL") },
            stopRelay = { relayStopped = true }
        )
        assertEquals("https://example.org/movie.mp4", direct)
        assertTrue(relayStopped)

        // Missing Wi-Fi fails cleanly instead of handing 127.0.0.1 to TV
        try {
            DlnaCastBridge.resolveCastStreamUrl(
                rawUrl = "http://127.0.0.1:50000/mpvx-torrent/abc123",
                isLoopbackTorrent = { true },
                startRelay = { _, _ -> null },
                stopRelay = {}
            )
            fail("Expected IllegalStateException when LAN relay cannot start")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun torrentPrefsSafeDefaultsAndClampingWorkWithoutContext() {
        assertEquals(5, TorrentPrefs.cacheLimitGb.value)
        assertEquals(24, TorrentPrefs.cacheRetentionHours.value)
        assertEquals(0L, TorrentPrefs.uploadCapBytesPerSec.value)
        assertTrue(TorrentPrefs.wifiOnlyWarning.value)
        assertTrue(TorrentPrefs.autoPrefetchNextEpisode.value)
    }
}
