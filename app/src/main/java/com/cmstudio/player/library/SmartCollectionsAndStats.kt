package com.cmstudio.player.library

import com.cmstudio.player.PlaybackHistoryEntry
import com.cmstudio.player.ui.model.MediaVideoItem
import java.io.File
import java.util.Locale

data class SmartMediaEntry(
    val id: String,
    val title: String,
    val progress: Float = 0f,
    val isWatched: Boolean = false,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateAddedTimestamp: Long = 0L,
    val resolutionLabel: String = "",
    val fileNameWithExt: String = title
)

data class SmartHistoryEntry(
    val uriString: String,
    val title: String,
    val mimeType: String = "video/mp4",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val played: Boolean = false
)

private fun MediaVideoItem.toSmartEntry() = SmartMediaEntry(
    id = id,
    title = title,
    progress = progress,
    isWatched = isWatched,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAddedTimestamp = dateAddedTimestamp,
    resolutionLabel = resolutionLabel,
    fileNameWithExt = fileNameWithExt
)

private fun PlaybackHistoryEntry.toSmartHistory() = SmartHistoryEntry(
    uriString = uri.toString(),
    title = title,
    mimeType = mimeType,
    positionMs = positionMs,
    durationMs = durationMs,
    lastPlayedAtMs = lastPlayedAtMs,
    played = played
)

enum class SmartCollectionType(val id: String, val title: String, val subtitle: String) {
    UNWATCHED("UNWATCHED", "Unwatched", "Videos you haven't started or finished yet"),
    RECENTLY_ADDED("RECENTLY_ADDED", "Recently Added", "Newest additions to your local library"),
    RECENTLY_PLAYED("RECENTLY_PLAYED", "Recently Played", "Latest watched videos & streams"),
    PARTIALLY_WATCHED("PARTIALLY_WATCHED", "Partially Watched", "In-progress videos ready to resume"),
    COMPLETED("COMPLETED", "Completed", "Videos marked as watched"),
    LONG_VIDEOS("LONG_VIDEOS", "Long Videos", "20 minutes or longer"),
    SHORT_VIDEOS("SHORT_VIDEOS", "Short Videos", "Under 5 minutes")
}

enum class QualityFilterGroup {
    ALL,
    RESOLUTION,
    CODEC_HDR,
    FORMAT
}

enum class MediaQualityFilterType(
    val id: String,
    val label: String,
    val group: QualityFilterGroup
) {
    ALL("ALL", "All", QualityFilterGroup.ALL),
    UHD_8K("UHD_8K", "8K", QualityFilterGroup.RESOLUTION),
    UHD_4K("UHD_4K", "4K UHD", QualityFilterGroup.RESOLUTION),
    QHD_2K("QHD_2K", "2K / QHD", QualityFilterGroup.RESOLUTION),
    FHD_1080P("FHD_1080P", "1080p", QualityFilterGroup.RESOLUTION),
    HD_720P("HD_720P", "720p", QualityFilterGroup.RESOLUTION),
    SD_480P("SD_480P", "480p / SD", QualityFilterGroup.RESOLUTION),
    HDR("HDR", "HDR / DV", QualityFilterGroup.CODEC_HDR),
    HEVC("HEVC", "HEVC / H.265", QualityFilterGroup.CODEC_HDR),
    AV1("AV1", "AV1", QualityFilterGroup.CODEC_HDR),
    MKV("MKV", "MKV", QualityFilterGroup.FORMAT),
    MP4("MP4", "MP4", QualityFilterGroup.FORMAT),
    WEBM("WEBM", "WebM", QualityFilterGroup.FORMAT),
    AVI("AVI", "AVI", QualityFilterGroup.FORMAT),
    MOV("MOV", "MOV", QualityFilterGroup.FORMAT)
}

data class DailyWatchStat(
    val dayLabel: String,
    val minutes: Int
)

data class WatchStatisticsSummary(
    val totalWatchTimeMs: Long,
    val videosPlayedCount: Int,
    val completedCount: Int,
    val weeklyWatchTimeMs: Long,
    val monthlyWatchTimeMs: Long,
    val mostPlayed: List<PlaybackHistoryEntry>,
    val recentlyWatched: List<PlaybackHistoryEntry>,
    val dailyBreakdown: List<DailyWatchStat>
)

data class LibraryHealthSummary(
    val totalIndexedVideos: Int,
    val totalHistoryEntries: Int,
    val missingFileEntries: List<PlaybackHistoryEntry>,
    val zeroDurationCount: Int,
    val duplicatePathCount: Int
) {
    val isHealthy: Boolean get() = missingFileEntries.isEmpty() && duplicatePathCount == 0
}

