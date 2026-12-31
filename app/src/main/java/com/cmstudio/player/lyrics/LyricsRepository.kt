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
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import kotlin.math.abs

enum class LyricsSourceType(val label: String) {
    LOCAL("Local File"),
    ONLINE("LRCLIB Online")
}

enum class LyricsFetchStatus {
    FOUND,
    NOT_FOUND,
    NETWORK_ERROR
}

data class LyricsFetchResult(
    val lyrics: ParsedLyrics?,
    val status: LyricsFetchStatus,
    val errorMessage: String? = null
)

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

data class LyricsSearchResult(
    val candidates: List<LyricsSearchCandidate> = emptyList(),
    val networkError: String? = null
)

object LrcParser {
    private val LRC_TAG_REGEX = Pattern.compile("\\[(\\d{1,3}):(\\d{2})[.:](\\d{1,3})]")
    private val LRC_WORD_TAG_REGEX = Regex("<\\d{1,3}:\\d{2}[.:]\\d{2,3}>")
    private val LRC_METADATA_REGEX = Pattern.compile("^\\[[a-zA-Z]+:.*]$")

    fun parse(rawText: String?, sourceType: LyricsSourceType): ParsedLyrics {
        if (rawText.isNullOrBlank()) return ParsedLyrics(sourceType = sourceType)
        // Strip UTF-8 BOM often present in downloaded .lrc files so line 1 matches timestamp regex
        val normalized = rawText.removePrefix("\uFEFF")
        val synced = mutableListOf<SyncedLyricLine>()
        val plain = mutableListOf<String>()
        var foundTimestamps = false

        normalized.lines().forEach { rawLine ->
            val trimmed = rawLine.trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty() || LRC_METADATA_REGEX.matcher(trimmed).matches()) return@forEach
            val matcher = LRC_TAG_REGEX.matcher(trimmed)
            val timestamps = mutableListOf<Long>()
            var pos = 0
            while (pos < trimmed.length && matcher.find(pos) && matcher.start() == pos) {
                val mins = matcher.group(1)?.toLongOrNull() ?: 0L
                val secs = matcher.group(2)?.toLongOrNull() ?: 0L
                val fracStr = matcher.group(3).orEmpty()
                val frac = fracStr.toLongOrNull() ?: 0L
                val millis = when (fracStr.length) {
                    1 -> frac * 100L
                    2 -> frac * 10L
                    else -> frac
                }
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
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private const val USER_AGENT = "MPVX Player/1.1.1 (https://github.com/CM-Studio77/mpvx)"
    private const val MAX_CACHE_ENTRIES = 64
    private const val MAX_DISK_CACHE_FILES = 200
    private const val MAX_RESPONSE_BYTES = 1024 * 1024
    private const val MAX_SIDE_CAR_BYTES = 2L * 1024L * 1024L
    private const val NEGATIVE_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val LYRICS_PREFS_NAME = "mpvx_lyrics_prefs"
    private const val MAX_OFFSET_MS = 30_000L

    @Volatile
    private var diskCacheDir: File? = null
    private val cacheLock = Any()
    private val cache = object : LruCache<String, ParsedLyrics>(MAX_CACHE_ENTRIES) {}
    private val negativeCache = ConcurrentHashMap<String, Long>()

    fun getLyricsOffsetMs(context: Context, cacheKey: String): Long {
        if (cacheKey.isBlank()) return 0L
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(LYRICS_PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getLong("offset_${keyHash(cacheKey)}", 0L).coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
        }.getOrDefault(0L)
    }

    fun setLyricsOffsetMs(context: Context, cacheKey: String, offsetMs: Long): Long {
        val clamped = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
        if (cacheKey.isNotBlank()) {
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences(LYRICS_PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putLong("offset_${keyHash(cacheKey)}", clamped).apply()
            }
        }
        return clamped
    }

    private fun keyHash(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private val BRACKETED_REGEX = Regex("""[\(\[\{].*?[\)\]\}]""")
    private val TRACK_NO_REGEX = Regex("""^\s*\d{1,3}\s*[._-]\s+""")
    private val TELEGRAM_HANDLE_REGEX = Regex("""@[a-zA-Z0-9_]{3,}""")
    private val SITE_DOMAIN_REGEX = Regex(
        """\b(pagalworld|pagalnew|djpunjab|mrjatt|mr-jatt|songspk|pendujatt|koshalworld|djjohal|vipmarathi|jiosaavn|gaana|spotifydown|ytmp3|mp3juice|sensongs|naasongs|masstamilan|isaimini|downloadming|wynk|raaga|hungama|savetube|y2mate|snaptube)(\.[a-z]{2,5})?\b""",
        RegexOption.IGNORE_CASE
    )
    private val GENERIC_DOMAIN_REGEX = Regex(
        """\b[a-z0-9-]{2,}\.(com|in|net|org|co|cc|me|pk|info|vip|wap|mobi|live|xyz|fm|io)\b""",
        RegexOption.IGNORE_CASE
    )
    private val MEDIA_NOISE_REGEX = Regex(
        """\b(official\s+(music\s+)?(video|audio)|lyric(al|s)?(\s+video)?|full\s+(song|video|audio)|video\s+song|audio\s+song|320\s*kbps|256\s*kbps|192\s*kbps|128\s*kbps|kbps|flac|mp3|m4a|wav|aac|opus|hd|4k|hq|remaster(ed)?|slowed|reverb|bass\s+boosted|status|whatsapp|reels?|visualizer)\b""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_VIDEO_PREFIX_REGEX = Regex("""^\s*(video|audio|song|music|track)\s*[-:|]?\s+""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val AUDIO_EXT_REGEX = Regex("""\.(mp3|flac|m4a|aac|wav|ogg|oga|opus|wma|mka|amr|aiff|aif|alac|ape|wv)$""", RegexOption.IGNORE_CASE)
    private val PUBLISHER_NOISE_REGEX = Regex(
        """\b(t[\s-]?series|bhushan\s+kumar|speed\s+records|zee\s+music(\s+company)?|sony\s+music(\s+india)?|saregama|tips\s+(official|music)|yrf|yash\s+raj\s+films|white\s+hill(\s+music)?|desi\s+melodies|vyrl(\s+originals)?|geet\s+mp3|jass\s+records|panj[\s-]?aab\s+records|vevo|official\s+channel)\b""",
        RegexOption.IGNORE_CASE
    )
    private val UNKNOWN_ARTISTS = setOf(
        "", "unknown", "unknown artist", "<unknown>", "various artists", "various", "opened externally"
    )

    fun init(context: Context) {
        if (diskCacheDir == null) {
            runCatching {
                val dir = File(context.applicationContext.filesDir, "lyrics_cache")
                if (!dir.exists()) dir.mkdirs()
                diskCacheDir = dir
            }
        }
    }

    fun loadLocalSidecar(path: String): ParsedLyrics? {
        if (path.isBlank() ||
            path.startsWith("http", ignoreCase = true) ||
            path.startsWith("content:", ignoreCase = true)
        ) return null
        return runCatching {
            val cleanPath = path.removePrefix("file://")
            val f = File(cleanPath)
            val base = f.nameWithoutExtension
            val parent = f.parentFile ?: return@runCatching null
            val sidecar = File(parent, "$base.lrc").takeIf { it.isFile && it.length() in 1L..MAX_SIDE_CAR_BYTES }
                ?: File(parent, "$base.txt").takeIf { it.isFile && it.length() in 1L..MAX_SIDE_CAR_BYTES }
                ?: return@runCatching null
            val rawText = com.cmstudio.player.Utils.readFileTextBounded(sidecar, MAX_SIDE_CAR_BYTES.toInt())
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
    ): ParsedLyrics? = loadLyricsWithStatus(
        cacheKey = path,
        localPath = path,
        rawTitle = rawTitle,
        rawArtist = rawArtist,
        durationSec = durationSec,
        forceOnlineRefresh = forceOnlineRefresh
    ).lyrics

    suspend fun loadLyricsWithStatus(
        cacheKey: String,
        localPath: String = cacheKey,
        rawTitle: String,
        rawArtist: String?,
        durationSec: Int = 0,
        forceOnlineRefresh: Boolean = false
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val safeKey = cacheKey.ifBlank { "${rawTitle}_${rawArtist.orEmpty()}_$durationSec" }
        if (!forceOnlineRefresh) {
            synchronized(cacheLock) { cache.get(safeKey) }?.let {
                return@withContext LyricsFetchResult(it, LyricsFetchStatus.FOUND)
            }
            loadLocalSidecar(localPath)?.let { local ->
                synchronized(cacheLock) { cache.put(safeKey, local) }
                negativeCache.remove(safeKey)
                return@withContext LyricsFetchResult(local, LyricsFetchStatus.FOUND)
            }
            loadFromDiskCache(safeKey)?.let { cached ->
                synchronized(cacheLock) { cache.put(safeKey, cached) }
                negativeCache.remove(safeKey)
                return@withContext LyricsFetchResult(cached, LyricsFetchStatus.FOUND)
            }
            val missAt = negativeCache[safeKey]
            if (missAt != null && (System.currentTimeMillis() - missAt) < NEGATIVE_CACHE_TTL_MS) {
                return@withContext LyricsFetchResult(null, LyricsFetchStatus.NOT_FOUND)
            }
        }

        val onlineFetch = fetchOnlineLyrics(rawTitle, rawArtist, durationSec)
        val online = onlineFetch.lyrics
        if (online != null && online.isValid) {
            synchronized(cacheLock) { cache.put(safeKey, online) }
            negativeCache.remove(safeKey)
            onlineFetch.rawLrcText?.let { saveToDiskCache(safeKey, it, online.sourceType) }
            return@withContext LyricsFetchResult(online, LyricsFetchStatus.FOUND)
        }

        val localFallback = loadLocalSidecar(localPath) ?: loadFromDiskCache(safeKey)
        if (localFallback != null) {
            synchronized(cacheLock) { cache.put(safeKey, localFallback) }
            negativeCache.remove(safeKey)
            return@withContext LyricsFetchResult(localFallback, LyricsFetchStatus.FOUND)
        }

        // Only cache definitive NOT_FOUND misses; never poison cache on transient network errors
        if (onlineFetch.status == LyricsFetchStatus.NOT_FOUND) {
            negativeCache[safeKey] = System.currentTimeMillis()
        }
        LyricsFetchResult(null, onlineFetch.status, onlineFetch.errorMessage)
    }

    suspend fun searchCandidates(query: String): List<LyricsSearchCandidate> =
        searchCandidatesWithStatus(query).candidates

    suspend fun searchCandidatesWithStatus(query: String): LyricsSearchResult = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext LyricsSearchResult()
        val resp = searchLrcLib(query = query.trim())
        LyricsSearchResult(candidates = resp.candidates, networkError = resp.errorMessage)
    }

    fun cacheManualSelection(path: String, candidate: LyricsSearchCandidate): ParsedLyrics? {
        val raw = candidate.syncedLyrics?.takeIf { it.isNotBlank() } ?: candidate.plainLyrics ?: return null
        val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
        if (parsed.isValid) {
            val safeKey = path.ifBlank { "${candidate.trackName}_${candidate.artistName}_${candidate.id}" }
            synchronized(cacheLock) { cache.put(safeKey, parsed) }
            negativeCache.remove(safeKey)
            saveToDiskCache(safeKey, raw, LyricsSourceType.ONLINE)
        }
        return if (parsed.isValid) parsed else null
    }

    fun formatAsLrc(parsed: ParsedLyrics, title: String = "", artist: String = ""): String = buildString {
        if (title.isNotBlank()) appendLine("[ti:${title.trim()}]")
        if (artist.isNotBlank() && artist.lowercase(Locale.ROOT) !in UNKNOWN_ARTISTS) {
            appendLine("[ar:${artist.trim()}]")
        }
        if (parsed.isSynced) {
            parsed.synced.forEach { line ->
                val ms = line.timeMs.coerceAtLeast(0L)
                val mins = ms / 60_000L
                val secs = (ms % 60_000L) / 1000L
                val centis = (ms % 1000L) / 10L
                val text = if (!line.translation.isNullOrBlank()) "${line.text} / ${line.translation}" else line.text
                appendLine(String.format(Locale.US, "[%02d:%02d.%02d]%s", mins, secs, centis, text))
            }
        } else {
            parsed.plain.forEach { appendLine(it) }
        }
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(AUDIO_EXT_REGEX, "")
            .replace(BRACKETED_REGEX, " ")
            .replace(TELEGRAM_HANDLE_REGEX, " ")
            .replace(SITE_DOMAIN_REGEX, " ")
            .replace(GENERIC_DOMAIN_REGEX, " ")
            .replace('_', ' ')
            .replace(TRACK_NO_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    private fun superCleanTitle(raw: String): String {
        val s1 = cleanTitle(raw)
        val s2 = s1
            .replace(LEADING_VIDEO_PREFIX_REGEX, "")
            .replace(MEDIA_NOISE_REGEX, " ")
            .replace(PUBLISHER_NOISE_REGEX, " ")
            .replace(Regex("""\s*[-|•]+\s*$"""), "")
            .replace(Regex("""^\s*[-|•]+\s*"""), "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return s2.split(" feat.", " ft.", " featuring", ignoreCase = true)
            .first()
            .trim()
            .ifBlank { s1 }
    }

    /**
     * Parses common YouTube/downloader title formats like
     * `"GUZARISH (गुज़ारिश) - SATINDER SARTAAJ | BHUSHAN KUMAR"` into candidate `(title, artist)` pairs
     * even when the embedded ID3 artist tag is a channel name like `"TrendTune"`.
     */
    internal fun extractTitleArtistCandidates(rawTitle: String, rawArtist: String?): List<Pair<String, String>> {
        val out = linkedSetOf<Pair<String, String>>()
        val cleanedFull = cleanTitle(rawTitle)
        val id3Artist = cleanArtist(rawArtist)

        // Segment by '|' or '•' first to drop trailing label/movie credits like "| BHUSHAN KUMAR"
        val pipeSegments = cleanedFull.split(Regex("""\s*[|•]\s*"""))
            .map { superCleanTitle(it) }
            .filter { it.isNotBlank() && !it.equals("video", true) && !it.equals("audio", true) && !it.equals("song", true) }

        val primarySegment = pipeSegments.firstOrNull().orEmpty()
        val dashParts = primarySegment.split(Regex("""\s+-\s+|\s*-\s+"""), limit = 2)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (dashParts.size == 2) {
            val left = superCleanTitle(dashParts[0])
            val right = superCleanTitle(dashParts[1])
            if (left.isNotBlank() && right.isNotBlank() &&
                !left.equals("video", true) && !left.equals("audio", true) &&
                !left.equals("song", true) && !left.equals("music", true)
            ) {
                // Handle both "Song - Artist" (common Bollywood/Punjabi YT) and "Artist - Song"
                out.add(left to right)
                out.add(right to left)
                out.add("$left $right" to "")
                out.add(left to "")
            }
        }

        val (normTitle, normArtist) = normalizeForSearch(rawTitle, rawArtist)
        if (normTitle.isNotBlank()) out.add(normTitle to normArtist)
        if (primarySegment.isNotBlank()) {
            if (id3Artist.isNotBlank()) out.add(primarySegment to id3Artist)
            out.add(primarySegment to "")
        }
        val superFull = superCleanTitle(rawTitle)
        if (superFull.isNotBlank()) out.add(superFull to id3Artist)
        return out.filter { it.first.isNotBlank() }.toList()
    }

    private fun cleanArtist(raw: String?): String {
        val v = raw?.replace(TELEGRAM_HANDLE_REGEX, "")
            ?.replace(SITE_DOMAIN_REGEX, "")
            ?.replace(GENERIC_DOMAIN_REGEX, "")
            ?.replace('_', ' ')
            ?.trim()
            .orEmpty()
        if (v.lowercase(Locale.ROOT) in UNKNOWN_ARTISTS) return ""
        return v.split(" feat.", " ft.", " featuring", " & ", ",", ignoreCase = true)
            .first()
            .trim()
    }

    /**
     * Normalizes noisy filenames (including Telegram bot prefixes and MP3 download site tags)
     * into `(cleanTitle, cleanArtist)` for lyrics lookup.
     */
    fun normalizeForSearch(rawTitle: String, rawArtist: String?): Pair<String, String> {
        var title = cleanTitle(rawTitle)
        var artist = cleanArtist(rawArtist)
        if (artist.isBlank()) {
            val splitParts = when {
                title.contains(" - ") -> title.split(" - ", limit = 2)
                title.contains("|") -> title.split("|", limit = 2)
                title.contains("•") -> title.split("•", limit = 2)
                title.contains("-") -> title.split("-", limit = 2)
                else -> emptyList()
            }
            if (splitParts.size == 2) {
                val left = cleanArtist(splitParts[0])
                val right = superCleanTitle(splitParts[1])
                if (left.isNotBlank() && right.isNotBlank() &&
                    !left.equals("video", true) && !left.equals("audio", true) &&
                    !left.equals("song", true) && !left.equals("music", true)
                ) {
                    if (title.contains("|") || title.contains("•")) {
                        // Common format: "Song Name | Movie | Artist" -> keep left as title
                        title = superCleanTitle(splitParts[0])
                    } else {
                        artist = left
                        title = right
                    }
                }
            }
        }
        return superCleanTitle(title) to artist
    }

    fun cleanQueryForManualSearch(rawTitle: String, rawArtist: String?): String {
        val cleanedFull = cleanTitle(rawTitle)
        val firstPipe = cleanedFull.split(Regex("""\s*[|•]\s*"""))
            .map { superCleanTitle(it) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val dashParts = firstPipe.split(Regex("""\s+-\s+"""), limit = 2)
            .map { superCleanTitle(it) }
            .filter { it.isNotBlank() }
        if (dashParts.size == 2) {
            return "${dashParts[0]} ${dashParts[1]}".trim()
        }
        val (title, artist) = normalizeForSearch(rawTitle, rawArtist)
        return listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    private data class OnlineFetchOutcome(
        val lyrics: ParsedLyrics?,
        val rawLrcText: String?,
        val status: LyricsFetchStatus,
        val errorMessage: String? = null
    )

    private data class HttpSingleResult(
        val candidate: LyricsSearchCandidate?,
        val errorMessage: String?
    )

    private data class HttpSearchResult(
        val candidates: List<LyricsSearchCandidate>,
        val errorMessage: String?
    )

    private fun fetchOnlineLyrics(rawTitle: String, rawArtist: String?, durationSec: Int): OnlineFetchOutcome {
        val pairs = extractTitleArtistCandidates(rawTitle, rawArtist)
        if (pairs.isEmpty()) {
            return OnlineFetchOutcome(null, null, LyricsFetchStatus.NOT_FOUND)
        }

        // Skip pure numeric opaque filenames (e.g. `1474680727848973`) that cannot match any lyrics database
        val firstPair = pairs.first()
        if (firstPair.second.isBlank() && firstPair.first.all { it.isDigit() || it.isWhitespace() }) {
            return OnlineFetchOutcome(null, null, LyricsFetchStatus.NOT_FOUND)
        }

        var lastNetworkError: String? = null
        var hadSuccessResponse = false

        // 1) Exact lookups for structured (title, artist) pairs
        for ((t, a) in pairs.filter { it.second.isNotBlank() }.take(4)) {
            val exact = getExactLrcLib(t, a, durationSec)
            if (exact.errorMessage != null) lastNetworkError = exact.errorMessage else hadSuccessResponse = true
            exact.candidate?.let { resp ->
                val raw = resp.syncedLyrics?.takeIf { it.isNotBlank() } ?: resp.plainLyrics
                val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
                if (parsed.isValid) return OnlineFetchOutcome(parsed, raw, LyricsFetchStatus.FOUND)
            }
        }

        // 2) Flexible search queries (handles YouTube channel names in ID3 artist tags & "Song - Artist | Label")
        val attempts = linkedSetOf<Triple<String?, String?, String?>>()
        pairs.forEach { (t, a) ->
            if (a.isNotBlank()) {
                attempts.add(Triple(null, t, a))
                attempts.add(Triple("$t $a", null, null))
            } else {
                attempts.add(Triple(t, null, null))
                attempts.add(Triple(null, t, null))
            }
        }

        for ((q, t, a) in attempts.take(10)) {
            val resp = searchLrcLib(query = q, trackName = t, artistName = a)
            if (resp.errorMessage != null) {
                lastNetworkError = resp.errorMessage
                continue
            }
            hadSuccessResponse = true
            pickBestPair(resp.candidates, durationSec)?.let { (parsed, raw) ->
                return OnlineFetchOutcome(parsed, raw, LyricsFetchStatus.FOUND)
            }
        }

        return if (!hadSuccessResponse && lastNetworkError != null) {
            OnlineFetchOutcome(null, null, LyricsFetchStatus.NETWORK_ERROR, lastNetworkError)
        } else {
            OnlineFetchOutcome(null, null, LyricsFetchStatus.NOT_FOUND)
        }
    }

    internal fun pickBestCandidate(candidates: List<LyricsSearchCandidate>, durationSec: Int = 0): LyricsSearchCandidate? {
        val valid = candidates.filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
        if (valid.isEmpty()) return null
        return valid.maxByOrNull { c ->
            var score = 0
            if (!c.syncedLyrics.isNullOrBlank()) score += 20
            if (durationSec > 0 && c.durationSec > 0.0) {
                val diff = abs(c.durationSec - durationSec.toDouble())
                score += when {
                    diff <= 2.0 -> 30
                    diff <= 6.0 -> 20
                    diff <= 15.0 -> 10
                    diff <= 30.0 -> 0
                    else -> -25
                }
            }
            score
        }
    }

    private fun pickBestPair(candidates: List<LyricsSearchCandidate>, durationSec: Int): Pair<ParsedLyrics, String>? {
        val chosen = pickBestCandidate(candidates, durationSec) ?: return null
        val raw = chosen.syncedLyrics?.takeIf { it.isNotBlank() } ?: chosen.plainLyrics ?: return null
        val parsed = LrcParser.parse(raw, LyricsSourceType.ONLINE)
        return if (parsed.isValid) parsed to raw else null
    }

    private fun getExactLrcLib(track: String, artist: String, durationSec: Int): HttpSingleResult {
        val builder = "https://lrclib.net/api/get".toHttpUrlOrNull()?.newBuilder()
            ?: return HttpSingleResult(null, "Invalid lyrics URL")
        builder.addQueryParameter("track_name", track)
        builder.addQueryParameter("artist_name", artist)
        if (durationSec > 0) builder.addQueryParameter("duration", durationSec.toString())
        return try {
            val req = Request.Builder()
                .url(builder.build())
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return HttpSingleResult(null, null)
                if (!resp.isSuccessful) {
                    val err = if (resp.code >= 500 || resp.code == 429) "LRCLIB HTTP ${resp.code}" else null
                    return HttpSingleResult(null, err)
                }
                val bodyStr = readBoundedBody(resp.body) ?: return HttpSingleResult(null, null)
                HttpSingleResult(parseCandidate(JSONObject(bodyStr)), null)
            }
        } catch (e: IOException) {
            HttpSingleResult(null, e.localizedMessage ?: "Network unavailable")
        } catch (t: Throwable) {
            HttpSingleResult(null, t.localizedMessage ?: "Lyrics lookup failed")
        }
    }

    private fun searchLrcLib(
        query: String? = null,
        trackName: String? = null,
        artistName: String? = null
    ): HttpSearchResult {
        val builder = "https://lrclib.net/api/search".toHttpUrlOrNull()?.newBuilder()
            ?: return HttpSearchResult(emptyList(), "Invalid lyrics URL")
        query?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("q", it) }
        trackName?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("track_name", it) }
        artistName?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("artist_name", it) }
        return try {
            val req = Request.Builder()
                .url(builder.build())
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return HttpSearchResult(emptyList(), null)
                if (!resp.isSuccessful) {
                    val err = if (resp.code >= 500 || resp.code == 429) "LRCLIB HTTP ${resp.code}" else null
                    return HttpSearchResult(emptyList(), err)
                }
                val bodyStr = readBoundedBody(resp.body) ?: return HttpSearchResult(emptyList(), null)
                val arr = JSONArray(bodyStr)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        runCatching { add(parseCandidate(arr.getJSONObject(i))) }
                    }
                }
                HttpSearchResult(list, null)
            }
        } catch (e: IOException) {
            HttpSearchResult(emptyList(), e.localizedMessage ?: "Network unavailable")
        } catch (t: Throwable) {
            HttpSearchResult(emptyList(), t.localizedMessage ?: "Lyrics search failed")
        }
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

    private fun cacheFileFor(key: String): File? {
        val dir = diskCacheDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$hex.json")
    }

    private fun loadFromDiskCache(key: String): ParsedLyrics? = runCatching {
        val file = cacheFileFor(key)?.takeIf { it.isFile && it.length() in 1L..MAX_SIDE_CAR_BYTES }
            ?: return@runCatching null
        val obj = JSONObject(file.readText(Charsets.UTF_8))
        val raw = obj.optString("raw", "").takeIf { it.isNotBlank() } ?: return@runCatching null
        val src = runCatching {
            LyricsSourceType.valueOf(obj.optString("source", LyricsSourceType.ONLINE.name))
        }.getOrDefault(LyricsSourceType.ONLINE)
        LrcParser.parse(raw, src).takeIf { it.isValid }
    }.getOrNull()

    private fun saveToDiskCache(key: String, rawText: String, sourceType: LyricsSourceType) {
        if (rawText.isBlank() || rawText.length > MAX_RESPONSE_BYTES) return
        val dir = diskCacheDir ?: return
        runCatching {
            val target = cacheFileFor(key) ?: return@runCatching
            val tmp = File(dir, "${target.name}.tmp")
            val payload = JSONObject().apply {
                put("source", sourceType.name)
                put("raw", rawText)
            }.toString()
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(payload, Charsets.UTF_8)
                tmp.delete()
            }
            val files = dir.listFiles { f -> f.isFile && f.extension == "json" } ?: return@runCatching
            if (files.size > MAX_DISK_CACHE_FILES) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - MAX_DISK_CACHE_FILES)
                    .forEach { runCatching { it.delete() } }
            }
        }
    }
}
