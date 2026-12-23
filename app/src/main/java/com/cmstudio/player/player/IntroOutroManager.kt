package com.cmstudio.player.player

import android.content.SharedPreferences
import com.cmstudio.player.BuildConfig
import com.cmstudio.player.ui.player.VideoChapterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class IntroSegmentKind(val label: String, val buttonLabel: String) {
    INTRO("Intro", "Skip Intro"),
    OUTRO("Outro", "Skip Outro"),
    RECAP("Recap", "Skip Recap"),
    PREVIEW("Preview", "Skip Preview"),
    SPONSOR("Sponsor", "Skip Sponsor"),
    SELF_PROMO("Self-Promo", "Skip Promo"),
    INTERACTION("Interaction", "Skip Reminder")
}

data class IntroOutroSegment(
    val kind: IntroSegmentKind,
    val startMs: Long,
    val endMs: Long,
    val title: String,
    val source: String
) {
    fun contains(positionMs: Long): Boolean =
        startMs >= 0L && endMs > startMs && positionMs in startMs until endMs
}

data class ParsedMediaEpisodeInfo(
    val cleanTitle: String,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val imdbId: String? = null
)

data class IntroLookupResult(
    val segments: List<IntroOutroSegment>,
    val statusMessage: String,
    val fromOnlineProvider: Boolean
)

/**
 * Intro/Outro detection combining embedded Matroska/MPV chapter matching (100% offline-reliable)
 * with legitimate public community timestamp providers (`IntroDB`, `TheIntroDB`, `AniSkip`).
 *
 * Strictly avoids false positives: only marks chapters matching explicit keywords or verified
 * external show/episode matches.
 */
object IntroOutroManager {

    val DEFAULT_INTRO_KEYWORDS = listOf("intro", "opening", "op", "title sequence", "prologue", "recap")
    val DEFAULT_OUTRO_KEYWORDS = listOf("outro", "ending", "ed", "credits", "end credits", "preview", "next episode")
    val DEFAULT_SB_CATEGORIES = setOf("sponsor", "selfpromo", "interaction")
    const val SPONSORBLOCK_API_BASE = "https://sponsor.ajay.app/api"
    const val DEFAULT_SPONSORBLOCK_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_SB_CACHE_ENTRIES = 64
    private const val KEY_SPONSORBLOCK_CACHE_JSON = "intro_sponsorblock_cache_v1"

    data class SponsorBlockCacheEntry(
        val videoId: String,
        val categoriesKey: String,
        val cachedAtMs: Long,
        val segments: List<IntroOutroSegment>
    )

