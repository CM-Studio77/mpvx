package com.cmstudio.player.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Android-SDK (MediaExtractor + MediaMuxer) on-device keyframe A-B clip exporter.
 * Cuts the selected [startMs]..[endMs] range with zero re-encoding quality loss for
 * MP4/M4V/AVC/HEVC/AAC streams into `Downloads/MPVX Clips`.
 */
object LocalClipTrimmer {

    data class ClipExportResult(
        val success: Boolean,
        val outputPathOrUri: String = "",
        val message: String
    )

    private val MUXABLE_MIME_PREFIXES = setOf(
        "video/avc",
        "video/hevc",
        "video/mp4v-es",
        "video/3gpp",
        "audio/mp4a-latm",
        "audio/mpeg",
        "audio/ac3",
        "audio/eac3",
        "audio/3gpp",
        "audio/amr-wb"
    )

    internal fun validateTrimRequest(
        uriString: String?,
        startMs: Long,
        endMs: Long
    ): String? {
        if (uriString.isNullOrBlank()) return "No active video loaded."
        val lower = uriString.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("rtsp://") || lower.startsWith("rtmp://")) {
            return "Remote streams must be downloaded first before trimming a local clip."
        }
        if (startMs < 0L || endMs <= startMs + 200L) {
            return "Set Point A and Point B at least 0.2s apart first."
        }
        return null
    }

    internal fun buildClipFileName(videoTitle: String?): String {
        val base = (videoTitle ?: "Clip")
            .substringBeforeLast('.')
            .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
            .trim('_', '.')
            .take(36)
            .ifBlank { "MPVX_Clip" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${base}_${stamp}.mp4"
    }

    @JvmOverloads
    suspend fun exportAbClip(
        context: Context,
        sourceUri: Uri?,
        videoTitle: String,
        startMs: Long,
        endMs: Long,
        includeAudio: Boolean = true
    ): ClipExportResult = withContext(Dispatchers.IO) {
        val validationError = validateTrimRequest(sourceUri?.toString(), startMs, endMs)
        if (validationError != null || sourceUri == null) {
            return@withContext ClipExportResult(success = false, message = validationError ?: "Invalid clip range.")
        }

        val appCtx = context.applicationContext
        val fileName = buildClipFileName(videoTitle)
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var insertedMediaUri: Uri? = null
        var legacyOutFile: File? = null

        try {
            extractor.setDataSource(appCtx, sourceUri, null)
            val trackCount = extractor.trackCount
            val selectedTracks = mutableListOf<Pair<Int, MediaFormat>>()
            for (i in 0 until trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.ROOT).orEmpty()
                val wantTrack = mime.startsWith("video/") || (includeAudio && mime.startsWith("audio/"))
                if (wantTrack && mime in MUXABLE_MIME_PREFIXES) {
                    selectedTracks += i to fmt
                }
            }
            if (selectedTracks.none { it.second.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }) {
                return@withContext ClipExportResult(
                    success = false,
                    message = "Container/codec requires transcoding (not MP4/AVC/HEVC); local keyframe trim supports MP4/M4V files."
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MPVX Clips")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = appCtx.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ClipExportResult(false, message = "Could not create clip file in Downloads/MPVX Clips.")
                insertedMediaUri = destUri
                val pfd = resolver.openFileDescriptor(destUri, "w")
                    ?: throw IllegalStateException("Unable to open output clip descriptor.")
                pfd.use { fd ->
                    muxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val wrote = muxTracks(extractor, muxer!!, selectedTracks, startMs, endMs) {
                        muxerStarted = true
                    }
                    if (!wrote) {
                        throw IllegalStateException("No frames matched the A-B interval.")
                    }
                    muxer?.stop()
                    muxerStarted = false
                }
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(destUri, doneValues, null, null)
                ClipExportResult(
                    success = true,
                    outputPathOrUri = destUri.toString(),
                    message = "Clip saved to Downloads/MPVX Clips/$fileName"
                )
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MPVX Clips")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                legacyOutFile = outFile
                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val wrote = muxTracks(extractor, muxer!!, selectedTracks, startMs, endMs) {
                    muxerStarted = true
                }
                if (!wrote) {
                    throw IllegalStateException("No frames matched the A-B interval.")
                }
                muxer?.stop()
                muxerStarted = false
                ClipExportResult(
                    success = true,
                    outputPathOrUri = outFile.absolutePath,
                    message = "Clip saved to Downloads/MPVX Clips/$fileName"
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            insertedMediaUri?.let { uri ->
                runCatching { appCtx.contentResolver.delete(uri, null, null) }
            }
            legacyOutFile?.let { file ->
                if (file.exists()) runCatching { file.delete() }
            }
            throw ce
        } catch (t: Throwable) {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            insertedMediaUri?.let { uri ->
                runCatching { appCtx.contentResolver.delete(uri, null, null) }
            }
            legacyOutFile?.let { file ->
                if (file.exists()) runCatching { file.delete() }
            }
            ClipExportResult(
                success = false,
                message = "Clip export failed: ${t.message ?: "unsupported codec/container"}"
            )
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun muxTracks(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        selectedTracks: List<Pair<Int, MediaFormat>>,
        startMs: Long,
        endMs: Long,
        onStarted: () -> Unit
    ): Boolean {
        val indexMap = linkedMapOf<Int, Int>()
        var bufSize = 1024 * 1024
        selectedTracks.forEach { (srcIdx, fmt) ->
            extractor.selectTrack(srcIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            val added = runCatching { muxer.addTrack(fmt) }.getOrNull()
            if (added != null) {
                indexMap[srcIdx] = added
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    val hint = fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    if (hint > bufSize) bufSize = hint.coerceAtMost(16 * 1024 * 1024)
                }
            } else if (!mime.startsWith("audio/")) {
                throw IllegalStateException("Unsupported video codec for MP4 clip: $mime")
            }
        }
        if (indexMap.isEmpty()) throw IllegalStateException("No MP4-compatible tracks found.")
        muxer.start()
        onStarted()

        val startUs = startMs * 1000L
        val endUs = endMs * 1000L
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        val buffer = ByteBuffer.allocate(bufSize)
        val info = MediaCodec.BufferInfo()
        val firstPtsByTrack = mutableMapOf<Int, Long>()
        val lastPtsByTrack = mutableMapOf<Int, Long>()
        var wroteAny = false

        while (true) {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.let { job ->
                if (!job.isActive) throw kotlinx.coroutines.CancellationException("Clip export cancelled")
            }
            info.offset = 0
            info.size = extractor.readSampleData(buffer, 0)
            if (info.size < 0) break
            val sampleTimeUs = extractor.sampleTime
            if (sampleTimeUs > endUs + 500_000L && wroteAny) break

            val srcTrack = extractor.sampleTrackIndex
            val dstTrack = indexMap[srcTrack]
            if (dstTrack != null && sampleTimeUs <= endUs) {
                val basePts = firstPtsByTrack.getOrPut(dstTrack) { sampleTimeUs }
                val relPts = (sampleTimeUs - basePts).coerceAtLeast(0L)
                val prevPts = lastPtsByTrack[dstTrack]
                info.presentationTimeUs = if (prevPts != null && relPts <= prevPts) prevPts + 1L else relPts
                lastPtsByTrack[dstTrack] = info.presentationTimeUs
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)
                wroteAny = true
            }
            extractor.advance()
        }
        return wroteAny
    }
}
