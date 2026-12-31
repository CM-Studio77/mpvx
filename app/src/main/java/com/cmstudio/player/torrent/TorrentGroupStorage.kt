package com.cmstudio.player.torrent

import android.net.Uri
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class PersistedTorrentFile(
    val stableKey: String,
    val canonicalSourceUri: String,
    val infoHash: String?,
    val fileIndex: Int,
    val fileName: String,
    val filePath: String?,
    val fileSizeBytes: Long,
    val mimeType: String,
    val updatedAt: Long
)

data class PersistedTorrentGroup(
    val id: String,
    val infoHash: String?,
    val title: String,
    val canonicalSourceUri: String,
    val files: List<PersistedTorrentFile>,
    val totalSizeBytes: Long,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val updatedAt: Long
)

data class TorrentArtworkInfo(
    val title: String,
    val description: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseYear: String? = null,
    val mediaType: String? = null
)

object TorrentGroupStorage {

    private const val MAX_PERSISTED_GROUPS = 40

    private val seasonEpisodeRegex = Regex("(?i)\\b(S\\d{1,2}[ ._-]*E\\d{1,3}|\\d{1,2}x\\d{2,3})\\b")
    private val episodeOnlyRegex = Regex("(?i)(?:^|[ ._\\-\\[])E(?:p|pisode)?[ ._]?(\\d{1,3})(?:[ ._\\-\\]]|$)")
    private val seasonRegex = Regex("(?i)\\bS(?:eason)?[ ._-]*\\d{1,2}\\b")
    private val knownExtRegex = Regex("(?i)\\.(?:torrent|mkv|mp4|m4v|webm|avi|mov|ts|m2ts|mts|mp3|m4a|flac|ogg|opus)$")
    private val releaseNoiseRegex = Regex(
        "(?i)\\b(?:2160p|1080p|720p|480p|uhd|4k|hdr10\\+?|hdr|dv|dolby[ ._-]*vision|" +
            "bluray|blu[._-]*ray|brrip|bdrip|web[ ._-]*dl|webrip|hdtv|hdrip|dvdrip|" +
            "x26[45]|h\\.?26[45]|hevc|av1|aac|ac3|eac3|ddp?5\\.?1|dts|atmos|truehd|10bit|8bit|" +
            "proper|repack|extended|remastered|dual[ ._-]*audio|multi)\\b.*$"
    )
    private val yearRegex = Regex("\\b(?:19|20)\\d{2}\\b")

