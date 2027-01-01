package com.cmstudio.player.mediainfo

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.common.Tracks
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.VideoChapterItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Analyzes a media file rapidly and builds a complete [MediaInfoReport].
 * Combines:
 *  1. [ContainerMetadataParser] (fast EBML/Matroska & ISO-BMFF header + SeekHead parsing in <25ms).
 *  2. Bounded [MediaMetadataRetriever] / [MediaExtractor] (2.2s timeout for local files only, skipped for network URLs).
 *  3. [ReleaseTagParser] for release-tag badges (WEB-DL, 1080p, Dolby Atmos ...).
 *  4. Live [MpvRuntimeSnapshot], ExoPlayer [Tracks], and active player track/chapter state.
 */
object MediaInfoAnalyzer {

    private val activeProbeWorkers = AtomicInteger(0)
    private const val MAX_CONCURRENT_PROBES = 2

    private data class ContentMeta(
        val fileSize: Long = 0L,
        val filePath: String? = null,
        val displayName: String? = null,
        val dateTakenMs: Long = 0L,
        val lastModifiedMs: Long = 0L
    )

    suspend fun analyze(
        context: Context,
        uri: Uri,
        displayName: String,
        sizeBytes: Long = 0L,
        durationMs: Long = 0L,
        liveSnapshot: MpvRuntimeSnapshot? = null,
        liveExoTracks: Tracks? = null,
        playerChapters: List<VideoChapterItem> = emptyList(),
        playerAudioTracks: List<PlayerTrackOption> = emptyList(),
        playerSubtitleTracks: List<PlayerTrackOption> = emptyList()
    ): MediaInfoReport = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        val appContext = context.applicationContext
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val isLocal = scheme == "file" || scheme == "content" || scheme.isEmpty()

        // ── 1. Fast ContentResolver / File metadata resolution ─────────────────
        val resolvedMeta = queryLocalContentMeta(appContext, uri)
        val effSize = sizeBytes.takeIf { it > 0L } ?: resolvedMeta.fileSize
        val effName = displayName.ifBlank { resolvedMeta.displayName ?: uri.lastPathSegment ?: "Media" }
        val completePath = resolvedMeta.filePath ?: if (scheme == "file") uri.path.orEmpty() else uri.toString()

        // ── 2. Ultra-fast Container Header Parse (EBML / ISO-BMFF) ─────────────
        val containerInfo = if (isLocal) {
            runCatching {
                ContainerMetadataParser.parseUri(appContext, uri, resolvedMeta.filePath)
            }.getOrNull()
        } else null

        var mimeType = ""
        var width = liveSnapshot?.videoWidth ?: 0
        var height = liveSnapshot?.videoHeight ?: 0
        var fileDurationMs = durationMs
            .coerceAtLeast(liveSnapshot?.durationMs ?: 0L)
            .coerceAtLeast(containerInfo?.durationMs ?: 0L)
        var overallBitrate = 0L

        val parsedTags = ReleaseTagParser.parse(effName)
        val mmrVideoTracks = mutableListOf<VideoTrackInfo>()
        val mmrAudioTracks = mutableListOf<AudioTrackInfo>()
        val mmrSubtitleTracks = mutableListOf<SubtitleTrackInfo>()

        // ── 3. Bounded Android MediaMetadataRetriever + MediaExtractor (local only) ──
        if (isLocal && activeProbeWorkers.incrementAndGet() <= MAX_CONCURRENT_PROBES) {
            val probeDone = java.util.concurrent.CountDownLatch(1)
            val probeWorker = Thread({
                var localMime = ""
                var localW = 0
                var localH = 0
                var localDur = 0L
                var localBr = 0L
                val localVideo = mutableListOf<VideoTrackInfo>()
                val localAudio = mutableListOf<AudioTrackInfo>()
                val localSubs = mutableListOf<SubtitleTrackInfo>()
                try {
                    val mmr = MediaMetadataRetriever()
                    try {
                        runCatching { mmr.setDataSource(appContext, uri) }
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                            ?.let { localMime = it }
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                            ?.toIntOrNull()?.let { if (it > 0) localW = it }
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                            ?.toIntOrNull()?.let { if (it > 0) localH = it }
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()?.let { if (it > 0) localDur = it }
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                            ?.toLongOrNull()?.let { if (it > 0) localBr = it }
                    } finally {
                        runCatching { mmr.release() }
                    }

                    if (!Thread.currentThread().isInterrupted) {
                        val extractor = MediaExtractor()
                        try {
                            if (runCatching { extractor.setDataSource(appContext, uri, null) }.isSuccess) {
                                for (i in 0 until extractor.trackCount) {
                                    val fmt = extractor.getTrackFormat(i)
                                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                                    when {
                                        mime.startsWith("video/") -> {
                                            val w = runCatching { fmt.getInteger(MediaFormat.KEY_WIDTH) }.getOrDefault(localW)
                                            val h = runCatching { fmt.getInteger(MediaFormat.KEY_HEIGHT) }.getOrDefault(localH)
                                            val br = runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() }
                                                .getOrElse { runCatching { fmt.getLong(MediaFormat.KEY_BIT_RATE) }.getOrDefault(0L) }
                                            val fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }
                                                .getOrElse { runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrDefault(24f) }
                                            val profile = runCatching { fmt.getInteger(MediaFormat.KEY_PROFILE) }.getOrDefault(0)
                                            val level = runCatching { fmt.getInteger(MediaFormat.KEY_LEVEL) }.getOrDefault(0)
                                            val colorStd = runCatching { fmt.getInteger(MediaFormat.KEY_COLOR_STANDARD) }.getOrDefault(0)
                                            val colorTrans = runCatching { fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER) }.getOrDefault(0)
                                            val colorRange = runCatching { fmt.getInteger(MediaFormat.KEY_COLOR_RANGE) }.getOrDefault(0)
                                            val hdrType = resolveHdrType(colorStd, colorTrans, colorRange, parsedTags.hdrTag)
                                            val depth = resolveVideoBitDepth(fmt, hdrType, parsedTags.bitDepthTag)
                                            val codecLabel = mimeToVideoCodecLabel(mime, profile, parsedTags.videoCodecTag)
                                            if (w > 0 && localW == 0) localW = w
                                            if (h > 0 && localH == 0) localH = h
                                            localVideo += VideoTrackInfo(
                                                index = i,
                                                codec = codecLabel,
                                                width = w.coerceAtLeast(localW),
                                                height = h.coerceAtLeast(localH),
                                                frameRate = fps,
                                                bitrateBps = br,
                                                colorSpace = resolveColorSpace(colorStd),
                                                hdrType = hdrType,
                                                bitDepth = depth,
                                                profile = if (profile > 0) profile.toString() else "",
                                                level = if (level > 0) level.toString() else "",
                                                colorRange = when (colorRange) {
                                                    MediaFormat.COLOR_RANGE_FULL -> "Full"
                                                    MediaFormat.COLOR_RANGE_LIMITED -> "Limited"
                                                    else -> ""
                                                }
                                            )
                                        }
                                        mime.startsWith("audio/") -> {
                                            val chCount = runCatching { fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(0)
                                            val sampleRate = runCatching { fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(0)
                                            val br = runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() }
                                                .getOrElse { runCatching { fmt.getLong(MediaFormat.KEY_BIT_RATE) }.getOrDefault(0L) }
                                            val lang = runCatching { fmt.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull().orEmpty()
                                            val title = runCatching { fmt.getString("title") }.getOrNull().orEmpty()
                                            localAudio += AudioTrackInfo(
                                                index = i,
                                                codec = mimeToAudioCodecLabel(mime, parsedTags.audioCodecTag),
                                                language = lang,
                                                channelCount = chCount,
                                                sampleRateHz = sampleRate,
                                                bitrateBps = br,
                                                isDefault = localAudio.isEmpty(),
                                                title = title
                                            )
                                        }
                                        mime.startsWith("text/") || mime.contains("subtitle") || mime.contains("ttml") || mime.contains("vtt") || mime.contains("subrip") -> {
                                            val lang = runCatching { fmt.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull().orEmpty()
                                            val title = runCatching { fmt.getString("title") }.getOrNull().orEmpty()
                                            val isSDH = title.contains("SDH", ignoreCase = true)
                                            localSubs += SubtitleTrackInfo(
                                                index = i,
                                                language = lang,
                                                format = mimeToSubtitleLabel(mime),
                                                isDefault = localSubs.isEmpty(),
                                                isForced = false,
                                                isHearingImpaired = isSDH,
                                                title = title
                                            )
                                        }
                                    }
                                }
                            }
                        } finally {
                            runCatching { extractor.release() }
                        }
                    }
                    if (!Thread.currentThread().isInterrupted) {
                        if (localMime.isNotEmpty()) mimeType = localMime
                        if (localW > 0) width = localW
                        if (localH > 0) height = localH
                        if (localDur > 0L) fileDurationMs = localDur
                        if (localBr > 0L) overallBitrate = localBr
                        synchronized(mmrVideoTracks) { mmrVideoTracks.addAll(localVideo) }
                        synchronized(mmrAudioTracks) { mmrAudioTracks.addAll(localAudio) }
                        synchronized(mmrSubtitleTracks) { mmrSubtitleTracks.addAll(localSubs) }
                    }
                } finally {
                    activeProbeWorkers.decrementAndGet()
                    probeDone.countDown()
                }
            }, "mpvx-mediainfo-probe").apply { isDaemon = true }
            probeWorker.start()
            val finished = try {
                runInterruptible(Dispatchers.IO) {
                    probeDone.await(2200L, java.util.concurrent.TimeUnit.MILLISECONDS)
                }
            } catch (ce: CancellationException) {
                probeWorker.interrupt()
                throw ce
            }
            if (!finished) {
                probeWorker.interrupt()
            }
        } else if (isLocal) {
            activeProbeWorkers.decrementAndGet()
        }

