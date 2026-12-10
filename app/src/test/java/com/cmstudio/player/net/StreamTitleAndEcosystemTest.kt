package com.cmstudio.player.net

import com.cmstudio.player.download.StreamDownloadEngine
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.ui.servers.CatalogFeedClient
import com.cmstudio.player.ui.servers.JellyfinClient
import com.cmstudio.player.ui.servers.MediaServerKind
import com.cmstudio.player.ui.servers.SeerrApiClient
import com.cmstudio.player.ui.servers.TorrServerClient
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamTitleAndEcosystemTest {

    @Test
    fun streamTitleResolverRejectsPlaceholdersAndOpaqueTokens() {
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("Network Stream"))
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("Online Stream"))
        assertTrue(StreamTitleResolver.isOpaqueStreamToken("AgAawgX7w1801491"))
        assertFalse(StreamTitleResolver.isOpaqueStreamToken("Dune Part Two 1080p.mkv"))

        val resolved = StreamTitleResolver.resolveBestTitle(
            explicitTitle = "Network Stream",
            uriString = "https://cdn.example.com/watch/AgAawgX7w1801491?token=abc",
            contentDisposition = "attachment; filename*=UTF-8''Inception.2010.1080p.mkv",
            fallback = "Video"
        )
        assertEquals("Inception.2010.1080p.mkv", resolved)

        val icyResolved = StreamTitleResolver.resolveBestTitle(
            explicitTitle = "Online Stream",
            uriString = "https://radio.example.com:8000/stream",
            contentDisposition = null,
            fallback = "Video",
            icyName = "Nightwave Synth FM"
        )
        assertEquals("Nightwave Synth FM", icyResolved)
    }

    @Test
    fun safeSourceLabelHidesQueryTokens() {
        assertEquals("cdn.myhost.org", StreamTitleResolver.safeSourceLabel("https://www.cdn.myhost.org/dl/123?secret=xyz"))
        assertEquals("Torrent Magnet", StreamTitleResolver.safeSourceLabel("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
    }

    @Test
    fun torrentMagnetParserExtractsNameHashAndTrackers() {
        val magnet = "magnet:?xt=urn:btih:0123456789ABCDEF0123456789ABCDEF01234567&dn=Big%20Buck%20Bunny%201080p.mp4&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337"
        assertTrue(TorrentMagnetParser.isTorrentOrMagnet(magnet))
        val parsed = TorrentMagnetParser.parse(magnet)
        assertEquals("0123456789abcdef0123456789abcdef01234567", parsed.infoHash)
        assertEquals("Big Buck Bunny 1080p.mp4", parsed.displayName)
        assertEquals(1, parsed.trackers.size)

        // Base32 32-char hash converts cleanly to 40-char hex
        val b32 = "magnet:?xt=urn:btih:MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U"
        val parsedB32 = TorrentMagnetParser.parse(b32)
        assertNotNull(parsedB32.infoHash)
        assertEquals(40, parsedB32.infoHash!!.length)
    }

    @Test
    fun torrServerParserBuildsPlayableStreamUrls() {
        val sample = JSONObject(
            """
            {
              "hash": "deadbeef01234567",
              "title": "Sample Movie",
              "poster": "https://img.example.com/poster.jpg",
              "file_stats": [
                {"id": 1, "path": "Sample.Movie/Movie.1080p.mkv", "length": 1500000000}
              ]
            }
            """.trimIndent()
        )
        val parsed = TorrServerClient.parseTorrentJson(sample, "http://127.0.0.1:8090")
        assertEquals("Sample Movie", parsed.title)
        assertEquals(1, parsed.files.size)
        assertEquals("Movie.1080p.mkv", parsed.files[0].name)
        assertTrue(parsed.files[0].streamUrl.contains("/stream/Movie.1080p.mkv?link=deadbeef01234567&index=1&play"))
    }

    @Test
    fun seerrCatalogParserFiltersPersonAndFormatsCards() {
        val json = """
            {
              "results": [
                {"id": 10, "mediaType": "movie", "title": "Interstellar", "releaseDate": "2014-11-05", "posterPath": "/abc.jpg", "voteAverage": 8.6, "mediaInfo": {"status": 5}},
                {"id": 99, "mediaType": "person", "name": "Some Actor"}
              ]
            }
        """.trimIndent()
        val cards = SeerrApiClient.parseDiscoverJson(json)
        assertEquals(1, cards.size)
        assertEquals("Interstellar", cards[0].title)
        assertEquals("2014", cards[0].year)
        assertEquals("Available", cards[0].statusLabel)
        assertTrue(cards[0].posterUrl.endsWith("/w500/abc.jpg"))
    }

    @Test
    fun catalogFeedParsesM3uAndJsonCleanly() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example.com/news.png" group-title="News",Global News HD
            #EXTVLCOPT:http-user-agent=CustomUA/2.0
            https://live.example.com/news/master.m3u8
        """.trimIndent()
        val m3uItems = CatalogFeedClient.parseCatalogContent(m3u, "My IPTV", "M3U")
        assertEquals(1, m3uItems.size)
        assertEquals("Global News HD", m3uItems[0].title)
        assertEquals("News", m3uItems[0].category)
        assertEquals("https://img.example.com/news.png", m3uItems[0].posterUrl)
        assertEquals("CustomUA/2.0", m3uItems[0].headers["User-Agent"])

        val jsonFeed = """{"items":[{"title":"Blender Open","url":"https://example.com/sintel.mp4","poster":"https://example.com/p.jpg","category":"Sci-Fi"}]}"""
        val jsonItems = CatalogFeedClient.parseCatalogContent(jsonFeed, "Catalog", "JSON")
        assertEquals(1, jsonItems.size)
        assertEquals("Blender Open", jsonItems[0].title)
        assertEquals("Sci-Fi", jsonItems[0].category)
    }

    @Test
    fun jellyfinAndEmbyKindsAndEpisodeFormattingWork() {
        assertTrue(MediaServerKind.EMBY in MediaServerKind.entries)
        assertTrue(MediaServerKind.JELLYSEERR in MediaServerKind.entries)
        val raw = """
            {
              "Items": [
                {
                  "Id": "ep42",
                  "Name": "Ozymandias",
                  "Type": "Episode",
                  "IsFolder": false,
                  "SeriesName": "Breaking Bad",
                  "ParentIndexNumber": 5,
                  "IndexNumber": 14,
                  "RunTimeTicks": 28000000000
                }
              ]
            }
        """.trimIndent()
        val parsed = JellyfinClient.parseItemsJson(raw, "https://jf.local", "tok123")
        assertEquals(1, parsed.size)
        assertEquals("Breaking Bad - S05E14 - Ozymandias", parsed[0].name)
    }

    @Test
    fun downloadManagerRoutingAndFilenameSanitizationWork() {
        assertEquals(
            StreamDownloadEngine.YTDLP,
            StreamDownloadManager.decideEngine("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            StreamDownloadEngine.YTDLP,
            StreamDownloadManager.decideEngine("https://cdn.example.com/live/master.m3u8?token=1")
        )
        assertEquals(
            StreamDownloadEngine.DIRECT_HTTP,
            StreamDownloadManager.decideEngine("https://cdn.example.com/movies/film.mkv?dl=1")
        )
        val safe = StreamDownloadManager.sanitizeDownloadFileName("Movie: Part 1 / Director's Cut?", "https://cdn.example.com/v")
        assertFalse(safe.contains(":"))
        assertFalse(safe.contains("/"))
        assertFalse(safe.contains("?"))
        assertTrue(safe.endsWith(".mp4"))
    }
}