    val DEFAULT_PUBLIC_TRACKERS = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "https://tracker.opentrackr.org:443/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://p4p.arenabg.com:1337/announce",
        "https://tracker.tamersunion.org:443/announce",
        "https://tracker.gbitt.info:443/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://open.tracker.cl:1337/announce"
    )

    fun extractSeasonEpisodeBadge(fileName: String, filePath: String = ""): String? {
        val target = "$fileName $filePath"
        seasonEpisodeRegex.find(target)?.value?.let { raw ->
            val compact = raw.replace(Regex("[ ._-]+"), "").uppercase(Locale.ROOT)
            val sMatch = Regex("S(\\d{1,2})E(\\d{1,3})").find(compact)
            if (sMatch != null) {
                val s = sMatch.groupValues[1].padStart(2, '0')
                val e = sMatch.groupValues[2].padStart(2, '0')
                return "S${s}E${e}"
            }
            val xMatch = Regex("(\\d{1,2})X(\\d{2,3})").find(compact)
            if (xMatch != null) {
                val s = xMatch.groupValues[1].padStart(2, '0')
                val e = xMatch.groupValues[2].padStart(2, '0')
                return "S${s}E${e}"
            }
        }
        episodeOnlyRegex.find(fileName)?.groupValues?.getOrNull(1)?.let { ep ->
            return "E${ep.padStart(2, '0')}"
        }
        return null
    }

    fun prettyTorrentTitle(raw: String): String {
        val base = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(knownExtRegex, "")
            .replace(seasonEpisodeRegex, " ")
            .replace(seasonRegex, " ")
            .replace(releaseNoiseRegex, " ")
            .replace(Regex("[\\[(].*?[\\])]"), " ")
            .replace(Regex("[._]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '_')
        return base.ifBlank { "Torrent Media" }
    }

    fun extractYearHint(raw: String): String? = yearRegex.find(raw)?.value

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
        bytes > 0L -> "$bytes B"
        else -> ""
    }

    fun resolveGroupTitle(
        sourceUri: String,
        infoHash: String?,
        explicitTitle: String?,
        files: List<PersistedTorrentFile>
    ): String {
        runCatching { TorrentMagnetParser.parse(sourceUri).displayName?.trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        explicitTitle?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("magnet:", ignoreCase = true) }
            ?.let { return it }

        commonRootDirectory(files)?.let { return it }

        runCatching {
            Uri.parse(sourceUri).lastPathSegment
                ?.substringAfterLast('/')
                ?.removeSuffix(".torrent")
                ?.trim()
        }.getOrNull()
            ?.takeIf { it.isNotEmpty() && !it.startsWith("magnet:", ignoreCase = true) }
            ?.let { return it }

        files.singleOrNull()?.fileName
            ?.substringBeforeLast('.', missingDelimiterValue = files.single().fileName)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        return infoHash?.take(8)?.uppercase(Locale.ROOT)?.let { "Torrent $it" } ?: "Torrent"
    }

    private fun commonRootDirectory(files: List<PersistedTorrentFile>): String? {
        val segments = files.map { f ->
            f.filePath
                .orEmpty()
                .replace('\\', '/')
                .trim('/')
                .split('/')
                .filter { it.isNotBlank() }
        }
        if (segments.isEmpty() || segments.any { it.isEmpty() }) return null
        val first = segments.first().firstOrNull() ?: return null
        return first.takeIf { root ->
            segments.all { seg -> seg.size > 1 && seg.first().equals(root, ignoreCase = true) }
        }
    }

    fun mergeResolvedTorrentGroup(
        existing: List<PersistedTorrentGroup>,
        canonicalSourceUri: String,
        infoHash: String?,
        rawTitle: String,
        files: List<BuiltInTorrentFile>,
        posterUrl: String? = null,
        backdropUrl: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): List<PersistedTorrentGroup> {
        if (files.isEmpty()) return existing
        val cleanHash = infoHash?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val groupId = cleanHash ?: "src:${canonicalSourceUri.trim()}"
        val previous = existing.firstOrNull { it.id == groupId || (cleanHash != null && it.infoHash == cleanHash) }
        val sortedFiles = files
            .sortedWith(compareBy<BuiltInTorrentFile> { it.index }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .map { file ->
                PersistedTorrentFile(
                    stableKey = "$groupId::${file.index}",
                    canonicalSourceUri = canonicalSourceUri.trim(),
                    infoHash = cleanHash,
                    fileIndex = file.index,
                    fileName = file.name,
                    filePath = file.path.takeIf { it.isNotBlank() && it != file.name },
                    fileSizeBytes = file.sizeBytes.coerceAtLeast(0L),
                    mimeType = file.mimeType,
                    updatedAt = nowMs
                )
            }
        val title = resolveGroupTitle(canonicalSourceUri, cleanHash, rawTitle, sortedFiles)
        val totalBytes = sortedFiles.fold(0L) { acc, item ->
            val v = item.fileSizeBytes.coerceAtLeast(0L)
            if (Long.MAX_VALUE - acc < v) Long.MAX_VALUE else acc + v
        }
        val merged = PersistedTorrentGroup(
            id = groupId,
            infoHash = cleanHash,
            title = title,
            canonicalSourceUri = canonicalSourceUri.trim(),
            files = sortedFiles,
            totalSizeBytes = totalBytes,
            posterUrl = posterUrl?.takeIf { it.isNotBlank() } ?: previous?.posterUrl,
            backdropUrl = backdropUrl?.takeIf { it.isNotBlank() } ?: previous?.backdropUrl,
            updatedAt = nowMs
        )
        return (listOf(merged) + existing.filterNot { it.id == groupId || (cleanHash != null && it.infoHash == cleanHash) })
            .sortedByDescending { it.updatedAt }
            .take(MAX_PERSISTED_GROUPS)
    }

    fun updateGroupArtwork(
        existing: List<PersistedTorrentGroup>,
        groupIdOrHash: String,
        posterUrl: String?,
        backdropUrl: String?
    ): List<PersistedTorrentGroup> {
        val cleanId = groupIdOrHash.trim().lowercase(Locale.ROOT)
        if (cleanId.isEmpty() || (posterUrl.isNullOrBlank() && backdropUrl.isNullOrBlank())) return existing
        return existing.map { group ->
            if (group.id.equals(cleanId, ignoreCase = true) || group.infoHash?.equals(cleanId, ignoreCase = true) == true) {
                group.copy(
                    posterUrl = posterUrl?.takeIf { it.isNotBlank() } ?: group.posterUrl,
                    backdropUrl = backdropUrl?.takeIf { it.isNotBlank() } ?: group.backdropUrl
                )
            } else {
                group
            }
        }
    }

    fun removeTorrentFile(
        existing: List<PersistedTorrentGroup>,
        stableKey: String
    ): List<PersistedTorrentGroup> = existing.mapNotNull { group ->
        val remaining = group.files.filterNot { it.stableKey == stableKey }
        if (remaining.isEmpty()) null else group.copy(
            files = remaining,
            totalSizeBytes = remaining.fold(0L) { acc, item ->
                val v = item.fileSizeBytes.coerceAtLeast(0L)
                if (Long.MAX_VALUE - acc < v) Long.MAX_VALUE else acc + v
            }
        )
    }

    fun serializeGroups(groups: List<PersistedTorrentGroup>): String {
        val arr = JSONArray()
        for (g in groups.take(MAX_PERSISTED_GROUPS)) {
            val filesArr = JSONArray()
            for (f in g.files) {
                filesArr.put(
                    JSONObject()
                        .put("stableKey", f.stableKey)
                        .put("sourceUri", f.canonicalSourceUri)
                        .put("infoHash", f.infoHash ?: "")
                        .put("fileIndex", f.fileIndex)
                        .put("fileName", f.fileName)
                        .put("filePath", f.filePath ?: "")
                        .put("fileSizeBytes", f.fileSizeBytes)
                        .put("mimeType", f.mimeType)
                        .put("updatedAt", f.updatedAt)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("infoHash", g.infoHash ?: "")
                    .put("title", g.title)
                    .put("sourceUri", g.canonicalSourceUri)
                    .put("totalSizeBytes", g.totalSizeBytes)
                    .put("posterUrl", g.posterUrl ?: "")
                    .put("backdropUrl", g.backdropUrl ?: "")
                    .put("updatedAt", g.updatedAt)
                    .put("files", filesArr)
            )
        }
        return arr.toString()
    }

    fun deserializeGroups(rawJson: String): List<PersistedTorrentGroup> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim().ifBlank { continue }
                    val sourceUri = obj.optString("sourceUri").trim().ifBlank { continue }
                    val infoHash = obj.optString("infoHash").trim().ifBlank { null }
                    val filesJson = obj.optJSONArray("files") ?: JSONArray()
                    val files = buildList(filesJson.length()) {
                        for (j in 0 until filesJson.length()) {
                            val f = filesJson.optJSONObject(j) ?: continue
                            val name = f.optString("fileName").trim().ifBlank { continue }
                            val idx = f.optInt("fileIndex", -1).takeIf { it >= 0 } ?: continue
                            add(
                                PersistedTorrentFile(
                                    stableKey = f.optString("stableKey").ifBlank { "$id::$idx" },
                                    canonicalSourceUri = f.optString("sourceUri").ifBlank { sourceUri },
                                    infoHash = f.optString("infoHash").trim().ifBlank { infoHash },
                                    fileIndex = idx,
                                    fileName = name,
                                    filePath = f.optString("filePath").trim().ifBlank { null },
                                    fileSizeBytes = f.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                                    mimeType = f.optString("mimeType").ifBlank { "video/mp4" },
                                    updatedAt = f.optLong("updatedAt", 0L)
                                )
                            )
                        }
                    }
                    if (files.isEmpty()) continue
                    add(
                        PersistedTorrentGroup(
                            id = id,
                            infoHash = infoHash,
                            title = obj.optString("title").trim().ifBlank { "Torrent" },
                            canonicalSourceUri = sourceUri,
                            files = files,
                            totalSizeBytes = obj.optLong("totalSizeBytes", 0L).coerceAtLeast(0L),
                            posterUrl = obj.optString("posterUrl").trim().ifBlank { null },
                            backdropUrl = obj.optString("backdropUrl").trim().ifBlank { null },
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }
}