    private val sbCacheLock = Any()
    private val sbCacheMap = object : LinkedHashMap<String, SponsorBlockCacheEntry>(MAX_SB_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SponsorBlockCacheEntry>?): Boolean =
            size > MAX_SB_CACHE_ENTRIES
    }

    @Volatile
    private var sbCachePrefs: SharedPreferences? = null

    fun sanitizeSponsorBlockBaseUrl(rawUrl: String?): String {
        val clean = rawUrl?.replace(Regex("[\\r\\n]+"), "")?.trim()?.trimEnd('/').orEmpty()
        if (clean.isEmpty()) return SPONSORBLOCK_API_BASE
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return SPONSORBLOCK_API_BASE
        val parsed = runCatching { "$clean/skipSegments".toHttpUrlOrNull() }.getOrNull()
        return if (parsed != null) clean else SPONSORBLOCK_API_BASE
    }

    internal fun bindCachePrefs(prefs: SharedPreferences?) {
        sbCachePrefs = prefs
        if (prefs == null) return
        val raw = prefs.getString(KEY_SPONSORBLOCK_CACHE_JSON, null).orEmpty()
        if (raw.isBlank()) return
        val restored = deserializeSponsorBlockCache(raw)
        synchronized(sbCacheLock) {
            sbCacheMap.clear()
            restored.forEach { entry ->
                sbCacheMap["${entry.videoId}|${entry.categoriesKey}"] = entry
            }
        }
    }

    fun clearSponsorBlockCache(prefs: SharedPreferences? = sbCachePrefs) {
        synchronized(sbCacheLock) {
            sbCacheMap.clear()
        }
        prefs?.edit()?.remove(KEY_SPONSORBLOCK_CACHE_JSON)?.apply()
    }

    fun cachedSponsorBlockEntryCount(): Int = synchronized(sbCacheLock) { sbCacheMap.size }

    internal fun sponsorBlockCacheKey(videoId: String, categories: Set<String>): Pair<String, String> {
        val catsKey = categories.map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .joinToString(",")
            .ifEmpty { DEFAULT_SB_CATEGORIES.sorted().joinToString(",") }
        return "${videoId.trim()}|$catsKey" to catsKey
    }

    internal fun getCachedSponsorBlockSegments(
        videoId: String,
        categories: Set<String> = DEFAULT_SB_CATEGORIES,
        ttlMs: Long = DEFAULT_SPONSORBLOCK_CACHE_TTL_MS,
        nowMs: Long = System.currentTimeMillis(),
        allowExpiredStale: Boolean = false
    ): List<IntroOutroSegment>? {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return null
        val (fullKey, _) = sponsorBlockCacheKey(cleanId, categories)
        return synchronized(sbCacheLock) {
            val entry = sbCacheMap[fullKey] ?: return@synchronized null
            val age = nowMs - entry.cachedAtMs
            val fresh = age >= 0L && age <= ttlMs.coerceAtLeast(0L)
            if (fresh || allowExpiredStale) entry.segments else null
        }
    }

    internal fun putCachedSponsorBlockSegments(
        videoId: String,
        categories: Set<String>,
        segments: List<IntroOutroSegment>,
        nowMs: Long = System.currentTimeMillis(),
        prefs: SharedPreferences? = sbCachePrefs
    ) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val (fullKey, catsKey) = sponsorBlockCacheKey(cleanId, categories)
        val snapshot = synchronized(sbCacheLock) {
            sbCacheMap[fullKey] = SponsorBlockCacheEntry(
                videoId = cleanId,
                categoriesKey = catsKey,
                cachedAtMs = nowMs,
                segments = segments
            )
            sbCacheMap.values.toList()
        }
        prefs?.edit()?.putString(KEY_SPONSORBLOCK_CACHE_JSON, serializeSponsorBlockCache(snapshot))?.apply()
    }

    internal fun serializeSponsorBlockCache(entries: List<SponsorBlockCacheEntry>): String {
        val root = JSONArray()
        entries.takeLast(MAX_SB_CACHE_ENTRIES).forEach { entry ->
            val segsArr = JSONArray()
            entry.segments.forEach { s ->
                segsArr.put(JSONObject().apply {
                    put("kind", s.kind.name)
                    put("startMs", s.startMs)
                    put("endMs", s.endMs)
                    put("title", s.title)
                    put("source", s.source)
                })
            }
            root.put(JSONObject().apply {
                put("videoId", entry.videoId)
                put("categoriesKey", entry.categoriesKey)
                put("cachedAtMs", entry.cachedAtMs)
                put("segments", segsArr)
            })
        }
        return root.toString()
    }

    internal fun deserializeSponsorBlockCache(rawJson: String): List<SponsorBlockCacheEntry> {
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val videoId = obj.optString("videoId").trim()
                    val catsKey = obj.optString("categoriesKey").trim()
                    if (videoId.isEmpty() || catsKey.isEmpty()) continue
                    val cachedAtMs = obj.optLong("cachedAtMs", 0L)
                    val segsArr = obj.optJSONArray("segments") ?: JSONArray()
                    val segs = buildList {
                        for (j in 0 until segsArr.length()) {
                            val sObj = segsArr.optJSONObject(j) ?: continue
                            val kind = runCatching { IntroSegmentKind.valueOf(sObj.optString("kind")) }
                                .getOrDefault(IntroSegmentKind.SPONSOR)
                            val startMs = sObj.optLong("startMs", -1L)
                            val endMs = sObj.optLong("endMs", -1L)
                            if (startMs >= 0L && endMs > startMs) {
                                add(
                                    IntroOutroSegment(
                                        kind = kind,
                                        startMs = startMs,
                                        endMs = endMs,
                                        title = sObj.optString("title", kind.label),
                                        source = sObj.optString("source", "SponsorBlock")
                                    )
                                )
                            }
                        }
                    }
                    add(SponsorBlockCacheEntry(videoId, catsKey, cachedAtMs, segs))
                }
            }
        }.getOrDefault(emptyList())
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    private val imdbRegex = Regex("""\b(tt\d{7,9})\b""", RegexOption.IGNORE_CASE)
    private val sxeRegex = Regex("""(?i)\bS(\d{1,2})[\s._-]*E(\d{1,3})\b""")
    private val epOnlyRegex = Regex("""(?i)(?:\bEpisode\b|\bEp\.?\b|\s-\s)(\d{1,3})\b""")
    private val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val ytWatchRegex = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)
    private val ytBracketRegex = Regex("""\[([A-Za-z0-9_-]{11})\]""")

    fun extractYouTubeVideoId(urlOrTitle: String?): String? {
        val raw = urlOrTitle?.trim().orEmpty()
        if (raw.isEmpty()) return null
        ytWatchRegex.find(raw)?.groupValues?.getOrNull(1)?.let { return it }
        ytBracketRegex.find(raw)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun parseEpisodeInfo(rawTitleOrName: String): ParsedMediaEpisodeInfo {
        val base = rawTitleOrName
            .substringBeforeLast('.')
            .replace('.', ' ')
            .replace('_', ' ')
            .trim()
        val imdb = imdbRegex.find(base)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
        val year = yearRegex.find(base)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val sxeMatch = sxeRegex.find(base)
        val season = sxeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val episode = sxeMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: epOnlyRegex.find(base)?.groupValues?.getOrNull(1)?.toIntOrNull()

        var clean = base
        if (sxeMatch != null) clean = clean.substring(0, sxeMatch.range.first)
        if (imdb != null) clean = clean.replace(imdbRegex, "")
        clean = clean
            .replace(Regex("""\[[^\]]*\]"""), " ")
            .replace(Regex("""\([^\)]*\)"""), " ")
            .replace(Regex("""(?i)\bTG\s*:\s*"""), " ")
            .replace(Regex("""@[A-Za-z0-9_.-]+"""), " ")
            .replace(Regex("""(?i)\b(1080p|2160p|720p|480p|4k|8k|10bit|8bit|x264|x265|h264|h265|hevc|avc|av1|hdr|hdr10|dv|dolby|bluray|bdrip|brrip|web-dl|webdl|webrip|hdrip|dvdrip|camrip|aac|ac3|eac3|ddp?5\.?1|dts|atmos)\b.*"""), "")
            .replace(yearRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', '|')

        return ParsedMediaEpisodeInfo(
            cleanTitle = clean.ifBlank { base },
            season = season,
            episode = episode,
            year = year,
            imdbId = imdb
        )
    }

    fun parseKeywordCsv(raw: String, defaults: List<String>): List<String> {
        val custom = raw.split(',', ';', '\n')
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.length >= 2 }
        return (defaults + custom).distinct()
    }

    /**
     * Detects intro/outro intervals from embedded chapters using word/phrase boundary checks
     * so normal chapter names (e.g., "Top of the Hill") are never falsely matched by "op".
     */
    fun detectFromChapters(
        chapters: List<VideoChapterItem>,
        totalDurationMs: Long,
        customIntroCsv: String = "",
        customOutroCsv: String = ""
    ): List<IntroOutroSegment> {
        if (chapters.isEmpty()) return emptyList()
        val introKeywords = parseKeywordCsv(customIntroCsv, DEFAULT_INTRO_KEYWORDS)
        val outroKeywords = parseKeywordCsv(customOutroCsv, DEFAULT_OUTRO_KEYWORDS)
        val out = mutableListOf<IntroOutroSegment>()

        chapters.forEachIndexed { idx, ch ->
            val start = ch.startMs.coerceAtLeast(0L)
            val nextStart = chapters.getOrNull(idx + 1)?.startMs?.takeIf { it > start }
            val end = when {
                ch.endMs > start -> ch.endMs
                nextStart != null -> nextStart
                totalDurationMs > start -> totalDurationMs
                else -> 0L
            }
            if (end <= start) return@forEachIndexed
            val dur = end - start
            // Avoid matching giant 20-minute main feature chapters
            if (dur > 6L * 60L * 1000L) return@forEachIndexed

            val titleLower = ch.title.trim().lowercase(Locale.ROOT)
            val isIntro = matchesAnyKeyword(titleLower, introKeywords)
            val isOutro = !isIntro && matchesAnyKeyword(titleLower, outroKeywords)

            if (isIntro) {
                val kind = if (titleLower.contains("recap")) IntroSegmentKind.RECAP else IntroSegmentKind.INTRO
                out += IntroOutroSegment(kind, start, end, ch.title, "Chapters")
            } else if (isOutro) {
                val kind = if (titleLower.contains("preview")) IntroSegmentKind.PREVIEW else IntroSegmentKind.OUTRO
                out += IntroOutroSegment(kind, start, end, ch.title, "Chapters")
            }
        }
        return out
    }

    private fun matchesAnyKeyword(titleLower: String, keywords: List<String>): Boolean {
        if (titleLower.isBlank()) return false
        return keywords.any { kw ->
            val escaped = Regex.escape(kw)
            Regex("""(?:^|[^a-z0-9])$escaped(?:$|[^a-z0-9])""").containsMatchIn(titleLower)
        }
    }

    suspend fun lookupMarkers(
        titleOrFilename: String,
        chapters: List<VideoChapterItem>,
        totalDurationMs: Long,
        providerMode: String, // CHAPTERS, INTRODB, THEINTRODB, ANISKIP, SPONSORBLOCK, HYBRID
        detectFromChaptersEnabled: Boolean,
        customIntroCsv: String,
        customOutroCsv: String,
        mediaUriString: String = "",
        sponsorBlockEnabled: Boolean = false,
        sponsorBlockCategories: Set<String> = DEFAULT_SB_CATEGORIES,
        sponsorBlockBaseUrl: String = SPONSORBLOCK_API_BASE
    ): IntroLookupResult = withContext(Dispatchers.IO) {
        val chapterMarkers = if (detectFromChaptersEnabled) {
            detectFromChapters(chapters, totalDurationMs, customIntroCsv, customOutroCsv)
        } else {
            emptyList()
        }

        val ytId = if (sponsorBlockEnabled || providerMode.equals("SPONSORBLOCK", ignoreCase = true)) {
            extractYouTubeVideoId(mediaUriString) ?: extractYouTubeVideoId(titleOrFilename)
        } else null

        val normProvider = providerMode.trim().uppercase(Locale.ROOT)
        if ((normProvider == "CHAPTERS" && ytId == null) ||
            (chapterMarkers.isNotEmpty() && normProvider == "HYBRID" && ytId == null)
        ) {
            val msg = if (chapterMarkers.isNotEmpty()) {
                "Detected ${chapterMarkers.size} chapter marker(s)"
            } else {
                "No chapter intro/outro markers"
            }
            return@withContext IntroLookupResult(chapterMarkers, msg, fromOnlineProvider = false)
        }

        val sbSegments = if (ytId != null && (sponsorBlockEnabled || normProvider == "SPONSORBLOCK")) {
            runCatching {
                fetchSponsorBlockSegments(
                    videoId = ytId,
                    categories = sponsorBlockCategories.ifEmpty { DEFAULT_SB_CATEGORIES },
                    baseUrl = sponsorBlockBaseUrl
                )
            }.getOrDefault(emptyList())
        } else emptyList()

        if (normProvider == "SPONSORBLOCK" || normProvider == "CHAPTERS") {
            val mergedSb = (sbSegments + chapterMarkers).distinctBy { "${it.kind}_${it.startMs / 1000L}" }
            val msg = when {
                sbSegments.isNotEmpty() -> "SponsorBlock: ${sbSegments.size} segment(s)"
                chapterMarkers.isNotEmpty() -> "Detected ${chapterMarkers.size} chapter marker(s)"
                else -> "No segments found"
            }
            return@withContext IntroLookupResult(mergedSb, msg, fromOnlineProvider = sbSegments.isNotEmpty())
        }

        val parsed = parseEpisodeInfo(titleOrFilename)
        if (parsed.cleanTitle.length < 2 && sbSegments.isEmpty()) {
            return@withContext IntroLookupResult(chapterMarkers, "Offline chapters only (title unresolved)", false)
        }

        val onlineSegments = mutableListOf<IntroOutroSegment>()
        onlineSegments += sbSegments
        var providerNote = if (sbSegments.isNotEmpty()) "SponsorBlock: ${sbSegments.size}" else ""

        try {
            if (normProvider == "INTRODB" || normProvider == "THEINTRODB" || normProvider == "HYBRID") {
                val tidbSegments = queryTheIntroDb(parsed)
                if (tidbSegments.isNotEmpty()) {
                    onlineSegments += tidbSegments
                    providerNote = listOfNotNull(providerNote.ifBlank { null }, "TheIntroDB: ${tidbSegments.size} marker(s)").joinToString(" · ")
                } else if (!parsed.imdbId.isNullOrBlank()) {
                    val idb = queryIntroDbApp(parsed.imdbId, parsed.season, parsed.episode)
                    if (idb.isNotEmpty()) {
                        onlineSegments += idb
                        providerNote = listOfNotNull(providerNote.ifBlank { null }, "IntroDB: ${idb.size} marker(s)").joinToString(" · ")
                    }
                }
            }

            if (onlineSegments.none { it.source != "SponsorBlock" } &&
                (normProvider == "ANISKIP" || normProvider == "ISKIP" || normProvider == "HYBRID") &&
                parsed.episode != null
            ) {
                val ani = queryAniSkip(parsed.cleanTitle, parsed.episode)
                if (ani.isNotEmpty()) {
                    onlineSegments += ani
                    providerNote = listOfNotNull(providerNote.ifBlank { null }, "AniSkip: ${ani.size} marker(s)").joinToString(" · ")
                }
            }
        } catch (e: Exception) {
            val fallbackMerged = (sbSegments + chapterMarkers).distinctBy { "${it.kind}_${it.startMs / 1000L}" }
            return@withContext IntroLookupResult(
                segments = fallbackMerged,
                statusMessage = if (sbSegments.isNotEmpty()) {
                    "SponsorBlock: ${sbSegments.size} segment(s)"
                } else {
                    "Marker lookup unavailable (${e.javaClass.simpleName}); using chapters"
                },
                fromOnlineProvider = sbSegments.isNotEmpty()
            )
        }

        val merged = (onlineSegments + chapterMarkers).distinctBy { "${it.kind}_${it.startMs / 1000L}" }
        val status = when {
            onlineSegments.isNotEmpty() -> providerNote
            chapterMarkers.isNotEmpty() -> "Chapters: ${chapterMarkers.size} marker(s)"
            else -> "No intro/outro markers found"
        }
        IntroLookupResult(merged, status, fromOnlineProvider = onlineSegments.isNotEmpty())
    }

    suspend fun fetchSponsorBlockSegments(
        videoId: String,
        categories: Set<String> = DEFAULT_SB_CATEGORIES,
        baseUrl: String = SPONSORBLOCK_API_BASE,
        useCache: Boolean = true,
        ttlMs: Long = DEFAULT_SPONSORBLOCK_CACHE_TTL_MS,
        nowMs: Long = System.currentTimeMillis(),
        forceRefresh: Boolean = false
    ): List<IntroOutroSegment> = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return@withContext emptyList()
        val cats = categories.ifEmpty { DEFAULT_SB_CATEGORIES }
        if (useCache && !forceRefresh) {
            getCachedSponsorBlockSegments(cleanId, cats, ttlMs = ttlMs, nowMs = nowMs)?.let { cached ->
                return@withContext cached
            }
        }
        val categoriesJson = JSONArray(cats.toList()).toString()
        val trimmedBase = sanitizeSponsorBlockBaseUrl(baseUrl)
        val parsedBase = runCatching { "$trimmedBase/skipSegments".toHttpUrlOrNull() }.getOrNull()
            ?: return@withContext emptyList()
        val url = parsedBase.newBuilder()
            .addQueryParameter("videoID", cleanId)
            .addQueryParameter("categories", categoriesJson)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MPVXPlayer/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        return@withContext try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    if (useCache) putCachedSponsorBlockSegments(cleanId, cats, emptyList(), nowMs = nowMs)
                    return@withContext emptyList()
                }
                if (!resp.isSuccessful) {
                    return@withContext if (useCache) {
                        getCachedSponsorBlockSegments(cleanId, cats, ttlMs = ttlMs, nowMs = nowMs, allowExpiredStale = true)
                            ?: emptyList()
                    } else emptyList()
                }
                val body = readBoundedBody(resp.body)
                val parsed = if (body.isBlank()) emptyList() else parseSponsorBlockJson(body)
                if (useCache) {
                    putCachedSponsorBlockSegments(cleanId, cats, parsed, nowMs = nowMs)
                }
                parsed
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            if (useCache) {
                getCachedSponsorBlockSegments(cleanId, cats, ttlMs = ttlMs, nowMs = nowMs, allowExpiredStale = true)
                    ?: emptyList()
            } else emptyList()
        }
    }

    internal fun parseSponsorBlockJson(rawJson: String): List<IntroOutroSegment> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        val out = mutableListOf<IntroOutroSegment>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val segArr = obj.optJSONArray("segment") ?: continue
            if (segArr.length() < 2) continue
            val startSec = segArr.optDouble(0, -1.0)
            val endSec = segArr.optDouble(1, -1.0)
            if (!startSec.isFinite() || !endSec.isFinite() || startSec < 0.0 || endSec <= startSec) continue
            val category = obj.optString("category", "sponsor").trim().lowercase(Locale.ROOT)
            val kind = when (category) {
                "selfpromo" -> IntroSegmentKind.SELF_PROMO
                "interaction" -> IntroSegmentKind.INTERACTION
                "intro" -> IntroSegmentKind.INTRO
                "outro" -> IntroSegmentKind.OUTRO
                "preview" -> IntroSegmentKind.PREVIEW
                else -> IntroSegmentKind.SPONSOR
            }
            out += IntroOutroSegment(
                kind = kind,
                startMs = (startSec * 1000.0).toLong(),
                endMs = (endSec * 1000.0).toLong(),
                title = "${kind.label} (${category})",
                source = "SponsorBlock"
            )
        }
        return out
    }

    private const val MAX_JSON_BYTES = 2 * 1024 * 1024

    private fun readBoundedBody(body: okhttp3.ResponseBody, maxBytes: Int = MAX_JSON_BYTES): String {
        if (body.contentLength() > maxBytes) return ""
        return body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return@use ""
                out.write(buf, 0, n)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun queryIntroDbApp(imdbId: String, season: Int?, episode: Int?): List<IntroOutroSegment> {
        val url = "https://api.introdb.app/segments".toHttpUrl().newBuilder()
            .addQueryParameter("imdb_id", imdbId)
            .apply {
                if (season != null) addQueryParameter("season", season.toString())
                if (episode != null) addQueryParameter("episode", episode.toString())
            }
            .build()
        val userAgent = "MPVXPlayer/${BuildConfig.VERSION_NAME}"
        val req = Request.Builder().url(url).header("User-Agent", userAgent).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = readBoundedBody(resp.body)
            if (body.isBlank()) return emptyList()
            return parseIntroJsonSegments(body, "IntroDB")
        }
    }

    private fun queryTheIntroDb(info: ParsedMediaEpisodeInfo): List<IntroOutroSegment> {
        val imdbId = info.imdbId ?: lookupTmdbOrImdbViaWyzie(info.cleanTitle) ?: return emptyList()
        val urlBuilder = "https://api.theintrodb.org/v2/media".toHttpUrl().newBuilder()
        if (imdbId.startsWith("tt", ignoreCase = true)) {
            urlBuilder.addQueryParameter("imdb_id", imdbId)
        } else {
            urlBuilder.addQueryParameter("tmdb_id", imdbId)
        }
        if (info.season != null) urlBuilder.addQueryParameter("season", info.season.toString())
        if (info.episode != null) urlBuilder.addQueryParameter("episode", info.episode.toString())
        val userAgent = "MPVXPlayer/${BuildConfig.VERSION_NAME}"
        val req = Request.Builder().url(urlBuilder.build()).header("User-Agent", userAgent).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = readBoundedBody(resp.body)
            if (body.isBlank()) return emptyList()
            return parseIntroJsonSegments(body, "TheIntroDB")
        }
    }

    private fun lookupTmdbOrImdbViaWyzie(title: String): String? {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val req = Request.Builder()
            .url("https://sub.wyzie.io/api/tmdb/search?q=$encoded")
            .header("User-Agent", "MPVXPlayer/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = readBoundedBody(resp.body)
                if (raw.isBlank()) return@use null
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("results") ?: return@use null
                if (arr.length() == 0) return@use null
                val first = arr.getJSONObject(0)
                val matchedTitle = first.optString("title").ifBlank { first.optString("name") }.trim().lowercase(Locale.ROOT)
                val qNorm = title.trim().lowercase(Locale.ROOT)
                if (matchedTitle.isEmpty() || qNorm.isEmpty()) return@use null
                if (!matchedTitle.contains(qNorm) && !qNorm.contains(matchedTitle)) return@use null
                first.optInt("id", -1).takeIf { it > 0 }?.toString()
            }
        }.getOrNull()
    }

    private fun queryAniSkip(title: String, episode: Int): List<IntroOutroSegment> {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val userAgent = "MPVXPlayer/${BuildConfig.VERSION_NAME}"
        val jikanReq = Request.Builder()
            .url("https://api.jikan.moe/v4/anime?q=$encoded&limit=3")
            .header("User-Agent", userAgent)
            .get()
            .build()
        val malId = client.newCall(jikanReq).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val raw = readBoundedBody(resp.body)
            if (raw.isBlank()) return emptyList()
            val data = JSONObject(raw).optJSONArray("data") ?: return emptyList()
            if (data.length() == 0) return emptyList()
            data.getJSONObject(0).optInt("mal_id", -1).takeIf { it > 0 } ?: return emptyList()
        }

        val skipReq = Request.Builder()
            .url("https://api.aniskip.com/v2/skip-times/$malId/$episode?types[]=op&types[]=ed&types[]=recap&episodeLength=0")
            .header("User-Agent", userAgent)
            .get()
            .build()
        return client.newCall(skipReq).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val raw = readBoundedBody(resp.body)
            if (raw.isBlank()) return emptyList()
            val root = JSONObject(raw)
            if (!root.optBoolean("found", false)) return emptyList()
            val results = root.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<IntroOutroSegment>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val interval = item.optJSONObject("interval") ?: continue
                val startSec = interval.optDouble("startTime", -1.0)
                val endSec = interval.optDouble("endTime", -1.0)
                if (!startSec.isFinite() || !endSec.isFinite() || startSec < 0.0 || endSec <= startSec) continue
                val startMs = (startSec * 1000.0).toLong()
                val endMs = (endSec * 1000.0).toLong()
                val skipType = item.optString("skipType").lowercase(Locale.ROOT)
                val kind = when {
                    skipType.contains("ed") -> IntroSegmentKind.OUTRO
                    skipType.contains("recap") -> IntroSegmentKind.RECAP
                    else -> IntroSegmentKind.INTRO
                }
                out += IntroOutroSegment(kind, startMs, endMs, kind.label, "AniSkip")
            }
            out
        }
    }

    internal fun parseIntroJsonSegments(rawJson: String, sourceLabel: String): List<IntroOutroSegment> {
        val out = mutableListOf<IntroOutroSegment>()
        val trimmed = rawJson.trim()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("segments")
                    ?: obj.optJSONArray("results")
                    ?: run {
                        // TheIntroDB v2 returns keys like intro/outro/recap directly or array
                        val direct = JSONArray()
                        listOf("intro" to "intro", "outro" to "outro", "recap" to "recap").forEach { (k, type) ->
                            obj.optJSONObject(k)?.let { segObj ->
                                segObj.put("segment_type", type)
                                direct.put(segObj)
                            }
                        }
                        direct
                    }
            }
            else -> return emptyList()
        }
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val startSec = obj.optDouble("start_sec", obj.optDouble("start", -1.0))
            val endSec = obj.optDouble("end_sec", obj.optDouble("end", -1.0))
            if (!startSec.isFinite() || !endSec.isFinite() || startSec < 0.0 || endSec <= startSec) continue
            val typeStr = obj.optString("segment_type", obj.optString("type", "intro")).lowercase(Locale.ROOT)
            val kind = when {
                "outro" in typeStr || "end" in typeStr || "credit" in typeStr -> IntroSegmentKind.OUTRO
                "recap" in typeStr -> IntroSegmentKind.RECAP
                "preview" in typeStr -> IntroSegmentKind.PREVIEW
                else -> IntroSegmentKind.INTRO
            }
            out += IntroOutroSegment(
                kind = kind,
                startMs = (startSec * 1000.0).toLong(),
                endMs = (endSec * 1000.0).toLong(),
                title = kind.label,
                source = sourceLabel
            )
        }
        return out
    }
}
