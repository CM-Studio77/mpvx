package com.cmstudio.player.subtitle

import android.content.Context
import android.net.Uri
import com.cmstudio.player.player.IntroOutroManager
import com.sigpwned.chardet4j.io.DecodedInputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class OnlineMediaMatch(
    val id: String,
    val title: String,
    val year: String,
    val mediaType: String, // "movie" or "series"
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null
)

data class OnlineSubtitleResult(
    val id: String,
    val title: String,
    val languageCode: String,
    val languageName: String,
    val format: String,
    val downloadUrl: String,
    val source: String,
    val isHearingImpaired: Boolean = false,
    val downloadCount: Int = 0
)

data class OnlineSubtitleSearchOutcome(
    val results: List<OnlineSubtitleResult>,
    val statusMessage: String,
    val providerUsed: String,
    val error: String? = null,
    val mediaMatches: List<OnlineMediaMatch> = emptyList(),
    val selectedMedia: OnlineMediaMatch? = null
)

/**
 * Online Subtitle Search, Poster Catalog Identification, ZIP/GZIP Unpacker & Live Cue Translator.
 *
 * Keyless open providers:
 * - Cinemeta (`v3-cinemeta.strem.io`) & Wyzie Catalog (`sub.wyzie.io/api/tmdb/search`) for Movie/Series posters & IDs
 * - OpenSubtitles v3 (`opensubtitles-v3.strem.io`) for direct keyless subtitle downloads
 * - Optional Wyzie (`sub.wyzie.io/search`) & SubDL (`api.subdl.com`) when user configures API keys.
 */
object OnlineSubtitleClient {

    private const val WYZIE_BASE = "https://sub.wyzie.io"
    private const val CINEMETA_BASE = "https://v3-cinemeta.strem.io"
    private const val OPENSUBS_V3_BASE = "https://opensubtitles-v3.strem.io"
    private const val SUBDL_API = "https://api.subdl.com/api/v1/subtitles"
    private const val SUBDL_DL_PREFIX = "https://dl.subdl.com"
    private const val MAX_SUB_BYTES = 8 * 1024 * 1024
    private const val MAX_TRANSLATE_CACHE = 300

    val SUPPORTED_LANGUAGES = listOf(
        "all" to "All",
        "en" to "English",
        // Major Indian / South Asian languages
        "hi" to "Hindi (हिन्दी)",
        "bn" to "Bengali (বাংলা)",
        "ta" to "Tamil (தமிழ்)",
        "te" to "Telugu (తెలుగు)",
        "mr" to "Marathi (मराठी)",
        "gu" to "Gujarati (ગુજરાતી)",
        "kn" to "Kannada (ಕನ್ನಡ)",
        "ml" to "Malayalam (മലയാളം)",
        "pa" to "Punjabi (ਪੰਜਾਬੀ)",
        "or" to "Odia (ଓଡ଼ିଆ)",
        "as" to "Assamese (অসমীয়া)",
        "ur" to "Urdu (اردو)",
        "ne" to "Nepali (नेपाली)",
        "si" to "Sinhala (සිංහල)",
        "sd" to "Sindhi",
        "sa" to "Sanskrit",
        // Major global languages
        "es" to "Spanish (Español)",
        "fr" to "French (Français)",
        "de" to "German (Deutsch)",
        "it" to "Italian (Italiano)",
        "pt" to "Portuguese (Português)",
        "pt-br" to "Portuguese - Brazil",
        "ru" to "Russian (Русский)",
        "uk" to "Ukrainian (Українська)",
        "pl" to "Polish (Polski)",
        "nl" to "Dutch (Nederlands)",
        "ar" to "Arabic (العربية)",
        "fa" to "Persian (فارسی)",
        "he" to "Hebrew (עברית)",
        "tr" to "Turkish (Türkçe)",
        "ja" to "Japanese (日本語)",
        "ko" to "Korean (한국어)",
        "zh" to "Chinese (中文)",
        "id" to "Indonesian (Bahasa Indonesia)",
        "ms" to "Malay (Bahasa Melayu)",
        "th" to "Thai (ไทย)",
        "vi" to "Vietnamese (Tiếng Việt)",
        "tl" to "Filipino / Tagalog",
        "my" to "Burmese (မြန်မာ)",
        "km" to "Khmer (ខ្មែរ)",
        "lo" to "Lao (ລາວ)",
        "el" to "Greek (Ελληνικά)",
        "cs" to "Czech (Čeština)",
        "sk" to "Slovak (Slovenčina)",
        "hu" to "Hungarian (Magyar)",
        "ro" to "Romanian (Română)",
        "bg" to "Bulgarian (Български)",
        "hr" to "Croatian (Hrvatski)",
        "sr" to "Serbian (Српски)",
        "sl" to "Slovenian (Slovenščina)",
        "bs" to "Bosnian",
        "sv" to "Swedish (Svenska)",
        "da" to "Danish (Dansk)",
        "no" to "Norwegian (Norsk)",
        "fi" to "Finnish (Suomi)",
        "is" to "Icelandic",
        "et" to "Estonian",
        "lv" to "Latvian",
        "lt" to "Lithuanian",
        "ca" to "Catalan",
        "eu" to "Basque",
        "gl" to "Galician",
        "sq" to "Albanian",
        "mk" to "Macedonian",
        "az" to "Azerbaijani",
        "kk" to "Kazakh",
        "uz" to "Uzbek",
        "ka" to "Georgian",
        "hy" to "Armenian",
        "sw" to "Swahili",
        "af" to "Afrikaans",
        "am" to "Amharic",
        "cy" to "Welsh",
        "ga" to "Irish"
    )

