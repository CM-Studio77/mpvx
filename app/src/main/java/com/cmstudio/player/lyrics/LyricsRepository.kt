package com.cmstudio.player.lyrics

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

enum class LyricsSourceType(val label: String) {
    LOCAL("Local File"),
    ONLINE("LRCLIB Online")
}

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null
)

data class ParsedLyrics(
    val synced: List<SyncedLyricLine> = emptyList(),
    val plain: List<String> = emptyList(),
    val sourceType: LyricsSourceType = LyricsSourceType.ONLINE
) {
    val isSynced: Boolean get() = synced.isNotEmpty()
    val isValid: Boolean get() = synced.isNotEmpty() || plain.isNotEmpty()
}

data class LyricsSearchCandidate(
    val id: Int,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Double,
    val syncedLyrics: String?,
    val plainLyrics: String?
)

object LrcParser {
    private val LRC_TAG_REGEX = Pattern.compile("\\[(\\d{1,3}):(\\d{2})[.:](\\d{2,3})]")
    private val LRC_WORD_TAG_REGEX = Regex("<\\d{1,3}:\\d{2}[.:]\\d{2,3}>")
    private val LRC_METADATA_REGEX = Pattern.compile("^\\[[a-zA-Z]+:.*]$")

    fun parse(rawText: String?, sourceType: LyricsSourceType): ParsedLyrics {
        if (rawText.isNullOrBlank()) return ParsedLyrics(sourceType = sourceType)
        val synced = mutableListOf<SyncedLyricLine>()
        val plain = mutableListOf<String>()
        var foundTimestamps = false

        rawText.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || LRC_METADATA_REGEX.matcher(trimmed).matches()) return@forEach
            val matcher = LRC_TAG_REGEX.matcher(trimmed)
            val timestamps = mutableListOf<Long>()
            var pos = 0
            while (pos < trimmed.length && matcher.find(pos) && matcher.start() == pos) {
                val mins = matcher.group(1)?.toLongOrNull() ?: 0L
                val secs = matcher.group(2)?.toLongOrNull() ?: 0L
                val fracStr = matcher.group(3).orEmpty()
                val frac = fracStr.toLongOrNull() ?: 0L
                val millis = if (fracStr.length == 2) frac * 10L else frac
                timestamps.add((mins * 60_000L) + (secs * 1000L) + millis)
                pos = matcher.end()
            }
            if (timestamps.isNotEmpty()) {
                foundTimestamps = true
                val cleaned = LRC_WORD_TAG_REGEX.replace(trimmed.substring(pos), "").trim()

                val (mainText, translation) = when {
                    cleaned.contains(" / ") -> {
                        val p = cleaned.split(" / ", limit = 2)
                        p[0].trim() to p.getOrNull(1)?.trim()
                    }
                    cleaned.contains(" | ") -> {
                        val p = cleaned.split(" | ", limit = 2)
                        p[0].trim() to p.getOrNull(1)?.trim()
                    }
                    else -> cleaned to null
                }

                timestamps.forEach { timeMs ->
                    val prev = synced.lastOrNull()
                    if (prev != null && prev.timeMs == timeMs && prev.translation == null && mainText.isNotEmpty() && timestamps.size == 1) {
                        synced[synced.lastIndex] = prev.copy(translation = mainText)
                    } else {
                        synced.add(SyncedLyricLine(timeMs = timeMs, text = mainText, translation = translation))
                    }
                }
            } else if (!foundTimestamps) {
                plain.add(trimmed)
            }
        }

        return if (foundTimestamps && synced.isNotEmpty()) {
            val sorted = synced.sortedBy { it.timeMs }
            ParsedLyrics(
                synced = sorted,
                plain = sorted.map { it.text }.filter { it.isNotBlank() },
                sourceType = sourceType
            )
        } else {
            ParsedLyrics(synced = emptyList(), plain = plain, sourceType = sourceType)
        }
    }

    fun activeLineIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) active = i else break
        }
        return active
    }
}

object LyricsRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private const val MAX_CACHE_ENTRIES = 64
    private const val MAX_RESPONSE_BYTES = 1024 * 1024
    private const val NEGATIVE_CACHE_TTL_MS = 10L * 60L * 1000L
    private val cacheLock = Any()
    private val cache = object : LruCache<String, ParsedLyrics>(MAX_CACHE_ENTRIES) {}
    private val negativeCache = ConcurrentHashMap<String, Long>()
    private val BRACKETED_REGEX = Regex("""[\(\[\{].*?[\)\]\}]""")
    private val TRACK_NO_REGEX = Regex("""^\s*\d{1,3}\s*[._-]\s+""")
    private val TELEGRAM_HANDLE_REGEX = Regex("""@[a-zA-Z0-9_]{3,}""")
    private val MEDIA_NOISE_REGEX = Regex(
        """\b(official\s+(music\s+)?(video|audio)|lyric(al|s)?(\s+video)?|full\s+(song|video|audio)|video\s+song|audio\s+song|320\s*kbps|256\s*kbps|192\s*kbps|128\s*kbps|kbps|flac|mp3|m4a|hd|4k|hq|remaster(ed)?|slowed|reverb|bass\s+boosted|status|whatsapp|reels?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_VIDEO_PREFIX_REGEX = Regex("""^\s*(video|audio|song|music|track)\s*[-:|]?\s+""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val AUDIO_EXT_REGEX = Regex("""\.(mp3|flac|m4a|aac|wav|ogg|opus|wma|alac|ape)$""", RegexOption.IGNORE_CASE)
    private val UNKNOWN_ARTISTS = setOf("", "unknown", "unknown artist", "<unknown>", "various artists", "various")

    fun loadLocalSidecar(path: String): ParsedLyrics? {
        if (path.isBlank() || path.startsWith("http", ignoreCase = true)) return null
        return runCatching {
            val f = File(path)
            val base = f.nameWithoutExtension
            val parent = f.parentFile ?: return@runCatching null
            val sidecar = File(parent, "$base.lrc").takeIf { it.isFile && it.length() <= 2L * 1024L * 1024L }
                ?: File(parent, "$base.txt").takeIf { it.isFile && it.length() <= 2L * 1024L * 1024L }
                ?: return@runCatching null
            val rawText = com.cmstudio.player.Utils.readFileTextBounded(sidecar, 2 * 1024 * 1024)
            val parsed = LrcParser.parse(rawText, LyricsSourceType.LOCAL)
            if (parsed.isValid) parsed else null
        }.getOrNull()
    }

    suspend fun loadLyricsForTrack(
        path: String,
        rawTitle: String,
        rawArtist: String?,
        durationSec: Int = 0,
        forceOnlineRefresh: Boolean = false
    ): ParsedLyrics? = withContext(Dispatchers.IO) {
        if (!forceOnlineRefresh) {
            synchronized(cacheLock) { cache.get(path) }?.let { return@withContext it }
            loadLocalSidecar(path)?.let { local ->
                synchronized(cacheLock) { cache.put(path, local) }
                negativeCache.remove(path)
                return@withContext local
            }
            val missAt = negativeCache[path]
            if (missAt != null && (System.currentTimeMillis() - missAt) < NEGATIVE_CACHE_TTL_MS) {
                return@withContext null
            }
        }
        val online = fetchOnlineLyrics(rawTitle, rawArtist, durationSec)
        if (online != null && online.isValid) {
            synchronized(cacheLock) { cache.put(path, online) }
            negativeCache.remove(path)
            return@withContext online
        }
        val localFallback = loadLocalSidecar(path)
        if (localFallback != null) {
            synchronized(cacheLock) { cache.put(path, localFallback) }
            negativeCache.remove(path)
        } else {
            negativeCache[path] = System.currentTimeMillis()
        }
        localFallback
    }

    suspend fun searchCandidates(query: String): List<LyricsSearchCandidate> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        searchLrcLib(query = query.trim())
    }

    fun cacheManualSelection(path: String, candidate: LyricsSearchCandidate): ParsedLyrics? {
        val raw = candidate.syncedLyrics?.takeIf { it.isNotBlank() } ?: candidate.plainLyrics ?: return null
        val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
        if (parsed.isValid) {
            synchronized(cacheLock) { cache.put(path, parsed) }
            negativeCache.remove(path)
        }
        return if (parsed.isValid) parsed else null
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(AUDIO_EXT_REGEX, "")
            .replace(BRACKETED_REGEX, " ")
            .replace(TELEGRAM_HANDLE_REGEX, " ")
            .replace('_', ' ')
            .replace(TRACK_NO_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    private fun superCleanTitle(raw: String): String {
        val s1 = cleanTitle(raw)
        val s2 = s1
            .replace(LEADING_VIDEO_PREFIX_REGEX, "")
            .replace(MEDIA_NOISE_REGEX, " ")
            .replace(Regex("""\s*[-|]+\s*$"""), "")
            .replace(Regex("""^\s*[-|]+\s*"""), "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return s2.split(" feat.", " ft.", " featuring", ignoreCase = true)
            .first()
            .trim()
            .ifBlank { s1 }
    }

    private fun cleanArtist(raw: String?): String {
        val v = raw?.replace(TELEGRAM_HANDLE_REGEX, "")?.replace('_', ' ')?.trim().orEmpty()
        if (v.lowercase(Locale.ROOT) in UNKNOWN_ARTISTS) return ""
        return v.split(" feat.", " ft.", " featuring", " & ", " , ", ignoreCase = true).first().trim()
    }

    /**
     * Normalizes noisy filenames (including Telegram bot prefixes like `[@download_it_bot mp3] Video - ...`)
     * into `(cleanTitle, cleanArtist)` for lyrics lookup.
     */
    fun normalizeForSearch(rawTitle: String, rawArtist: String?): Pair<String, String> {
        var title = cleanTitle(rawTitle)
        var artist = cleanArtist(rawArtist)
        if (artist.isBlank() && title.contains("-")) {
            val parts = title.split("-", limit = 2)
            val left = cleanArtist(parts[0])
            val right = superCleanTitle(parts[1])
            if (parts.size == 2 && left.isNotBlank() && right.isNotBlank() &&
                !left.equals("video", true) && !left.equals("audio", true)
            ) {
                artist = left
                title = right
            }
        }
        return superCleanTitle(title) to artist
    }

    private fun fetchOnlineLyrics(rawTitle: String, rawArtist: String?, durationSec: Int): ParsedLyrics? {
        val (superTitle, artist) = normalizeForSearch(rawTitle, rawArtist)
        val title = cleanTitle(rawTitle).ifBlank { superTitle }
        if (superTitle.isBlank()) return null

        // Skip pure numeric opaque filenames (e.g. `1474680727848973`) that cannot match any lyrics database
        if (artist.isBlank() && superTitle.all { it.isDigit() || it.isWhitespace() }) return null

        if (artist.isNotBlank()) {
            getExactLrcLib(superTitle, artist, durationSec)?.let { resp ->
                val raw = resp.syncedLyrics?.takeIf { it.isNotBlank() } ?: resp.plainLyrics
                val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
                if (parsed.isValid) return parsed
            }
            if (title != superTitle) {
                getExactLrcLib(title, artist, durationSec)?.let { resp ->
                    val raw = resp.syncedLyrics?.takeIf { it.isNotBlank() } ?: resp.plainLyrics
                    val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
                    if (parsed.isValid) return parsed
                }
            }
        }

        pickBest(searchLrcLib(trackName = superTitle, artistName = artist.ifBlank { null }))?.let { return it }
        if (title != superTitle) {
            pickBest(searchLrcLib(trackName = title, artistName = artist.ifBlank { null }))?.let { return it }
        }
        if (artist.isNotBlank()) {
            pickBest(searchLrcLib(query = "$artist $superTitle"))?.let { return it }
        }
        pickBest(searchLrcLib(trackName = superTitle))?.let { return it }
        return pickBest(searchLrcLib(query = superTitle))
    }

    private fun pickBest(candidates: List<LyricsSearchCandidate>): ParsedLyrics? {
        val chosen = candidates.firstOrNull { !it.syncedLyrics.isNullOrBlank() }
            ?: candidates.firstOrNull { !it.plainLyrics.isNullOrBlank() }
            ?: return null
        val raw = chosen.syncedLyrics?.takeIf { it.isNotBlank() } ?: chosen.plainLyrics
        val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
        return if (parsed.isValid) parsed else null
    }

    private fun getExactLrcLib(track: String, artist: String, durationSec: Int): LyricsSearchCandidate? {
        val builder = "https://lrclib.net/api/get".toHttpUrlOrNull()?.newBuilder() ?: return null
        builder.addQueryParameter("track_name", track)
        builder.addQueryParameter("artist_name", artist)
        if (durationSec > 0) builder.addQueryParameter("duration", durationSec.toString())
        return runCatching {
            val req = Request.Builder()
                .url(builder.build())
                .header("User-Agent", "MPVX Player/2.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bodyStr = readBoundedBody(resp.body) ?: return@use null
                parseCandidate(JSONObject(bodyStr))
            }
        }.getOrNull()
    }

    private fun searchLrcLib(
        query: String? = null,
        trackName: String? = null,
        artistName: String? = null
    ): List<LyricsSearchCandidate> {
        val builder = "https://lrclib.net/api/search".toHttpUrlOrNull()?.newBuilder() ?: return emptyList()
        query?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("q", it) }
        trackName?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("track_name", it) }
        artistName?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("artist_name", it) }
        return runCatching {
            val req = Request.Builder()
                .url(builder.build())
                .header("User-Agent", "MPVX Player/2.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val bodyStr = readBoundedBody(resp.body) ?: return@use emptyList()
                val arr = JSONArray(bodyStr)
                buildList {
                    for (i in 0 until arr.length()) {
                        add(parseCandidate(arr.getJSONObject(i)))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readBoundedBody(body: okhttp3.ResponseBody): String? {
        if (body.contentLength() > MAX_RESPONSE_BYTES) return null
        return body.byteStream().use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) return@use null
                out.write(buf, 0, n)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun parseCandidate(o: JSONObject): LyricsSearchCandidate {
        return LyricsSearchCandidate(
            id = o.optInt("id", 0),
            trackName = o.optString("trackName", o.optString("name", "")),
            artistName = o.optString("artistName", ""),
            albumName = o.optString("albumName", ""),
            durationSec = o.optDouble("duration", 0.0),
            syncedLyrics = if (o.has("syncedLyrics") && !o.isNull("syncedLyrics")) o.optString("syncedLyrics", "").ifBlank { null } else null,
            plainLyrics = if (o.has("plainLyrics") && !o.isNull("plainLyrics")) o.optString("plainLyrics", "").ifBlank { null } else null
        )
    }
}