object SmartCollectionsAndStats {

    private const val LONG_VIDEO_MIN_MS = 20L * 60L * 1000L
    private const val SHORT_VIDEO_MAX_MS = 5L * 60L * 1000L
    private const val DAY_MS = 24L * 3600L * 1000L

    fun resolveSmartCollection(
        type: SmartCollectionType,
        videos: List<MediaVideoItem>,
        history: List<PlaybackHistoryEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): List<MediaVideoItem> {
        val seedMap = videos.associateBy { it.id }
        val selectedIds = resolveSmartCollectionIds(
            type = type,
            entries = videos.map { it.toSmartEntry() },
            history = history.map { it.toSmartHistory() },
            nowMs = nowMs
        )
        return selectedIds.mapNotNull { seedMap[it] }
    }

    internal fun resolveSmartCollectionIds(
        type: SmartCollectionType,
        entries: List<SmartMediaEntry>,
        history: List<SmartHistoryEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val recentThresholdMs = nowMs - 14L * DAY_MS
        val selected = when (type) {
            SmartCollectionType.UNWATCHED ->
                entries.filter { !it.isWatched && it.progress <= 0.02f }
            SmartCollectionType.RECENTLY_ADDED ->
                entries.filter { it.dateAddedTimestamp >= recentThresholdMs || entries.size <= 20 }
                    .sortedByDescending { it.dateAddedTimestamp }
                    .take(50)
            SmartCollectionType.RECENTLY_PLAYED -> {
                val byUri = entries.associateBy { it.id }
                history.asSequence()
                    .filter { !it.mimeType.startsWith("audio/", ignoreCase = true) }
                    .mapNotNull { entry -> byUri[entry.uriString] }
                    .distinctBy { it.id }
                    .take(50)
                    .toList()
            }
            SmartCollectionType.PARTIALLY_WATCHED ->
                entries.filter { !it.isWatched && it.progress > 0.02f }
                    .sortedByDescending { it.progress }
            SmartCollectionType.COMPLETED ->
                entries.filter { it.isWatched }
            SmartCollectionType.LONG_VIDEOS ->
                entries.filter { it.durationMs >= LONG_VIDEO_MIN_MS }
                    .sortedByDescending { it.durationMs }
            SmartCollectionType.SHORT_VIDEOS ->
                entries.filter { it.durationMs in 1L until SHORT_VIDEO_MAX_MS }
                    .sortedBy { it.durationMs }
        }
        return selected.map { it.id }
    }

