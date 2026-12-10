package com.cmstudio.player.mediainfo

import java.util.Locale

/**
 * Parses release tags from a media file name or title string.
 * Produces a list of [MediaSpecBadge] values without touching any media codec APIs.
 * Pure-JVM, no Android dependencies — fully unit-testable.
 */
object ReleaseTagParser {

    data class ParsedReleaseTags(
        val sourceTag: String?,       // WEB-DL, BluRay, REMUX, HDTV, iTunes, AMZN
        val resolutionTag: String?,   // 1080p, 4K, 816p, 720p …
        val videoCodecTag: String?,   // H.264, HEVC, AV1 …
        val bitDepthTag: String?,     // 8 BIT, 10 BIT
        val hdrTag: String?,          // SDR, HDR10, HDR10+, Dolby Vision, HLG
        val audioCodecTag: String?,   // Primary: Dolby Atmos, Digital+, TrueHD, DTS, AAC, AC3
        val channelsTag: String?,     // 5.1, 7.1, 2.0, Stereo
        val subtitleTags: List<String>, // SRT, ASS, PGS, SDH …
        val audioCodecTags: List<String> = listOfNotNull(audioCodecTag) // Multi-codec e.g. [Dolby Atmos, Digital+]
    )

    fun parse(fileNameOrTitle: String): ParsedReleaseTags {
        val name = fileNameOrTitle.replace(Regex("[._]"), " ").trim()
        val upper = name.uppercase(Locale.ROOT)
        val audioCodecs = detectAudioCodecs(upper)

        return ParsedReleaseTags(
            sourceTag = detectSource(upper),
            resolutionTag = detectResolution(upper),
            videoCodecTag = detectVideoCodec(upper),
            bitDepthTag = detectBitDepth(upper),
            hdrTag = detectHdr(upper),
            audioCodecTag = audioCodecs.firstOrNull(),
            channelsTag = detectChannels(upper),
            subtitleTags = detectSubtitles(upper),
            audioCodecTags = audioCodecs
        )
    }

    /** Convert parsed tags into badge list (badges from filename only). */
    fun toBadges(tags: ParsedReleaseTags): List<MediaSpecBadge> {
        val list = mutableListOf<MediaSpecBadge>()
        tags.sourceTag?.let { list += MediaSpecBadge(it, BadgeType.SOURCE) }
        tags.resolutionTag?.let { list += MediaSpecBadge(it, BadgeType.RESOLUTION) }
        tags.videoCodecTag?.let { list += MediaSpecBadge(it, BadgeType.VIDEO_CODEC) }
        tags.bitDepthTag?.let { list += MediaSpecBadge(it, BadgeType.BIT_DEPTH) }
        tags.hdrTag?.let { list += MediaSpecBadge(it, BadgeType.HDR) }
        val audioList = tags.audioCodecTags.ifEmpty { listOfNotNull(tags.audioCodecTag) }
        audioList.distinct().forEach { list += MediaSpecBadge(it, BadgeType.AUDIO_CODEC) }
        tags.channelsTag?.let { list += MediaSpecBadge(it, BadgeType.CHANNELS) }
        tags.subtitleTags.distinct().forEach { list += MediaSpecBadge(it, BadgeType.SUBTITLE) }
        return list
    }

    // ── Detection helpers ────────────────────────────────────────────────────

    private fun detectSource(u: String): String? = when {
        "REMUX" in u                                         -> "REMUX"
        "WEB-DL" in u || "WEBDL" in u || "WEB DL" in u     -> "WEB-DL"
        "AMZN" in u || "AMAZON" in u                        -> "WEB-DL"
        "DSNP" in u || "DISNEY" in u                        -> "WEB-DL"
        "HULU" in u || "NFLX" in u || "NETFLIX" in u        -> "WEB-DL"
        "WEBRIP" in u || "WEB-RIP" in u || "WEB RIP" in u  -> "WEB-RIP"
        "BLURAY" in u || "BLU-RAY" in u || "BDR" in u || "BDRIP" in u -> "BluRay"
        "HDTV" in u                                          -> "HDTV"
        "ITUNES" in u || "ATVP" in u                        -> "iTunes"
        "DVDRIP" in u || "DVDSCR" in u                      -> "DVDRip"
        else                                                 -> null
    }

    private fun detectResolution(u: String): String? {
        // Named resolutions first
        return when {
            Regex("""\b2160P\b|\b4K\b|\bUHD\b""").containsMatchIn(u) -> "4K"
            Regex("""\b1080P\b|\bFHD\b""").containsMatchIn(u)        -> "1080p"
            Regex("""\b816P\b""").containsMatchIn(u)                  -> "816p"
            Regex("""\b720P\b|\bHD\b""").containsMatchIn(u)           -> "720p"
            Regex("""\b480P\b|\bSD\b""").containsMatchIn(u)           -> "480p"
            else -> {
                // Try numeric: e.g. 1920x1080 → "1080p"
                val m = Regex("""\b(\d{3,4})X(\d{3,4})\b""").find(u)
                if (m != null) {
                    val h = m.groupValues[2].toIntOrNull() ?: m.groupValues[1].toIntOrNull() ?: 0
                    formatHeight(h)
                } else null
            }
        }
    }

