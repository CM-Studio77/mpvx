package com.cmstudio.player.catalog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class CatalogMediaType { MOVIE, SERIES, ANIME }

data class ManifestCatalogSource(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val isEnabled: Boolean = true,
    val hasCatalog: Boolean = true,
    val hasStream: Boolean = false,
    val hasSubtitles: Boolean = false,
    val idPrefixes: List<String> = emptyList(),
    val isBuiltInMetadata: Boolean = false,
    val priority: Int = 0,
    val requiresAuth: Boolean = false
)

data class ManifestSubtitleOption(
    val id: String,
    val url: String,
    val lang: String,
    val sourceLabel: String = ""
)

data class ResolverHealthStatus(
    val sourceId: String,
    val isReachable: Boolean,
    val latencyMs: Long,
    val hasStream: Boolean = false,
    val error: String? = null
)

data class StreamResolutionResult(
    val streams: List<ManifestStreamOption>,
    val failuresBySource: Map<String, String> = emptyMap()
)

data class CatalogEpisode(
    val number: Int,
    val title: String,
    val overview: String,
    val stillUrl: String?,
    val runtime: String? = null
)

data class CatalogSeason(
    val number: Int,
    val episodes: List<CatalogEpisode> = emptyList()
)

data class CatalogMediaItem(
    val id: String,
    val providerId: String,
    val imdbId: String? = null,
    val type: CatalogMediaType,
    val title: String,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseYear: String? = null,
    val rating: String? = null,
    val duration: String? = null,
    val genres: List<String> = emptyList(),
    val catalogSourceId: String = "",
    val catalogType: String = "movie",
    val catalogId: String = "top",
    val catalogName: String = "Catalog",
    val seasons: List<CatalogSeason> = emptyList()
)

data class ManifestStreamOption(
    val url: String,
    val title: String,
    val rawName: String = "",
    val isDirectHttp: Boolean = false,
    val qualityRank: Int = 0,
    val seeders: Int = 0,
    val size: String? = null,
    val sourceLabel: String = "",
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val fileIdx: Int? = null,
    val headers: Map<String, String> = emptyMap()
)

data class ParsedManifestInfo(
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val manifestUrl: String,
    val hasCatalog: Boolean,
    val hasMeta: Boolean,
    val hasStream: Boolean,
    val hasSubtitles: Boolean = false,
    val idPrefixes: List<String> = emptyList(),
    val catalogCount: Int
)

/**
 * Clean, generic JSON `manifest.json` catalog & stream resolver engine.
 * Ships ONLY with public metadata catalogs (Cinemeta / Kitsu posters, synopses, seasons & episodes).
 * Zero third-party piracy indexers or unauthorized stream endpoints are bundled; users can paste
 * any `manifest.json` URL they own or are authorized to access.
 */
object ManifestCatalogEngine {

    private const val USER_AGENT = "MPVXPlayer/1.1"
    private const val CACHE_TTL_MS = 5 * 60 * 1000L
    private const val MANIFEST_TTL_MS = 30 * 60 * 1000L
    private const val RESOLVER_TIMEOUT_MS = 10_000L
    private const val MAX_JSON_BYTES = 8 * 1024 * 1024

