package com.cmstudio.player.ui.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.cmstudio.player.net.StreamTitleResolver
import java.io.File
import java.util.Locale

/**
 * Pure intent classification and safe metadata resolution for opening audio files
 * from external file managers, browsers, and share sheets into MPVX Music Player.
 */
object AudioIntentHelper {
    const val EXTRA_FORCE_VIDEO_PLAYER = "force_video_player"

    private val STREAM_MANIFEST_MIME_TYPES = setOf(
        "application/x-mpegurl",
        "application/vnd.apple.mpegurl",
        "audio/x-mpegurl",
        "audio/mpegurl",
        "application/dash+xml"
    )

    private val EXPLICIT_AUDIO_MIME_TYPES = setOf(
        "application/ogg",
        "application/x-ogg",
        "application/x-flac",
        "application/flac"
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "ogg", "oga", "opus",
        "wav", "wma", "mka", "amr", "aiff", "aif", "alac", "ape", "wv"
    )

    private val STREAM_OR_VIDEO_EXTENSIONS = setOf(
        "m3u", "m3u8", "mpd", "pls",
        "mp4", "mkv", "webm", "mov", "m4v", "3gp", "ts", "m2ts", "avi", "flv", "wmv"
    )

    fun extractExtension(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val decoded = runCatching {
            java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(raw)
        val noQuery = decoded.substringBefore('#').substringBefore('?')
        val lastSeg = noQuery.substringAfterLast('/')
        val dotIdx = lastSeg.lastIndexOf('.')
        if (dotIdx < 0 || dotIdx == lastSeg.lastIndex) return ""
        return lastSeg.substring(dotIdx + 1).lowercase(Locale.ROOT)
    }

    fun isLocalAudioScheme(scheme: String?): Boolean {
        val norm = scheme?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return norm.isEmpty() || norm == "content" || norm == "file"
    }

    fun isPureAudioIntent(uriString: String?, mimeType: String?): Boolean {
        val normMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val ext = extractExtension(uriString)

        if (normMime in STREAM_MANIFEST_MIME_TYPES) return false
        if (normMime.startsWith("video/")) return false
        if (ext in STREAM_OR_VIDEO_EXTENSIONS) return false

        if (normMime.startsWith("audio/")) return true
        if (normMime in EXPLICIT_AUDIO_MIME_TYPES) return true

        val genericMime = normMime.isEmpty() ||
            normMime == "application/octet-stream" ||
            normMime == "*/*" ||
            normMime == "application/x-matroska"
        return genericMime && ext in AUDIO_EXTENSIONS
    }

    fun shouldRouteToMusicPlayer(
        uriString: String?,
        scheme: String?,
        mimeType: String?,
        fromHome: Boolean = false,
        forceVideoPlayer: Boolean = false,
        hasQueueOrExtraAudio: Boolean = false
    ): Boolean {
        if (uriString.isNullOrBlank() || fromHome || forceVideoPlayer || hasQueueOrExtraAudio) {
            return false
        }
        return isLocalAudioScheme(scheme) && isPureAudioIntent(uriString, mimeType)
    }

    /**
     * Resolves display metadata safely on a background thread without throwing on revoked
     * URIs, missing MediaStore columns, or unsupported metadata headers.
     */
    fun resolveExternalAudioTrack(
        context: Context,
        uri: Uri,
        explicitTitle: String? = null,
        explicitArtist: String? = null
    ): RealAudioTrack {
        var displayName = ""
        var sizeBytes = 0L
        var filePath = ""
        var msTitle = ""
        var msArtist = ""
        var msAlbum = ""
        var msDurationMs = 0L

        if (uri.scheme.equals("file", ignoreCase = true)) {
            filePath = uri.path.orEmpty()
            val f = if (filePath.isNotBlank()) runCatching { File(filePath) }.getOrNull() else null
            if (f != null) {
                displayName = f.name
                sizeBytes = runCatching { f.length().coerceAtLeast(0L) }.getOrDefault(0L)
            }
        } else if (uri.scheme.equals("content", ignoreCase = true)) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx).orEmpty()
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
            if (uri.authority == MediaStore.AUTHORITY) {
                runCatching {
                    context.contentResolver.query(
                        uri,
                        arrayOf(
                            MediaStore.Audio.Media.DATA,
                            MediaStore.Audio.Media.TITLE,
                            MediaStore.Audio.Media.ARTIST,
                            MediaStore.Audio.Media.ALBUM,
                            MediaStore.Audio.Media.DURATION
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            fun colStr(name: String): String {
                                val idx = cursor.getColumnIndex(name)
                                return if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx).orEmpty() else ""
                            }
                            filePath = colStr(MediaStore.Audio.Media.DATA)
                            msTitle = colStr(MediaStore.Audio.Media.TITLE)
                            msArtist = colStr(MediaStore.Audio.Media.ARTIST)
                            msAlbum = colStr(MediaStore.Audio.Media.ALBUM)
                            val durIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                            if (durIdx >= 0 && !cursor.isNull(durIdx)) {
                                msDurationMs = cursor.getLong(durIdx).coerceAtLeast(0L)
                            }
                        }
                    }
                }
            }
        }

        var metaTitle = ""
        var metaArtist = ""
        var metaAlbum = ""
        var metaDurationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme.equals("file", ignoreCase = true) && filePath.isNotBlank()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(context, uri)
            }
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().trim()
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
            metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
            metaDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Throwable) {
            // Gracefully ignore unreadable or restricted metadata
        } finally {
            runCatching { retriever.release() }
        }

        val fallbackTitle = displayName.substringBeforeLast('.').ifBlank {
            StreamTitleResolver.resolveBestTitle(
                explicitTitle = null,
                uriString = uri.toString(),
                contentDisposition = null,
                fallback = "Audio Track"
            )
        }
        val cleanTitle = listOf(metaTitle, msTitle, explicitTitle.orEmpty(), fallbackTitle)
            .firstOrNull { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            ?: "Audio Track"
        val cleanArtist = listOf(metaArtist, msArtist, explicitArtist.orEmpty())
            .firstOrNull { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            ?: "Unknown Artist"
        val cleanAlbum = listOf(metaAlbum, msAlbum)
            .firstOrNull { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            ?: "Opened Externally"
        val finalDurationMs = if (metaDurationMs > 0L) metaDurationMs else msDurationMs
        val folderName = if (filePath.isNotBlank()) {
            runCatching { File(filePath).parentFile?.name }.getOrNull().orEmpty().ifBlank { "Music" }
        } else {
            "External"
        }

        return RealAudioTrack(
            id = "ext_${uri}",
            uri = uri,
            title = cleanTitle,
            artist = cleanArtist,
            album = cleanAlbum,
            durationMs = finalDurationMs,
            durationText = formatDuration(finalDurationMs),
            sizeBytes = sizeBytes,
            sizeText = formatFileSize(sizeBytes),
            artworkUri = null,
            path = filePath,
            folderName = folderName,
            isRadio = false
        )
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        return String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }
}
