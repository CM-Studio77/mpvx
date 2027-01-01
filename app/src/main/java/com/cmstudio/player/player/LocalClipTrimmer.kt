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

    private val MP4_MUXABLE_MIME_TYPES = setOf(
        "video/avc",
        "video/hevc",
        "video/mp4v-es",
        "video/3gpp",
        "video/av01",
        "audio/mp4a-latm",
        "audio/mpeg",
        "audio/ac3",
        "audio/eac3",
        "audio/3gpp",
        "audio/amr-wb"
    )

    private val WEBM_MUXABLE_MIME_TYPES = setOf(
        "video/x-vnd.on2.vp8",
        "video/x-vnd.on2.vp9",
        "video/av01",
        "audio/opus",
        "audio/vorbis"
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

    internal fun buildClipFileName(videoTitle: String?, extension: String = "mp4"): String {
        val base = (videoTitle ?: "Clip")
            .substringBeforeLast('.')
            .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
            .trim('_', '.')
            .take(36)
            .ifBlank { "MPVX_Clip" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ext = extension.trim('.').lowercase(Locale.ROOT).ifBlank { "mp4" }
        return "${base}_${stamp}.$ext"
    }

    internal fun selectMuxPlan(
        trackMimes: List<String>,
        includeAudio: Boolean,
        sdkInt: Int
    ): Pair<Boolean, List<Int>>? {
        val normalized = trackMimes.map { it.lowercase(Locale.ROOT) }
        val mp4Indices = normalized.mapIndexedNotNull { idx, mime ->
            val want = mime.startsWith("video/") || (includeAudio && mime.startsWith("audio/"))
            val av1Allowed = mime != "video/av01" || sdkInt >= Build.VERSION_CODES.Q
            if (want && mime in MP4_MUXABLE_MIME_TYPES && av1Allowed) idx else null
        }
        if (mp4Indices.any { normalized[it].startsWith("video/") }) {
            return false to mp4Indices // false = MP4
        }
        if (sdkInt >= Build.VERSION_CODES.O) {
            val webmIndices = normalized.mapIndexedNotNull { idx, mime ->
                val want = mime.startsWith("video/") || (includeAudio && mime.startsWith("audio/"))
                val av1Allowed = mime != "video/av01" || sdkInt >= Build.VERSION_CODES.Q
                if (want && mime in WEBM_MUXABLE_MIME_TYPES && av1Allowed) idx else null
            }
            if (webmIndices.any { normalized[it].startsWith("video/") }) {
                return true to webmIndices // true = WebM
            }
        }
        return null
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
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var insertedMediaUri: Uri? = null
        var legacyOutFile: File? = null

        try {
            extractor.setDataSource(appCtx, sourceUri, null)
            val trackCount = extractor.trackCount
            val formats = (0 until trackCount).map { extractor.getTrackFormat(it) }
            val mimes = formats.map { it.getString(MediaFormat.KEY_MIME).orEmpty() }
            val muxPlan = selectMuxPlan(mimes, includeAudio, Build.VERSION.SDK_INT)
                ?: return@withContext ClipExportResult(
                    success = false,
                    message = "Container/codec requires transcoding; local keyframe trim supports MP4 (AVC/HEVC/MPEG-4/AV1) & WebM (VP8/VP9/AV1/Opus/Vorbis)."
                )
            val useWebm = muxPlan.first
            val selectedTracks = muxPlan.second.map { idx -> idx to formats[idx] }
            val outExt = if (useWebm) "webm" else "mp4"
            val outMime = if (useWebm) "video/webm" else "video/mp4"
            val muxFormat = if (useWebm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            val fileName = buildClipFileName(videoTitle, outExt)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, outMime)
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
                    muxer = MediaMuxer(fd.fileDescriptor, muxFormat)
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
                muxer = MediaMuxer(outFile.absolutePath, muxFormat)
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