    val TRANSLATION_LANGUAGES = listOf(
        "en" to "English",
        "hi" to "Hindi (हिन्दी)",
        "bn" to "Bengali (বাংলা)",
        "ta" to "Tamil (தமிழ்)",
        "te" to "Telugu (తెలుగు)",
        "mr" to "Marathi (मराठी)",
        "gu" to "Gujarati (ગુજરાતી)",
        "kn" to "Kannada (ಕನ್ನಡ)",
        "ml" to "Malayalam (മലയാളം)",
        "pa" to "Punjabi (ਪੰਜਾਬੀ)",
        "or" to "Odia (ଓଡ଼ିଆ)",
        "as" to "Assamese (অসমীয়া)",
        "ur" to "Urdu (اردو)",
        "ne" to "Nepali (नेपाली)",
        "si" to "Sinhala (සිංහල)",
        "es" to "Spanish (Español)",
        "fr" to "French (Français)",
        "de" to "German (Deutsch)",
        "it" to "Italian (Italiano)",
        "pt" to "Portuguese (Português)",
        "ru" to "Russian (Русский)",
        "uk" to "Ukrainian (Українська)",
        "pl" to "Polish (Polski)",
        "nl" to "Dutch (Nederlands)",
        "ar" to "Arabic (العربية)",
        "fa" to "Persian (فارسی)",
        "he" to "Hebrew (עברית)",
        "tr" to "Turkish (Türkçe)",
        "ja" to "Japanese (日本語)",
        "ko" to "Korean (한국어)",
        "zh-CN" to "Chinese Simplified (简体中文)",
        "zh-TW" to "Chinese Traditional (繁體中文)",
        "id" to "Indonesian (Bahasa Indonesia)",
        "ms" to "Malay (Bahasa Melayu)",
        "th" to "Thai (ไทย)",
        "vi" to "Vietnamese (Tiếng Việt)",
        "tl" to "Filipino / Tagalog",
        "my" to "Burmese (မြန်မာ)",
        "km" to "Khmer (ខ្មែរ)",
        "el" to "Greek (Ελληνικά)",
        "cs" to "Czech (Čeština)",
        "sk" to "Slovak (Slovenčina)",
        "hu" to "Hungarian (Magyar)",
        "ro" to "Romanian (Română)",
        "bg" to "Bulgarian (Български)",
        "hr" to "Croatian (Hrvatski)",
        "sr" to "Serbian (Српски)",
        "sl" to "Slovenian (Slovenščina)",
        "sv" to "Swedish (Svenska)",
        "da" to "Danish (Dansk)",
        "no" to "Norwegian (Norsk)",
        "fi" to "Finnish (Suomi)",
        "et" to "Estonian",
        "lv" to "Latvian",
        "lt" to "Lithuanian",
        "ca" to "Catalan",
        "az" to "Azerbaijani",
        "kk" to "Kazakh",
        "uz" to "Uzbek",
        "ka" to "Georgian",
        "hy" to "Armenian",
        "sw" to "Swahili",
        "af" to "Afrikaans",
        "am" to "Amharic",
        "sa" to "Sanskrit (संस्कृतम्)",
        "sd" to "Sindhi (سنڌي)",
        "ps" to "Pashto (پښتو)"
    )

    private val ISO639_TO_SHORT = mapOf(
        "eng" to "en", "en" to "en",
        "hin" to "hi", "hi" to "hi",
        "tam" to "ta", "ta" to "ta",
        "tel" to "te", "te" to "te",
        "ben" to "bn", "bn" to "bn",
        "mal" to "ml", "ml" to "ml",
        "mar" to "mr", "mr" to "mr",
        "kan" to "kn", "kn" to "kn",
        "guj" to "gu", "gu" to "gu",
        "pan" to "pa", "pa" to "pa",
        "ori" to "or", "or" to "or",
        "asm" to "as", "as" to "as",
        "nep" to "ne", "ne" to "ne",
        "sin" to "si", "si" to "si",
        "snd" to "sd", "sd" to "sd",
        "san" to "sa", "sa" to "sa",
        "urd" to "ur", "ur" to "ur",
        "spa" to "es", "es" to "es",
        "fre" to "fr", "fra" to "fr", "fr" to "fr",
        "deu" to "de", "ger" to "de", "de" to "de",
        "jpn" to "ja", "ja" to "ja",
        "kor" to "ko", "ko" to "ko",
        "por" to "pt", "pob" to "pt", "pt" to "pt",
        "ara" to "ar", "ar" to "ar",
        "fas" to "fa", "per" to "fa", "fa" to "fa",
        "heb" to "he", "iw" to "he", "he" to "he",
        "rus" to "ru", "ru" to "ru",
        "ukr" to "uk", "uk" to "uk",
        "pol" to "pl", "pl" to "pl",
        "nld" to "nl", "dut" to "nl", "nl" to "nl",
        "chi" to "zh", "zho" to "zh", "zhs" to "zh", "zht" to "zh", "zh" to "zh",
        "ind" to "id", "in" to "id", "id" to "id",
        "msa" to "ms", "may" to "ms", "ms" to "ms",
        "tha" to "th", "th" to "th",
        "vie" to "vi", "vi" to "vi",
        "fil" to "tl", "tgl" to "tl", "tl" to "tl",
        "mya" to "my", "bur" to "my", "my" to "my",
        "khm" to "km", "km" to "km",
        "lao" to "lo", "lo" to "lo",
        "ita" to "it", "it" to "it",
        "tur" to "tr", "tr" to "tr",
        "ell" to "el", "gre" to "el", "el" to "el",
        "ces" to "cs", "cze" to "cs", "cs" to "cs",
        "slk" to "sk", "slo" to "sk", "sk" to "sk",
        "hun" to "hu", "hu" to "hu",
        "ron" to "ro", "rum" to "ro", "ro" to "ro",
        "bul" to "bg", "bg" to "bg",
        "hrv" to "hr", "hr" to "hr",
        "srp" to "sr", "scc" to "sr", "sr" to "sr",
        "slv" to "sl", "sl" to "sl",
        "bos" to "bs", "bs" to "bs",
        "swe" to "sv", "sv" to "sv",
        "dan" to "da", "da" to "da",
        "nor" to "no", "nob" to "no", "nno" to "no", "no" to "no",
        "fin" to "fi", "fi" to "fi",
        "isl" to "is", "ice" to "is", "is" to "is",
        "est" to "et", "et" to "et",
        "lav" to "lv", "lv" to "lv",
        "lit" to "lt", "lt" to "lt",
        "cat" to "ca", "ca" to "ca",
        "eus" to "eu", "baq" to "eu", "eu" to "eu",
        "glg" to "gl", "gl" to "gl",
        "sqi" to "sq", "alb" to "sq", "sq" to "sq",
        "mkd" to "mk", "mac" to "mk", "mk" to "mk",
        "aze" to "az", "az" to "az",
        "kaz" to "kk", "kk" to "kk",
        "uzb" to "uz", "uz" to "uz",
        "kat" to "ka", "geo" to "ka", "ka" to "ka",
        "hye" to "hy", "arm" to "hy", "hy" to "hy",
        "swa" to "sw", "sw" to "sw",
        "afr" to "af", "af" to "af",
        "amh" to "am", "am" to "am",
        "cym" to "cy", "wel" to "cy", "cy" to "cy",
        "gle" to "ga", "gae" to "ga", "ga" to "ga"
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val translateClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val translationCache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_TRANSLATE_CACHE
    }

    fun normalizeLanguageCode(raw: String): String {
        val clean = raw.trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
        return ISO639_TO_SHORT[clean] ?: clean.take(2).ifBlank { "en" }
    }

    fun languageDisplayName(code: String): String {
        val norm = normalizeLanguageCode(code)
        return SUPPORTED_LANGUAGES.firstOrNull { it.first == norm }?.second?.substringBefore(" (")
            ?: Locale.forLanguageTag(norm).getDisplayLanguage(Locale.ENGLISH).ifBlank { norm.uppercase(Locale.ROOT) }
    }

