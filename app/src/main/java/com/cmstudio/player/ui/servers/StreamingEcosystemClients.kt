package com.cmstudio.player.ui.servers

import android.net.Uri
import android.util.Base64
import com.cmstudio.player.net.StreamTitleResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

data class MagnetMetadata(
    val rawUri: String,
    val infoHash: String? = null,
    val displayName: String? = null,
    val trackers: List<String> = emptyList(),
    val isTorrentLink: Boolean = false,
    val fileIndex: Int? = null
)

/**
 * Parses BitTorrent magnet URIs (`xt=urn:btih:...`, `dn=...`, `tr=...`), bare hashes,
 * `torrent://` URIs, and `.torrent` links cleanly.
 */
object TorrentMagnetParser {

    private val hex40Regex = Regex("^[0-9a-fA-F]{40}$")
    private val base32HashRegex = Regex("^[A-Z2-7a-z2-7]{32}$")

    fun normalizeSource(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        if (hex40Regex.matches(clean)) {
            return "magnet:?xt=urn:btih:${clean.lowercase(Locale.ROOT)}"
        }
        if (base32HashRegex.matches(clean)) {
            val hex = decodeBase32ToHex(clean) ?: return null
            return "magnet:?xt=urn:btih:$hex"
        }
        if (clean.startsWith("torrent:", ignoreCase = true)) {
            val payload = clean.substringAfter(':')
                .removePrefix("//")
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
            if (hex40Regex.matches(payload)) {
                return "magnet:?xt=urn:btih:${payload.lowercase(Locale.ROOT)}"
            }
            if (base32HashRegex.matches(payload)) {
                val hex = decodeBase32ToHex(payload) ?: return null
                return "magnet:?xt=urn:btih:$hex"
            }
            return null
        }
        return if (isTorrentOrMagnet(clean)) clean else null
    }

    fun isTorrentOrMagnet(raw: String?, mimeType: String? = null): Boolean {
        val normMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (normMime in setOf("application/x-bittorrent", "application/x-torrent", "application/torrent")) {
            return true
        }
        val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (clean.isEmpty()) return false
        if (clean.startsWith("magnet:") || clean.startsWith("torrent:")) return true
        if (hex40Regex.matches(clean) || base32HashRegex.matches(clean)) return true
        val noQuery = clean.substringBefore('?').substringBefore('#')
        return noQuery.endsWith(".torrent")
    }

    fun parse(rawUri: String?): MagnetMetadata {
        val trimmed = rawUri?.trim().orEmpty()
        val clean = normalizeSource(trimmed) ?: trimmed
        if (!isTorrentOrMagnet(clean)) {
            return MagnetMetadata(rawUri = clean, isTorrentLink = false)
        }
        if (!clean.startsWith("magnet:", ignoreCase = true)) {
            val fileTitle = StreamTitleResolver.resolveBestTitle(null, clean, null, fallback = "Torrent File")
                .removeSuffix(".torrent")
                .trim()
                .ifEmpty { "Torrent File" }
            return MagnetMetadata(
                rawUri = clean,
                displayName = fileTitle,
                isTorrentLink = true
            )
        }
        val query = clean.substringAfter('?', "")
        var infoHash: String? = null
        var displayName: String? = null
        var fileIndex: Int? = null
        val trackers = mutableListOf<String>()

        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = pair.substring(0, eq).lowercase(Locale.ROOT)
            val v = pair.substring(eq + 1)
            when (k) {
                "dn" -> {
                    val decoded = runCatching { URLDecoder.decode(v, StandardCharsets.UTF_8.name()) }.getOrDefault(v).trim()
                    if (decoded.isNotEmpty() && displayName == null) displayName = decoded
                }
                "xt" -> {
                    val decoded = runCatching { URLDecoder.decode(v, StandardCharsets.UTF_8.name()) }.getOrDefault(v).trim()
                    val lower = decoded.lowercase(Locale.ROOT)
                    if (lower.startsWith("urn:btih:")) {
                        val rawHash = decoded.substringAfter("urn:btih:", "").substringBefore('&').trim()
                        if (rawHash.length == 40) {
                            infoHash = rawHash.lowercase(Locale.ROOT)
                        } else if (rawHash.length == 32) {
                            infoHash = decodeBase32ToHex(rawHash) ?: rawHash.lowercase(Locale.ROOT)
                        } else if (rawHash.isNotBlank()) {
                            infoHash = rawHash.lowercase(Locale.ROOT)
                        }
                    }
                }
                "tr" -> {
                    val tr = runCatching { URLDecoder.decode(v, StandardCharsets.UTF_8.name()) }.getOrDefault(v).trim()
                    if (tr.isNotEmpty()) trackers += tr
                }
                "so", "index", "fileindex", "file_index", "fileidx" -> {
                    val decoded = runCatching { URLDecoder.decode(v, StandardCharsets.UTF_8.name()) }.getOrDefault(v).trim()
                    val parsedIdx = decoded.toIntOrNull()?.takeIf { it >= 0 }
                    if (parsedIdx != null && fileIndex == null) fileIndex = parsedIdx
                }
            }
        }
        return MagnetMetadata(
            rawUri = clean,
            infoHash = infoHash,
            displayName = displayName,
            trackers = trackers.distinct(),
            isTorrentLink = true,
            fileIndex = fileIndex
        )
    }

    private fun decodeBase32ToHex(input: String): String? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val upper = input.trim().uppercase(Locale.ROOT)
        if (upper.length != 32) return null
        val out = ByteArray(20)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0
        for (ch in upper) {
            val valIdx = alphabet.indexOf(ch)
            if (valIdx < 0) return null
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        if (outIndex != 20) return null
        return out.joinToString("") { "%02x".format(it) }
    }
}