    private fun formatHeight(h: Int): String? = when {
        h >= 2000 -> "4K"
        h >= 1050 -> "1080p"
        h >= 800  -> "816p"
        h >= 680  -> "720p"
        h >= 440  -> "480p"
        else      -> null
    }

    private fun detectVideoCodec(u: String): String? = when {
        Regex("""\bAV1\b""").containsMatchIn(u)                                               -> "AV1"
        Regex("""\bHEVC\b|\bH[\s.]?265\b|\bX265\b""").containsMatchIn(u)                        -> "H.265"
        Regex("""\bH[\s.]?264\b|\bX264\b|\bAVC\b""").containsMatchIn(u)                         -> "H.264"
        Regex("""\bVP9\b""").containsMatchIn(u)                                               -> "VP9"
        Regex("""\bXVID\b|\bDIVX\b""").containsMatchIn(u)                                    -> "XviD"
        else                                                                                  -> null
    }

    private fun detectBitDepth(u: String): String? = when {
        Regex("""\b12.?BIT\b|\b12BIT\b""").containsMatchIn(u) -> "12 BIT"
        Regex("""\b10.?BIT\b|\b10BIT\b|\bHI10P\b""").containsMatchIn(u) -> "10 BIT"
        Regex("""\b8.?BIT\b|\b8BIT\b""").containsMatchIn(u)   -> "8 BIT"
        else -> null
    }

    private fun detectHdr(u: String): String? = when {
        Regex("""\bDOLBY.?VISION\b|\bDOVI\b|\bDV\b""").containsMatchIn(u)  -> "Dolby Vision"
        Regex("""\bHDR10\+\b|\bHDR10PLUS\b""").containsMatchIn(u)           -> "HDR10+"
        Regex("""\bHDR10\b""").containsMatchIn(u)                            -> "HDR10"
        Regex("""\bHLG\b""").containsMatchIn(u)                              -> "HLG"
        Regex("""\bHDR\b""").containsMatchIn(u)                              -> "HDR"
        Regex("""\bSDR\b""").containsMatchIn(u)                              -> "SDR"
        else -> null
    }

    private fun detectAudioCodecs(u: String): List<String> {
        val out = mutableListOf<String>()
        if (Regex("""\bATMOS\b|\bDOLBY\s+ATMOS\b""").containsMatchIn(u)) out += "Dolby Atmos"
        if (Regex("""\bTRUEHD\b|\bTRUE\s+HD\b""").containsMatchIn(u)) out += "TrueHD"
        if (Regex("""\bDDP\b|\bDDP\s*\d|\bDD\+\b|\bDIGITAL\+\b|\bEAC3\b|\bE-AC-3\b""").containsMatchIn(u)) {
            out += "Digital+"
        }
        if (Regex("""\bDTS\s*[- ]?X\b""").containsMatchIn(u)) out += "DTS:X"
        if (Regex("""\bDTS\s*[- ]?HD\b|\bDTSHD\b""").containsMatchIn(u)) {
            out += "DTS-HD"
        } else if (Regex("""\bDTS\b""").containsMatchIn(u) && "DTS:X" !in out) {
            out += "DTS"
        }
        if ("Digital+" !in out && Regex("""\bAC3\b|\bDOLBY\s+DIGITAL\b|\bDD\s*[257](?:\s|\b)""").containsMatchIn(u)) {
            out += "DD"
        }
        if (Regex("""\bAAC\b|\bAAC\s*\d""").containsMatchIn(u)) out += "AAC"
        if (Regex("""\bFLAC\b""").containsMatchIn(u)) out += "FLAC"
        if (Regex("""\bOPUS\b""").containsMatchIn(u)) out += "OPUS"
        if (Regex("""\bMP3\b""").containsMatchIn(u)) out += "MP3"
        return out
    }

    private fun detectChannels(u: String): String? = when {
        Regex("""7\s*[. ]\s*1""").containsMatchIn(u)        -> "7.1"
        Regex("""5\s*[. ]\s*1""").containsMatchIn(u)        -> "5.1"
        Regex("""2\s*[. ]\s*0|\bSTEREO\b""").containsMatchIn(u) -> "2.0"
        Regex("""\bMONO\b|1\s*[. ]\s*0""").containsMatchIn(u)   -> "1.0"
        else -> null
    }

    private fun detectSubtitles(u: String): List<String> {
        val subs = mutableListOf<String>()
        if (Regex("""\bPGS\b""").containsMatchIn(u)) subs += "PGS"
        if (Regex("""\bASS\b|\bSSA\b""").containsMatchIn(u)) subs += "ASS"
        if (Regex("""\bSRT\b""").containsMatchIn(u)) subs += "SRT"
        if (Regex("""\bVTT\b""").containsMatchIn(u)) subs += "VTT"
        if (Regex("""\bSDH\b""").containsMatchIn(u)) subs += "SDH"
        return subs
    }
}