        // Compute overall bitrate accurately from file size + duration when missing
        if (overallBitrate <= 0L && effSize > 0L && fileDurationMs > 1000L) {
            overallBitrate = ((effSize * 8.0) / (fileDurationMs / 1000.0)).toLong()
        }

        // ── 4. Merge Container EBML/MP4 + Extractor + Exo + MPV Tracks ─────────
        val videoTracks = mergeVideoTracks(containerInfo, mmrVideoTracks, liveExoTracks, parsedTags, width, height, fileDurationMs, overallBitrate, effSize)
        val audioTracks = mergeAudioTracks(containerInfo, mmrAudioTracks, liveExoTracks, playerAudioTracks, parsedTags, fileDurationMs, effSize)
        val subtitleTracks = mergeSubtitleTracks(containerInfo, mmrSubtitleTracks, liveExoTracks, playerSubtitleTracks, parsedTags, fileDurationMs)

        val resolvedChapters = when {
            containerInfo != null && containerInfo.chapters.isNotEmpty() -> containerInfo.chapters
            liveSnapshot != null && liveSnapshot.chapters.isNotEmpty() -> liveSnapshot.chapters.mapIndexed { idx, c ->
                ChapterInfoItem(idx, c.title, c.startMs)
            }
            else -> playerChapters.mapIndexed { idx, c -> ChapterInfoItem(idx, c.title, c.startMs) }
        }

        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
        PlaybackDiagnosticsLog.info(
            engine = "MEDIAINFO",
            category = "ANALYZE",
            message = "Analyzed '${effName}' in ${elapsedMs}ms (v=${videoTracks.size}, a=${audioTracks.size}, s=${subtitleTracks.size}, ch=${resolvedChapters.size})"
        )