data class TorrServerFile(
    val id: Int,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val streamUrl: String
)

data class TorrServerTorrentInfo(
    val hash: String,
    val title: String,
    val posterUrl: String,
    val files: List<TorrServerFile>
)

/**
 * Lightweight TorrServer REST client for streaming magnet links & .torrent files directly in MPVX.
 */
object TorrServerClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()
    }

    fun authHeaders(auth: String): Map<String, String> {
        val clean = auth.trim()
        if (clean.isEmpty()) return emptyMap()
        val encoded = Base64.encodeToString(clean.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return mapOf("Authorization" to "Basic $encoded")
    }

    private fun Request.Builder.withAuth(auth: String): Request.Builder {
        authHeaders(auth).forEach { (k, v) -> header(k, v) }
        return this
    }

    suspend fun testConnection(baseUrl: String, auth: String = ""): ServerCallResult<String> =
        withContext(Dispatchers.IO) {
            try {
                val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
                val req = Request.Builder().url("$cleanBase/echo").get().withAuth(auth).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        ServerCallResult.Ok(MediaServerUrlUtils.readBoundedBody(resp.body, 128 * 1024).trim().ifEmpty { "TorrServer Online" })
                    } else if (resp.code == 401 || resp.code == 403) {
                        ServerCallResult.Err("Authentication required (HTTP ${resp.code})", authExpired = true)
                    } else {
                        ServerCallResult.Err("TorrServer returned HTTP ${resp.code}")
                    }
                }
            } catch (e: Exception) {
                ServerCallResult.Err(e.localizedMessage ?: "Cannot reach TorrServer at $baseUrl")
            }
        }

    suspend fun listTorrents(baseUrl: String, auth: String = ""): ServerCallResult<List<TorrServerTorrentInfo>> =
        withContext(Dispatchers.IO) {
            try {
                val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
                val body = JSONObject().put("action", "list").toString().toRequestBody(jsonMediaType)
                val req = Request.Builder().url("$cleanBase/torrents").post(body).withAuth(auth).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext ServerCallResult.Err("HTTP ${resp.code}")
                    val raw = MediaServerUrlUtils.readBoundedBody(resp.body).trim()
                    if (raw.isEmpty() || raw == "null") return@withContext ServerCallResult.Ok(emptyList())
                    val arr = JSONArray(raw)
                    val out = mutableListOf<TorrServerTorrentInfo>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        out += parseTorrentJson(obj, cleanBase)
                    }
                    ServerCallResult.Ok(out)
                }
            } catch (e: Exception) {
                ServerCallResult.Err(e.localizedMessage ?: "Failed to list TorrServer torrents")
            }
        }

    suspend fun addOrLoadTorrent(
        baseUrl: String,
        link: String,
        title: String = "",
        poster: String = "",
        auth: String = ""
    ): ServerCallResult<TorrServerTorrentInfo> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
            val magnetMeta = TorrentMagnetParser.parse(link)
            val reqJson = JSONObject().apply {
                put("action", "add")
                put("link", link.trim())
                if (title.isNotBlank()) put("title", title.trim())
                else magnetMeta.displayName?.let { put("title", it) }
                if (poster.isNotBlank()) put("poster", poster.trim())
                put("save_to_db", true)
            }
            val addReq = Request.Builder()
                .url("$cleanBase/torrents")
                .post(reqJson.toString().toRequestBody(jsonMediaType))
                .withAuth(auth)
                .build()
            var info = client.newCall(addReq).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext ServerCallResult.Err("TorrServer auth required", authExpired = true)
                }
                if (!resp.isSuccessful) {
                    return@withContext ServerCallResult.Err("TorrServer error (HTTP ${resp.code})")
                }
                parseTorrentJson(JSONObject(MediaServerUrlUtils.readBoundedBody(resp.body)), cleanBase)
            }
            val targetHash = info.hash.ifBlank { magnetMeta.infoHash.orEmpty() }
            if (info.files.isEmpty() && targetHash.isNotBlank()) {
                repeat(7) {
                    delay(750L)
                    val getBody = JSONObject().put("action", "get").put("hash", targetHash).toString().toRequestBody(jsonMediaType)
                    val getReq = Request.Builder().url("$cleanBase/torrents").post(getBody).withAuth(auth).build()
                    runCatching {
                        client.newCall(getReq).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val updated = parseTorrentJson(JSONObject(MediaServerUrlUtils.readBoundedBody(resp.body)), cleanBase)
                                if (updated.files.isNotEmpty()) info = updated
                            }
                        }
                    }
                    if (info.files.isNotEmpty()) return@repeat
                }
            }
            ServerCallResult.Ok(info)
        } catch (e: Exception) {
            ServerCallResult.Err(e.localizedMessage ?: "Failed to resolve torrent via TorrServer")
        }
    }

    internal fun parseTorrentJson(obj: JSONObject, cleanBase: String): TorrServerTorrentInfo {
        val hash = obj.optString("hash").trim()
        val title = obj.optString("title").trim()
            .ifEmpty { obj.optString("name").trim() }
            .ifEmpty { hash.ifEmpty { "Torrent" } }
        val poster = obj.optString("poster").trim()
        val statsArr = obj.optJSONArray("file_stats")
            ?: obj.optJSONObject("data")?.optJSONArray("Torrents")?.optJSONObject(0)?.optJSONArray("file_stats")
            ?: JSONArray()
        val files = mutableListOf<TorrServerFile>()
        for (i in 0 until statsArr.length()) {
            val f = statsArr.optJSONObject(i) ?: continue
            val id = f.optInt("id", i + 1)
            val path = f.optString("path").trim()
            val name = path.substringAfterLast('/').ifEmpty { "File $id" }
            val len = f.optLong("length", 0L).coerceAtLeast(0L)
            val streamUrl = if (hash.isNotBlank()) {
                val encName = URLEncoder.encode(name, StandardCharsets.UTF_8.name()).replace("+", "%20")
                "$cleanBase/stream/$encName?link=$hash&index=$id&play"
            } else {
                ""
            }
            if (streamUrl.isNotEmpty()) {
                files += TorrServerFile(
                    id = id,
                    path = path,
                    name = name,
                    sizeBytes = len,
                    streamUrl = streamUrl
                )
            }
        }
        return TorrServerTorrentInfo(
            hash = hash,
            title = title,
            posterUrl = poster,
            files = files
        )
    }
}

