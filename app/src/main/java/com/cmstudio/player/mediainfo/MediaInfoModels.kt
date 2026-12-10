package com.cmstudio.player.mediainfo

import androidx.compose.ui.graphics.Color

// ─── Badge Types ─────────────────────────────────────────────────────────────

enum class BadgeType {
    SOURCE,       // WEB-DL, BluRay, REMUX, HDTV, iTunes, AMZN
    RESOLUTION,   // 1080p, 4K, 816p, 720p
    VIDEO_CODEC,  // H.264/AVC, H.265/HEVC, AV1, VP9
    BIT_DEPTH,    // 8 BIT, 10 BIT, 12 BIT
    HDR,          // SDR, HDR10, HDR10+, Dolby Vision, HLG
    AUDIO_CODEC,  // Dolby Atmos, Digital+ (DDP), TrueHD, DTS, AAC
    CHANNELS,     // 5.1, 7.1, 2.0, Stereo
    SUBTITLE,     // SRT, ASS, PGS, SDH
    CONTAINER     // MKV/MATROSKA, MP4, AVI, TS
}

data class MediaSpecBadge(
    val label: String,
    val badgeType: BadgeType,
    val colorTint: Color? = null   // null = use theme default per type
)

// ─── Track & Chapter Models ──────────────────────────────────────────────────

data class VideoTrackInfo(
    val index: Int,
    val codec: String,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val bitrateBps: Long,
    val colorSpace: String,
    val hdrType: String,
    val bitDepth: Int,
    val profile: String,
    val level: String,
    val id: String = "",
    val format: String = "",
    val formatInfo: String = "",
    val formatProfile: String = "",
    val cabac: String = "",
    val refFrames: String = "",
    val gopSettings: String = "",
    val codecId: String = "",
    val durationMs: Long = 0L,
    val nominalBitrateBps: Long = 0L,
    val displayAspectRatio: String = "",
    val frameRateMode: String = "",
    val chromaSubsampling: String = "",
    val scanType: String = "",
    val bitsPerPixelFrame: String = "",
    val streamSizeBytes: Long = 0L,
    val writingLibrary: String = "",
    val encodingSettings: String = "",
    val isDefault: Boolean = true,
    val isForced: Boolean = false,
    val colorRange: String = "",
    val colorPrimaries: String = "",
    val transferCharacteristics: String = "",
    val matrixCoefficients: String = ""
)

data class AudioTrackInfo(
    val index: Int,
    val codec: String,
    val language: String,
    val channelCount: Int,
    val sampleRateHz: Int,
    val bitrateBps: Long,
    val isDefault: Boolean,
    val title: String,
    val id: String = "",
    val format: String = "",
    val formatInfo: String = "",
    val commercialName: String = "",
    val codecId: String = "",
    val durationMs: Long = 0L,
    val bitrateMode: String = "",
    val channelLayout: String = "",
    val frameRateFps: Float = 0f,
    val compressionMode: String = "",
    val streamSizeBytes: Long = 0L,
    val serviceKind: String = "",
    val isForced: Boolean = false,
    val extraProperties: Map<String, String> = emptyMap()
)

data class SubtitleTrackInfo(
    val index: Int,
    val language: String,
    val format: String,
    val isDefault: Boolean,
    val isForced: Boolean,
    val isHearingImpaired: Boolean,
    val title: String,
    val id: String = "",
    val codecId: String = "",
    val codecIdInfo: String = "",
    val durationMs: Long = 0L,
    val bitrateBps: Long = 0L,
    val frameRateFps: Float = 0f,
    val elementCount: Int = 0,
    val streamSizeBytes: Long = 0L
)

data class ChapterInfoItem(
    val index: Int,
    val title: String,
    val startMs: Long
)

// ─── Main Report ──────────────────────────────────────────────────────────────

data class MediaInfoReport(
    val containerFormat: String,
    val fileName: String,
    val uriString: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val resolutionLabel: String,     // e.g. "1080p FHD", "4K UHD", "816p"
    val fileSizeBytes: Long,
    val durationMs: Long,
    val overallBitrateBps: Long,
    val specBadges: List<MediaSpecBadge>,
    val videoTracks: List<VideoTrackInfo>,
    val audioTracks: List<AudioTrackInfo>,
    val subtitleTracks: List<SubtitleTrackInfo>,
    val uniqueId: String = "",
    val completeName: String = "",
    val formatVersion: String = "",
    val frameRate: Float = 0f,
    val writingApplication: String = "",
    val writingLibrary: String = "",
    val dateTakenMs: Long = 0L,
    val lastModifiedMs: Long = 0L,
    val chapters: List<ChapterInfoItem> = emptyList(),
    val rawMediaInfoText: String = ""
) {
    companion object {
        val EMPTY = MediaInfoReport(
            containerFormat = "—",
            fileName = "",
            uriString = "",
            mimeType = "",
            width = 0,
            height = 0,
            resolutionLabel = "—",
            fileSizeBytes = 0L,
            durationMs = 0L,
            overallBitrateBps = 0L,
            specBadges = emptyList(),
            videoTracks = emptyList(),
            audioTracks = emptyList(),
            subtitleTracks = emptyList()
        )
    }
}