    fun parseQualityFilters(raw: String): Set<MediaQualityFilterType> {
        val tokens = raw.split(",")
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it != MediaQualityFilterType.ALL.id }
        if (tokens.isEmpty()) return emptySet()
        return tokens.mapNotNull { id ->
            MediaQualityFilterType.entries.firstOrNull { it.id == id && it != MediaQualityFilterType.ALL }
        }.toCollection(linkedSetOf())
    }

    fun serializeQualityFilters(filters: Set<MediaQualityFilterType>): String {
        val clean = filters.filterNot { it == MediaQualityFilterType.ALL }
        if (clean.isEmpty()) return MediaQualityFilterType.ALL.id
        return clean.joinToString(",") { it.id }
    }

    fun toggleQualityFilter(
        current: Set<MediaQualityFilterType>,
        clicked: MediaQualityFilterType
    ): Set<MediaQualityFilterType> {
        if (clicked == MediaQualityFilterType.ALL) return emptySet()
        val next = current.filterNot { it == MediaQualityFilterType.ALL }.toCollection(linkedSetOf())
        if (!next.add(clicked)) next.remove(clicked)
        return next
    }

    fun matchesQualityFilter(
        resolutionLabel: String,
        fileNameWithExt: String,
        filter: MediaQualityFilterType
    ): Boolean {
        val res = resolutionLabel.trim().lowercase(Locale.ROOT)
        val name = fileNameWithExt.trim().lowercase(Locale.ROOT)
        return when (filter) {
            MediaQualityFilterType.ALL -> true
            MediaQualityFilterType.UHD_8K ->
                res.contains("8k") || res.contains("4320") ||
                    name.contains("4320p") || name.contains("8k")
            MediaQualityFilterType.UHD_4K ->
                res.contains("4k") || res.contains("2160") || res.contains("uhd") ||
                    name.contains("2160") || name.contains("4k") || name.contains("uhd")
            MediaQualityFilterType.QHD_2K ->
                res.contains("2k") || res.contains("qhd") || res.contains("1440") ||
                    name.contains("1440") || name.contains("2k") || name.contains("qhd")
            MediaQualityFilterType.FHD_1080P ->
                res.contains("1080") || res.contains("fhd") || name.contains("1080")
            MediaQualityFilterType.HD_720P ->
                res.contains("720") || name.contains("720")
            MediaQualityFilterType.SD_480P ->
                res.contains("480") || res.contains("360") || res.contains("sd") ||
                    name.contains("480p") || name.contains("360p") || name.contains("dvdrip")
            MediaQualityFilterType.HDR ->
                res.contains("hdr") || res.contains("dv") || res.contains("dolby") ||
                    name.contains("hdr10") || name.contains("hdr") ||
                    Regex("(?i)(?:^|[ ._\\-\\[])(dv|dovi|dolby[ ._-]*vision)(?:[ ._\\-\\]]|$)").containsMatchIn(name)
            MediaQualityFilterType.HEVC ->
                res.contains("hevc") || res.contains("265") ||
                    name.contains("hevc") || name.contains("x265") || name.contains("h265") || name.contains("h.265")
            MediaQualityFilterType.AV1 ->
                res.contains("av1") || Regex("(?i)(?:^|[ ._\\-\\[])av1(?:[ ._\\-\\]]|$)").containsMatchIn(name)
            MediaQualityFilterType.MKV -> name.endsWith(".mkv")
            MediaQualityFilterType.MP4 -> name.endsWith(".mp4") || name.endsWith(".m4v")
            MediaQualityFilterType.WEBM -> name.endsWith(".webm")
            MediaQualityFilterType.AVI -> name.endsWith(".avi")
            MediaQualityFilterType.MOV -> name.endsWith(".mov")
        }
    }

    /**
     * Multi-select matching: OR within each category group (e.g. 4K OR 1080p),
     * AND across active groups (e.g. (4K OR 1080p) AND MKV).
     */
    fun matchesQualityFilters(
        resolutionLabel: String,
        fileNameWithExt: String,
        filters: Set<MediaQualityFilterType>
    ): Boolean {
        val active = filters.filterNot { it == MediaQualityFilterType.ALL }
        if (active.isEmpty()) return true
        val grouped = active.groupBy { it.group }
        return grouped.values.all { groupItems ->
            groupItems.any { matchesQualityFilter(resolutionLabel, fileNameWithExt, it) }
        }
    }

    fun filterByQuality(
        videos: List<MediaVideoItem>,
        filter: MediaQualityFilterType
    ): List<MediaVideoItem> {
        if (filter == MediaQualityFilterType.ALL) return videos
        return videos.filter { matchesQualityFilter(it.resolutionLabel, it.fileNameWithExt, filter) }
    }

    fun filterByQualities(
        videos: List<MediaVideoItem>,
        filters: Set<MediaQualityFilterType>
    ): List<MediaVideoItem> {
        val active = filters.filterNot { it == MediaQualityFilterType.ALL }.toSet()
        if (active.isEmpty()) return videos
        return videos.filter { matchesQualityFilters(it.resolutionLabel, it.fileNameWithExt, active) }
    }

    fun computeWatchStatistics(
        history: List<PlaybackHistoryEntry>,
        playCountsByKey: Map<String, Int> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): WatchStatisticsSummary {
        val byUri = history.associateBy { it.uri.toString() }
        val pureStats = computeWatchStatisticsFromRecords(
            records = history.map { it.toSmartHistory() },
            playCountsByKey = playCountsByKey,
            nowMs = nowMs
        )
        return WatchStatisticsSummary(
            totalWatchTimeMs = pureStats.totalWatchTimeMs,
            videosPlayedCount = pureStats.videosPlayedCount,
            completedCount = pureStats.completedCount,
            weeklyWatchTimeMs = pureStats.weeklyWatchTimeMs,
            monthlyWatchTimeMs = pureStats.monthlyWatchTimeMs,
            mostPlayed = pureStats.mostPlayedIds.mapNotNull { byUri[it] },
            recentlyWatched = pureStats.recentlyWatchedIds.mapNotNull { byUri[it] },
            dailyBreakdown = pureStats.dailyBreakdown
        )
    }

    internal data class PureWatchStats(
        val totalWatchTimeMs: Long,
        val videosPlayedCount: Int,
        val completedCount: Int,
        val weeklyWatchTimeMs: Long,
        val monthlyWatchTimeMs: Long,
        val mostPlayedIds: List<String>,
        val recentlyWatchedIds: List<String>,
        val dailyBreakdown: List<DailyWatchStat>
    )

    internal fun computeWatchStatisticsFromRecords(
        records: List<SmartHistoryEntry>,
        playCountsByKey: Map<String, Int> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): PureWatchStats {
        val videoEntries = records.filter { !it.mimeType.startsWith("audio/", ignoreCase = true) }
        val totalMs = records.sumOf { watchedMsForRecord(it) }
        val completed = videoEntries.count { it.played }
        val weekAgo = nowMs - 7L * DAY_MS
        val monthAgo = nowMs - 30L * DAY_MS
        val weeklyMs = records.filter { it.lastPlayedAtMs >= weekAgo }.sumOf { watchedMsForRecord(it) }
        val monthlyMs = records.filter { it.lastPlayedAtMs >= monthAgo }.sumOf { watchedMsForRecord(it) }

        val mostPlayed = videoEntries.sortedWith(
            compareByDescending<SmartHistoryEntry> {
                playCountsByKey[it.uriString] ?: 1
            }.thenByDescending { watchedMsForRecord(it) }
        ).take(8).map { it.uriString }

        val dayFormat = java.text.SimpleDateFormat("EEE", Locale.getDefault())
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayStartMs = cal.timeInMillis
        val daily = (6 downTo 0).map { offset ->
            val dayCal = (cal.clone() as java.util.Calendar).apply {
                timeInMillis = todayStartMs
                add(java.util.Calendar.DAY_OF_YEAR, -offset)
            }
            val dayStart = dayCal.timeInMillis
            dayCal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            val dayEnd = dayCal.timeInMillis
            val mins = (records.filter { it.lastPlayedAtMs in dayStart until dayEnd }
                .sumOf { watchedMsForRecord(it) } / 60_000L).toInt().coerceAtLeast(0)
            DailyWatchStat(dayLabel = dayFormat.format(java.util.Date(dayStart)), minutes = mins)
        }

        return PureWatchStats(
            totalWatchTimeMs = totalMs,
            videosPlayedCount = videoEntries.size,
            completedCount = completed,
            weeklyWatchTimeMs = weeklyMs,
            monthlyWatchTimeMs = monthlyMs,
            mostPlayedIds = mostPlayed,
            recentlyWatchedIds = videoEntries.sortedByDescending { it.lastPlayedAtMs }.take(8).map { it.uriString },
            dailyBreakdown = daily
        )
    }

    fun computeLibraryHealth(
        videos: List<MediaVideoItem>,
        history: List<PlaybackHistoryEntry>
    ): LibraryHealthSummary {
        val byUri = history.associateBy { it.uri.toString() }
        val pure = computeLibraryHealthFromRecords(
            entries = videos.map { it.toSmartEntry() },
            records = history.map { it.toSmartHistory() },
            fileExists = { path -> path.isNotBlank() && File(path).exists() }
        )
        return LibraryHealthSummary(
            totalIndexedVideos = pure.totalIndexedVideos,
            totalHistoryEntries = pure.totalHistoryEntries,
            missingFileEntries = pure.missingFileUriStrings.mapNotNull { byUri[it] },
            zeroDurationCount = pure.zeroDurationCount,
            duplicatePathCount = pure.duplicatePathCount
        )
    }

    internal data class PureLibraryHealth(
        val totalIndexedVideos: Int,
        val totalHistoryEntries: Int,
        val missingFileUriStrings: List<String>,
        val zeroDurationCount: Int,
        val duplicatePathCount: Int
    )

    internal fun computeLibraryHealthFromRecords(
        entries: List<SmartMediaEntry>,
        records: List<SmartHistoryEntry>,
        fileExists: (String) -> Boolean = { path -> path.isNotBlank() && File(path).exists() }
    ): PureLibraryHealth {
        val missing = records.filter { rec ->
            val raw = rec.uriString
            if (raw.startsWith("file://")) {
                val encodedPath = raw.removePrefix("file://").substringBefore('?').substringBefore('#')
                val path = runCatching {
                    java.net.URLDecoder.decode(encodedPath.replace("+", "%2B"), "UTF-8")
                }.getOrDefault(encodedPath)
                path.isBlank() || !fileExists(path)
            } else {
                false
            }
        }.map { it.uriString }
        val zeroDuration = entries.count { it.durationMs <= 0L }
        val duplicateCount = entries.size - entries.distinctBy {
            "${it.fileNameWithExt.lowercase(Locale.ROOT)}:${it.sizeBytes}"
        }.size

        return PureLibraryHealth(
            totalIndexedVideos = entries.size,
            totalHistoryEntries = records.size,
            missingFileUriStrings = missing,
            zeroDurationCount = zeroDuration,
            duplicatePathCount = duplicateCount.coerceAtLeast(0)
        )
    }

    private fun watchedMsForRecord(entry: SmartHistoryEntry): Long {
        return when {
            entry.played && entry.durationMs > 0L -> entry.durationMs
            entry.positionMs > 0L -> entry.positionMs
            else -> 0L
        }
    }
}