data class SeerrMediaCard(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val year: String,
    val overview: String,
    val posterUrl: String,
    val backdropUrl: String,
    val rating: Double,
    val statusCode: Int,
    val statusLabel: String
)

/**
 * Jellyseerr & Overseerr REST v1 client (API Key or Cookie session) for discovery & media requests.
 */
object SeerrApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private const val TMDB_IMG_W500 = "https://image.tmdb.org/t/p/w500"
    private const val TMDB_IMG_W780 = "https://image.tmdb.org/t/p/w780"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
    }

    private fun Request.Builder.withCredential(credential: String): Request.Builder {
        val clean = credential.trim()
        if (clean.startsWith("COOKIE:", ignoreCase = true)) {
            header("Cookie", clean.removePrefix("COOKIE:").trim())
        } else if (clean.isNotEmpty()) {
            header("X-Api-Key", clean)
        }
        return this
    }

    suspend fun authenticateWithApiKey(baseUrl: String, apiKey: String): ServerCallResult<String> =
        withContext(Dispatchers.IO) {
            try {
                val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
                val req = Request.Builder()
                    .url("$cleanBase/api/v1/auth/me")
                    .header("X-Api-Key", apiKey.trim())
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        return@withContext ServerCallResult.Err("Invalid API key (HTTP ${resp.code})", authExpired = true)
                    }
                    if (!resp.isSuccessful) {
                        return@withContext ServerCallResult.Err("Seerr returned HTTP ${resp.code}")
                    }
                    ServerCallResult.Ok(apiKey.trim())
                }
            } catch (e: Exception) {
                ServerCallResult.Err(e.localizedMessage ?: "Failed to connect to Jellyseerr/Overseerr")
            }
        }

    suspend fun authenticateWithCredentials(
        baseUrl: String,
        username: String,
        password: String,
        useJellyfin: Boolean = true
    ): ServerCallResult<String> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
            val endpoint = if (useJellyfin) "/api/v1/auth/jellyfin" else "/api/v1/auth/local"
            val payload = JSONObject().apply {
                if (useJellyfin) {
                    put("username", username)
                    put("password", password)
                } else {
                    put("email", username)
                    put("password", password)
                }
            }
            val req = Request.Builder()
                .url("$cleanBase$endpoint")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext ServerCallResult.Err("Invalid credentials (HTTP ${resp.code})", authExpired = true)
                }
                if (!resp.isSuccessful) {
                    return@withContext ServerCallResult.Err("Login failed (HTTP ${resp.code})")
                }
                val cookies = resp.headers("Set-Cookie")
                    .mapNotNull { it.substringBefore(';').trim().takeIf { c -> c.isNotEmpty() } }
                if (cookies.isEmpty()) {
                    return@withContext ServerCallResult.Err("Server did not return a session cookie")
                }
                ServerCallResult.Ok("COOKIE:" + cookies.joinToString("; "))
            }
        } catch (e: Exception) {
            ServerCallResult.Err(e.localizedMessage ?: "Seerr login failed")
        }
    }

    suspend fun fetchDiscover(
        baseUrl: String,
        credential: String,
        category: String = "trending",
        page: Int = 1
    ): ServerCallResult<List<SeerrMediaCard>> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
            val path = when (category.lowercase(Locale.ROOT)) {
                "movies" -> "/api/v1/discover/movies?page=$page"
                "tv" -> "/api/v1/discover/tv?page=$page"
                else -> "/api/v1/discover/trending?page=$page"
            }
            val req = Request.Builder().url("$cleanBase$path").withCredential(credential).get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext ServerCallResult.Err("Seerr session expired", authExpired = true)
                }
                if (!resp.isSuccessful) {
                    return@withContext ServerCallResult.Err("HTTP ${resp.code}")
                }
                ServerCallResult.Ok(parseDiscoverJson(MediaServerUrlUtils.readBoundedBody(resp.body)))
            }
        } catch (e: Exception) {
            ServerCallResult.Err(e.localizedMessage ?: "Failed to load Seerr catalog")
        }
    }

    suspend fun search(
        baseUrl: String,
        credential: String,
        query: String
    ): ServerCallResult<List<SeerrMediaCard>> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
            val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name()).replace("+", "%20")
            val req = Request.Builder()
                .url("$cleanBase/api/v1/search?query=$encoded&page=1")
                .withCredential(credential)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ServerCallResult.Err("HTTP ${resp.code}")
                ServerCallResult.Ok(parseDiscoverJson(MediaServerUrlUtils.readBoundedBody(resp.body)))
            }
        } catch (e: Exception) {
            ServerCallResult.Err(e.localizedMessage ?: "Search failed")
        }
    }

    suspend fun requestMedia(
        baseUrl: String,
        credential: String,
        mediaType: String,
        tmdbId: Int
    ): ServerCallResult<String> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = MediaServerUrlUtils.normalizeBaseUrl(baseUrl)
            val payload = JSONObject().apply {
                put("mediaType", mediaType)
                put("mediaId", tmdbId)
                if (mediaType.equals("tv", ignoreCase = true)) {
                    put("seasons", "all")
                }
            }
            val req = Request.Builder()
                .url("$cleanBase/api/v1/request")
                .withCredential(credential)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 201 || resp.code == 202) {
                    ServerCallResult.Ok("Requested cleanly")
                } else {
                    val bodyErr = runCatching { JSONObject(MediaServerUrlUtils.readBoundedBody(resp.body, 256 * 1024)).optString("message") }.getOrDefault("")
                    ServerCallResult.Err(bodyErr.ifBlank { "Request rejected (HTTP ${resp.code})" })
                }
            }
        } catch (e: Exception) {
            ServerCallResult.Err(e.localizedMessage ?: "Request failed")
        }
    }

    internal fun parseDiscoverJson(raw: String): List<SeerrMediaCard> {
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<SeerrMediaCard>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val mediaType = item.optString("mediaType").ifBlank {
                if (item.has("firstAirDate") || item.has("name")) "tv" else "movie"
            }
            if (mediaType == "person") continue
            val id = item.optInt("id", 0)
            if (id <= 0) continue
            val title = item.optString("title").ifBlank { item.optString("name") }.trim().ifBlank { "Untitled" }
            val date = item.optString("releaseDate").ifBlank { item.optString("firstAirDate") }
            val year = date.take(4)
            val posterPath = item.optString("posterPath").trim()
            val backdropPath = item.optString("backdropPath").trim()
            val mediaInfo = item.optJSONObject("mediaInfo")
            val statusCode = mediaInfo?.optInt("status", 1) ?: 1
            val statusLabel = when (statusCode) {
                5 -> "Available"
                4 -> "Partial"
                3 -> "Processing"
                2 -> "Pending"
                else -> "Requestable"
            }
            out += SeerrMediaCard(
                tmdbId = id,
                mediaType = mediaType,
                title = title,
                year = year,
                overview = item.optString("overview").trim(),
                posterUrl = if (posterPath.startsWith("/")) "$TMDB_IMG_W500$posterPath" else posterPath,
                backdropUrl = if (backdropPath.startsWith("/")) "$TMDB_IMG_W780$backdropPath" else backdropPath,
                rating = item.optDouble("voteAverage", 0.0),
                statusCode = statusCode,
                statusLabel = statusLabel
            )
        }
        return out
    }
}

