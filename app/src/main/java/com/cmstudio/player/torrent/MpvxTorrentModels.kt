package com.cmstudio.player.torrent

import java.util.Locale

data class MpvxHttpByteRange(
    val start: Long,
    val endInclusive: Long
) {
    val length: Long get() = (endInclusive - start + 1L).coerceAtLeast(0L)
}

data class BuiltInTorrentFile(
    val index: Int,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String
)

data class BuiltInTorrentCatalog(
    val preparationId: String,
    val source: String,
    val infoHash: String,
    val title: String,
    val files: List<BuiltInTorrentFile>
)

sealed interface BuiltInTorrentStatus {
    data object Idle : BuiltInTorrentStatus
    data class Connecting(
        val phase: String,
        val peers: Int = 0,
        val seeds: Int = 0,
        val downloadRateBytes: Long = 0L,
        val downloadedBytes: Long = 0L,
        val selectedFileName: String? = null,
        val freeSpaceBytes: Long = 0L
    ) : BuiltInTorrentStatus

    data class Streaming(
        val localUrl: String,
        val fileName: String,
        val fileSizeBytes: Long,
        val peers: Int,
        val seeds: Int,
        val downloadRateBytes: Long,
        val bufferProgress: Float,
        val uploadRateBytes: Long = 0L,
        val downloadedBytes: Long = 0L,
        val pieceBuckets: List<Float> = emptyList(),
        val nextEpisodeIndex: Int? = null,
        val nextEpisodeName: String? = null,
        val isPrefetchingNext: Boolean = false,
        val infoHash: String = ""
    ) : BuiltInTorrentStatus

    data class Failed(val message: String) : BuiltInTorrentStatus
}

class BuiltInTorrentException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

object MpvxTorrentRangeMath {