    suspend fun search(
        query: String,
        languageCode: String = "en",
        searchMode: String = "HYBRID", // OPENSUBS, WYZIE, SUBHUB, HYBRID
        subdlApiKey: String = "",
        wyzieApiKey: String = ""
    ): OnlineSubtitleSearchOutcome = withContext(Dispatchers.IO) {
        val rawQuery = query.trim()
        if (rawQuery.isEmpty()) {
            return@withContext OnlineSubtitleSearchOutcome(emptyList(), "Enter a movie or episode title to search.", searchMode, "Empty query")
        }

        val parsed = IntroOutroManager.parseEpisodeInfo(rawQuery)
        val cleanLang = normalizeLanguageCode(languageCode).let {
            if (languageCode.trim().equals("all", ignoreCase = true)) "all" else it
        }
        var matches = searchMediaCatalog(
            cleanTitle = parsed.cleanTitle,
            preferredYear = parsed.year,
            isSeriesHint = parsed.season != null || parsed.episode != null
        )
        if (matches.isEmpty()) {
            val fallbackTitle = parsed.cleanTitle
                .replace(Regex("""(?i)\b(hindi|english|eng|tamil|telugu|malayalam|kannada|punjabi|bengali|marathi|dual[\s._-]*audio|multi[\s._-]*audio|dubbed|esub|esubs|uncut|extended|remastered)\b.*"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '-', '_', '|', ':')
            if (fallbackTitle.length >= 2 && !fallbackTitle.equals(parsed.cleanTitle, ignoreCase = true)) {
                matches = searchMediaCatalog(
                    cleanTitle = fallbackTitle,
                    preferredYear = parsed.year,
                    isSeriesHint = parsed.season != null || parsed.episode != null
                )
            }
        }

        val chosen = when {
            !parsed.imdbId.isNullOrBlank() -> OnlineMediaMatch(
                id = parsed.imdbId,
                title = parsed.cleanTitle,
                year = parsed.year?.toString().orEmpty(),
                mediaType = if (parsed.season != null) "series" else "movie",
                imdbId = parsed.imdbId
            )
            matches.isNotEmpty() -> matches.first()
            else -> null
        }

        fetchSubtitlesForSelection(
            cleanTitle = parsed.cleanTitle,
            selectedMedia = chosen,
            allMatches = matches,
            season = parsed.season,
            episode = parsed.episode,
            requestedLang = cleanLang,
            searchMode = searchMode,
            subdlApiKey = subdlApiKey,
            wyzieApiKey = wyzieApiKey
        )
    }

    suspend fun searchForMedia(
        media: OnlineMediaMatch,
        allMatches: List<OnlineMediaMatch>,
        season: Int? = null,
        episode: Int? = null,
        languageCode: String = "en",
        searchMode: String = "HYBRID",
        subdlApiKey: String = "",
        wyzieApiKey: String = ""
    ): OnlineSubtitleSearchOutcome = withContext(Dispatchers.IO) {
        val cleanLang = if (languageCode.trim().equals("all", ignoreCase = true)) "all" else normalizeLanguageCode(languageCode)
        fetchSubtitlesForSelection(
            cleanTitle = media.title,
            selectedMedia = media,
            allMatches = allMatches,
            season = season,
            episode = episode,
            requestedLang = cleanLang,
            searchMode = searchMode,
            subdlApiKey = subdlApiKey,
            wyzieApiKey = wyzieApiKey
        )
    }

    private suspend fun fetchSubtitlesForSelection(
        cleanTitle: String,
        selectedMedia: OnlineMediaMatch?,
        allMatches: List<OnlineMediaMatch>,
        season: Int?,
        episode: Int?,
        requestedLang: String,
        searchMode: String,
        subdlApiKey: String,
        wyzieApiKey: String
    ): OnlineSubtitleSearchOutcome = coroutineScope {
        val mode = searchMode.trim().uppercase(Locale.ROOT)
        val combined = mutableListOf<OnlineSubtitleResult>()
        val errors = mutableListOf<String>()
        var fellBackToAllLangs = false

        val imdbId = selectedMedia?.imdbId
        val tmdbId = selectedMedia?.tmdbId

        // 1. Keyless OpenSubtitles v3 (works out-of-the-box without any API key)
        if (!imdbId.isNullOrBlank()) {
            runCatching {
                searchOpenSubtitlesV3(
                    imdbId = imdbId,
                    mediaType = selectedMedia.mediaType,
                    season = season,
                    episode = episode,
                    requestedLang = requestedLang
                )
            }.onSuccess { (filtered, unfiltered) ->
                if (filtered.isNotEmpty()) {
                    combined += filtered
                } else if (requestedLang != "all" && unfiltered.isNotEmpty()) {
                    fellBackToAllLangs = true
                    combined += unfiltered
                }
            }.onFailure { errors += "OpenSubtitles: ${it.message ?: "unavailable"}" }
        }

        // 2. Wyzie (only if user configured a Wyzie API key)
        val effectiveWyzieId = imdbId ?: tmdbId ?: cleanTitle.takeIf { it.all(Char::isDigit) && it.length >= 2 }
        if ((mode == "WYZIE" || mode == "HYBRID") && wyzieApiKey.isNotBlank() && !effectiveWyzieId.isNullOrBlank()) {
            runCatching {
                searchWyzie(effectiveWyzieId, season, episode, requestedLang, wyzieApiKey.trim())
            }.onSuccess { combined += it }
                .onFailure { errors += "Wyzie: ${it.message ?: "unavailable"}" }
        }

        // 3. SubDL (when user configures optional SubDL API key)
        if ((mode == "SUBHUB" || mode == "HYBRID") && subdlApiKey.isNotBlank()) {
            runCatching {
                searchSubDl(cleanTitle, season, episode, requestedLang, subdlApiKey.trim())
            }.onSuccess { combined += it }
                .onFailure { errors += "SubDL: ${it.message ?: "unavailable"}" }
        }

        val deduped = combined.distinctBy { "${it.downloadUrl}_${it.languageCode}" }
        val targetName = selectedMedia?.let {
            if (it.year.isNotBlank()) "${it.title} (${it.year})" else it.title
        } ?: cleanTitle

        val status = when {
            deduped.isNotEmpty() && fellBackToAllLangs ->
                "No ${languageDisplayName(requestedLang)} subs yet for \"$targetName\"; showing ${deduped.size} available"
            deduped.isNotEmpty() ->
                "Found ${deduped.size} subtitle(s) for \"$targetName\""
            errors.isNotEmpty() -> errors.joinToString(" • ")
            else -> "No subtitles found for \"$targetName\""
        }

        OnlineSubtitleSearchOutcome(
            results = deduped,
            statusMessage = status,
            providerUsed = if (imdbId != null) "OpenSubtitles v3" else mode,
            error = if (deduped.isEmpty() && errors.isNotEmpty()) errors.joinToString("; ") else null,
            mediaMatches = allMatches,
            selectedMedia = selectedMedia
        )
    }

    suspend fun searchMediaCatalog(
        cleanTitle: String,
        preferredYear: Int? = null,
        isSeriesHint: Boolean = false
    ): List<OnlineMediaMatch> = coroutineScope {
        if (cleanTitle.isBlank()) return@coroutineScope emptyList()
        val encoded = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")

        val movieJob = async(Dispatchers.IO) {
            runCatching { queryCinemetaCatalog("movie", encoded) }.getOrDefault(emptyList())
        }
        val seriesJob = async(Dispatchers.IO) {
            runCatching { queryCinemetaCatalog("series", encoded) }.getOrDefault(emptyList())
        }
        val tmdbJob = async(Dispatchers.IO) {
            runCatching { queryWyzieCatalog(cleanTitle) }.getOrDefault(emptyList())
        }

        val all = movieJob.await() + seriesJob.await() + tmdbJob.await()
        val normTarget = cleanTitle.lowercase(Locale.ROOT).trim()

        // Prefer entries that have an IMDb ID (works keyless on OpenSubtitles v3), plus exact title/year matches
        val merged = linkedMapOf<String, OnlineMediaMatch>()
        all.forEach { item ->
            val key = item.imdbId ?: "${item.title.lowercase(Locale.ROOT)}_${item.year}_${item.mediaType}"
            val existing = merged[key]
            if (existing == null) {
                merged[key] = item
            } else {
                merged[key] = existing.copy(
                    posterUrl = existing.posterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl,
                    backdropUrl = existing.backdropUrl?.takeIf { it.isNotBlank() } ?: item.backdropUrl,
                    overview = existing.overview?.takeIf { it.isNotBlank() } ?: item.overview,
                    tmdbId = existing.tmdbId ?: item.tmdbId
                )
            }
        }

        merged.values.sortedByDescending { item ->
            var score = 0
            val itemLower = item.title.lowercase(Locale.ROOT).trim()
            if (itemLower == normTarget) score += 100
            else if (itemLower.contains(normTarget)) score += 40
            if (preferredYear != null && item.year.startsWith(preferredYear.toString())) score += 80
            if (!item.imdbId.isNullOrBlank()) score += 50
            if (!item.posterUrl.isNullOrBlank()) score += 15
            if (isSeriesHint && item.mediaType == "series") score += 25
            if (!isSeriesHint && item.mediaType == "movie") score += 15
            score
        }.take(12)
    }

    private const val MAX_JSON_RESPONSE_BYTES = 4 * 1024 * 1024

    private fun readBoundedString(body: okhttp3.ResponseBody, maxBytes: Int = MAX_JSON_RESPONSE_BYTES): String {
        val len = body.contentLength()
        if (len > maxBytes) throw IllegalStateException("Subtitle response too large ($len bytes)")
        return body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) throw IllegalStateException("Subtitle response exceeded $maxBytes bytes")
                out.write(buf, 0, n)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun queryCinemetaCatalog(type: String, encodedTitle: String): List<OnlineMediaMatch> {
        val url = "$CINEMETA_BASE/catalog/$type/top/search=$encodedTitle.json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MPVX Player/2.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            return parseCinemetaJson(readBoundedString(resp.body), type)
        }
    }

    private fun queryWyzieCatalog(title: String): List<OnlineMediaMatch> {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val req = Request.Builder()
            .url("$WYZIE_BASE/api/tmdb/search?q=$encoded")
            .header("User-Agent", "MPVX Player/2.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            return parseWyzieCatalogJson(readBoundedString(resp.body))
        }
    }

    internal fun parseCinemetaJson(raw: String, fallbackType: String): List<OnlineMediaMatch> {
        val metas = JSONObject(raw).optJSONArray("metas") ?: return emptyList()
        val out = mutableListOf<OnlineMediaMatch>()
        for (i in 0 until metas.length()) {
            val obj = metas.optJSONObject(i) ?: continue
            val imdb = obj.optString("imdb_id").ifBlank { obj.optString("id") }.takeIf { it.startsWith("tt") }
                ?: continue
            val title = obj.optString("name").trim().ifBlank { continue }
            val year = obj.optString("releaseInfo").trim().take(4)
            val poster = obj.optString("poster").trim().ifBlank { null }
            val mType = obj.optString("type").ifBlank { fallbackType }
            out += OnlineMediaMatch(
                id = imdb,
                title = title,
                year = year,
                mediaType = if (mType == "series" || mType == "tv") "series" else "movie",
                imdbId = imdb,
                posterUrl = poster
            )
        }
        return out
    }

    internal fun parseWyzieCatalogJson(raw: String): List<OnlineMediaMatch> {
        val arr = JSONObject(raw).optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<OnlineMediaMatch>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val tmdbId = obj.optInt("id", -1).takeIf { it > 0 }?.toString() ?: continue
            val title = obj.optString("title").ifBlank { obj.optString("name") }.trim().ifBlank { continue }
            val year = obj.optString("releaseYear").ifBlank {
                obj.optString("release_date").ifBlank { obj.optString("first_air_date") }.take(4)
            }
            val posterRaw = obj.optString("poster").ifBlank { obj.optString("poster_path") }.trim()
            val posterUrl = when {
                posterRaw.startsWith("http") -> posterRaw
                posterRaw.startsWith("/") -> "https://image.tmdb.org/t/p/w342$posterRaw"
                else -> null
            }
            val backdropRaw = obj.optString("backdrop").ifBlank { obj.optString("backdrop_path") }.trim()
            val backdropUrl = when {
                backdropRaw.startsWith("http") -> backdropRaw
                backdropRaw.startsWith("/") -> "https://image.tmdb.org/t/p/w1280$backdropRaw"
                else -> null
            }
            val overview = obj.optString("overview").trim().takeIf { it.isNotBlank() }
            val mType = obj.optString("mediaType").ifBlank { obj.optString("media_type") }
            val normalizedType = if (mType == "tv" || mType == "series") "series" else "movie"
            out += OnlineMediaMatch(
                id = "tmdb:$normalizedType:$tmdbId",
                title = title,
                year = year,
                mediaType = normalizedType,
                tmdbId = tmdbId,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                overview = overview
            )
        }
        return out
    }

    private fun searchOpenSubtitlesV3(
        imdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        requestedLang: String
    ): Pair<List<OnlineSubtitleResult>, List<OnlineSubtitleResult>> {
        val cleanImdb = imdbId.trim().lowercase(Locale.ROOT)
        val path = if (mediaType == "series" || (season != null && episode != null)) {
            val s = season ?: 1
            val e = episode ?: 1
            "$OPENSUBS_V3_BASE/subtitles/series/$cleanImdb:$s:$e.json"
        } else {
            "$OPENSUBS_V3_BASE/subtitles/movie/$cleanImdb.json"
        }

        val req = Request.Builder()
            .url(path)
            .header("User-Agent", "MPVX Player/2.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = readBoundedString(resp.body)
            val all = parseOpenSubtitlesV3Json(body, "all")
            val filtered = if (requestedLang == "all") all else all.filter {
                it.languageCode.equals(requestedLang, ignoreCase = true)
            }
            return filtered to all
        }
    }

    internal fun parseOpenSubtitlesV3Json(raw: String, requestedLang: String): List<OnlineSubtitleResult> {
        val arr = JSONObject(raw).optJSONArray("subtitles") ?: return emptyList()
        val out = mutableListOf<OnlineSubtitleResult>()
        val targetLang = if (requestedLang.equals("all", ignoreCase = true)) "all" else normalizeLanguageCode(requestedLang)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (url.isEmpty()) continue
            val rawLang = obj.optString("lang").ifBlank { "eng" }
            val shortLang = normalizeLanguageCode(rawLang)
            if (targetLang != "all" && !shortLang.equals(targetLang, ignoreCase = true)) {
                continue
            }
            val fileName = obj.optString("subtitleFileName")
                .ifBlank { obj.optString("movieReleaseName") }
                .ifBlank { "OpenSubtitles_${i + 1}.srt" }
            val ext = fileName.substringAfterLast('.', "srt").lowercase(Locale.ROOT)
                .takeIf { it in setOf("srt", "ass", "ssa", "vtt", "sub") } ?: "srt"
            out += OnlineSubtitleResult(
                id = obj.optString("id").ifBlank { url.hashCode().toString() },
                title = fileName,
                languageCode = shortLang,
                languageName = languageDisplayName(shortLang),
                format = ext,
                downloadUrl = url,
                source = "OpenSubtitles",
                isHearingImpaired = obj.optString("m").equals("hi", ignoreCase = true),
                downloadCount = obj.optInt("g", 0)
            )
        }
        return out
    }

    private fun searchWyzie(
        idParam: String,
        season: Int?,
        episode: Int?,
        languageCode: String,
        apiKey: String
    ): List<OnlineSubtitleResult> {
        val urlBuilder = "$WYZIE_BASE/search".toHttpUrl().newBuilder()
            .addQueryParameter("id", idParam)
            .addQueryParameter("key", apiKey)
            .addQueryParameter("unzip", "true")
        if (season != null && episode != null) {
            urlBuilder.addQueryParameter("season", season.toString())
            urlBuilder.addQueryParameter("episode", episode.toString())
        }
        if (languageCode != "all") {
            urlBuilder.addQueryParameter("language", languageCode)
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", "MPVX Player/2.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = readBoundedString(resp.body)
            if (resp.code == 400 && body.contains("No subtitles found", ignoreCase = true)) {
                return emptyList()
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            return parseWyzieJson(body, languageCode)
        }
    }

    private fun searchSubDl(
        cleanTitle: String,
        season: Int?,
        episode: Int?,
        languageCode: String,
        apiKey: String
    ): List<OnlineSubtitleResult> {
        val urlBuilder = SUBDL_API.toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("film_name", cleanTitle)
        if (season != null) urlBuilder.addQueryParameter("season_number", season.toString())
        if (episode != null) urlBuilder.addQueryParameter("episode_number", episode.toString())
        if (languageCode != "all") urlBuilder.addQueryParameter("languages", languageCode.uppercase(Locale.ROOT))

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", "MPVX Player/2.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return parseSubDlJson(readBoundedString(resp.body))
        }
    }

    internal fun parseWyzieJson(raw: String, requestedLang: String): List<OnlineSubtitleResult> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        val out = mutableListOf<OnlineSubtitleResult>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (url.isEmpty()) continue
            val lang = normalizeLanguageCode(obj.optString("language").ifBlank { requestedLang })
            val display = obj.optString("display").ifBlank { languageDisplayName(lang) }
            if (requestedLang != "all" &&
                !lang.equals(requestedLang, ignoreCase = true) &&
                !display.equals(languageDisplayName(requestedLang), ignoreCase = true)
            ) {
                continue
            }
            val title = obj.optString("fileName")
                .ifBlank { obj.optString("release") }
                .ifBlank { obj.optString("media") }
                .ifBlank { "Subtitle ${i + 1}" }
            out += OnlineSubtitleResult(
                id = obj.optString("id").ifBlank { url.hashCode().toString() },
                title = title,
                languageCode = lang,
                languageName = display,
                format = obj.optString("format").ifBlank { "srt" }.lowercase(Locale.ROOT),
                downloadUrl = url,
                source = "Wyzie/${obj.optString("source").ifBlank { "online" }}",
                isHearingImpaired = obj.optBoolean("isHearingImpaired", false),
                downloadCount = obj.optInt("downloadCount", 0)
            )
        }
        return out
    }

    internal fun parseSubDlJson(raw: String): List<OnlineSubtitleResult> {
        val root = JSONObject(raw)
        if (!root.optBoolean("status", true)) return emptyList()
        val arr = root.optJSONArray("subtitles") ?: return emptyList()
        val out = mutableListOf<OnlineSubtitleResult>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val relUrl = obj.optString("url").trim()
            if (relUrl.isEmpty()) continue
            val fullUrl = if (relUrl.startsWith("http")) relUrl else "$SUBDL_DL_PREFIX$relUrl"
            val lang = normalizeLanguageCode(obj.optString("lang", "en"))
            out += OnlineSubtitleResult(
                id = obj.optString("sd_id", fullUrl.hashCode().toString()),
                title = obj.optString("release_name").ifBlank { obj.optString("name", "SubDL Subtitle") },
                languageCode = lang,
                languageName = obj.optString("language", languageDisplayName(lang)),
                format = if (fullUrl.endsWith(".zip", ignoreCase = true)) "zip" else "srt",
                downloadUrl = fullUrl,
                source = "SubDL",
                isHearingImpaired = obj.optBoolean("hi", false)
            )
        }
        return out
    }

    private const val MAX_UNCOMPRESSED_SUB_BYTES = 16 * 1024 * 1024

    internal fun readBoundedBytes(
        input: InputStream,
        maxBytes: Int,
        maxCumulativeBytes: Int = maxBytes,
        alreadyReadTotal: Int = 0
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var totalForEntry = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            totalForEntry += read
            if (totalForEntry > maxBytes || alreadyReadTotal + totalForEntry > maxCumulativeBytes) {
                error("Subtitle payload exceeds ${maxBytes / (1024 * 1024)} MB safety limit")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    internal fun extractSubtitleBytesIfArchive(rawBytes: ByteArray, hintExt: String): Pair<ByteArray, String> {
        if (rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()) {
            var bestBytes: ByteArray? = null
            var bestExt = "srt"
            var totalUncompressed = 0
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    try {
                        if (!entry.isDirectory) {
                            if (entry.size > MAX_UNCOMPRESSED_SUB_BYTES) {
                                error("Subtitle archive entry exceeds safety limit")
                            }
                            val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (ext in setOf("srt", "ass", "ssa", "vtt", "ttml", "sub")) {
                                val data = readBoundedBytes(
                                    input = zis,
                                    maxBytes = MAX_UNCOMPRESSED_SUB_BYTES,
                                    maxCumulativeBytes = MAX_UNCOMPRESSED_SUB_BYTES,
                                    alreadyReadTotal = totalUncompressed
                                )
                                totalUncompressed += data.size
                                val currentBest = bestBytes
                                if (currentBest == null || data.size > currentBest.size) {
                                    bestBytes = data
                                    bestExt = ext
                                }
                            }
                        }
                    } finally {
                        runCatching { zis.closeEntry() }
                    }
                    entry = zis.nextEntry
                }
            }
            bestBytes?.let { return it to bestExt }
            error("ZIP archive contains no supported subtitle file")
        }
        if (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()) {
            val unzipped = GZIPInputStream(ByteArrayInputStream(rawBytes)).use { gzis ->
                readBoundedBytes(gzis, MAX_UNCOMPRESSED_SUB_BYTES)
            }
            val ext = hintExt.lowercase(Locale.ROOT).takeIf { it in setOf("srt", "ass", "ssa", "vtt") } ?: "srt"
            return unzipped to ext
        }
        val cleanExt = hintExt.lowercase(Locale.ROOT).takeIf { it in setOf("srt", "ass", "ssa", "vtt") } ?: "srt"
        return rawBytes to cleanExt
    }

    fun rankSubtitleResults(
        results: List<OnlineSubtitleResult>,
        preferredLang: String,
        releaseTitleHint: String
    ): List<OnlineSubtitleResult> {
        if (results.size <= 1) return results
        val normLang = normalizeLanguageCode(preferredLang)
        val epInfo = IntroOutroManager.parseEpisodeInfo(releaseTitleHint)
        val hintTokens = releaseTitleHint
            .lowercase(Locale.ROOT)
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 3 }
            .toSet()
        val sxeToken = if (epInfo.season != null && epInfo.episode != null) {
            String.format(Locale.US, "s%02de%02d", epInfo.season, epInfo.episode)
        } else null

        return results.sortedByDescending { item ->
            var score = 0
            if (normLang == "all" || item.languageCode.equals(normLang, ignoreCase = true)) {
                score += 1000
            }
            val lowerTitle = item.title.lowercase(Locale.ROOT)
            if (sxeToken != null && sxeToken in lowerTitle) {
                score += 200
            }
            val tokenOverlap = hintTokens.count { it in lowerTitle }
            score += (tokenOverlap * 40).coerceAtMost(240)
            if (!item.isHearingImpaired) score += 300
            when (item.format.lowercase(Locale.ROOT)) {
                "srt" -> score += 30
                "ass", "ssa" -> score += 25
                "vtt" -> score += 15
            }
            score += (item.downloadCount.coerceIn(0, 100_000) / 1000)
            score
        }
    }

    internal fun decodeSubtitleBytes(subBytes: ByteArray): String {
        val strictUtf8 = runCatching {
            val dec = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            dec.decode(ByteBuffer.wrap(subBytes)).toString()
        }.getOrNull()
        if (strictUtf8 != null) return strictUtf8

        val detected = DecodedInputStreamReader(ByteArrayInputStream(subBytes), StandardCharsets.UTF_8).use {
            it.readText()
        }
        return if ('\uFFFD' !in detected) {
            detected
        } else {
            String(subBytes, Charset.forName("windows-1252"))
        }
    }

    suspend fun downloadSubtitleToDirectory(
        item: OnlineSubtitleResult,
        targetDir: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val rawUrl = item.downloadUrl.trim()
            val parsedUrl = rawUrl.toHttpUrlOrNull()
                ?: error("Invalid subtitle download URL")
            val isLoopbackHttp = parsedUrl.scheme == "http" &&
                parsedUrl.host in setOf("127.0.0.1", "localhost", "::1")
            require(parsedUrl.scheme == "https" || isLoopbackHttp) {
                "Only HTTPS subtitle downloads are permitted"
            }
            val req = Request.Builder()
                .url(parsedUrl)
                .header("User-Agent", "MPVX Player/2.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                if (resp.body.contentLength() > MAX_SUB_BYTES) {
                    error("Subtitle file exceeds 8 MB safety cap")
                }
                val rawBytes = resp.body.byteStream().use { stream ->
                    readBoundedBytes(stream, MAX_SUB_BYTES)
                }
                if (rawBytes.isEmpty()) error("Downloaded subtitle file is empty")

                val (subBytes, resolvedExt) = extractSubtitleBytesIfArchive(rawBytes, item.format)
                targetDir.mkdirs()
                val safeName = item.title
                    .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                    .take(48)
                    .ifBlank { "online_sub" }
                val hashSuffix = (item.downloadUrl.hashCode() and 0xFFFF).toString(16)
                val outFile = File(targetDir, "${safeName}_${item.languageCode}_${hashSuffix}.$resolvedExt")
                val tmpFile = File(targetDir, ".${outFile.name}.tmp")
                try {
                    tmpFile.writeText(decodeSubtitleBytes(subBytes), StandardCharsets.UTF_8)
                    if (outFile.exists()) outFile.delete()
                    if (!tmpFile.renameTo(outFile)) {
                        tmpFile.copyTo(outFile, overwrite = true)
                        tmpFile.delete()
                    }
                } catch (t: Throwable) {
                    runCatching { tmpFile.delete() }
                    throw t
                }
                outFile
            }
        }
    }

    suspend fun autoFetchBestSubtitleToDir(
        title: String,
        preferredLang: String,
        searchMode: String,
        subdlApiKey: String = "",
        wyzieApiKey: String = "",
        targetDir: File,
        resultsOverride: List<OnlineSubtitleResult>? = null
    ): File? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank() && resultsOverride.isNullOrEmpty()) return@withContext null
        val candidates = resultsOverride ?: search(
            query = cleanTitle,
            languageCode = preferredLang,
            searchMode = searchMode,
            subdlApiKey = subdlApiKey,
            wyzieApiKey = wyzieApiKey
        ).results
        if (candidates.isEmpty()) return@withContext null
        val ranked = rankSubtitleResults(candidates, preferredLang, cleanTitle)
        for (item in ranked.take(3)) {
            val file = downloadSubtitleToDirectory(item, targetDir).getOrNull()
            if (file != null && file.isFile && file.length() > 0L) {
                return@withContext file
            }
        }
        null
    }

    suspend fun autoDownloadBestSubtitleToCache(
        context: Context,
        title: String,
        preferredLang: String,
        searchMode: String,
        subdlApiKey: String = "",
        wyzieApiKey: String = ""
    ): Uri? = withContext(Dispatchers.IO) {
        val dir = File(context.applicationContext.cacheDir, "online_subs")
        val downloaded = autoFetchBestSubtitleToDir(
            title = title,
            preferredLang = preferredLang,
            searchMode = searchMode,
            subdlApiKey = subdlApiKey,
            wyzieApiKey = wyzieApiKey,
            targetDir = dir
        ) ?: return@withContext null
        Uri.fromFile(downloaded)
    }

    suspend fun downloadSubtitleToCache(
        context: Context,
        item: OnlineSubtitleResult
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val dir = File(context.applicationContext.cacheDir, "online_subs")
        downloadSubtitleToDirectory(item, dir).map { Uri.fromFile(it) }
    }

    data class SubtitleTranslationOutcome(
        val text: String,
        val succeeded: Boolean,
        val provider: String
    )

    private val ASS_OVERRIDE_REGEX = Regex("\\{\\\\[^}]*\\}|\\{[^}]*\\\\[^}]*\\}")
    private val HTML_TAG_REGEX = Regex("<[^>]+>")

    /**
     * Removes ASS/SSA override blocks and inline HTML tags while preserving natural dialogue line breaks.
     */
    fun sanitizeSubtitleCue(raw: String): String {
        if (raw.isBlank()) return ""
        val cleaned = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")
            .let { ASS_OVERRIDE_REGEX.replace(it, "") }
            .let { HTML_TAG_REGEX.replace(it, "") }
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        return cleaned.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun peekCachedTranslation(text: String, targetLang: String, providerTag: String = "auto"): String? {
        val clean = sanitizeSubtitleCue(text)
        if (clean.isEmpty()) return ""
        val rawTarget = targetLang.trim()
        val lang = if (rawTarget.equals("zh-CN", ignoreCase = true)) "zh-CN"
        else if (rawTarget.equals("zh-TW", ignoreCase = true)) "zh-TW"
        else normalizeLanguageCode(rawTarget)
        val tag = providerTag.trim().ifEmpty { "auto" }
        val scopedKey = "$lang|$tag|$clean"
        synchronized(translationCache) {
            translationCache[scopedKey]?.let { return it }
            if (tag != "auto") return null
            return translationCache["$lang|$clean"]
        }
    }

    private const val TRANSLATION_PROVIDER_COOLDOWN_MS = 15L * 60L * 1000L
    private val translationProviderCooldownUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    internal fun isTranslationProviderCooledDown(provider: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = translationProviderCooldownUntilMs[provider] ?: return false
        if (nowMs >= until) {
            translationProviderCooldownUntilMs.remove(provider, until)
            return false
        }
        return true
    }

    internal fun tripTranslationProviderCooldown(provider: String, nowMs: Long = System.currentTimeMillis()) {
        translationProviderCooldownUntilMs[provider] = nowMs + TRANSLATION_PROVIDER_COOLDOWN_MS
    }

    internal fun resetTranslationProviderCooldowns() {
        translationProviderCooldownUntilMs.clear()
    }

    internal fun isLikelyHtmlOrChallenge(rawBody: String): Boolean {
        val head = rawBody.trimStart().take(120).lowercase(Locale.US)
        return head.startsWith("<!doctype") ||
            head.startsWith("<html") ||
            head.contains("sorry...") ||
            head.contains("automated queries") ||
            head.contains("just a moment")
    }

    internal fun detectSourceLangForMyMemory(clean: String, targetLang: String): String? {
        val targetBase = targetLang.lowercase(Locale.US).substringBefore('-')
        var devanagari = 0
        var bengali = 0
        var gurmukhi = 0
        var gujarati = 0
        var odia = 0
        var tamil = 0
        var telugu = 0
        var kannada = 0
        var malayalam = 0
        var sinhala = 0
        var thai = 0
        var hebrew = 0
        var greek = 0
        var cyrillic = 0
        var arabic = 0
        var hangul = 0
        var hiraganaKatakana = 0
        var cjk = 0
        var latin = 0
        for (ch in clean) {
            when (ch.code) {
                in 0x0900..0x097F -> devanagari++
                in 0x0980..0x09FF -> bengali++
                in 0x0A00..0x0A7F -> gurmukhi++
                in 0x0A80..0x0AFF -> gujarati++
                in 0x0B00..0x0B7F -> odia++
                in 0x0B80..0x0BFF -> tamil++
                in 0x0C00..0x0C7F -> telugu++
                in 0x0C80..0x0CFF -> kannada++
                in 0x0D00..0x0D7F -> malayalam++
                in 0x0D80..0x0DFF -> sinhala++
                in 0x0E00..0x0E7F -> thai++
                in 0x0590..0x05FF -> hebrew++
                in 0x0370..0x03FF -> greek++
                in 0x0400..0x04FF -> cyrillic++
                in 0x0600..0x06FF -> arabic++
                in 0xAC00..0xD7AF, in 0x1100..0x11FF -> hangul++
                in 0x3040..0x30FF -> hiraganaKatakana++
                in 0x4E00..0x9FFF -> cjk++
                in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> latin++
            }
        }
        val detected = when {
            devanagari >= 2 -> "hi"
            bengali >= 2 -> "bn"
            gurmukhi >= 2 -> "pa"
            gujarati >= 2 -> "gu"
            odia >= 2 -> "or"
            tamil >= 2 -> "ta"
            telugu >= 2 -> "te"
            kannada >= 2 -> "kn"
            malayalam >= 2 -> "ml"
            sinhala >= 2 -> "si"
            thai >= 2 -> "th"
            hebrew >= 2 -> "he"
            greek >= 2 -> "el"
            hangul >= 2 -> "ko"
            hiraganaKatakana >= 1 -> "ja"
            cjk >= 2 -> "zh-CN"
            arabic >= 2 -> "ar"
            cyrillic >= 2 -> "ru"
            latin >= 1 -> "en"
            else -> return null
        }
        val detectedBase = detected.lowercase(Locale.US).substringBefore('-')
        return if (detectedBase == targetBase) null else detected
    }

    private fun decodeBasicHtmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")

    suspend fun translateCueCached(text: String, targetLang: String): String =
        translateCueSmart(text = text, targetLang = targetLang).text

    suspend fun translateCueSmart(
        text: String,
        targetLang: String,
        aiApiKey: String = "",
        aiEndpoint: String = "",
        aiModel: String = ""
    ): SubtitleTranslationOutcome = withContext(Dispatchers.IO) {
        val clean = sanitizeSubtitleCue(text)
        if (clean.isEmpty()) return@withContext SubtitleTranslationOutcome("", succeeded = true, provider = "empty")

        val rawTarget = targetLang.trim()
        val lang = if (rawTarget.equals("zh-CN", ignoreCase = true)) "zh-CN"
        else if (rawTarget.equals("zh-TW", ignoreCase = true)) "zh-TW"
        else normalizeLanguageCode(rawTarget)
        val cleanKey = aiApiKey.trim()
        val providerTag = if (cleanKey.isNotEmpty()) {
            "ai:${aiModel.trim().ifBlank { "default" }}"
        } else {
            "auto"
        }
        val scopedKey = "$lang|$providerTag|$clean"
        synchronized(translationCache) {
            translationCache[scopedKey]?.let { cached ->
                return@withContext SubtitleTranslationOutcome(cached, succeeded = true, provider = "cache:$providerTag")
            }
        }

        // 1. Optional user-configured OpenAI-compatible AI model when API key is present
        if (cleanKey.isNotEmpty()) {
            translateViaAiEndpoint(clean, lang, cleanKey, aiEndpoint, aiModel)?.let { aiText ->
                synchronized(translationCache) {
                    translationCache[scopedKey] = aiText
                }
                return@withContext SubtitleTranslationOutcome(aiText, succeeded = true, provider = "AI")
            }
        }

        // 2. Primary fast keyless translation with circuit-breaker cooldown
        if (!isTranslationProviderCooledDown("gtx")) {
            val primary = translateViaGoogleGtx(clean, lang)
            if (primary != null) {
                synchronized(translationCache) {
                    translationCache[scopedKey] = primary.first
                    translationCache["$lang|$clean"] = primary.first
                }
                return@withContext SubtitleTranslationOutcome(primary.first, succeeded = true, provider = "Direct")
            }
        }

        // 3. Resilient fallback #1: MyMemory JSON API (works even when GTX/Lingva are blocked)
        val myMemorySource = detectSourceLangForMyMemory(clean, lang)
        if (myMemorySource != null && !isTranslationProviderCooledDown("mymemory")) {
            val mm = translateViaMyMemory(clean, sourceLang = myMemorySource, targetLang = lang)
            if (mm != null) {
                synchronized(translationCache) {
                    translationCache[scopedKey] = mm
                    translationCache["$lang|$clean"] = mm
                }
                return@withContext SubtitleTranslationOutcome(mm, succeeded = true, provider = "Fallback-M")
            }
        }

        // 4. Resilient fallback #2: Lingva public JSON bridge (with circuit-breaker cooldown)
        if (!isTranslationProviderCooledDown("lingva")) {
            val lingva = translateViaLingva(clean, lang)
            if (lingva != null) {
                synchronized(translationCache) {
                    translationCache[scopedKey] = lingva
                    translationCache["$lang|$clean"] = lingva
                }
                return@withContext SubtitleTranslationOutcome(lingva, succeeded = true, provider = "Fallback-L")
            }
        }

        // Never poison translationCache with untranslated text on HTTP/network failure
        SubtitleTranslationOutcome(clean, succeeded = false, provider = "original")
    }

    private fun translateViaGoogleGtx(clean: String, targetLang: String): Pair<String, String?>? = runCatching {
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .get()
            .build()
        translateClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 429 || resp.code >= 500) {
                    tripTranslationProviderCooldown("gtx")
                }
                return@runCatching null
            }
            val rawBody = readBoundedString(resp.body, 512 * 1024)
            if (isLikelyHtmlOrChallenge(rawBody)) {
                tripTranslationProviderCooldown("gtx")
                return@runCatching null
            }
            val outer = try {
                JSONArray(rawBody)
            } catch (_: Throwable) {
                tripTranslationProviderCooldown("gtx")
                return@runCatching null
            }
            val sentences = outer.optJSONArray(0) ?: return@runCatching null
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                sb.append(sentences.optJSONArray(i)?.optString(0).orEmpty())
            }
            val result = sb.toString().trim()
            if (result.isBlank()) return@runCatching null
            val detectedLang = outer.optString(2).takeIf { it.isNotBlank() }
            result to detectedLang
        }
    }.getOrNull()

    private fun translateViaLingva(clean: String, targetLang: String): String? = runCatching {
        val encodedPath = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val url = "https://lingva.ml/api/v1/auto/$targetLang/$encodedPath"
        val req = Request.Builder().url(url).get().build()
        translateClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 429 || resp.code >= 500) {
                    tripTranslationProviderCooldown("lingva")
                }
                return@runCatching null
            }
            val rawBody = readBoundedString(resp.body, 512 * 1024)
            if (isLikelyHtmlOrChallenge(rawBody)) {
                tripTranslationProviderCooldown("lingva")
                return@runCatching null
            }
            val obj = try {
                JSONObject(rawBody)
            } catch (_: Throwable) {
                tripTranslationProviderCooldown("lingva")
                return@runCatching null
            }
            obj.optString("translation").trim().takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun translateViaMyMemory(clean: String, sourceLang: String, targetLang: String): String? = runCatching {
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$sourceLang|$targetLang"
        val req = Request.Builder().url(url).get().build()
        translateClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 403 || resp.code == 429 || resp.code >= 500) {
                    tripTranslationProviderCooldown("mymemory")
                }
                return@runCatching null
            }
            val rawBody = readBoundedString(resp.body, 512 * 1024)
            if (isLikelyHtmlOrChallenge(rawBody)) {
                tripTranslationProviderCooldown("mymemory")
                return@runCatching null
            }
            val obj = try {
                JSONObject(rawBody)
            } catch (_: Throwable) {
                tripTranslationProviderCooldown("mymemory")
                return@runCatching null
            }
            val status = obj.optInt("responseStatus", 0)
            if (status == 429) {
                tripTranslationProviderCooldown("mymemory")
                return@runCatching null
            }
            if (status != 200) return@runCatching null
            val match = decodeBasicHtmlEntities(
                obj.optJSONObject("responseData")?.optString("translatedText")?.trim().orEmpty()
            ).trim()
            if (match.isBlank() || match.contains("MYMEMORY WARNING", ignoreCase = true)) {
                if (match.contains("MYMEMORY WARNING", ignoreCase = true)) {
                    tripTranslationProviderCooldown("mymemory")
                }
                return@runCatching null
            }
            match
        }
    }.getOrNull()

    private fun translateViaAiEndpoint(
        clean: String,
        targetLang: String,
        apiKey: String,
        endpointUrl: String,
        model: String
    ): String? = runCatching {
        val url = endpointUrl.trim().ifBlank { "https://api.openai.com/v1/chat/completions" }
        val resolvedModel = model.trim().ifBlank { "gpt-4o-mini" }
        val targetName = languageDisplayName(targetLang)
        val payload = JSONObject().apply {
            put("model", resolvedModel)
            put("temperature", 0.2)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", "Translate movie/video subtitle dialogue accurately into $targetName. Keep natural tone and line breaks. Output ONLY the translated subtitle text without explanations or surrounding quotes.")
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", clean)
                })
            })
        }
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        translateClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val json = JSONObject(readBoundedString(resp.body, 512 * 1024))
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            content.takeIf { it.isNotBlank() }
        }
    }.getOrNull()
}