data class TvShowEpisodeMatch(
    val showTitle: String,
    val showKey: String,
    val season: Int,
    val episode: Int
)

data class TvShowEpisodeEntry(
    val videoId: String,
    val title: String,
    val season: Int,
    val episode: Int
)

data class TvShowGroup(
    val showKey: String,
    val showTitle: String,
    val seasons: List<Int>,
    val episodes: List<TvShowEpisodeEntry>
)

/**
 * Pure Kotlin helper that groups episodic TV / anime files (`S01E01`, `1x02`, `Season 2 Episode 5`)
 * across any folders cleanly on a background dispatcher.
 */
object TvShowGroupingHelper {
    private val SXXEXX_REGEX = Regex("""(?i)\bS(\d{1,2})\s*[._-]?\s*E(\d{1,3})\b""")
    private val NUMERIC_X_REGEX = Regex("""(?i)\b(\d{1,2})x(\d{1,3})\b""")
    private val SEASON_EP_REGEX = Regex("""(?i)\bseason\s*(\d{1,2})\s*[-._ ]*\s*(?:episode|ep)\s*(\d{1,3})\b""")
    private val EXT_REGEX = Regex("""\.(mkv|mp4|avi|mov|wmv|flv|webm|m4v|ts|m2ts)$""", RegexOption.IGNORE_CASE)
    private val BRACKET_REGEX = Regex("""[\(\[\{].*?[\)\]\}]""")
    private val SEPARATOR_REGEX = Regex("""[._]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val YEAR_SUFFIX_REGEX = Regex("""\s+(19|20)\d{2}$""")

    fun parseEpisodeInfo(rawName: String?): TvShowEpisodeMatch? {
        if (rawName.isNullOrBlank()) return null
        val noExt = rawName.trim().replace(EXT_REGEX, "")
        val match = SXXEXX_REGEX.find(noExt)
            ?: SEASON_EP_REGEX.find(noExt)
            ?: NUMERIC_X_REGEX.find(noExt)
            ?: return null
        val season = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..99 } ?: return null
        val episode = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..999 } ?: return null
        val prefix = noExt.substring(0, match.range.first)
        val cleaned = MULTI_SPACE_REGEX.replace(
            SEPARATOR_REGEX.replace(BRACKET_REGEX.replace(prefix, " "), " "),
            " "
        ).trim(' ', '-', '_', '.', ':').replace(YEAR_SUFFIX_REGEX, "").trim()
        if (cleaned.length < 2) return null
        val displayTitle = cleaned.split(' ').joinToString(" ") { word ->
            if (word.isEmpty()) word
            else word.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
            }
        }
        return TvShowEpisodeMatch(
            showTitle = displayTitle,
            showKey = cleaned.lowercase(Locale.ROOT),
            season = season,
            episode = episode
        )
    }

    fun groupMediaVideos(videos: List<MediaVideoItem>): List<TvShowGroup> {
        val grouped = linkedMapOf<String, Pair<String, MutableList<TvShowEpisodeEntry>>>()
        for (video in videos) {
            val info = parseEpisodeInfo(video.fileNameWithExt.ifBlank { video.title })
                ?: parseEpisodeInfo(video.title)
                ?: continue
            val bucket = grouped.getOrPut(info.showKey) { info.showTitle to mutableListOf() }
            bucket.second += TvShowEpisodeEntry(
                videoId = video.id,
                title = video.title,
                season = info.season,
                episode = info.episode
            )
        }
        return grouped.entries.mapNotNull { (key, value) ->
            val sortedEps = value.second.sortedWith(compareBy({ it.season }, { it.episode }, { it.title }))
            if (sortedEps.isEmpty()) null else TvShowGroup(
                showKey = key,
                showTitle = value.first,
                seasons = sortedEps.map { it.season }.distinct().sorted(),
                episodes = sortedEps
            )
        }.sortedBy { it.showTitle.lowercase(Locale.ROOT) }
    }
}