        buildReportFromSnapshot(
            displayName = effName,
            uriString = uri.toString(),
            mimeType = mimeType,
            sizeBytes = effSize,
            durationMs = fileDurationMs,
            width = width,
            height = height,
            overallBitrateBps = overallBitrate,
            liveSnapshot = liveSnapshot,
            videoTracks = videoTracks,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            uniqueId = containerInfo?.uniqueId.orEmpty(),
            completeName = completePath,
            formatVersion = containerInfo?.formatVersion.orEmpty(),
            writingApplication = containerInfo?.writingApplication.orEmpty(),
            writingLibrary = containerInfo?.writingLibrary.orEmpty(),
            dateTakenMs = resolvedMeta.dateTakenMs.takeIf { it > 0L } ?: (containerInfo?.dateUtcMs ?: 0L),
            lastModifiedMs = resolvedMeta.lastModifiedMs,
            chapters = resolvedChapters
        )
    }

    /**
     * Pure-JVM entry point suitable for both UI previews and unit tests without Android Context.
     */
    fun buildReportFromSnapshot(
        displayName: String,
        uriString: String = "",
        mimeType: String = "",
        sizeBytes: Long = 0L,
        durationMs: Long = 0L,
        width: Int = 0,
        height: Int = 0,
        overallBitrateBps: Long = 0L,
        liveSnapshot: MpvRuntimeSnapshot? = null,
        videoTracks: List<VideoTrackInfo> = emptyList(),
        audioTracks: List<AudioTrackInfo> = emptyList(),
        subtitleTracks: List<SubtitleTrackInfo> = emptyList(),
        uniqueId: String = "",
        completeName: String = "",
        formatVersion: String = "",
        writingApplication: String = "",
        writingLibrary: String = "",
        dateTakenMs: Long = 0L,
        lastModifiedMs: Long = 0L,
        chapters: List<ChapterInfoItem> = emptyList()
    ): MediaInfoReport {
        val parsedTags = ReleaseTagParser.parse(displayName)
        val mergedVideo = videoTracks.toMutableList()
        val mergedAudio = audioTracks.toMutableList()
        val mergedSubs = subtitleTracks.toMutableList()

        var effWidth = width.coerceAtLeast(liveSnapshot?.videoWidth ?: 0)
        var effHeight = height.coerceAtLeast(liveSnapshot?.videoHeight ?: 0)
        val effDuration = durationMs.coerceAtLeast(liveSnapshot?.durationMs ?: 0L)
        var effBitrate = overallBitrateBps.coerceAtLeast(liveSnapshot?.bitrateBps ?: 0L)
        if (effBitrate <= 0L && sizeBytes > 0L && effDuration > 1000L) {
            effBitrate = ((sizeBytes * 8.0) / (effDuration / 1000.0)).toLong()
        }

        if (effWidth <= 0 || effHeight <= 0) {
            mergedVideo.firstOrNull()?.let { v ->
                if (effWidth <= 0 && v.width > 0) effWidth = v.width
                if (effHeight <= 0 && v.height > 0) effHeight = v.height
            }
        }

        if (liveSnapshot != null) {
            if (mergedVideo.isEmpty() && (liveSnapshot.videoTracks.isNotEmpty() || liveSnapshot.videoWidth > 0)) {
                mergedVideo += enrichVideoTrack(
                    VideoTrackInfo(
                        index = 0,
                        codec = liveSnapshot.codecName.ifBlank { parsedTags.videoCodecTag ?: "Video" },
                        width = effWidth,
                        height = effHeight,
                        frameRate = liveSnapshot.detectedFps,
                        bitrateBps = liveSnapshot.bitrateBps,
                        colorSpace = "BT.709",
                        hdrType = liveSnapshot.hdrLabel.ifBlank { parsedTags.hdrTag ?: "SDR" },
                        bitDepth = if (parsedTags.bitDepthTag == "10 BIT") 10 else if (parsedTags.bitDepthTag == "12 BIT") 12 else 8,
                        profile = "",
                        level = ""
                    ),
                    effDuration,
                    effBitrate,
                    sizeBytes
                )
            }
            if (mergedAudio.isEmpty() && liveSnapshot.audioTrackDetails.isNotEmpty()) {
                liveSnapshot.audioTrackDetails.forEachIndexed { idx, meta ->
                    val resolvedCodec = meta.codec.ifBlank { parsedTags.audioCodecTag ?: "Audio" }
                    mergedAudio += enrichAudioTrack(
                        AudioTrackInfo(
                            index = idx,
                            codec = resolvedCodec,
                            language = normalizeLanguageDisplay(meta.language),
                            channelCount = meta.channelCount,
                            sampleRateHz = meta.sampleRateHz,
                            bitrateBps = meta.bitrateBps,
                            isDefault = meta.isDefault || meta.isSelected || idx == 0,
                            title = meta.title,
                            id = meta.id.takeIf { it > 0 }?.toString() ?: "${idx + 2}",
                            channelLayout = meta.channelLayout
                        ),
                        effDuration,
                        parsedTags
                    )
                }
            } else if (mergedAudio.isEmpty() && liveSnapshot.audioTracks.isNotEmpty()) {
                val layoutCh = channelLayoutToCount(liveSnapshot.channelLayout)
                liveSnapshot.audioTracks.forEachIndexed { idx, a ->
                    val parts = a.label.split("•").map { it.trim() }
                    val langPart = parts.firstOrNull().orEmpty()
                    val detailPart = parts.drop(1).joinToString(" • ")
                    mergedAudio += enrichAudioTrack(
                        AudioTrackInfo(
                            index = idx,
                            codec = detailPart.ifBlank { parsedTags.audioCodecTag ?: "Audio" },
                            language = langPart,
                            channelCount = layoutCh,
                            sampleRateHz = 0,
                            bitrateBps = 0L,
                            isDefault = a.selected || idx == 0,
                            title = a.label,
                            channelLayout = liveSnapshot.channelLayout
                        ),
                        effDuration,
                        parsedTags
                    )
                }
            } else if (mergedAudio.isNotEmpty() && liveSnapshot.audioTrackDetails.isNotEmpty()) {
                for (i in mergedAudio.indices) {
                    val existing = mergedAudio[i]
                    val meta = liveSnapshot.audioTrackDetails.getOrNull(i) ?: continue
                    val filledCh = if (existing.channelCount > 0) existing.channelCount else meta.channelCount
                    val filledSr = if (existing.sampleRateHz > 0) existing.sampleRateHz else meta.sampleRateHz
                    val filledBr = if (existing.bitrateBps > 0L) existing.bitrateBps else meta.bitrateBps
                    if (filledCh != existing.channelCount || filledSr != existing.sampleRateHz || filledBr != existing.bitrateBps) {
                        mergedAudio[i] = existing.copy(
                            channelCount = filledCh,
                            sampleRateHz = filledSr,
                            bitrateBps = filledBr,
                            channelLayout = existing.channelLayout.ifBlank { channelsToLayoutString(filledCh) }
                        )
                    }
                }
            }
            if (mergedSubs.isEmpty() && liveSnapshot.subtitleTracks.isNotEmpty()) {
                liveSnapshot.subtitleTracks.forEachIndexed { idx, s ->
                    val langPart = s.label.substringBefore("•").trim()
                    mergedSubs += SubtitleTrackInfo(
                        index = idx,
                        language = langPart,
                        format = parsedTags.subtitleTags.firstOrNull() ?: "UTF-8",
                        isDefault = s.selected || idx == 0,
                        isForced = s.label.contains("Forced", ignoreCase = true),
                        isHearingImpaired = s.label.contains("SDH", ignoreCase = true),
                        title = s.label,
                        id = "${idx + 4}",
                        codecId = subtitleFormatToCodecId(parsedTags.subtitleTags.firstOrNull() ?: "UTF-8"),
                        codecIdInfo = "UTF-8 Plain Text",
                        durationMs = effDuration
                    )
                }
            }
        }

        val resolvedChapters = chapters.ifEmpty {
            liveSnapshot?.chapters?.mapIndexed { idx, c -> ChapterInfoItem(idx, c.title, c.startMs) } ?: emptyList()
        }

        val enrichedVideos = mergedVideo.map { enrichVideoTrack(it, effDuration, effBitrate, sizeBytes) }
        val enrichedAudios = mergedAudio.map { enrichAudioTrack(it, effDuration, parsedTags) }

        val containerFormat = resolveContainerFormat(mimeType, displayName, uriString)
        val liveResBadge = resolveLiveResolutionBadge(effWidth, effHeight, parsedTags.resolutionTag)
        val adjustedFilenameBadges = ReleaseTagParser.toBadges(parsedTags).map { b ->
            if (b.badgeType == BadgeType.RESOLUTION && liveResBadge != null) {
                b.copy(label = liveResBadge)
            } else {
                b
            }
        }.toMutableList()
        if (liveResBadge != null && adjustedFilenameBadges.none { it.badgeType == BadgeType.RESOLUTION }) {
            val insertAt = if (adjustedFilenameBadges.firstOrNull()?.badgeType == BadgeType.SOURCE) 1 else 0
            adjustedFilenameBadges.add(insertAt, MediaSpecBadge(liveResBadge, BadgeType.RESOLUTION))
        }

        val codecBadges = buildCodecBadges(enrichedVideos, enrichedAudios, mergedSubs, parsedTags, liveResBadge)
        val finalBadges = mergeBadges(adjustedFilenameBadges, codecBadges)
        val resLabel = buildResolutionLabel(effWidth, effHeight, parsedTags.resolutionTag)
        val topFps = enrichedVideos.firstOrNull()?.frameRate?.takeIf { it > 0f } ?: (liveSnapshot?.detectedFps ?: 0f)

        val partialReport = MediaInfoReport(
            containerFormat = containerFormat,
            fileName = displayName,
            uriString = uriString,
            mimeType = mimeType,
            width = effWidth,
            height = effHeight,
            resolutionLabel = resLabel,
            fileSizeBytes = sizeBytes,
            durationMs = effDuration,
            overallBitrateBps = effBitrate,
            specBadges = finalBadges,
            videoTracks = enrichedVideos,
            audioTracks = enrichedAudios,
            subtitleTracks = mergedSubs,
            uniqueId = uniqueId,
            completeName = completeName.ifBlank { displayName },
            formatVersion = formatVersion,
            frameRate = topFps,
            writingApplication = writingApplication,
            writingLibrary = writingLibrary,
            dateTakenMs = dateTakenMs,
            lastModifiedMs = lastModifiedMs,
            chapters = resolvedChapters
        )
        return partialReport.copy(rawMediaInfoText = buildRawReportText(partialReport))
    }

    // ── Merging Helpers ──────────────────────────────────────────────────────

    private fun mergeVideoTracks(
        container: ContainerMetadataParser.ParsedContainerInfo?,
        mmrTracks: List<VideoTrackInfo>,
        exoTracks: Tracks?,
        tags: ReleaseTagParser.ParsedReleaseTags,
        wFallback: Int,
        hFallback: Int,
        durMs: Long,
        overallBr: Long,
        fileSizeBytes: Long
    ): List<VideoTrackInfo> {
        val containerVideos = container?.tracks?.filter { it.trackType == 1 }.orEmpty()
        if (containerVideos.isNotEmpty()) {
            return containerVideos.mapIndexed { idx, ct ->
                val mmr = mmrTracks.getOrNull(idx)
                val codecLabel = codecIdToVideoLabel(ct.codecId, tags.videoCodecTag)
                val w = ct.width.takeIf { it > 0 } ?: (mmr?.width ?: wFallback)
                val h = ct.height.takeIf { it > 0 } ?: (mmr?.height ?: hFallback)
                val fps = ct.frameRate.takeIf { it > 0f } ?: (mmr?.frameRate ?: 24f)
                val primaries = ct.colorPrimaries.ifBlank { mmr?.colorSpace ?: "BT.709" }
                val hdr = resolveHdrFromStrings(ct.transferCharacteristics, ct.colorPrimaries, mmr?.hdrType ?: tags.hdrTag)
                val depth = ct.bitDepth.takeIf { it > 0 } ?: (mmr?.bitDepth ?: if (tags.bitDepthTag == "10 BIT") 10 else 8)
                val aspectRatio = computeAspectRatioString(
                    ct.displayWidth.takeIf { it > 0 } ?: w,
                    ct.displayHeight.takeIf { it > 0 } ?: h
                )
                enrichVideoTrack(
                    VideoTrackInfo(
                        index = idx,
                        codec = codecLabel,
                        width = w,
                        height = h,
                        frameRate = fps,
                        bitrateBps = mmr?.bitrateBps?.takeIf { it > 0L } ?: 0L,
                        colorSpace = "YUV",
                        hdrType = hdr,
                        bitDepth = depth,
                        profile = ct.profile.ifBlank { mmr?.profile.orEmpty() },
                        level = ct.level.ifBlank { mmr?.level.orEmpty() },
                        id = ct.number.takeIf { it > 0 }?.toString() ?: "${idx + 1}",
                        format = codecToShortFormat(codecLabel),
                        formatInfo = codecToFormatInfo(codecLabel),
                        formatProfile = ct.profile.ifBlank { mmr?.profile.orEmpty() },
                        cabac = ct.cabac,
                        codecId = ct.codecId,
                        durationMs = durMs,
                        displayAspectRatio = aspectRatio,
                        frameRateMode = if (fps > 0f) "Constant" else "",
                        chromaSubsampling = ct.chromaSubsampling.ifBlank { "4:2:0" },
                        scanType = "Progressive",
                        writingLibrary = ct.writingLibrary,
                        encodingSettings = ct.encodingSettings,
                        isDefault = ct.isDefault,
                        isForced = ct.isForced,
                        colorRange = ct.colorRange.ifBlank { mmr?.colorRange.orEmpty() },
                        colorPrimaries = primaries,
                        transferCharacteristics = ct.transferCharacteristics.ifBlank { primaries },
                        matrixCoefficients = ct.matrixCoefficients.ifBlank { primaries }
                    ),
                    durMs,
                    overallBr,
                    fileSizeBytes
                )
            }
        }
        if (mmrTracks.isNotEmpty()) {
            return mmrTracks.map { enrichVideoTrack(it, durMs, overallBr, fileSizeBytes) }
        }
        val exoOut = mutableListOf<VideoTrackInfo>()
        exoTracks?.groups?.forEachIndexed { gi, group ->
            if (group.type == C.TRACK_TYPE_VIDEO && group.length > 0) {
                val fmt = group.getTrackFormat(0)
                exoOut += enrichVideoTrack(
                    VideoTrackInfo(
                        index = gi,
                        codec = mimeToVideoCodecLabel(fmt.sampleMimeType ?: fmt.codecs.orEmpty(), 0, tags.videoCodecTag),
                        width = fmt.width.coerceAtLeast(wFallback),
                        height = fmt.height.coerceAtLeast(hFallback),
                        frameRate = fmt.frameRate.takeIf { it > 0f } ?: 24f,
                        bitrateBps = fmt.bitrate.toLong().coerceAtLeast(0L),
                        colorSpace = "YUV",
                        hdrType = tags.hdrTag ?: "SDR",
                        bitDepth = if (tags.bitDepthTag == "10 BIT") 10 else 8,
                        profile = fmt.codecs.orEmpty(),
                        level = "",
                        id = "${gi + 1}"
                    ),
                    durMs,
                    overallBr,
                    fileSizeBytes
                )
            }
        }
        return exoOut
    }

    private fun mergeAudioTracks(
        container: ContainerMetadataParser.ParsedContainerInfo?,
        mmrTracks: List<AudioTrackInfo>,
        exoTracks: Tracks?,
        playerAudioTracks: List<PlayerTrackOption>,
        tags: ReleaseTagParser.ParsedReleaseTags,
        durMs: Long,
        fileSizeBytes: Long
    ): List<AudioTrackInfo> {
        val containerAudios = container?.tracks?.filter { it.trackType == 2 }.orEmpty()
        val exoAudioFormats = buildList {
            exoTracks?.groups?.forEach { group ->
                if (group.type == C.TRACK_TYPE_AUDIO && group.length > 0) {
                    for (i in 0 until group.length) {
                        add(group.getTrackFormat(i))
                    }
                }
            }
        }
        if (containerAudios.isNotEmpty()) {
            return containerAudios.mapIndexed { idx, ct ->
                val mmr = mmrTracks.getOrNull(idx)
                val exoFmt = exoAudioFormats.getOrNull(idx) ?: exoAudioFormats.firstOrNull {
                    ct.channels > 0 && it.channelCount == ct.channels
                }
                val exoBr = (exoFmt?.bitrate?.takeIf { it > 0 } ?: exoFmt?.averageBitrate?.takeIf { it > 0 } ?: exoFmt?.peakBitrate?.takeIf { it > 0 })?.toLong() ?: 0L
                val isAtmos = (ct.codecId.contains("EAC3", true) || ct.codecId.contains("TRUEHD", true) || ct.codecId.equals("ec-3", true)) &&
                    (ct.name.contains("Atmos", true) || exoFmt?.codecs?.contains("ec+3", true) == true || exoFmt?.codecs?.contains("joc", true) == true)
                val codecLabel = codecIdToAudioLabel(ct.codecId, isAtmos, tags.audioCodecTag)
                val fmtShort = audioCodecIdToFormat(ct.codecId, isAtmos)
                val fmtInfo = audioCodecIdToFormatInfo(ct.codecId, isAtmos)
                val commName = audioCodecIdToCommercialName(ct.codecId, isAtmos)
                val ch = ct.channels.takeIf { it > 0 } ?: (exoFmt?.channelCount?.takeIf { it > 0 } ?: (mmr?.channelCount ?: 0))
                val sr = ct.sampleRate.takeIf { it > 0 } ?: (exoFmt?.sampleRate?.takeIf { it > 0 } ?: (mmr?.sampleRateHz ?: 0))
                val br = ct.bitrateBps.takeIf { it > 0L } ?: exoBr.takeIf { it > 0L } ?: (mmr?.bitrateBps?.takeIf { it > 0L } ?: 0L)
                val streamSize = if (br > 0L && durMs > 1000L) ((br * (durMs / 1000.0)) / 8.0).toLong() else 0L
                val frameRate = if (sr > 0) {
                    when {
                        ct.codecId.contains("EAC3", true) || ct.codecId.contains("AC3", true) || ct.codecId.equals("ac-3", true) || ct.codecId.equals("ec-3", true) -> sr / 1536f
                        ct.codecId.contains("AAC", true) || ct.codecId.equals("mp4a", true) -> sr / 1024f
                        ct.codecId.contains("OPUS", true) -> 50f
                        else -> 0f
                    }
                } else 0f
                AudioTrackInfo(
                    index = idx,
                    codec = codecLabel,
                    language = normalizeLanguageDisplay(ct.language.ifBlank { mmr?.language.orEmpty() }),
                    channelCount = ch,
                    sampleRateHz = sr,
                    bitrateBps = br,
                    isDefault = ct.isDefault,
                    title = ct.name.ifBlank { mmr?.title.orEmpty() },
                    id = ct.number.takeIf { it > 0 }?.toString() ?: "${idx + 2}",
                    format = fmtShort,
                    formatInfo = fmtInfo,
                    commercialName = commName,
                    codecId = ct.codecId,
                    durationMs = durMs,
                    bitrateMode = if (ct.codecId.contains("OPUS", true) || ct.codecId.contains("FLAC", true)) "Variable" else if (br > 0L) "Constant" else "",
                    channelLayout = channelsToLayoutString(ch),
                    frameRateFps = frameRate,
                    compressionMode = if (ct.codecId.contains("TRUEHD", true) || ct.codecId.contains("FLAC", true)) "Lossless" else "Lossy",
                    streamSizeBytes = if (fileSizeBytes > 0L) streamSize.takeIf { it in 1L..fileSizeBytes } ?: 0L else streamSize.coerceAtLeast(0L),
                    serviceKind = if (ct.codecId.contains("AC3", true)) "Complete Main" else "",
                    isForced = ct.isForced
                )
            }
        }
        if (mmrTracks.isNotEmpty()) {
            return mmrTracks.map { enrichAudioTrack(it, durMs, tags) }
        }
        val exoOut = mutableListOf<AudioTrackInfo>()
        var exoTrackOrdinal = 0
        exoTracks?.groups?.forEach { group ->
            if (group.type == C.TRACK_TYPE_AUDIO && group.length > 0) {
                for (ti in 0 until group.length) {
                    val fmt = group.getTrackFormat(ti)
                    val exoBr = (fmt.bitrate.takeIf { it > 0 } ?: fmt.averageBitrate.takeIf { it > 0 } ?: fmt.peakBitrate.takeIf { it > 0 })?.toLong() ?: 0L
                    val trackCodecStr = fmt.codecs ?: fmt.sampleMimeType.orEmpty()
                    exoOut += enrichAudioTrack(
                        AudioTrackInfo(
                            index = exoTrackOrdinal,
                            codec = mimeToAudioCodecLabel(fmt.sampleMimeType ?: trackCodecStr, tags.audioCodecTag),
                            language = normalizeLanguageDisplay(fmt.language.orEmpty()),
                            channelCount = fmt.channelCount.coerceAtLeast(0),
                            sampleRateHz = fmt.sampleRate.coerceAtLeast(0),
                            bitrateBps = exoBr,
                            isDefault = group.isTrackSelected(ti),
                            title = fmt.label ?: "",
                            id = "${exoTrackOrdinal + 2}",
                            codecId = fmt.codecs.orEmpty()
                        ),
                        durMs,
                        tags
                    )
                    exoTrackOrdinal++
                }
            }
        }
        if (exoOut.isNotEmpty()) return exoOut

        return playerAudioTracks.filterNot { it.label.equals("Off", true) }.mapIndexed { idx, opt ->
            val parts = opt.label.split("•").map { it.trim() }
            enrichAudioTrack(
                AudioTrackInfo(
                    index = idx,
                    codec = parts.getOrNull(1).orEmpty().ifBlank { tags.audioCodecTag ?: "Audio" },
                    language = parts.firstOrNull().orEmpty(),
                    channelCount = channelLayoutToCount(opt.label),
                    sampleRateHz = 0,
                    bitrateBps = 0L,
                    isDefault = opt.selected || idx == 0,
                    title = opt.label,
                    id = "${idx + 2}"
                ),
                durMs,
                tags
            )
        }
    }

    private fun mergeSubtitleTracks(
        container: ContainerMetadataParser.ParsedContainerInfo?,
        mmrTracks: List<SubtitleTrackInfo>,
        exoTracks: Tracks?,
        playerSubTracks: List<PlayerTrackOption>,
        tags: ReleaseTagParser.ParsedReleaseTags,
        durMs: Long
    ): List<SubtitleTrackInfo> {
        val containerSubs = container?.tracks?.filter { it.trackType == 17 }.orEmpty()
        if (containerSubs.isNotEmpty()) {
            return containerSubs.mapIndexed { idx, ct ->
                val fmtShort = subtitleCodecIdToFormat(ct.codecId)
                val langDisplay = normalizeLanguageDisplay(ct.language)
                val title = ct.name.ifBlank { langDisplay }
                val isSdh = title.contains("SDH", true)
                SubtitleTrackInfo(
                    index = idx,
                    language = langDisplay.ifBlank { ct.language },
                    format = fmtShort,
                    isDefault = ct.isDefault,
                    isForced = ct.isForced,
                    isHearingImpaired = isSdh,
                    title = title,
                    id = ct.number.takeIf { it > 0 }?.toString() ?: "${idx + 4}",
                    codecId = ct.codecId,
                    codecIdInfo = subtitleCodecIdToInfo(ct.codecId),
                    durationMs = durMs
                )
            }
        }
        if (mmrTracks.isNotEmpty()) return mmrTracks
        val exoOut = mutableListOf<SubtitleTrackInfo>()
        exoTracks?.groups?.forEachIndexed { gi, group ->
            if (group.type == C.TRACK_TYPE_TEXT && group.length > 0) {
                val fmt = group.getTrackFormat(0)
                val shortFmt = mimeToSubtitleLabel(fmt.sampleMimeType.orEmpty())
                exoOut += SubtitleTrackInfo(
                    index = gi,
                    language = normalizeLanguageDisplay(fmt.language.orEmpty()),
                    format = shortFmt,
                    isDefault = group.isTrackSelected(0),
                    isForced = fmt.selectionFlags and C.SELECTION_FLAG_FORCED != 0,
                    isHearingImpaired = (fmt.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND or C.ROLE_FLAG_DESCRIBES_VIDEO) != 0) ||
                        (fmt.label?.contains("SDH", ignoreCase = true) == true),
                    title = fmt.label ?: "",
                    id = "${gi + 4}",
                    codecId = subtitleFormatToCodecId(shortFmt),
                    codecIdInfo = if (shortFmt == "ASS") "Advanced SubStation Alpha" else "UTF-8 Plain Text",
                    durationMs = durMs
                )
            }
        }
        if (exoOut.isNotEmpty()) return exoOut

        return playerSubTracks.filterNot {
            it.label.equals("Off", true) || it.label.equals("None", true)
        }.mapIndexed { idx, opt ->
            val fmtShort = tags.subtitleTags.firstOrNull() ?: "UTF-8"
            SubtitleTrackInfo(
                index = idx,
                language = opt.label.substringBefore("•").trim(),
                format = fmtShort,
                isDefault = opt.selected || idx == 0,
                isForced = opt.label.contains("Forced", true),
                isHearingImpaired = opt.label.contains("SDH", true),
                title = opt.label,
                id = "${idx + 4}",
                codecId = subtitleFormatToCodecId(fmtShort),
                codecIdInfo = "UTF-8 Plain Text",
                durationMs = durMs
            )
        }
    }

    private fun enrichVideoTrack(
        t: VideoTrackInfo,
        durMs: Long,
        overallBr: Long,
        fileSizeBytes: Long
    ): VideoTrackInfo {
        val aspect = t.displayAspectRatio.ifBlank { computeAspectRatioString(t.width, t.height) }
        val br = t.bitrateBps.takeIf { it > 0L } ?: (overallBr * 0.85).toLong().coerceAtLeast(0L)
        val bpp = if (br > 0L && t.width > 0 && t.height > 0 && t.frameRate > 0f) {
            String.format(Locale.US, "%.3f", br.toDouble() / (t.width.toDouble() * t.height.toDouble() * t.frameRate.toDouble()))
        } else ""
        val estStreamSize = t.streamSizeBytes.takeIf { it > 0L }
            ?: if (br > 0L && durMs > 1000L) {
                val est = ((br * (durMs / 1000.0)) / 8.0).toLong().coerceAtLeast(0L)
                if (fileSizeBytes > 0L) est.coerceAtMost(fileSizeBytes) else est
            } else 0L
        return t.copy(
            id = t.id.ifBlank { "${t.index + 1}" },
            format = t.format.ifBlank { codecToShortFormat(t.codec) },
            formatInfo = t.formatInfo.ifBlank { codecToFormatInfo(t.codec) },
            codecId = t.codecId.ifBlank { videoLabelToCodecId(t.codec) },
            durationMs = t.durationMs.takeIf { it > 0L } ?: durMs,
            displayAspectRatio = aspect,
            frameRateMode = t.frameRateMode.ifBlank { if (t.frameRate > 0f) "Constant" else "" },
            colorSpace = "YUV",
            chromaSubsampling = t.chromaSubsampling.ifBlank { "4:2:0" },
            scanType = t.scanType.ifBlank { "Progressive" },
            bitsPerPixelFrame = bpp,
            streamSizeBytes = estStreamSize,
            colorRange = t.colorRange.ifBlank { "Limited" },
            colorPrimaries = t.colorPrimaries.ifBlank { t.colorSpace.ifBlank { "BT.709" } },
            transferCharacteristics = t.transferCharacteristics.ifBlank { t.colorSpace.ifBlank { "BT.709" } },
            matrixCoefficients = t.matrixCoefficients.ifBlank { t.colorSpace.ifBlank { "BT.709" } }
        )
    }

    private fun enrichAudioTrack(
        a: AudioTrackInfo,
        durMs: Long,
        tags: ReleaseTagParser.ParsedReleaseTags
    ): AudioTrackInfo {
        val isAtmos = a.codec.contains("Atmos", true) ||
            a.title.contains("Atmos", true) ||
            a.codecId.contains("ec+3", true) ||
            a.codecId.contains("joc", true) ||
            a.format.contains("JOC", true)
        val fmtShort = a.format.ifBlank {
            when {
                a.codec.contains("Digital+", true) || a.codec.contains("EAC3", true) || a.codec.contains("Atmos", true) ->
                    if (isAtmos) "E-AC-3 JOC" else "E-AC-3"
                a.codec.contains("TrueHD", true) -> if (isAtmos) "MLP FBA 16-ch" else "MLP FBA"
                a.codec == "DD" || a.codec.contains("AC-3", true) || a.codec.equals("AC3", true) -> "AC-3"
                else -> a.codec
            }
        }
        val fmtInfo = a.formatInfo.ifBlank {
            when {
                fmtShort == "E-AC-3 JOC" -> "Enhanced AC-3 with Joint Object Coding"
                fmtShort == "E-AC-3" -> "Enhanced AC-3"
                fmtShort == "AC-3" -> "Audio Coding 3"
                else -> a.codec
            }
        }
        val commercial = a.commercialName.ifBlank {
            when {
                isAtmos && fmtShort.startsWith("E-AC-3") -> "Dolby Digital Plus with Dolby Atmos"
                isAtmos && fmtShort.contains("MLP") -> "Dolby TrueHD with Dolby Atmos"
                fmtShort == "E-AC-3" -> "Dolby Digital Plus"
                fmtShort == "AC-3" -> "Dolby Digital"
                else -> ""
            }
        }
        val br = a.bitrateBps.coerceAtLeast(0L)
        val estSize = a.streamSizeBytes.takeIf { it > 0L } ?: if (br > 0L && durMs > 1000L) ((br * (durMs / 1000.0)) / 8.0).toLong() else 0L
        return a.copy(
            id = a.id.ifBlank { "${a.index + 2}" },
            format = fmtShort,
            formatInfo = fmtInfo,
            commercialName = commercial,
            codecId = a.codecId.ifBlank { audioLabelToCodecId(fmtShort) },
            durationMs = a.durationMs.takeIf { it > 0L } ?: durMs,
            bitrateBps = br,
            bitrateMode = a.bitrateMode.ifBlank { if (br > 0L) "Constant" else "" },
            channelLayout = a.channelLayout.ifBlank { channelsToLayoutString(a.channelCount) },
            compressionMode = a.compressionMode.ifBlank { if (a.codec.contains("TrueHD", true) || a.codec.contains("FLAC", true)) "Lossless" else "Lossy" },
            streamSizeBytes = estSize
        )
    }

    // ── Local ContentResolver Query ──────────────────────────────────────────

    private fun queryLocalContentMeta(context: Context, uri: Uri): ContentMeta {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme == "file") {
            val f = uri.path?.let(::File) ?: return ContentMeta()
            if (f.isFile) {
                return ContentMeta(
                    fileSize = f.length(),
                    filePath = f.absolutePath,
                    displayName = f.name,
                    lastModifiedMs = f.lastModified()
                )
            }
            return ContentMeta()
        }
        if (scheme != "content") return ContentMeta()
        var size = 0L
        var name: String? = null
        var path: String? = null
        var dateTaken = 0L
        var dateModified = 0L
        runCatching {
            val proj = arrayOf(
                OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.Video.Media.DATE_TAKEN
            )
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { idx ->
                        name = c.getString(idx)
                    }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { idx ->
                        size = c.getLong(idx).coerceAtLeast(0L)
                    }
                    @Suppress("DEPRECATION")
                    c.getColumnIndex(MediaStore.MediaColumns.DATA).takeIf { it >= 0 }?.let { idx ->
                        path = c.getString(idx)
                    }
                    c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED).takeIf { it >= 0 }?.let { idx ->
                        val sec = c.getLong(idx)
                        if (sec > 0L) dateModified = if (sec < 10_000_000_000L) sec * 1000L else sec
                    }
                    c.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN).takeIf { it >= 0 }?.let { idx ->
                        val ms = c.getLong(idx)
                        if (ms > 0L) dateTaken = ms
                    }
                }
            }
        }
        if (size <= 0L && !path.isNullOrBlank()) {
            val f = File(path)
            if (f.isFile) {
                size = f.length()
                if (dateModified <= 0L) dateModified = f.lastModified()
            }
        }
        if (size <= 0L) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) size = afd.length
                }
            }
        }
        return ContentMeta(size, path, name, dateTaken, dateModified)
    }

    // ── Raw MediaInfo Report Text Builder ────────────────────────────────────

    fun buildRawReportText(r: MediaInfoReport): String = buildString {
        appendLine("General")
        if (r.uniqueId.isNotBlank()) appendLine("Unique ID                                : ${r.uniqueId}")
        appendLine("Complete name                            : ${r.completeName.ifBlank { r.fileName }}")
        appendLine("Format                                   : ${r.containerFormat}")
        if (r.formatVersion.isNotBlank()) appendLine("Format version                           : ${r.formatVersion}")
        if (r.fileSizeBytes > 0L) appendLine("File size                                : ${formatSizeForRaw(r.fileSizeBytes)}")
        if (r.durationMs > 0L) appendLine("Duration                                 : ${formatDurationForRaw(r.durationMs)}")
        if (r.overallBitrateBps > 0L) appendLine("Overall bit rate                         : ${formatBitrateForRaw(r.overallBitrateBps)}")
        if (r.frameRate > 0f) appendLine("Frame rate                               : ${String.format(Locale.US, "%.3f FPS", r.frameRate)}")
        if (r.writingApplication.isNotBlank()) appendLine("Writing application                      : ${r.writingApplication}")
        if (r.writingLibrary.isNotBlank()) appendLine("Writing library                          : ${r.writingLibrary}")

        r.videoTracks.forEachIndexed { i, v ->
            appendLine()
            appendLine("Video${if (r.videoTracks.size > 1) " #${i + 1}" else ""}")
            appendLine("ID                                       : ${v.id.ifBlank { "${v.index + 1}" }}")
            appendLine("Format                                   : ${v.format.ifBlank { v.codec }}")
            if (v.formatInfo.isNotBlank()) appendLine("Format/Info                              : ${v.formatInfo}")
            if (v.formatProfile.isNotBlank()) appendLine("Format profile                           : ${v.formatProfile}")
            if (v.codecId.isNotBlank()) appendLine("Codec ID                                 : ${v.codecId}")
            appendLine("Width                                    : ${v.width} pixels")
            appendLine("Height                                   : ${v.height} pixels")
            if (v.displayAspectRatio.isNotBlank()) appendLine("Display aspect ratio                     : ${v.displayAspectRatio}")
            if (v.frameRate > 0f) appendLine("Frame rate                               : ${String.format(Locale.US, "%.3f FPS", v.frameRate)}")
            appendLine("Bit depth                                : ${v.bitDepth} bits")
            if (v.colorRange.isNotBlank()) appendLine("Color range                              : ${v.colorRange}")
            if (v.colorPrimaries.isNotBlank()) appendLine("Color primaries                          : ${v.colorPrimaries}")
            if (v.transferCharacteristics.isNotBlank()) appendLine("Transfer characteristics                 : ${v.transferCharacteristics}")
            if (v.matrixCoefficients.isNotBlank()) appendLine("Matrix coefficients                      : ${v.matrixCoefficients}")
            if (v.encodingSettings.isNotBlank()) appendLine("Encoding settings                        : ${v.encodingSettings}")
        }

        r.audioTracks.forEachIndexed { i, a ->
            appendLine()
            appendLine("Audio #${i + 1}")
            appendLine("ID                                       : ${a.id.ifBlank { "${a.index + 2}" }}")
            appendLine("Format                                   : ${a.format.ifBlank { a.codec }}")
            if (a.commercialName.isNotBlank()) appendLine("Commercial name                          : ${a.commercialName}")
            if (a.codecId.isNotBlank()) appendLine("Codec ID                                 : ${a.codecId}")
            if (a.channelCount > 0) appendLine("Channel(s)                               : ${a.channelCount} channels")
            if (a.channelLayout.isNotBlank()) appendLine("Channel layout                           : ${a.channelLayout}")
            if (a.sampleRateHz > 0) appendLine("Sampling rate                            : ${String.format(Locale.US, "%.1f kHz", a.sampleRateHz / 1000.0)}")
            if (a.bitrateBps > 0L) appendLine("Bit rate                                 : ${formatBitrateForRaw(a.bitrateBps)}")
            if (a.language.isNotBlank()) appendLine("Language                                 : ${a.language}")
            if (a.title.isNotBlank()) appendLine("Title                                    : ${a.title}")
            appendLine("Default                                  : ${if (a.isDefault) "Yes" else "No"}")
            appendLine("Forced                                   : ${if (a.isForced) "Yes" else "No"}")
        }

        r.subtitleTracks.forEachIndexed { i, s ->
            appendLine()
            appendLine("Text #${i + 1}")
            appendLine("ID                                       : ${s.id.ifBlank { "${s.index + 4}" }}")
            appendLine("Format                                   : ${s.format}")
            if (s.codecId.isNotBlank()) appendLine("Codec ID                                 : ${s.codecId}")
            if (s.codecIdInfo.isNotBlank()) appendLine("Codec ID/Info                            : ${s.codecIdInfo}")
            if (s.language.isNotBlank()) appendLine("Language                                 : ${s.language}")
            if (s.title.isNotBlank()) appendLine("Title                                    : ${s.title}")
            appendLine("Default                                  : ${if (s.isDefault) "Yes" else "No"}")
            appendLine("Forced                                   : ${if (s.isForced) "Yes" else "No"}")
        }

        if (r.chapters.isNotEmpty()) {
            appendLine()
            appendLine("Menu")
            val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
            r.chapters.forEach { ch ->
                val h = ch.startMs / 3600_000L
                val m = (ch.startMs % 3600_000L) / 60_000L
                val sec = (ch.startMs % 60_000L) / 1000L
                val ms = ch.startMs % 1000L
                appendLine(String.format(Locale.US, "%02d:%02d:%02d.%03d                             : %s", h, m, sec, ms, ch.title))
            }
        }
    }.trimEnd()

    // ── Container / Codec Mapping Tables ─────────────────────────────────────

    private fun resolveContainerFormat(mimeType: String, displayName: String, uriString: String): String {
        val nameLower = displayName.lowercase(Locale.ROOT)
        val uriLower = uriString.lowercase(Locale.ROOT)
        return when {
            mimeType.contains("matroska", ignoreCase = true) || nameLower.endsWith(".mkv") || uriLower.contains(".mkv") -> "MATROSKA"
            mimeType == "video/mp4" || mimeType == "video/m4v" || nameLower.endsWith(".mp4") || nameLower.endsWith(".m4v") -> "MP4"
            mimeType.contains("avi", ignoreCase = true) || nameLower.endsWith(".avi") -> "AVI"
            mimeType.contains("webm", ignoreCase = true) || nameLower.endsWith(".webm") -> "WEBM"
            mimeType.contains("mpeg", ignoreCase = true) || mimeType.contains("mp2t", ignoreCase = true) || nameLower.endsWith(".ts") || nameLower.endsWith(".m2ts") -> "MPEG-TS"
            mimeType.contains("quicktime", ignoreCase = true) || nameLower.endsWith(".mov") -> "QUICKTIME"
            mimeType.contains("x-flv", ignoreCase = true) || nameLower.endsWith(".flv") -> "FLV"
            else -> "VIDEO"
        }
    }

    private fun resolveLiveResolutionBadge(width: Int, height: Int, tagRes: String?): String? {
        if (width <= 0 || height <= 0) return tagRes
        return when {
            height >= 2050 || (width >= 3800 && height >= 1600) -> if (height >= 2000) "4K" else "${height}p"
            height in 1050..1200 -> "1080p"
            height in 750..1040 -> "${height}p"
            height in 680..749 -> "720p"
            height in 440..679 -> if (height in 470..490) "480p" else "${height}p"
            else -> "${height}p"
        }
    }

    private fun resolveHdrType(colorStd: Int, colorTrans: Int, colorRange: Int, tagHdr: String?): String {
        val isPQ = colorTrans == MediaFormat.COLOR_TRANSFER_ST2084
        val isHLG = colorTrans == MediaFormat.COLOR_TRANSFER_HLG
        // NOTE: MediaFormat.COLOR_STANDARD_BT2020 == 6 is shared by HDR10/HLG/BT.2020 SDR, NOT Dolby Vision.
        return when {
            tagHdr == "Dolby Vision"         -> "Dolby Vision"
            tagHdr == "HDR10+"               -> "HDR10+"
            isPQ                             -> "HDR10"
            isHLG                            -> "HLG"
            tagHdr != null && tagHdr != "SDR" -> tagHdr
            else                             -> "SDR"
        }
    }

    private fun resolveHdrFromStrings(transfer: String, primaries: String, fallback: String?): String = when {
        fallback == "Dolby Vision" -> "Dolby Vision"
        transfer.contains("PQ", true) || transfer.contains("2084") -> "HDR10"
        transfer.contains("HLG", true) -> "HLG"
        primaries.contains("2020") && fallback != null && fallback != "SDR" -> fallback
        fallback != null && fallback != "SDR" -> fallback
        else -> "SDR"
    }

    private fun resolveVideoBitDepth(fmt: MediaFormat, hdrType: String, tagDepth: String?): Int {
        return when {
            tagDepth == "10 BIT" || tagDepth == "12 BIT" ->
                if (tagDepth == "12 BIT") 12 else 10
            hdrType in listOf("HDR10", "HDR10+", "HLG", "Dolby Vision") -> 10
            else -> 8
        }
    }

    private fun resolveColorSpace(colorStd: Int): String = when (colorStd) {
        MediaFormat.COLOR_STANDARD_BT2020 -> "BT.2020"
        MediaFormat.COLOR_STANDARD_BT601_PAL, MediaFormat.COLOR_STANDARD_BT601_NTSC -> "BT.601"
        else -> "BT.709"
    }

    private fun mimeToVideoCodecLabel(mime: String, profile: Int, tagCodec: String?): String {
        if (!tagCodec.isNullOrBlank()) return tagCodec
        return when {
            mime.contains("av01") || mime.contains("av1")                       -> "AV1"
            mime.contains("hevc") || mime.contains("h265")                      -> "H.265"
            mime.contains("avc") || mime.contains("h264")                       -> "H.264"
            mime.contains("mp4v-es") || mime.contains("mpeg4")                  -> "MPEG-4"
            mime.contains("vp9")                                                -> "VP9"
            mime.contains("vp8")                                                -> "VP8"
            mime.contains("mpeg2")                                              -> "MPEG-2"
            else -> mime.substringAfterLast("/").uppercase(Locale.ROOT)
        }
    }

    private fun codecIdToVideoLabel(codecId: String, tagCodec: String?): String = when {
        codecId.contains("AVC", true) || codecId.equals("avc1", true) -> "H.264"
        codecId.contains("HEVC", true) || codecId.equals("hvc1", true) || codecId.equals("hev1", true) -> "H.265"
        codecId.contains("AV1", true) || codecId.equals("av01", true) -> "AV1"
        codecId.contains("VP9", true) || codecId.equals("vp09", true) -> "VP9"
        codecId.contains("VP8", true) -> "VP8"
        !tagCodec.isNullOrBlank() -> tagCodec
        else -> codecId.ifBlank { "Video" }
    }

    private fun codecToShortFormat(codec: String): String = when {
        codec.contains("264") || codec.contains("AVC", true) -> "AVC"
        codec.contains("265") || codec.contains("HEVC", true) -> "HEVC"
        else -> codec
    }

    private fun codecToFormatInfo(codec: String): String = when {
        codec.contains("264") || codec.contains("AVC", true) -> "Advanced Video Codec"
        codec.contains("265") || codec.contains("HEVC", true) -> "High Efficiency Video Coding"
        codec.contains("AV1", true) -> "AOMedia Video 1"
        else -> codec
    }

    private fun videoLabelToCodecId(codec: String): String = when {
        codec.contains("264") || codec.contains("AVC", true) -> "V_MPEG4/ISO/AVC"
        codec.contains("265") || codec.contains("HEVC", true) -> "V_MPEGH/ISO/HEVC"
        codec.contains("AV1", true) -> "V_AV1"
        codec.contains("VP9", true) -> "V_VP9"
        else -> ""
    }

    private fun codecIdToAudioLabel(codecId: String, isAtmos: Boolean, tagAudio: String?): String = when {
        codecId.contains("EAC3", true) || codecId.equals("ec-3", true) -> if (isAtmos) "Dolby Atmos" else "Digital+"
        codecId.contains("TRUEHD", true) -> if (isAtmos) "Dolby Atmos" else "TrueHD"
        codecId.contains("AC3", true) || codecId.equals("ac-3", true) -> "DD"
        codecId.contains("DTS", true) -> "DTS"
        codecId.contains("OPUS", true) -> "OPUS"
        codecId.contains("AAC", true) || codecId.equals("mp4a", true) -> "AAC"
        codecId.contains("FLAC", true) -> "FLAC"
        !tagAudio.isNullOrBlank() -> tagAudio
        else -> codecId.ifBlank { "Audio" }
    }

    private fun audioCodecIdToFormat(codecId: String, isAtmos: Boolean): String = when {
        codecId.contains("EAC3", true) || codecId.equals("ec-3", true) -> if (isAtmos) "E-AC-3 JOC" else "E-AC-3"
        codecId.contains("AC3", true) || codecId.equals("ac-3", true) -> "AC-3"
        codecId.contains("TRUEHD", true) -> if (isAtmos) "MLP FBA 16-ch" else "MLP FBA"
        codecId.contains("OPUS", true) -> "Opus"
        codecId.contains("AAC", true) || codecId.equals("mp4a", true) -> "AAC LC"
        codecId.contains("FLAC", true) -> "FLAC"
        codecId.contains("DTS", true) -> "DTS"
        else -> codecId
    }

    private fun audioCodecIdToFormatInfo(codecId: String, isAtmos: Boolean): String = when {
        codecId.contains("EAC3", true) || codecId.equals("ec-3", true) ->
            if (isAtmos) "Enhanced AC-3 with Joint Object Coding" else "Enhanced AC-3"
        codecId.contains("AC3", true) -> "Audio Coding 3"
        codecId.contains("TRUEHD", true) -> "Meridian Lossless Packing FBA"
        codecId.contains("AAC", true) -> "Advanced Audio Codec Low Complexity"
        else -> codecId
    }

    private fun audioCodecIdToCommercialName(codecId: String, isAtmos: Boolean): String = when {
        codecId.contains("EAC3", true) || codecId.equals("ec-3", true) ->
            if (isAtmos) "Dolby Digital Plus with Dolby Atmos" else "Dolby Digital Plus"
        codecId.contains("TRUEHD", true) ->
            if (isAtmos) "Dolby TrueHD with Dolby Atmos" else "Dolby TrueHD"
        codecId.contains("AC3", true) -> "Dolby Digital"
        else -> ""
    }

    private fun audioLabelToCodecId(fmt: String): String = when {
        fmt.contains("E-AC-3", true) -> "A_EAC3"
        fmt.contains("AC-3", true) -> "A_AC3"
        fmt.contains("Opus", true) -> "A_OPUS"
        fmt.contains("AAC", true) -> "A_AAC-2"
        fmt.contains("FLAC", true) -> "A_FLAC"
        fmt.contains("MLP", true) -> "A_TRUEHD"
        fmt.contains("DTS", true) -> "A_DTS"
        else -> ""
    }

    private fun estimateAudioBitrate(codecOrId: String, ch: Int): Long = when {
        codecOrId.contains("EAC3", true) || codecOrId.contains("E-AC-3", true) -> if (ch >= 6) 384_000L else 192_000L
        codecOrId.contains("AC3", true) || codecOrId.contains("AC-3", true) -> if (ch >= 6) 384_000L else 192_000L
        codecOrId.contains("AAC", true) -> if (ch >= 6) 256_000L else 128_000L
        codecOrId.contains("OPUS", true) -> if (ch >= 6) 256_000L else 128_000L
        codecOrId.contains("MP3", true) -> 192_000L
        codecOrId.contains("FLAC", true) || codecOrId.contains("TRUEHD", true) -> if (ch >= 6) 1_500_000L else 700_000L
        else -> 0L
    }

    private fun mimeToAudioCodecLabel(mime: String, tagAudio: String?): String {
        val m = mime.lowercase(Locale.ROOT)
        return when {
            m.contains("eac3") || m.contains("ec-3") -> "Digital+"
            m.contains("ac3") || m.contains("ac-3") -> "DD"
            m.contains("truehd") || m.contains("true-hd") -> "TrueHD"
            m.contains("dts") -> "DTS"
            m.contains("aac") || m.contains("mp4a") -> "AAC"
            m.contains("flac") -> "FLAC"
            m.contains("opus") -> "OPUS"
            m.contains("vorbis") -> "Vorbis"
            m.contains("mp3") || m.contains("mpeg") -> "MP3"
            !tagAudio.isNullOrBlank() -> tagAudio
            else -> mime.substringAfterLast("/").uppercase(Locale.ROOT).ifBlank { "Audio" }
        }
    }

    private fun mimeToSubtitleLabel(mime: String): String = when {
        mime.contains("subrip") || mime.contains("srt") -> "SRT"
        mime.contains("ass") || mime.contains("ssa")    -> "ASS"
        mime.contains("vtt")                            -> "VTT"
        mime.contains("ttml")                           -> "TTML"
        mime.contains("pgs") || mime.contains("pgssub") -> "PGS"
        else -> "SUB"
    }

    private fun subtitleCodecIdToFormat(codecId: String): String = when {
        codecId.equals("S_TEXT/UTF8", true) -> "UTF-8"
        codecId.contains("ASS", true) -> "ASS"
        codecId.contains("SSA", true) -> "SSA"
        codecId.contains("WEBVTT", true) -> "WebVTT"
        codecId.contains("PGS", true) -> "PGS"
        codecId.contains("VOBSUB", true) -> "VobSub"
        else -> codecId.ifBlank { "UTF-8" }
    }

    private fun subtitleCodecIdToInfo(codecId: String): String = when {
        codecId.equals("S_TEXT/UTF8", true) -> "UTF-8 Plain Text"
        codecId.contains("ASS", true) -> "Advanced SubStation Alpha"
        codecId.contains("SSA", true) -> "SubStation Alpha"
        codecId.contains("PGS", true) -> "Presentation Graphic Stream"
        codecId.contains("WEBVTT", true) -> "Web Video Text Tracks"
        else -> codecId
    }

    private fun subtitleFormatToCodecId(fmt: String): String = when {
        fmt.equals("SRT", true) || fmt.equals("UTF-8", true) -> "S_TEXT/UTF8"
        fmt.equals("ASS", true) -> "S_TEXT/ASS"
        fmt.equals("VTT", true) || fmt.equals("WebVTT", true) -> "S_TEXT/WEBVTT"
        fmt.equals("PGS", true) -> "S_HDMV/PGS"
        else -> "S_TEXT/UTF8"
    }

    private fun normalizeLanguageDisplay(raw: String): String {
        val clean = raw.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || clean == "und") return ""
        return when (clean) {
            "hin", "hi" -> "Hindi"
            "eng", "en" -> "English"
            "mal", "ml" -> "Malayalam"
            "tam", "ta" -> "Tamil"
            "tel", "te" -> "Telugu"
            "kan", "kn" -> "Kannada"
            "jpn", "ja" -> "Japanese"
            "kor", "ko" -> "Korean"
            "spa", "es" -> "Spanish"
            "fre", "fra", "fr" -> "French"
            "ger", "deu", "de" -> "German"
            else -> Locale.forLanguageTag(clean.replace('_', '-'))
                .getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(clean, true) }
                ?: raw.replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    private fun channelsToLayoutString(ch: Int): String = when (ch) {
        8 -> "L R C LFE Ls Rs Lb Rb"
        6 -> "L R C LFE Ls Rs"
        2 -> "L R"
        1 -> "C"
        else -> ""
    }

    private fun computeAspectRatioString(w: Int, h: Int): String {
        if (w <= 0 || h <= 0) return ""
        val ratio = w.toDouble() / h.toDouble()
        return when {
            abs(ratio - 16.0 / 9.0) < 0.03 -> "16:9"
            abs(ratio - 4.0 / 3.0) < 0.03 -> "4:3"
            abs(ratio - 2.39) < 0.05 -> "2.39:1"
            abs(ratio - 2.35) < 0.04 -> "2.35:1"
            else -> String.format(Locale.US, "%.2f:1", ratio)
        }
    }

    private fun buildCodecBadges(
        video: List<VideoTrackInfo>,
        audio: List<AudioTrackInfo>,
        subs: List<SubtitleTrackInfo>,
        tags: ReleaseTagParser.ParsedReleaseTags,
        liveResBadge: String?
    ): List<MediaSpecBadge> {
        val list = mutableListOf<MediaSpecBadge>()
        if (tags.resolutionTag == null && liveResBadge != null) {
            list += MediaSpecBadge(liveResBadge, BadgeType.RESOLUTION)
        }
        video.firstOrNull()?.let { v ->
            if (tags.videoCodecTag == null && v.codec.isNotBlank()) list += MediaSpecBadge(v.codec, BadgeType.VIDEO_CODEC)
            if (tags.bitDepthTag == null && v.bitDepth > 0) list += MediaSpecBadge("${v.bitDepth} BIT", BadgeType.BIT_DEPTH)
            if (tags.hdrTag == null && v.hdrType.isNotBlank()) list += MediaSpecBadge(v.hdrType, BadgeType.HDR)
        }
        audio.firstOrNull()?.let { a ->
            if (tags.audioCodecTags.isEmpty() && tags.audioCodecTag == null && a.codec.isNotBlank()) {
                list += MediaSpecBadge(a.codec, BadgeType.AUDIO_CODEC)
            }
            if (tags.channelsTag == null && a.channelCount > 0) {
                list += MediaSpecBadge(channelCountToLabel(a.channelCount), BadgeType.CHANNELS)
            }
        }
        subs.forEach { s ->
            val badgeLabel = when {
                s.format.equals("UTF-8", true) -> "SRT"
                s.format.isNotBlank() && s.format != "SUB" -> s.format
                else -> null
            }
            if (badgeLabel != null) list += MediaSpecBadge(badgeLabel, BadgeType.SUBTITLE)
            if (s.isHearingImpaired) list += MediaSpecBadge("SDH", BadgeType.SUBTITLE)
        }
        return list
    }

    private fun channelCountToLabel(ch: Int): String = when (ch) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "2.0"
        1 -> "1.0"
        else -> "$ch ch"
    }

    private fun channelLayoutToCount(layout: String): Int {
        val low = layout.lowercase(Locale.ROOT)
        return when {
            "7.1" in low || "8 ch" in low -> 8
            "5.1" in low || "6 ch" in low -> 6
            "mono" in low || "1.0" in low -> 1
            else -> 2
        }
    }

    private fun mergeBadges(
        filenameBadges: List<MediaSpecBadge>,
        codecBadges: List<MediaSpecBadge>
    ): List<MediaSpecBadge> {
        val singleSlotTypes = setOf(
            BadgeType.SOURCE,
            BadgeType.RESOLUTION,
            BadgeType.VIDEO_CODEC,
            BadgeType.BIT_DEPTH,
            BadgeType.CHANNELS
        )
        val coveredSingleTypes = filenameBadges.map { it.badgeType }.filter { it in singleSlotTypes }.toSet()
        val seenKeys = filenameBadges.map { it.badgeType to it.label.lowercase(Locale.ROOT) }.toMutableSet()
        val out = filenameBadges.toMutableList()
        for (badge in codecBadges) {
            if (badge.badgeType in coveredSingleTypes) continue
            val key = badge.badgeType to badge.label.lowercase(Locale.ROOT)
            if (seenKeys.add(key)) {
                out += badge
            }
        }
        return out
    }

    private fun buildResolutionLabel(width: Int, height: Int, tagRes: String?): String {
        if (width > 0 && height > 0) {
            return when {
                height >= 2050 || (width >= 3800 && height >= 2000) -> "4K UHD"
                width >= 1900 && height in 1060..1120 -> "1080p FHD"
                width == 1280 && height == 720 -> "720p HD"
                else -> "${width}×${height}"
            }
        }
        if (!tagRes.isNullOrBlank()) {
            return when (tagRes) {
                "4K"    -> "4K UHD"
                "1080p" -> "1080p FHD"
                "720p"  -> "720p HD"
                else    -> tagRes
            }
        }
        return "—"
    }

    private fun formatSizeForRaw(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) String.format(Locale.US, "%.2f GiB", gb)
        else String.format(Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0))
    }

    private fun formatDurationForRaw(ms: Long): String {
        val totalMin = ms / 60_000L
        val h = totalMin / 60L
        val m = totalMin % 60L
        val s = (ms % 60_000L) / 1000L
        return if (h > 0L) "$h h $m min" else "$m min $s s"
    }

    private fun formatBitrateForRaw(bps: Long): String {
        val kbps = bps / 1000L
        val syms = DecimalFormatSymbols(Locale.US).apply { groupingSeparator = ' ' }
        return "${DecimalFormat("#,###", syms).format(kbps)} kb/s"
    }
}
