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
        val downloadRateBytes: Long = 0L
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
        val downloadedBytes: Long = 0L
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
}