data class CatalogFeedSource(
    val id: String,
    val name: String,
    val url: String,
    val feedType: String = "M3U" // "M3U" | "JSON"
)

data class CatalogEntry(
    val id: String,
    val title: String,
    val url: String,
    val category: String = "",
    val posterUrl: String = "",
    val description: String = "",
    val headers: Map<String, String> = emptyMap()
)

/**
 * Fetches and parses IPTV / M3U playlists and generic JSON streaming catalog feeds.
 */
object CatalogFeedClient {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetchFeed(feed: CatalogFeedSource): ServerCallResult<List<CatalogEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(feed.url.trim())
                    .header("User-Agent", "MPVX/1.0 (Android)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext ServerCallResult.Err("HTTP ${resp.code}")
                    val raw = MediaServerUrlUtils.readBoundedBody(resp.body)
                    val items = parseCatalogContent(raw, feed.name, feed.feedType)
                    ServerCallResult.Ok(items)
                }
            } catch (e: Exception) {
                ServerCallResult.Err(e.localizedMessage ?: "Failed to load catalog feed")
            }
        }

    fun parseCatalogContent(raw: String, sourceTitle: String = "Feed", hintType: String = ""): List<CatalogEntry> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("{") || trimmed.startsWith("[") || hintType.equals("JSON", ignoreCase = true)) {
            parseJsonCatalog(trimmed, sourceTitle)
        } else {
            parseM3uPlaylist(trimmed, sourceTitle)
        }
    }

    fun parseM3uPlaylist(raw: String, sourceTitle: String = "IPTV"): List<CatalogEntry> {
        val out = mutableListOf<CatalogEntry>()
        var pendingTitle: String? = null
        var pendingLogo = ""
        var pendingGroup = sourceTitle
        val pendingHeaders = linkedMapOf<String, String>()

        val logoAttr = Regex("""tvg-logo\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        val groupAttr = Regex("""group-title\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        val nameAttr = Regex("""tvg-name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    pendingLogo = logoAttr.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    pendingGroup = groupAttr.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { sourceTitle }
                    val afterComma = line.substringAfterLast(',', "").trim()
                    val tvgName = nameAttr.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    pendingTitle = afterComma.ifBlank { tvgName }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':', "").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            pendingHeaders["User-Agent"] = opt.substringAfter('=').trim()
                        }
                        opt.startsWith("http-referrer=", ignoreCase = true) -> {
                            pendingHeaders["Referer"] = opt.substringAfter('=').trim()
                        }
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val cleanTitle = StreamTitleResolver.resolveBestTitle(
                        explicitTitle = pendingTitle,
                        uriString = line,
                        contentDisposition = null,
                        fallback = "Channel ${out.size + 1}"
                    )
                    out += CatalogEntry(
                        id = "${out.size}_${line.hashCode()}",
                        title = cleanTitle,
                        url = line,
                        category = pendingGroup,
                        posterUrl = pendingLogo,
                        headers = pendingHeaders.toMap()
                    )
                    pendingTitle = null
                    pendingLogo = ""
                    pendingGroup = sourceTitle
                    pendingHeaders.clear()
                }
            }
        }
        return out
    }

    fun parseJsonCatalog(raw: String, sourceTitle: String = "Catalog"): List<CatalogEntry> {
        val trimmed = raw.trim()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("items")
                    ?: obj.optJSONArray("channels")
                    ?: obj.optJSONArray("videos")
                    ?: obj.optJSONArray("entries")
                    ?: obj.optJSONArray("catalog")
                    ?: JSONArray()
            }
            else -> JSONArray()
        }
        val out = mutableListOf<CatalogEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
                .ifEmpty { o.optString("streamUrl").trim() }
                .ifEmpty { o.optString("stream").trim() }
                .ifEmpty { o.optString("link").trim() }
            if (url.isEmpty()) continue
            val title = StreamTitleResolver.resolveBestTitle(
                explicitTitle = o.optString("title").ifBlank { o.optString("name") }.trim().ifBlank { null },
                uriString = url,
                contentDisposition = null,
                fallback = "Item ${i + 1}"
            )
            val poster = o.optString("poster").ifBlank {
                o.optString("thumbnail").ifBlank { o.optString("logo") }
            }.trim()
            val cat = o.optString("category").ifBlank { o.optString("group") }.trim().ifBlank { sourceTitle }
            val desc = o.optString("description").ifBlank { o.optString("overview") }.trim()
            val headers = linkedMapOf<String, String>()
            o.optJSONObject("headers")?.let { ho ->
                val keys = ho.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = ho.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) headers[k] = v
                }
            }
            out += CatalogEntry(
                id = o.optString("id").ifBlank { "${i}_${url.hashCode()}" },
                title = title,
                url = url,
                category = cat,
                posterUrl = poster,
                description = desc,
                headers = headers
            )
        }
        return out
    }

    fun serializeFeeds(feeds: List<CatalogFeedSource>): String {
        val arr = JSONArray()
        feeds.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("url", f.url)
                    .put("feedType", f.feedType)
            )
        }
        return arr.toString()
    }

    fun deserializeFeeds(raw: String): List<CatalogFeedSource> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    val url = o.optString("url").trim()
                    val type = o.optString("feedType", "M3U").trim()
                    if (id.isNotEmpty() && url.isNotEmpty()) {
                        add(CatalogFeedSource(id, name.ifBlank { "Feed" }, url, type))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Reports Jellyfin & Emby playback session start, progress ticks, and stop events so watch state stays in sync.
 */
class JellyfinProgressReporter(
    private val baseUrl: String,
    private val itemId: String,
    private val apiKey: String
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun reportStart(positionMs: Long) {
        postEvent("/Sessions/Playing", positionMs, isPaused = false)
    }

    suspend fun reportProgress(positionMs: Long, isPaused: Boolean) {
        postEvent("/Sessions/Playing/Progress", positionMs, isPaused = isPaused)
    }

    suspend fun reportStop(positionMs: Long) {
        postEvent("/Sessions/Playing/Stopped", positionMs, isPaused = true)
    }

    private suspend fun postEvent(endpoint: String, positionMs: Long, isPaused: Boolean) = withContext(Dispatchers.IO) {
        val ticks = (positionMs.coerceAtLeast(0L)) * 10_000L
        val bodyObj = JSONObject().apply {
            put("ItemId", itemId)
            put("MediaSourceId", itemId)
            put("PositionTicks", ticks)
            put("CanSeek", true)
            put("IsPaused", isPaused)
        }
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$endpoint?api_key=${URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name())}")
            .header("X-Emby-Token", apiKey)
            .header("User-Agent", "MPVX/1.0 (Android)")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()
        runCatching { client.newCall(req).execute().close() }
    }

    companion object {
        private val streamUrlPattern = Regex("""^(https?://.+)/Videos/([^/]+)/stream(?:\?.*)?$""", RegexOption.IGNORE_CASE)

        fun fromStreamUrl(rawUrl: String?): JellyfinProgressReporter? {
            val raw = rawUrl?.trim().orEmpty()
            val match = streamUrlPattern.find(raw) ?: return null
            val baseUrl = match.groupValues[1].trimEnd('/')
            val itemId = match.groupValues[2].trim()
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
            val apiKey = uri.getQueryParameter("api_key")?.trim().orEmpty()
            if (baseUrl.isEmpty() || itemId.isEmpty() || apiKey.isEmpty()) return null
            return JellyfinProgressReporter(baseUrl = baseUrl, itemId = itemId, apiKey = apiKey)
        }
    }
}

data class ShowcaseMediaItem(
    val id: String,
    val title: String,
    val category: String,
    val genres: List<String> = emptyList(),
    val year: Int = 0,
    val rating: Double = 0.0,
    val quality: String = "1080p",
    val language: String = "Multi",
    val durationText: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String = "",
    val featured: Boolean = false
)

/**
 * Loads & serializes editable Showcase / Catalog JSON stored in AppSettings.
 * Default showcase entries are read from `assets/demo_showcase_catalog.json` on first seed.
 */
object ShowcaseCatalogStore {

    fun loadDefaultAssetJson(context: android.content.Context): String = runCatching {
        context.assets.open("demo_showcase_catalog.json").bufferedReader().use { it.readText() }
    }.getOrDefault("[]")

    fun parseJson(raw: String): List<ShowcaseMediaItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val trimmed = raw.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("metas") ?: obj.optJSONArray("items") ?: obj.optJSONArray("entries") ?: JSONArray()
            }
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { "item_$i" }
                    val title = o.optString("title").ifBlank { o.optString("name", "Media") }.trim()
                    val url = o.optString("streamUrl").ifBlank { o.optString("url") }.trim()
                    if (title.isEmpty()) continue
                    val genresArr = o.optJSONArray("genres")
                    val genres = buildList {
                        if (genresArr != null) {
                            for (gi in 0 until genresArr.length()) {
                                val g = genresArr.optString(gi).trim()
                                if (g.isNotEmpty()) add(g)
                            }
                        }
                    }
                    val poster = o.optString("posterUrl").ifBlank { o.optString("poster") }.trim()
                    val backdrop = o.optString("backdropUrl").ifBlank { o.optString("background", poster) }.trim()
                    add(
                        ShowcaseMediaItem(
                            id = id,
                            title = title,
                            category = o.optString("category", genres.firstOrNull() ?: "Featured").trim(),
                            genres = genres,
                            year = o.optInt("year", 0).coerceAtLeast(0),
                            rating = o.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                            quality = o.optString("quality", "1080p").trim(),
                            language = o.optString("language", "Multi").trim(),
                            durationText = o.optString("durationText", "").trim(),
                            description = o.optString("description").ifBlank { o.optString("overview") }.trim(),
                            posterUrl = poster,
                            backdropUrl = backdrop,
                            streamUrl = url,
                            featured = o.optBoolean("featured", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