    val DEFAULT_METADATA_SOURCES: List<ManifestCatalogSource> = listOf(
        ManifestCatalogSource(
            id = "cinemeta-movies",
            name = "Cinemeta Movies",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            isEnabled = true,
            hasCatalog = true,
            hasStream = false,
            isBuiltInMetadata = true
        ),
        ManifestCatalogSource(
            id = "cinemeta-series",
            name = "Cinemeta Series",
            manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
            isEnabled = true,
            hasCatalog = true,
            hasStream = false,
            isBuiltInMetadata = true
        ),
        ManifestCatalogSource(
            id = "kitsu-anime",
            name = "Kitsu Anime",
            manifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
            isEnabled = true,
            hasCatalog = true,
            hasStream = false,
            isBuiltInMetadata = true
        )
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12L, TimeUnit.SECONDS)
            .readTimeout(18L, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private data class CacheEntry(val timestampMs: Long, val items: List<CatalogMediaItem>)
    private data class ManifestCacheEntry(val timestampMs: Long, val json: JSONObject)

    private val catalogCache = ConcurrentHashMap<String, CacheEntry>()
    private val metaCache = ConcurrentHashMap<String, List<CatalogSeason>>()
    private val manifestCache = ConcurrentHashMap<String, ManifestCacheEntry>()

    fun clearCaches() {
        catalogCache.clear()
        metaCache.clear()
        manifestCache.clear()
    }

    /**
     * Normalizes pasted manifest URLs (supports `https://`, `http://`, and generic addon deep-link
     * schemes pointing to `/manifest.json`) and ensures the path ends in `/manifest.json`.
     */
    fun normalizeManifestUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        val withScheme = when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            Regex("^[a-z][a-z0-9+.-]*://").containsMatchIn(lower) &&
                lower.substringBefore('?').substringBefore('#').endsWith("/manifest.json") ->
                "https://" + trimmed.substringAfter("://")
            lower.contains("://") -> return null
            else -> "https://$trimmed"
        }
        val withoutFragment = withScheme.substringBefore('#').trim()
        val parsed = runCatching { java.net.URI(withoutFragment) }.getOrNull() ?: return null
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty() || !host.contains('.')) {
            if (host != "localhost" && !host.startsWith("127.") && !host.startsWith("192.168.")) {
                return null
            }
        }
        val noQuery = withoutFragment.substringBefore('?').trimEnd('/')
        val query = withoutFragment.substringAfter('?', "")
        val finalPath = if (noQuery.endsWith("/manifest.json", ignoreCase = true)) {
            noQuery
        } else {
            "$noQuery/manifest.json"
        }
        return if (query.isNotEmpty()) "$finalPath?$query" else finalPath
    }

    fun baseUrlFromManifest(manifestUrl: String): String {
        val noQuery = manifestUrl.trim().substringBefore('?').substringBefore('#').trimEnd('/')
        return noQuery
            .replace(Regex("/manifest\\.json$", RegexOption.IGNORE_CASE), "")
            .trimEnd('/')
    }

    fun serializeSources(sources: List<ManifestCatalogSource>): String {
        val arr = JSONArray()
        sources.forEach { src ->
            arr.put(
                JSONObject()
                    .put("id", src.id)
                    .put("name", src.name)
                    .put("manifestUrl", src.manifestUrl)
                    .put("isEnabled", src.isEnabled)
                    .put("hasCatalog", src.hasCatalog)
                    .put("hasStream", src.hasStream)
                    .put("hasSubtitles", src.hasSubtitles)
                    .put("idPrefixes", JSONArray(src.idPrefixes))
                    .put("isBuiltInMetadata", src.isBuiltInMetadata)
                    .put("priority", src.priority)
                    .put("requiresAuth", src.requiresAuth)
            )
        }
        return arr.toString()
    }

    fun deserializeSources(rawJson: String?): List<ManifestCatalogSource> {
        if (rawJson.isNullOrBlank()) return DEFAULT_METADATA_SOURCES
        return runCatching {
            val arr = JSONArray(rawJson)
            val list = ArrayList<ManifestCatalogSource>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("manifestUrl").trim()
                if (url.isBlank()) continue
                val prefixesArr = obj.optJSONArray("idPrefixes")
                val prefixes = buildList {
                    if (prefixesArr != null) {
                        for (p in 0 until prefixesArr.length()) {
                            val token = prefixesArr.optString(p).trim()
                            if (token.isNotEmpty()) add(token)
                        }
                    }
                }
                list += ManifestCatalogSource(
                    id = obj.optString("id").ifBlank { "src_${url.hashCode()}" },
                    name = obj.optString("name").ifBlank { "Custom Addon" },
                    manifestUrl = url,
                    isEnabled = obj.optBoolean("isEnabled", true),
                    hasCatalog = obj.optBoolean("hasCatalog", true),
                    hasStream = obj.optBoolean("hasStream", false),
                    hasSubtitles = obj.optBoolean("hasSubtitles", false),
                    idPrefixes = prefixes,
                    isBuiltInMetadata = obj.optBoolean("isBuiltInMetadata", false),
                    priority = obj.optInt("priority", i),
                    requiresAuth = obj.optBoolean("requiresAuth", false)
                )
            }
            if (list.isEmpty()) DEFAULT_METADATA_SOURCES else list.sortedBy { it.priority }
        }.getOrElse { DEFAULT_METADATA_SOURCES }
    }

    fun buildAuthHeaders(bearerToken: String?): Map<String, String> {
        val token = bearerToken?.trim().orEmpty()
        if (token.isEmpty()) return emptyMap()
        return mapOf("Authorization" to "Bearer $token")
    }

    fun codecQualityBonus(option: ManifestStreamOption): Int {
        var bonus = 0
        val v = option.videoCodec?.uppercase(Locale.ROOT).orEmpty()
        val a = option.audioCodec?.uppercase(Locale.ROOT).orEmpty()
        if ("DV" in v || "HDR10+" in v) bonus += 4
        else if ("HDR" in v) bonus += 3
        if ("AV1" in v || "HEVC" in v || "H.265" in v || "X265" in v) bonus += 1
        if ("ATMOS" in a || "TRUEHD" in a || "DTS-HD" in a) bonus += 2
        else if ("EAC3" in a || "DDP" in a || "DTS" in a) bonus += 1
        return bonus
    }

    fun rankStreams(
        streams: List<ManifestStreamOption>,
        sourcePriorityByName: Map<String, Int> = emptyMap()
    ): List<ManifestStreamOption> =
        streams.distinctBy { it.url }
            .sortedWith(
                compareByDescending<ManifestStreamOption> { it.isDirectHttp }
                    .thenByDescending { it.qualityRank }
                    .thenByDescending { codecQualityBonus(it) }
                    .thenByDescending { it.seeders }
                    .thenBy { sourcePriorityByName[it.sourceLabel] ?: Int.MAX_VALUE }
            )

    suspend fun pingManifest(
        source: ManifestCatalogSource,
        bearerToken: String? = null
    ): ResolverHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val res = withTimeoutOrNull(RESOLVER_TIMEOUT_MS) {
                fetchJsonObject(source.manifestUrl, bearerToken)
            } ?: return@withContext ResolverHealthStatus(
                sourceId = source.id,
                isReachable = false,
                latencyMs = System.currentTimeMillis() - start,
                error = "Timed out (${RESOLVER_TIMEOUT_MS / 1000}s)"
            )
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val resourcesArr = res.optJSONArray("resources") ?: JSONArray()
            var hasStream = false
            for (i in 0 until resourcesArr.length()) {
                val entry = resourcesArr.opt(i)
                val name = when (entry) {
                    is String -> entry.lowercase(Locale.ROOT)
                    is JSONObject -> entry.optString("name").lowercase(Locale.ROOT)
                    else -> ""
                }
                if (name == "stream") hasStream = true
            }
            ResolverHealthStatus(
                sourceId = source.id,
                isReachable = true,
                latencyMs = latency,
                hasStream = hasStream
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            ResolverHealthStatus(
                sourceId = source.id,
                isReachable = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                error = t.message?.take(80) ?: "Unreachable"
            )
        }
    }

    suspend fun inspectManifest(
        rawUrl: String,
        bearerToken: String? = null
    ): Result<ParsedManifestInfo> = withContext(Dispatchers.IO) {
        val normalized = normalizeManifestUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid https://.../manifest.json URL"))
        runCatching {
            val obj = fetchJsonObject(normalized, bearerToken)
            manifestCache[normalized] = ManifestCacheEntry(System.currentTimeMillis(), obj)
            val resourcesArr = obj.optJSONArray("resources") ?: JSONArray()
            var hasCatalog = false
            var hasMeta = false
            var hasStream = false
            var hasSubtitles = false
            for (i in 0 until resourcesArr.length()) {
                val entry = resourcesArr.opt(i)
                val resName = when (entry) {
                    is String -> entry.lowercase(Locale.ROOT)
                    is JSONObject -> entry.optString("name").lowercase(Locale.ROOT)
                    else -> ""
                }
                when (resName) {
                    "catalog" -> hasCatalog = true
                    "meta" -> hasMeta = true
                    "stream" -> hasStream = true
                    "subtitles" -> hasSubtitles = true
                }
            }
            val prefixesArr = obj.optJSONArray("idPrefixes")
            val idPrefixes = buildList {
                if (prefixesArr != null) {
                    for (i in 0 until prefixesArr.length()) {
                        val token = prefixesArr.optString(i).trim()
                        if (token.isNotEmpty()) add(token)
                    }
                }
            }
            val catalogsArr = obj.optJSONArray("catalogs") ?: JSONArray()
            if (catalogsArr.length() > 0) hasCatalog = true
            val id = obj.optString("id").trim().ifBlank { "addon_${normalized.hashCode().toUInt()}" }
            val name = obj.optString("name").trim().ifBlank { "Manifest Addon" }
            val description = obj.optString("description").trim()
            val version = obj.optString("version").trim()
            ParsedManifestInfo(
                id = id,
                name = name,
                description = description,
                version = version,
                manifestUrl = normalized,
                hasCatalog = hasCatalog,
                hasMeta = hasMeta,
                hasStream = hasStream,
                hasSubtitles = hasSubtitles,
                idPrefixes = idPrefixes,
                catalogCount = catalogsArr.length()
            )
        }
    }

    val GLOBAL_CURATED_TABS: List<String> = listOf("Latest Releases", "Top Rated")

    @Deprecated("Use GLOBAL_CURATED_TABS instead")
    val REGIONAL_DISCOVER_TABS: List<String> = GLOBAL_CURATED_TABS

    fun matchesCuratedSection(item: CatalogMediaItem, section: String): Boolean {
        val yr = item.releaseYear?.toIntOrNull() ?: 0
        val r = item.rating?.toDoubleOrNull() ?: 0.0
        return when (section) {
            "Latest Releases" -> yr >= 2023 ||
                item.catalogName.contains("Latest", ignoreCase = true) ||
                item.catalogName.contains("Trending", ignoreCase = true)
            "Top Rated" -> r >= 8.0 ||
                item.catalogName.contains("Top", ignoreCase = true) ||
                item.catalogName.contains("Popular", ignoreCase = true)
            else -> true
        }
    }

    @Deprecated("Use matchesCuratedSection instead")
    fun matchesRegionalSection(item: CatalogMediaItem, section: String): Boolean =
        matchesCuratedSection(item, section)

    /**
     * Fetches public metadata catalog entries for global curated Discover sections (Latest Releases,
     * Top Rated) using enabled metadata catalog sources (cached for 5 minutes).
     */
    suspend fun fetchCuratedCatalogItems(
        sources: List<ManifestCatalogSource>,
        section: String,
        forceRefresh: Boolean = false
    ): List<CatalogMediaItem> = withContext(Dispatchers.IO) {
        val activeCatalogs = sources.filter { it.isEnabled && it.hasCatalog }
        if (activeCatalogs.isEmpty()) return@withContext emptyList()
        val cacheKey = "CURATED::${activeCatalogs.joinToString("|") { it.id }}::$section"
        if (!forceRefresh) {
            catalogCache[cacheKey]?.let { entry ->
                if (System.currentTimeMillis() - entry.timestampMs < CACHE_TTL_MS) {
                    return@withContext entry.items
                }
            }
        }
        val baseItems = fetchCatalogItems(activeCatalogs, query = "", page = 1, forceRefresh = forceRefresh)
        val sorted = when (section) {
            "Latest Releases" -> baseItems.sortedByDescending { it.releaseYear?.toIntOrNull() ?: 0 }
            "Top Rated" -> baseItems.sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
            else -> baseItems
        }
        val labeled = sorted.map { it.copy(catalogName = section) }
        if (labeled.isNotEmpty()) {
            catalogCache[cacheKey] = CacheEntry(System.currentTimeMillis(), labeled)
        }
        labeled
    }

    @Deprecated("Use fetchCuratedCatalogItems instead")
    suspend fun fetchRegionalCatalogItems(
        sources: List<ManifestCatalogSource>,
        section: String,
        forceRefresh: Boolean = false
    ): List<CatalogMediaItem> = fetchCuratedCatalogItems(sources, section, forceRefresh)

    suspend fun fetchCatalogItems(
        sources: List<ManifestCatalogSource>,
        query: String = "",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): List<CatalogMediaItem> = withContext(Dispatchers.IO) {
        val activeSources = sources.filter { it.isEnabled && it.hasCatalog }
        if (activeSources.isEmpty()) return@withContext emptyList()
        val trimmedQuery = query.trim()
        val cacheKey = "${activeSources.joinToString("|") { it.id }}::$trimmedQuery::$page"
        if (!forceRefresh) {
            catalogCache[cacheKey]?.let { entry ->
                if (System.currentTimeMillis() - entry.timestampMs < CACHE_TTL_MS) {
                    return@withContext entry.items
                }
            }
        }
        val combined = coroutineScope {
            activeSources.map { src ->
                async {
                    runCatching { loadSourceCatalog(src, trimmedQuery, page) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { "${it.catalogSourceId}|${it.catalogId}|${it.providerId}" }
        if (combined.isNotEmpty()) {
            catalogCache[cacheKey] = CacheEntry(System.currentTimeMillis(), combined)
        }
        combined
    }

    private suspend fun loadSourceCatalog(
        source: ManifestCatalogSource,
        query: String,
        page: Int
    ): List<CatalogMediaItem> {
        // Fast direct endpoints for built-in public metadata catalogs
        return when (source.id) {
            "cinemeta-movies" -> loadBuiltInEndpoint(
                source = source,
                type = "movie",
                catalogId = "top",
                catalogName = "Trending Movies",
                query = query,
                page = page
            )
            "cinemeta-series" -> loadBuiltInEndpoint(
                source = source,
                type = "series",
                catalogId = "top",
                catalogName = "Popular Series",
                query = query,
                page = page
            )
            "kitsu-anime" -> loadBuiltInEndpoint(
                source = source,
                type = "anime",
                catalogId = "kitsu-anime-popular",
                catalogName = "Top Anime",
                query = query,
                page = page
            )
            else -> loadGenericManifestCatalogs(source, query, page)
        }
    }

    private suspend fun loadBuiltInEndpoint(
        source: ManifestCatalogSource,
        type: String,
        catalogId: String,
        catalogName: String,
        query: String,
        page: Int
    ): List<CatalogMediaItem> {
        val base = baseUrlFromManifest(source.manifestUrl)
        val suffix = buildString {
            if (page > 1) append("/skip=${(page - 1) * 30}")
            if (query.isNotBlank()) append("/search=${encodeSegment(query)}")
        }
        val url = "$base/catalog/$type/$catalogId$suffix.json"
        val payload = fetchJsonObject(url)
        return parseMetaList(
            metas = payload.optJSONArray("metas"),
            source = source,
            fallbackType = type,
            catalogId = catalogId,
            catalogName = catalogName
        )
    }

    private suspend fun loadGenericManifestCatalogs(
        source: ManifestCatalogSource,
        query: String,
        page: Int
    ): List<CatalogMediaItem> {
        val now = System.currentTimeMillis()
        val manifest = manifestCache[source.manifestUrl]
            ?.takeIf { now - it.timestampMs < MANIFEST_TTL_MS }
            ?.json
            ?: fetchJsonObject(source.manifestUrl).also {
                manifestCache[source.manifestUrl] = ManifestCacheEntry(now, it)
            }
        val catalogs = manifest.optJSONArray("catalogs") ?: return emptyList()
        val base = baseUrlFromManifest(source.manifestUrl)
        val cap = catalogs.length().coerceAtMost(8)
        return coroutineScope {
            (0 until cap).map { idx ->
                async {
                    val cat = catalogs.optJSONObject(idx) ?: return@async emptyList()
                    val type = cat.optString("type").trim().ifBlank { return@async emptyList() }
                    val id = cat.optString("id").trim().ifBlank { return@async emptyList() }
                    val name = cat.optString("name").trim().ifBlank { source.name }
                    val extraArr = cat.optJSONArray("extra") ?: JSONArray()
                    var supportsSearch = false
                    var requiresExtra = false
                    for (e in 0 until extraArr.length()) {
                        val extraObj = extraArr.optJSONObject(e) ?: continue
                        val eName = extraObj.optString("name").lowercase(Locale.ROOT)
                        if (eName == "search") supportsSearch = true
                        if (extraObj.optBoolean("isRequired", false) && eName != "search") requiresExtra = true
                    }
                    if (requiresExtra && query.isBlank()) return@async emptyList()
                    if (query.isNotBlank() && !supportsSearch) return@async emptyList()
                    val suffix = buildString {
                        if (page > 1) append("/skip=${(page - 1) * 30}")
                        if (query.isNotBlank()) append("/search=${encodeSegment(query)}")
                    }
                    runCatching {
                        val payload = fetchJsonObject("$base/catalog/$type/$id$suffix.json")
                        parseMetaList(payload.optJSONArray("metas"), source, type, id, name)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
    }

    private fun parseMetaList(
        metas: JSONArray?,
        source: ManifestCatalogSource,
        fallbackType: String,
        catalogId: String,
        catalogName: String
    ): List<CatalogMediaItem> {
        if (metas == null) return emptyList()
        val items = ArrayList<CatalogMediaItem>(metas.length())
        for (i in 0 until metas.length()) {
            val obj = metas.optJSONObject(i) ?: continue
            val providerId = obj.optString("id").trim()
                .ifBlank { obj.optString("kitsu_id").trim() }
                .ifBlank { obj.optString("imdb_id").trim() }
            if (providerId.isEmpty()) continue
            val rawType = obj.optString("type").trim().lowercase(Locale.ROOT).ifBlank { fallbackType.lowercase(Locale.ROOT) }
            val mediaType = when {
                source.id == "kitsu-anime" || rawType == "anime" -> CatalogMediaType.ANIME
                rawType == "series" || rawType == "tv" -> CatalogMediaType.SERIES
                else -> CatalogMediaType.MOVIE
            }
            val genres = buildList {
                val arr = obj.optJSONArray("genres") ?: obj.optJSONArray("genre")
                if (arr != null) {
                    for (g in 0 until arr.length()) {
                        val txt = arr.optString(g).trim()
                        if (txt.isNotEmpty()) add(txt)
                    }
                } else {
                    val str = obj.optString("genre").trim()
                    if (str.isNotEmpty()) addAll(str.split(",").map { it.trim() }.filter { it.isNotEmpty() })
                }
            }
            items += CatalogMediaItem(
                id = "${source.id}_${catalogId}_$providerId",
                providerId = providerId,
                imdbId = obj.optString("imdb_id").trim().takeIf { it.isNotEmpty() }
                    ?: providerId.takeIf { it.startsWith("tt") },
                type = mediaType,
                title = obj.optString("name").trim().ifBlank { "Untitled" },
                overview = obj.optString("description").trim(),
                posterUrl = obj.optString("poster").trim().takeIf { it.startsWith("http") },
                backdropUrl = obj.optString("background").trim().takeIf { it.startsWith("http") },
                releaseYear = obj.optString("releaseInfo").trim().takeIf { it.isNotEmpty() }
                    ?: obj.optString("year").trim().takeIf { it.isNotEmpty() },
                rating = obj.optString("imdbRating").trim().takeIf { it.isNotEmpty() && it != "null" },
                duration = obj.optString("runtime").trim().takeIf { it.isNotEmpty() && it != "null" },
                genres = genres,
                catalogSourceId = source.id,
                catalogType = rawType,
                catalogId = catalogId,
                catalogName = catalogName
            )
        }
        return items
    }

    suspend fun fetchSeriesSeasons(
        item: CatalogMediaItem,
        sources: List<ManifestCatalogSource>
    ): List<CatalogSeason> = withContext(Dispatchers.IO) {
        if (item.type == CatalogMediaType.MOVIE) return@withContext emptyList()
        metaCache[item.providerId]?.let { return@withContext it }
        val matchingSource = sources.firstOrNull { it.id == item.catalogSourceId }
        val base = when {
            item.catalogSourceId == "kitsu-anime" -> "https://anime-kitsu.strem.fun"
            matchingSource != null -> baseUrlFromManifest(matchingSource.manifestUrl)
            else -> "https://v3-cinemeta.strem.io"
        }
        val metaType = item.catalogType.ifBlank { if (item.type == CatalogMediaType.ANIME) "anime" else "series" }
        val url = "$base/meta/$metaType/${encodeSegment(item.providerId)}.json"
        val seasons = runCatching {
            val payload = fetchJsonObject(url)
            val videos = payload.optJSONObject("meta")?.optJSONArray("videos") ?: return@runCatching emptyList()
            val grouped = linkedMapOf<Int, MutableList<CatalogEpisode>>()
            for (i in 0 until videos.length()) {
                val v = videos.optJSONObject(i) ?: continue
                val seasonNum = v.optInt("season", 1).coerceAtLeast(1)
                val epNum = v.optInt("episode", v.optInt("number", i + 1)).coerceAtLeast(1)
                val epTitle = v.optString("name").trim().ifBlank { v.optString("title").trim().ifBlank { "Episode $epNum" } }
                val epOverview = v.optString("overview").trim().ifBlank { v.optString("description").trim() }
                val thumb = v.optString("thumbnail").trim().takeIf { it.startsWith("http") }
                val runtime = v.optString("runtime").trim().takeIf { it.isNotEmpty() && it != "null" }
                grouped.getOrPut(seasonNum) { mutableListOf() } += CatalogEpisode(
                    number = epNum,
                    title = epTitle,
                    overview = epOverview,
                    stillUrl = thumb,
                    runtime = runtime
                )
            }
            grouped.entries.sortedBy { it.key }.map { (s, eps) ->
                CatalogSeason(s, eps.sortedBy { it.number }.distinctBy { it.number })
            }
        }.getOrDefault(emptyList())
        if (seasons.isNotEmpty()) metaCache[item.providerId] = seasons
        seasons
    }

    suspend fun resolveStreams(
        item: CatalogMediaItem,
        resolvers: List<ManifestCatalogSource>,
        season: Int? = null,
        episode: Int? = null,
        bearerTokenProvider: (ManifestCatalogSource) -> String? = { null }
    ): List<ManifestStreamOption> =
        resolveStreamsDetailed(
            item = item,
            resolvers = resolvers,
            season = season,
            episode = episode,
            bearerTokenProvider = bearerTokenProvider
        ).streams

    fun matchesIdPrefixes(source: ManifestCatalogSource, mediaId: String): Boolean {
        if (source.idPrefixes.isEmpty()) return true
        return source.idPrefixes.any { prefix -> prefix.isNotBlank() && mediaId.startsWith(prefix) }
    }

    suspend fun resolveStreamsDetailed(
        item: CatalogMediaItem,
        resolvers: List<ManifestCatalogSource>,
        season: Int? = null,
        episode: Int? = null,
        bearerTokenProvider: (ManifestCatalogSource) -> String? = { null }
    ): StreamResolutionResult = withContext(Dispatchers.IO) {
        val rawId = item.imdbId?.takeIf { it.isNotBlank() } ?: item.providerId
        val reqId = if (item.type != CatalogMediaType.MOVIE && season != null && episode != null) {
            "$rawId:$season:$episode"
        } else {
            rawId
        }
        val activeResolvers = resolvers
            .filter { it.isEnabled && it.hasStream && matchesIdPrefixes(it, reqId) }
            .sortedBy { it.priority }
        if (activeResolvers.isEmpty()) return@withContext StreamResolutionResult(emptyList())
        val streamType = when {
            item.type == CatalogMediaType.ANIME -> "anime"
            item.type == CatalogMediaType.SERIES -> "series"
            else -> "movie"
        }
        val failures = ConcurrentHashMap<String, String>()
        val priorityByName = activeResolvers.associate { it.name to it.priority }
        val collected = coroutineScope {
            activeResolvers.map { src ->
                async {
                    try {
                        val base = baseUrlFromManifest(src.manifestUrl)
                        val url = "$base/stream/$streamType/${encodeSegment(reqId)}.json"
                        val token = bearerTokenProvider(src)
                        val payload = withTimeoutOrNull(RESOLVER_TIMEOUT_MS) {
                            fetchJsonObject(url, token)
                        } ?: throw IOException("Timed out")
                        parseStreamOptions(payload.optJSONArray("streams"), src.name)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        failures[src.name] = t.message?.take(64) ?: "Failed"
                        emptyList()
                    }
                }
            }.awaitAll().flatten()
        }
        StreamResolutionResult(
            streams = rankStreams(collected, priorityByName),
            failuresBySource = failures.toMap()
        )
    }

    fun parseSubtitleOptions(subsArr: JSONArray?, fallbackSourceName: String): List<ManifestSubtitleOption> {
        if (subsArr == null) return emptyList()
        val out = ArrayList<ManifestSubtitleOption>(subsArr.length())
        for (i in 0 until subsArr.length()) {
            val obj = subsArr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) continue
            val id = obj.optString("id").trim().ifBlank { "sub_${i}_${url.hashCode()}" }
            val lang = obj.optString("lang").trim().ifBlank { "und" }
            out += ManifestSubtitleOption(
                id = id,
                url = url,
                lang = lang,
                sourceLabel = fallbackSourceName
            )
        }
        return out
    }

    suspend fun resolveSubtitles(
        item: CatalogMediaItem,
        sources: List<ManifestCatalogSource>,
        season: Int? = null,
        episode: Int? = null,
        bearerTokenProvider: (ManifestCatalogSource) -> String? = { null }
    ): List<ManifestSubtitleOption> = withContext(Dispatchers.IO) {
        val rawId = item.imdbId?.takeIf { it.isNotBlank() } ?: item.providerId
        val reqId = if (item.type != CatalogMediaType.MOVIE && season != null && episode != null) {
            "$rawId:$season:$episode"
        } else {
            rawId
        }
        val activeSubSources = sources
            .filter { it.isEnabled && it.hasSubtitles && matchesIdPrefixes(it, reqId) }
            .sortedBy { it.priority }
        if (activeSubSources.isEmpty()) return@withContext emptyList()
        val subType = when {
            item.type == CatalogMediaType.ANIME -> "anime"
            item.type == CatalogMediaType.SERIES -> "series"
            else -> "movie"
        }
        coroutineScope {
            activeSubSources.map { src ->
                async {
                    runCatching {
                        val base = baseUrlFromManifest(src.manifestUrl)
                        val url = "$base/subtitles/$subType/${encodeSegment(reqId)}.json"
                        val payload = withTimeoutOrNull(RESOLVER_TIMEOUT_MS) {
                            fetchJsonObject(url, bearerTokenProvider(src))
                        } ?: return@async emptyList()
                        parseSubtitleOptions(payload.optJSONArray("subtitles"), src.name)
                    }.onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.url }
        }
    }

    fun parseStreamOptions(streamsArr: JSONArray?, fallbackSourceName: String): List<ManifestStreamOption> {
        if (streamsArr == null) return emptyList()
        val out = ArrayList<ManifestStreamOption>(streamsArr.length())
        for (i in 0 until streamsArr.length()) {
            val obj = streamsArr.optJSONObject(i) ?: continue
            val rawName = obj.optString("name").trim()
            val rawTitle = obj.optString("title").trim()
                .ifBlank { obj.optString("description").trim() }
                .ifBlank { rawName.ifBlank { "Stream" } }
            val infoHash = obj.optString("infoHash").trim()
            val directUrl = obj.optString("url").trim()
                .ifBlank { obj.optString("externalUrl").trim() }
                .ifBlank { obj.optString("magnet").trim() }

            val finalUrl = when {
                directUrl.startsWith("http://", true) ||
                    directUrl.startsWith("https://", true) ||
                    directUrl.startsWith("magnet:", true) -> directUrl
                infoHash.isNotEmpty() -> buildMagnetFromInfoHash(infoHash, obj.optJSONArray("sources"), rawTitle)
                else -> ""
            }
            if (finalUrl.isEmpty() || isStaticImageUrl(finalUrl)) continue
            val isHttp = finalUrl.startsWith("http://", true) || finalUrl.startsWith("https://", true)
            val metaText = "$rawName $rawTitle"
            val seeders = obj.optInt("seeders", -1).takeIf { it >= 0 }
                ?: Regex("(?:👤|👥|S:)\\s*(\\d+)", RegexOption.IGNORE_CASE).find(metaText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: 0
            val size = obj.optString("size").trim().takeIf { it.isNotEmpty() }
                ?: Regex("([0-9]+(?:\\.[0-9]+)?\\s*(?:TB|GB|MB))", RegexOption.IGNORE_CASE).find(metaText)?.groupValues?.getOrNull(1)
            val vCodec = extractCodecHint(metaText, listOf("AV1", "HEVC", "H.265", "x265", "H.264", "x264", "HDR10+", "HDR", "DV", "10bit"))
            val aCodec = extractCodecHint(metaText, listOf("Atmos", "TrueHD", "DTS-HD", "DTS", "EAC3", "DDP", "AC3", "AAC", "Opus", "FLAC"))
            val headers = buildMap<String, String> {
                val proxyHeaders = obj.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")
                if (proxyHeaders != null) {
                    val keys = proxyHeaders.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = proxyHeaders.optString(k).trim()
                        if (k.isNotBlank() && v.isNotEmpty()) put(k, v)
                    }
                }
            }
            out += ManifestStreamOption(
                url = finalUrl,
                title = rawTitle.replace("\n", " • ").take(140),
                rawName = rawName.replace("\n", " ").take(48),
                isDirectHttp = isHttp,
                qualityRank = detectQualityRank("$metaText $finalUrl"),
                seeders = seeders,
                size = size,
                sourceLabel = fallbackSourceName,
                videoCodec = vCodec,
                audioCodec = aCodec,
                fileIdx = if (obj.has("fileIdx")) obj.optInt("fileIdx", -1).takeIf { it >= 0 } else null,
                headers = headers
            )
        }
        return out
    }

    private fun buildMagnetFromInfoHash(hash: String, sourcesArr: JSONArray?, name: String): String {
        val cleanHash = hash.trim().lowercase(Locale.ROOT)
        val sb = StringBuilder("magnet:?xt=urn:btih:").append(cleanHash)
        if (name.isNotBlank()) {
            val shortDn = name.lineSequence().firstOrNull()?.trim()?.take(80).orEmpty()
            if (shortDn.isNotEmpty()) sb.append("&dn=").append(URLEncoder.encode(shortDn, "UTF-8"))
        }
        if (sourcesArr != null) {
            for (i in 0 until sourcesArr.length().coerceAtMost(8)) {
                val tr = sourcesArr.optString(i).trim()
                if (tr.startsWith("tracker:")) {
                    sb.append("&tr=").append(URLEncoder.encode(tr.removePrefix("tracker:"), "UTF-8"))
                }
            }
        }
        return sb.toString()
    }

    private fun isStaticImageUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return clean.endsWith(".jpg") || clean.endsWith(".jpeg") || clean.endsWith(".png") ||
            clean.endsWith(".gif") || clean.endsWith(".webp") || clean.endsWith(".avif")
    }

    private fun extractCodecHint(text: String, tokens: List<String>): String? {
        return tokens.firstOrNull { tok -> text.contains(tok, ignoreCase = true) }
    }

    fun detectQualityRank(text: String): Int {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            "2160p" in lower || "4k" in lower || "uhd" in lower -> 2160
            "1440p" in lower || "2k" in lower -> 1440
            "1080p" in lower || "fhd" in lower -> 1080
            "720p" in lower || "hd" in lower -> 720
            "480p" in lower || "sd" in lower -> 480
            else -> 0
        }
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private suspend fun fetchJsonObject(
        url: String,
        bearerToken: String? = null
    ): JSONObject {
        val authHeaders = buildAuthHeaders(bearerToken)
        var attempt = 0
        while (true) {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
            authHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
            val req = reqBuilder.get().build()
            val bodyOrNull = try {
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 429 && attempt < 2) {
                        null
                    } else if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}")
                    } else {
                        val contentLen = resp.body.contentLength()
                        if (contentLen > MAX_JSON_BYTES) throw IOException("Response too large")
                        resp.body.string()
                    }
                }
            } catch (e: IOException) {
                throw e
            }
            if (bodyOrNull != null) {
                return JSONObject(bodyOrNull)
            }
            delay(450L shl attempt)
            attempt++
        }
    }
}