    private val PLAYABLE_MIME_BY_EXT = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "flv" to "video/x-flv",
        "3gp" to "video/3gpp",
        "wmv" to "video/x-ms-wmv",
        "mpg" to "video/mpeg",
        "mpeg" to "video/mpeg",
        "ogv" to "video/ogg",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "flac" to "audio/flac",
        "aac" to "audio/aac",
        "opus" to "audio/opus",
        "ogg" to "audio/ogg",
        "wav" to "audio/wav"
    )

    fun inferMimeType(fileNameOrPath: String): String? {
        val ext = fileNameOrPath.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        return PLAYABLE_MIME_BY_EXT[ext]
    }

    /**
     * Parses a single HTTP `Range: bytes=...` header safely against [totalSize].
     * Returns null when the header syntax is unsupported or out of bounds.
     */
    fun parseByteRange(rangeHeader: String?, totalSize: Long): MpvxHttpByteRange? {
        if (totalSize <= 0L || rangeHeader.isNullOrBlank()) return null
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substring(6).trim()
        if (spec.isEmpty() || ',' in spec) return null
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()

        return if (startStr.isEmpty()) {
            val suffixLen = endStr.toLongOrNull() ?: return null
            if (suffixLen <= 0L) return null
            val start = (totalSize - suffixLen).coerceAtLeast(0L)
            MpvxHttpByteRange(start = start, endInclusive = totalSize - 1L)
        } else {
            val start = startStr.toLongOrNull() ?: return null
            if (start < 0L || start >= totalSize) return null
            val end = if (endStr.isEmpty()) {
                totalSize - 1L
            } else {
                val explicitEnd = endStr.toLongOrNull() ?: return null
                if (explicitEnd < start) return null
                explicitEnd.coerceAtMost(totalSize - 1L)
            }
            MpvxHttpByteRange(start = start, endInclusive = end)
        }
    }

    /**
     * Prevents zip/torrent path traversal (`../`, absolute roots, null bytes) inside cache staging.
     */
    fun isSafeRelativeTorrentPath(rawPath: String): Boolean {
        if (rawPath.isBlank() || '\u0000' in rawPath) return false
        val normalized = rawPath.replace('\\', '/')
        if (normalized.startsWith("/")) return false
        if (normalized.length >= 2 && normalized[0].isLetter() && normalized[1] == ':') return false
        return normalized.split('/').none { seg -> seg == ".." || seg == "." || seg.isEmpty() }
    }

    /** Formats a live transfer rate for player HUD pills and sheets. */
    fun formatRateBytesPerSec(bytesPerSec: Long): String {
        val safe = bytesPerSec.coerceAtLeast(0L)
        return when {
            safe >= 1_048_576L -> String.format(Locale.US, "%.1f MB/s", safe / 1_048_576.0)
            safe >= 1_024L -> String.format(Locale.US, "%.0f KB/s", safe / 1_024.0)
            else -> "$safe B/s"
        }
    }

    /**
     * Preserves explicit/private tracker policies: only inject public fallback trackers
     * when the magnet source supplied none of its own.
     */
    fun selectFallbackTrackers(
        explicitTrackers: List<String>,
        fallbackTrackers: List<String>
    ): List<String> {
        if (explicitTrackers.any { it.isNotBlank() }) return emptyList()
        return fallbackTrackers.filter { it.isNotBlank() }.distinct()
    }

    /**
     * Dynamically scales sequential read-ahead bytes for 2GB-20GB+ torrents whose piece sizes
     * are commonly 4 MiB - 16 MiB, ensuring at least 4 pieces stay pipelined ahead.
     */
    fun calculateReadAheadBytes(pieceLengthBytes: Int): Long {
        val safePiece = pieceLengthBytes.toLong().coerceAtLeast(16L * 1024L)
        val minWindow = 32L * 1024L * 1024L
        val maxWindow = 64L * 1024L * 1024L
        val fourPieces = if (safePiece > maxWindow / 4L) maxWindow else safePiece * 4L
        return maxOf(minWindow, fourPieces).coerceAtMost(maxWindow)
    }

    /**
     * Byte-budgeted head priority window (~24 MiB) so huge 8-16 MiB pieces don't lock 256 MiB
     * at TOP_PRIORITY and starve active seeking or tail probes.
     */
    fun calculateInitialHeadPieceCount(pieceLengthBytes: Int): Int {
        val safePiece = pieceLengthBytes.toLong().coerceAtLeast(16L * 1024L)
        val budget = 24L * 1024L * 1024L
        val count = ((budget + safePiece - 1L) / safePiece).toInt()
        return count.coerceIn(2, 16)
    }

    /**
     * Byte-budgeted tail priority window (~12 MiB) for MP4 `moov` and MKV `Cues` headers
     * without locking 128 MiB of tail pieces ahead of piece 0.
     */
    fun calculateInitialTailPieceCount(pieceLengthBytes: Int): Int {
        val safePiece = pieceLengthBytes.toLong().coerceAtLeast(16L * 1024L)
        val budget = 12L * 1024L * 1024L
        val count = ((budget + safePiece - 1L) / safePiece).toInt()
        return count.coerceIn(1, 6)
    }

    /** Ensures playback engines don't prematurely time out while a large torrent buffers pieces. */
    fun calculateSafeNetworkTimeoutSec(isBuiltInTorrent: Boolean, userTimeoutSec: Int): Int {
        val clamped = userTimeoutSec.coerceIn(15, 120)
        return if (isBuiltInTorrent) maxOf(clamped, 120) else clamped
    }

    /** Returns true when external cache should be chosen over internal cache for large torrents. */
    fun shouldPreferExternalCache(internalFreeBytes: Long, externalFreeBytes: Long): Boolean {
        if (externalFreeBytes <= 0L) return false
        return externalFreeBytes > internalFreeBytes
    }

    /** Extracts an optional `#mpvx_file_idx=N` fragment from a direct torrent launch URI. */
    fun parseDirectTorrentFileIndex(rawSource: String?): Int? {
        val raw = rawSource?.trim().orEmpty()
        if ("#mpvx_file_idx=" !in raw) return null
        return raw.substringAfter("#mpvx_file_idx=").substringBefore('&').substringBefore('#').toIntOrNull()
            ?.takeIf { it >= 0 }
    }

    /** Strips `#mpvx_file_idx=N` so libtorrent / parser always receives a clean source URI. */
    fun stripTorrentFileIndexFragment(rawSource: String): String =
        rawSource.substringBefore("#mpvx_file_idx=").trim()

    /** Builds a clean launch URI carrying an optional preselected file index for the Player screen. */
    fun buildDirectTorrentLaunchUri(rawSource: String, fileIndex: Int? = null): String {
        val clean = stripTorrentFileIndexFragment(rawSource)
        return if (fileIndex != null && fileIndex >= 0) "$clean#mpvx_file_idx=$fileIndex" else clean
    }

    /**
     * Quantizes a contiguous torrent piece range `[firstPiece, lastPiece]` into [bucketCount]
     * completion fractions in `0f..1f`. Safe for inverted bounds, non-positive [bucketCount],
     * and very large torrents with 5,000+ pieces.
     */
    fun quantizePieceMap(
        firstPiece: Int,
        lastPiece: Int,
        bucketCount: Int = 96,
        hasPiece: (Int) -> Boolean
    ): List<Float> {
        if (bucketCount <= 0 || lastPiece < firstPiece) return emptyList()
        val totalPieces = lastPiece.toLong() - firstPiece.toLong() + 1L
        if (totalPieces <= 0L) return emptyList()

        val result = ArrayList<Float>(bucketCount)
        var lastQueriedPiece = -1
        var lastQueriedHas = false
        for (b in 0 until bucketCount) {
            val startOffset = (b.toLong() * totalPieces) / bucketCount.toLong()
            val nextOffset = ((b.toLong() + 1L) * totalPieces) / bucketCount.toLong()
            val endOffset = if (nextOffset > startOffset) nextOffset - 1L else startOffset
            val startPiece = (firstPiece.toLong() + startOffset).toInt()
            val endPiece = (firstPiece.toLong() + endOffset).toInt().coerceAtMost(lastPiece)
            if (startPiece == endPiece) {
                val present = if (startPiece == lastQueriedPiece) {
                    lastQueriedHas
                } else {
                    hasPiece(startPiece).also {
                        lastQueriedPiece = startPiece
                        lastQueriedHas = it
                    }
                }
                result.add(if (present) 1f else 0f)
            } else {
                var count = 0
                var present = 0
                for (p in startPiece..endPiece) {
                    count++
                    val has = hasPiece(p)
                    lastQueriedPiece = p
                    lastQueriedHas = has
                    if (has) present++
                }
                val frac = if (count > 0) (present.toFloat() / count.toFloat()).coerceIn(0f, 1f) else 0f
                result.add(frac)
            }
        }
        return result
    }

    /** Returns the next playable video/audio file after [currentFileIndex] sorted by `index`, or null. */
    fun findNextPlayableEpisode(
        files: List<BuiltInTorrentFile>,
        currentFileIndex: Int
    ): BuiltInTorrentFile? {
        return files
            .filter { file ->
                file.index > currentFileIndex &&
                    file.sizeBytes > 0L &&
                    (file.mimeType.startsWith("video/", ignoreCase = true) ||
                        file.mimeType.startsWith("audio/", ignoreCase = true))
            }
            .minByOrNull { it.index }
    }

    /** Returns peer connection cap based on battery-friendly preference (`60` vs `200`). */
    fun effectiveConnectionLimit(batteryFriendly: Boolean): Int = if (batteryFriendly) 60 else 200

    /** Returns true once playback crosses 85% and next-episode prefetch is eligible. */
    fun shouldTriggerNextPrefetch(
        playbackProgress: Float,
        autoPrefetchEnabled: Boolean,
        alreadyPrefetched: Boolean,
        hasNextEpisode: Boolean
    ): Boolean {
        return autoPrefetchEnabled &&
            !alreadyPrefetched &&
            hasNextEpisode &&
            playbackProgress.isFinite() &&
            playbackProgress >= 0.85f
    }
}
