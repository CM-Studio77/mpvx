package com.cmstudio.player.engine

import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale

enum class PlayerRenderPreset(
    val id: String,
    val label: String,
    val description: String,
    val mpvProfile: String,
    val anime4kMode: String,
    val hdrToysProfile: String,
    val decoderPriority: String,
    val smoothMotion: Boolean
) {
    DEFAULT(
        id = "DEFAULT",
        label = "Default Balanced",
        description = "Balanced HW+ decoding, fast shader pipeline & adaptive refresh",
        mpvProfile = "fast",
        anime4kMode = "OFF",
        hdrToysProfile = "OFF",
        decoderPriority = "AUTO",
        smoothMotion = true
    ),
    ANIME_CRISP(
        id = "ANIME_CRISP",
        label = "Anime Smooth",
        description = "High-quality profile with Anime4K Mode A upscale & HW+ decode",
        mpvProfile = "high-quality",
        anime4kMode = "MODE_A",
        hdrToysProfile = "OFF",
        decoderPriority = "HW_ONLY",
        smoothMotion = true
    ),
    CINEMA_HDR(
        id = "CINEMA_HDR",
        label = "4K HDR Cinema",
        description = "High-quality BT.2100 PQ tone mapping, copy-back HW & smooth motion",
        mpvProfile = "high-quality",
        anime4kMode = "OFF",
        hdrToysProfile = "BT_2100_PQ",
        decoderPriority = "HW_COPY",
        smoothMotion = true
    ),
    LOW_BATTERY_ECO(
        id = "LOW_BATTERY_ECO",
        label = "Low Battery Eco",
        description = "Lightweight fast decode with shaders OFF and native refresh rate",
        mpvProfile = "fast",
        anime4kMode = "OFF",
        hdrToysProfile = "OFF",
        decoderPriority = "HW_ONLY",
        smoothMotion = false
    );
}

enum class NativeRecoveryDecision {
    LIVE_WINDOW_RECOVER,
    RETRY_WITHOUT_EXTERNAL_AUDIO,
    FALLBACK_TO_MPV,
    UNRECOVERABLE
}

enum class PlaybackEngineMode(val id: String, val title: String, val shortLabel: String) {
    AUTO("AUTO", "Auto (Smart Routing)", "Auto"),
    MPV("MPV", "MPV (libmpv)", "MPV"),
    NATIVE("NATIVE", "Native (ExoPlayer)", "Exo");

    companion object {
        fun fromId(raw: String?): PlaybackEngineMode {
            return when (raw?.trim()?.uppercase(Locale.ROOT)) {
                "MPV", "LIBMPV" -> MPV
                "NATIVE", "MEDIA3", "EXO", "EXOPLAYER" -> NATIVE
                else -> AUTO
            }
        }
    }
}

data class EngineRenderConfig(
    val mpvProfile: String = "fast",
    val decoderPriority: String = "AUTO", // AUTO, HW_COPY, HW_ONLY, SW_PREFER
    val useGpuNext: Boolean = false,
    val useVulkan: Boolean = false,
    val forceOpenGlFallback: Boolean = false,
    val useYuv420p: Boolean = false,
    val hdrTonemapping: Boolean = true,
    val hdrToysProfile: String = "OFF", // OFF, BT_2100_PQ, BT_2100_HLG, BT_2020, LINEAR
    val debanding: String = "NONE", // NONE, CPU, GPU
    val debandIterations: Int = 1,
    val debandThreshold: Int = 48,
    val debandRange: Int = 16,
    val debandGrain: Int = 32,
    val anime4kEnabled: Boolean = false,
    val anime4kMode: String = "OFF", // OFF, MODE_A, MODE_B, MODE_C, MODE_AA, MODE_BB, MODE_CA
    val anime4kQuality: String = "FAST", // FAST, BALANCED, HQ
    val anime4kDarken: Boolean = false,
    val anime4kThin: Boolean = false,
    val anime4kDeblur: Boolean = false,
    val anime4kIn4k: Boolean = true
)

object RendererBackendPolicy {
    fun canUseVulkan(
        deviceSupportsVulkan: Boolean,
        userEnabledVulkan: Boolean,
        forceOpenGlFallback: Boolean = false
    ): Boolean = deviceSupportsVulkan && userEnabledVulkan && !forceOpenGlFallback

    fun shouldWarnOnGpuNextEnable(
        enablingGpuNext: Boolean,
        currentlyEnabled: Boolean,
        vulkanActive: Boolean
    ): Boolean = enablingGpuNext && !currentlyEnabled && !vulkanActive

    fun isAnime4kCompatibleWithGpuNext(
        useGpuNext: Boolean,
        vulkanActive: Boolean
    ): Boolean = !useGpuNext || vulkanActive
}

object PlaybackEngineResolver {
    private val hdrTokens = listOf(
        "dolby vision",
        "dolby-vision",
        "dolbyvision",
        "dovi",
        "dvhe",
        "dvh1",
        "hdr10+",
        "hdr10plus",
        "hdr10",
        "hlg",
        ".hdr."
    )

    fun isHdrOrDolbyVision(titleOrUri: String?, detectedHdrLabel: String = ""): Boolean {
        val hdrUpper = detectedHdrLabel.trim().uppercase(Locale.ROOT)
        if (hdrUpper in setOf("DOLBY VISION", "HDR10", "HDR10+", "HLG", "HDR")) {
            return true
        }
        val lower = titleOrUri?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return false
        return hdrTokens.any { token -> lower.contains(token) } ||
            Regex("""\bhdr\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
    }

    fun isNetworkStreamUri(uriString: String?): Boolean {
        val lower = uriString?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("smb://") ||
            lower.startsWith("ftp://") ||
            lower.startsWith("sftp://") ||
            lower.startsWith("127.0.0.1") ||
            lower.endsWith(".m3u8") ||
            lower.endsWith(".mpd")
    }

    /**
     * Infers explicit streaming manifest MIME types for extensionless HLS/DASH URLs
     * (e.g. YouTube `manifest.googlevideo.com/api/manifest/hls_playlist/...`), so Native ExoPlayer
     * selects [HlsMediaSource]/[DashMediaSource] instead of mis-probing as progressive MP4.
     */
    fun inferStreamingMimeType(uriString: String?): String? {
        val lower = uriString?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return null
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        return when {
            pathOnly.endsWith(".m3u8") ||
                pathOnly.endsWith(".m3u") ||
                "/hls_playlist/" in lower ||
                "/manifest/hls" in lower ||
                "format=m3u8" in lower ||
                "mime=application%2fx-mpegurl" in lower ||
                "mime=application/x-mpegurl" in lower -> "application/x-mpegURL"
            pathOnly.endsWith(".mpd") ||
                "/dash/" in pathOnly ||
                "/manifest/dash" in lower ||
                "format=mpd" in lower ||
                "mime=application%2fdash" in lower -> "application/dash+xml"
            pathOnly.endsWith(".ism/manifest") ||
                pathOnly.endsWith(".isml/manifest") -> "application/vnd.ms-sstr+xml"
            else -> null
        }
    }

    /**
     * Ignores broad container placeholders like `application/octet-stream` or wildcard MIME types
     * that block ExoPlayer extractor sniffing, and recovers explicit container MIME types from URL hints.
     */
    fun sanitizeDeclaredMimeType(rawMimeType: String?, uriString: String?): String? {
        val cleaned = rawMimeType?.trim()?.takeIf { candidate ->
            candidate.isNotBlank() &&
                !candidate.equals("application/octet-stream", ignoreCase = true) &&
                !candidate.equals("binary/octet-stream", ignoreCase = true) &&
                !candidate.equals("application/x-unknown", ignoreCase = true) &&
                !candidate.endsWith("/*")
        }
        if (cleaned != null) return cleaned

        inferStreamingMimeType(uriString)?.let { return it }
        val lower = uriString?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return null
        val pathExt = lower.substringBefore('?').substringBefore('#').substringAfterLast('.', "")
        val queryFormat = Regex("""(?:^|[?&])format=([a-z0-9]{2,6})(?:&|$)""")
            .find(lower)
            ?.groupValues
            ?.getOrNull(1)
            .orEmpty()
        val ext = queryFormat.ifBlank { pathExt }
        return when (ext) {
            "mkv", "mka" -> "video/x-matroska"
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "mov", "qt" -> "video/quicktime"
            "avi", "divx", "xvid" -> "video/avi"
            "flv", "f4v" -> "video/x-flv"
            "3gp", "3g2" -> "video/3gpp"
            "mpg", "mpeg", "vob", "m2v", "dat" -> "video/mpeg"
            "wmv", "asf", "wtv", "dvr-ms" -> "video/x-ms-wmv"
            "rm", "rmvb" -> "application/vnd.rn-realmedia-vbr"
            "mxf" -> "application/mxf"
            "ogv", "ogm" -> "video/ogg"
            "nsv" -> "video/x-nsv"
            "nut" -> "video/x-nut"
            "mp3" -> "audio/mpeg"
            "m4a", "m4b", "aac", "alac" -> "audio/mp4"
            "flac" -> "audio/flac"
            "ogg", "oga", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "wma" -> "audio/x-ms-wma"
            "amr" -> "audio/amr"
            "aiff" -> "audio/aiff"
            "ape" -> "audio/ape"
            "wv" -> "audio/wavpack"
            "dsf", "dff" -> "audio/dsd"
            "mid", "midi" -> "audio/midi"
            else -> null
        }
    }

    /**
     * Returns true when Media3 should read directly from upstream without writing to SimpleCache
     * (local files, SAF content URIs, loopback proxy URLs, live streams, and HLS/DASH manifests).
     */
    fun shouldBypassStreamDiskCache(uriString: String?, mimeType: String?): Boolean {
        val raw = uriString?.trim().orEmpty()
        if (raw.isEmpty()) return true
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.startsWith("file://") ||
            lower.startsWith("content://") ||
            lower.startsWith("asset://") ||
            lower.startsWith("/") ||
            lower.startsWith("ytdl://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("udp://") ||
            lower.startsWith("rtp://")
        ) {
            return true
        }
        if (lower.contains("://127.0.0.1") ||
            lower.contains("://localhost") ||
            lower.contains("://[::1]")
        ) {
            return true
        }
        val effectiveMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (effectiveMime.contains("mpegurl") ||
            effectiveMime.contains("dash") ||
            effectiveMime.contains("ms-sstr")
        ) {
            return true
        }
        return inferStreamingMimeType(lower) != null
    }

    /**
     * Resolves concrete runtime engine (`MPV` or `NATIVE`) cleanly:
     * - Per-video override wins if explicit (`MPV` or `NATIVE`).
     * - Explicit global setting wins (`MPV` or `NATIVE`).
     * - `AUTO` routes HDR / Dolby Vision (or network streams if auto-routing enabled) to `NATIVE` (ExoPlayer)
     *   for SurfaceFlinger HDR/DV passthrough & buffered streaming, and uses `MPV` for everything else.
     */
    fun resolveEffectiveEngine(
        configuredGlobal: PlaybackEngineMode,
        perVideoOverride: PlaybackEngineMode?,
        uriString: String?,
        title: String?,
        autoRouteDolbyVision: Boolean,
        autoRouteStreams: Boolean,
        detectedHdrLabel: String = ""
    ): PlaybackEngineMode {
        val selected = perVideoOverride ?: configuredGlobal
        return when (selected) {
            PlaybackEngineMode.MPV -> PlaybackEngineMode.MPV
            PlaybackEngineMode.NATIVE -> PlaybackEngineMode.NATIVE
            PlaybackEngineMode.AUTO -> {
                val hdrMatch = autoRouteDolbyVision &&
                    (isHdrOrDolbyVision(uriString, detectedHdrLabel) || isHdrOrDolbyVision(title, detectedHdrLabel))
                val streamMatch = autoRouteStreams && isNetworkStreamUri(uriString)
                if (hdrMatch || streamMatch) PlaybackEngineMode.NATIVE else PlaybackEngineMode.MPV
            }
        }
    }
}

object MpvBackendOptions {

    fun normalizeDecoderPriority(decoderPriority: String?): String {
        return when (decoderPriority?.trim()?.uppercase(Locale.ROOT)) {
            "HW_COPY", "HW_ONLY", "SW_PREFER", "AUTO" -> decoderPriority.trim().uppercase(Locale.ROOT)
            else -> "AUTO"
        }
    }

    fun preferredHwdecMode(decoderPriority: String, avoidZeroCopy: Boolean = false): String {
        return when (normalizeDecoderPriority(decoderPriority)) {
            "HW_ONLY" -> if (avoidZeroCopy) "mediacodec-copy,no" else "mediacodec,mediacodec-copy"
            "HW_COPY" -> "mediacodec-copy"
            "SW_PREFER" -> "no"
            else -> if (avoidZeroCopy) "mediacodec-copy,no" else "mediacodec-copy,mediacodec,no"
        }
    }

    /**
     * Limits hardware decoding to well-supported modern codecs so legacy MPEG-4 Part 2
     * (mp4v-es / XviD / DivX), MPEG-1/2, WMV3, and VC-1 decode cleanly in FFmpeg software
     * rather than stalling or rendering a blank screen on buggy vendor MediaCodec drivers.
     */
    fun safeHwdecCodecs(): String = "h264,hevc,vp8,vp9,av1"

    /** Maps UI/ISO language preference values into libmpv `alang` / `slang` fallback lists. */
    fun mapPreferredLanguageToMpvCodes(rawLang: String?): String {
        val norm = rawLang?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (norm.isEmpty() || norm == "auto") return ""
        return when (norm) {
            "en", "eng", "english" -> "en,eng"
            "hi", "hin", "hindi" -> "hi,hin"
            "ja", "jpn", "japanese" -> "ja,jpn"
            "es", "spa", "spanish" -> "es,spa"
            "ta", "tam", "tamil" -> "ta,tam"
            "te", "tel", "telugu" -> "te,tel"
            "bn", "ben", "bengali" -> "bn,ben"
            "mr", "mar", "marathi" -> "mr,mar"
            "pa", "pan", "punjabi" -> "pa,pan"
            "gu", "guj", "gujarati" -> "gu,guj"
            "kn", "kan", "kannada" -> "kn,kan"
            "ml", "mal", "malayalam" -> "ml,mal"
            "ur", "urd", "urdu" -> "ur,urd"
            "fr", "fra", "fre", "french" -> "fr,fra,fre"
            "de", "deu", "ger", "german" -> "de,deu,ger"
            "ko", "kor", "korean" -> "ko,kor"
            "zh", "zho", "chi", "chinese" -> "zh,zho,chi"
            "ru", "rus", "russian" -> "ru,rus"
            "ar", "ara", "arabic" -> "ar,ara"
            "pt", "por", "portuguese" -> "pt,por"
            else -> norm.take(8)
        }
    }

    /** Normalizes audio track labels across libmpv (`Title • HI • EAC3 • 5.1`) and ExoPlayer (`Hindi (E-AC3 • 5.1)`). */
    fun normalizeTrackLabel(raw: String): String {
        return raw.replace(Regex("^#\\d+[:\\s]+"), "")
            .replace(Regex("\\s*•\\s*Needs\\s+MPV\\s*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\([^)]*\\)\\s*$"), "")
            .substringBefore(" • ")
            .trim()
            .lowercase(Locale.ROOT)
    }

    /**
     * Resolves the best matching audio track list index across ExoPlayer (0-based per-group trackIndex)
     * and libmpv (1-based `aid`), honoring exact label, explicit list ordinal, normalized name, and
     * same-engine trackIndex fallback without confusing Track #1 (`aid=1`) with Track #2 (`tIdx=1`).
     */
    fun resolveCrossEngineAudioListIndex(
        savedTrackIndex: Int,
        savedOrdinal: Int,
        savedLabel: String,
        targetLabels: List<String>,
        targetTrackIndices: List<Int>,
        targetIsMpv: Boolean
    ): Int {
        if (targetLabels.isEmpty()) return -1
        val trimmedLabel = savedLabel.trim()
        if (trimmedLabel.isNotEmpty()) {
            val exact = targetLabels.indexOfFirst { it.equals(trimmedLabel, ignoreCase = true) }
            if (exact >= 0) return exact
        }
        val savedNorm = normalizeTrackLabel(trimmedLabel)
        val savedLooksMpv = trimmedLabel.contains(" • ") && !trimmedLabel.contains("(")
        val savedLooksExo = trimmedLabel.contains("(") && trimmedLabel.contains(")")
        val crossEngineToExo = savedLooksMpv && !targetIsMpv
        val crossEngineToMpv = savedLooksExo && targetIsMpv

        if (savedOrdinal in targetLabels.indices) {
            val candidateNorm = normalizeTrackLabel(targetLabels[savedOrdinal])
            if (savedNorm.isEmpty() || candidateNorm == savedNorm) {
                return savedOrdinal
            }
        }
        if (savedNorm.isNotEmpty()) {
            val mappedOrd = when {
                crossEngineToExo && savedTrackIndex >= 1 -> savedTrackIndex - 1
                crossEngineToMpv && savedTrackIndex >= 0 -> savedTrackIndex
                !targetIsMpv && savedTrackIndex >= 0 -> savedTrackIndex
                targetIsMpv && savedTrackIndex >= 1 -> savedTrackIndex - 1
                else -> -1
            }
            if (mappedOrd in targetLabels.indices &&
                normalizeTrackLabel(targetLabels[mappedOrd]) == savedNorm
            ) {
                return mappedOrd
            }
            val normMatch = targetLabels.indexOfFirst { normalizeTrackLabel(it) == savedNorm }
            if (normMatch >= 0) return normMatch
        }
        if (!crossEngineToExo && !crossEngineToMpv && savedTrackIndex >= 0) {
            val sameIdx = targetTrackIndices.indexOfFirst { it == savedTrackIndex }
            if (sameIdx >= 0) return sameIdx
        }
        if (savedOrdinal in targetLabels.indices) return savedOrdinal
        val fallbackOrd = when {
            crossEngineToExo && savedTrackIndex >= 1 -> savedTrackIndex - 1
            crossEngineToMpv && savedTrackIndex >= 0 -> savedTrackIndex
            else -> -1
        }
        return if (fallbackOrd in targetLabels.indices) fallbackOrd else -1
    }

    fun resolveVideoBackend(
        config: EngineRenderConfig,
        avoidGpuNext: Boolean = false
    ): Triple<String, String, String> {
        val vulkanWanted = config.useVulkan && !config.forceOpenGlFallback
        val vo = if (config.useGpuNext && !avoidGpuNext && !(config.anime4kEnabled && !vulkanWanted)) "gpu-next" else "gpu"
        val gpuApi = if (vulkanWanted) "vulkan" else "opengl"
        val gpuContext = if (vulkanWanted) "androidvk" else "android"
        return Triple(vo, gpuApi, gpuContext)
    }

    fun buildAudioFilterChain(
        eqBandsDb: List<Float>,
        channelMode: String,
        nightCompressor: Boolean,
        normalizeVolume: Boolean = false
    ): String {
        val filters = mutableListOf<String>()
        val freqs = listOf(60, 230, 910, 3600, 14000)
        val hasEq = eqBandsDb.any { kotlin.math.abs(it) > 0.1f }
        if (hasEq) {
            freqs.forEachIndexed { idx, hz ->
                val db = eqBandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
                if (kotlin.math.abs(db) > 0.1f) {
                    filters += String.format(Locale.US, "equalizer=f=%d:t=q:w=1.2:g=%.1f", hz, db)
                }
            }
        }
        when (channelMode.trim().uppercase(Locale.ROOT)) {
            "MONO" -> filters += "pan=mono|c0=0.5*c0+0.5*c1"
            "REVERSE", "REVERSE_STEREO" -> filters += "pan=stereo|c0=c1|c1=c0"
            "STEREO" -> filters += "pan=stereo|c0=c0|c1=c1"
        }
        if (normalizeVolume) {
            filters += "dynaudnorm=f=250:g=15:p=0.92:m=6.0"
        }
        if (nightCompressor) {
            filters += "acompressor=threshold=-18dB:ratio=4:attack=10:release=120:makeup=4dB"
        }
        return if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]"
    }

    /**
     * Resolves only clean MIT / Public-Domain Anime4K shaders (excludes proprietary/NC assets).
     */
    @JvmOverloads
    fun resolveAnime4kShaderNames(
        enabled: Boolean,
        mode: String,
        quality: String,
        darken: Boolean = false,
        thin: Boolean = false,
        deblur: Boolean = false,
        in4k: Boolean = true
    ): List<String> {
        if (!enabled) return emptyList()
        val normMode = mode.trim().uppercase(Locale.ROOT)
        if (normMode == "OFF") return emptyList()
        val normQuality = quality.trim().uppercase(Locale.ROOT)
        val suffix = when (normQuality) {
            "HQ" -> "L"
            "BALANCED" -> "M"
            else -> "S"
        }
        val upscaleSuffix = when {
            !in4k -> "S"
            normQuality == "HQ" -> "M"
            else -> "S"
        }
        val core = when (normMode) {
            "MODE_A" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            "MODE_B" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_Soft_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            "MODE_C" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Upscale_Denoise_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            "MODE_AA" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Restore_CNN_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            "MODE_BB" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_Soft_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Restore_CNN_Soft_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            "MODE_CA" -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Upscale_Denoise_CNN_x2_$upscaleSuffix.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Restore_CNN_$suffix.glsl",
                "Anime4K_Upscale_CNN_x2_$upscaleSuffix.glsl"
            )
            else -> listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_S.glsl",
                "Anime4K_Upscale_CNN_x2_S.glsl"
            )
        }
        val post = buildList {
            if (deblur) add("Anime4K_Deblur_DoG.glsl")
            if (darken) add(if (normQuality == "HQ" || normQuality == "BALANCED") "Anime4K_Darken_HQ.glsl" else "Anime4K_Darken_Fast.glsl")
            if (thin) add(if (normQuality == "HQ" || normQuality == "BALANCED") "Anime4K_Thin_HQ.glsl" else "Anime4K_Thin_Fast.glsl")
        }
        return core + post
    }

    fun buildHttpHeaderOption(headers: Map<String, String>): String {
        if (headers.isEmpty()) return ""
        return headers.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString(",") { (k, v) ->
                "${k.trim()}: ${v.trim()}".replace(",", "\\,")
            }
    }
}

enum class ExoResizeBehavior {
    FIT,
    FILL_STRETCH,
    ZOOM_CROP
}

data class ExoFrameSpec(
    val resizeBehavior: ExoResizeBehavior,
    val aspectRatio: Float
)

data class NativeZoomRenderPlan(
    val resizeBehavior: ExoResizeBehavior,
    val aspectRatio: Float,
    val residualSurfaceScale: Float
)

/**
 * Single source of truth for video framing, aspect ratios, rotation, "Original" 1:1 scaling,
 * and pan clamping so switching live between MPV and Native ExoPlayer keeps identical geometry.
 */
object PlayerGeometryMath {

    val CYCLE_ASPECT_MODES = listOf("Fit", "Fill", "Zoom", "Stretch", "Original")

    fun nextCycleAspectMode(currentMode: String?): String {
        val norm = normalizeAspectMode(currentMode)
        val idx = CYCLE_ASPECT_MODES.indexOf(norm)
        return if (idx < 0) "Fill" else CYCLE_ASPECT_MODES[(idx + 1) % CYCLE_ASPECT_MODES.size]
    }

    fun normalizeAspectMode(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return when (trimmed.lowercase(Locale.ROOT)) {
            "", "fit", "default", "auto" -> "Fit"
            "fill", "crop" -> "Fill"
            "zoom" -> "Zoom"
            "stretch" -> "Stretch"
            "original" -> "Original"
            "16:9" -> "16:9"
            "4:3" -> "4:3"
            "21:9" -> "21:9"
            "16:10" -> "16:10"
            "2.35:1" -> "2.35:1"
            "2.39:1" -> "2.39:1"
            "2:1" -> "2:1"
            "5:4" -> "5:4"
            else -> trimmed
        }
    }

    fun resolveExplicitAspectRatio(aspectMode: String): Float? {
        return when (normalizeAspectMode(aspectMode)) {
            "16:9" -> 16f / 9f
            "4:3" -> 4f / 3f
            "21:9" -> 21f / 9f
            "16:10" -> 16f / 10f
            "2.35:1" -> 2.35f
            "2.39:1" -> 2.39f
            "2:1" -> 2f
            "5:4" -> 5f / 4f
            else -> null
        }
    }

    fun resolveExoFrameSpec(aspectMode: String, naturalVideoAspect: Float): ExoFrameSpec {
        val safeNatural = naturalVideoAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
        val norm = normalizeAspectMode(aspectMode)
        val explicitRatio = resolveExplicitAspectRatio(norm)
        if (explicitRatio != null) {
            return ExoFrameSpec(ExoResizeBehavior.FIT, explicitRatio)
        }
        return when (norm) {
            "Fill", "Zoom" -> ExoFrameSpec(ExoResizeBehavior.ZOOM_CROP, safeNatural)
            "Stretch" -> ExoFrameSpec(ExoResizeBehavior.FILL_STRETCH, safeNatural)
            else -> ExoFrameSpec(ExoResizeBehavior.FIT, safeNatural)
        }
    }

    /**
     * Resolves Media3 VideoSize using ONLY unappliedRotationDegrees so decoder-rotated
     * MediaCodec frames (unappliedRotationDegrees == 0) are never rotated twice.
     */
    fun resolveExoVideoSizeDisplayAspect(
        width: Int,
        height: Int,
        unappliedRotationDegrees: Int,
        pixelWidthHeightRatio: Float
    ): Triple<Int, Int, Float> {
        if (width <= 0 || height <= 0) return Triple(0, 0, 16f / 9f)
        val rot = ((unappliedRotationDegrees % 360) + 360) % 360
        val swapped = rot == 90 || rot == 270
        val dispW = if (swapped) height else width
        val dispH = if (swapped) width else height
        val sar = pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
        val baseRatio = dispW.toFloat() / dispH.toFloat()
        val displayAspect = if (swapped) baseRatio / sar else baseRatio * sar
        return Triple(dispW, dispH, displayAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f))
    }

    fun computeFittedFrameSize(viewportW: Float, viewportH: Float, contentAspect: Float): Pair<Float, Float> {
        if (viewportW <= 0f || viewportH <= 0f) return 0f to 0f
        val safeAspect = contentAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
        val viewAspect = viewportW / viewportH
        return if (viewAspect > safeAspect) {
            (viewportH * safeAspect) to viewportH
        } else {
            viewportW to (viewportW / safeAspect)
        }
    }

    fun computeFillRatio(viewportW: Float, viewportH: Float, contentAspect: Float): Float {
        if (viewportW <= 0f || viewportH <= 0f) return 1f
        val safeAspect = contentAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
        val viewAspect = viewportW / viewportH
        return maxOf(viewAspect / safeAspect, safeAspect / viewAspect).coerceAtLeast(1f)
    }

    fun resolveEffectiveZoomScale(
        aspectMode: String,
        zoomScale: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        viewportW: Int,
        viewportH: Int,
        naturalVideoAspect: Float
    ): Float {
        val norm = normalizeAspectMode(aspectMode)
        if (norm == "Original" && kotlin.math.abs(zoomScale - 1.0f) < 0.02f &&
            videoWidthPx > 0 && videoHeightPx > 0 && viewportW > 0 && viewportH > 0
        ) {
            val (_, fittedH) = computeFittedFrameSize(
                viewportW.toFloat(),
                viewportH.toFloat(),
                naturalVideoAspect
            )
            if (fittedH > 1f) {
                return (videoHeightPx.toFloat() / fittedH).coerceIn(0.25f, 3.0f)
            }
        }
        val modeMultiplier = if (norm == "Zoom") 1.15f else 1.0f
        return (zoomScale * modeMultiplier).coerceIn(0.5f, 4.0f)
    }

    /**
     * Prevents ColorOS/Android OEM SurfaceView punch-hole clipping and side black borders during zoom:
     * whenever zoomScale > 1.005f on FIT/Original modes, dynamically promotes ExoPlayer container
     * to ZOOM_CROP (so SurfaceView fills >= viewport edge-to-edge) and applies residual surface scale
     * = effectiveScale / fillRatio.
     */
    fun resolveNativeZoomRenderPlan(
        aspectMode: String,
        effectiveScale: Float,
        viewportW: Int,
        viewportH: Int,
        naturalVideoAspect: Float
    ): NativeZoomRenderPlan {
        val baseSpec = resolveExoFrameSpec(aspectMode, naturalVideoAspect)
        return when (baseSpec.resizeBehavior) {
            ExoResizeBehavior.ZOOM_CROP, ExoResizeBehavior.FILL_STRETCH -> {
                NativeZoomRenderPlan(
                    resizeBehavior = baseSpec.resizeBehavior,
                    aspectRatio = baseSpec.aspectRatio,
                    residualSurfaceScale = effectiveScale
                )
            }
            ExoResizeBehavior.FIT -> {
                if (effectiveScale > 1.005f && viewportW > 0 && viewportH > 0) {
                    val fillRatio = computeFillRatio(viewportW.toFloat(), viewportH.toFloat(), baseSpec.aspectRatio)
                    NativeZoomRenderPlan(
                        resizeBehavior = ExoResizeBehavior.ZOOM_CROP,
                        aspectRatio = baseSpec.aspectRatio,
                        residualSurfaceScale = effectiveScale / fillRatio
                    )
                } else {
                    NativeZoomRenderPlan(
                        resizeBehavior = ExoResizeBehavior.FIT,
                        aspectRatio = baseSpec.aspectRatio,
                        residualSurfaceScale = effectiveScale
                    )
                }
            }
        }
    }

    fun computeClampedPanTranslation(
        panX: Float,
        panY: Float,
        renderedW: Float,
        renderedH: Float,
        viewportW: Float,
        viewportH: Float
    ): Pair<Float, Float> {
        val maxPanX = maxOf(0f, (renderedW - viewportW) * 0.5f)
        val maxPanY = maxOf(0f, (renderedH - viewportH) * 0.5f)
        return panX.coerceIn(-maxPanX, maxPanX) to panY.coerceIn(-maxPanY, maxPanY)
    }
}

/**
 * Classifies Media3 playback failures for non-intrusive live recovery or seamless MPV handoff.
 */
object PlaybackEngineRecoveryPolicy {
    fun collectCauseChainNames(error: Throwable?): List<String> {
        if (error == null) return emptyList()
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val names = mutableListOf<String>()
        var cursor: Throwable? = error
        while (cursor != null && seen.add(cursor)) {
            names += cursor.javaClass.name
            cursor = cursor.cause
        }
        return names
    }

    fun isBehindLiveWindow(causeClassNames: Iterable<String>): Boolean =
        causeClassNames.any { it.endsWith("BehindLiveWindowException") }

    fun classifyNativeError(
        errorCodeName: String,
        causeClassNames: Iterable<String>,
        rendererName: String? = null,
        rendererMimeType: String? = null,
        hasExternalAudioTracks: Boolean = false,
        isNetworkStream: Boolean = false
    ): NativeRecoveryDecision {
        val causes = causeClassNames.toList()
        if (isBehindLiveWindow(causes)) {
            return NativeRecoveryDecision.LIVE_WINDOW_RECOVER
        }
        val codeUpper = errorCodeName.trim().uppercase(Locale.ROOT)
        if (hasExternalAudioTracks && (codeUpper.contains("IO_") || codeUpper.contains("PARSING"))) {
            return NativeRecoveryDecision.RETRY_WITHOUT_EXTERNAL_AUDIO
        }
        val rendererLower = rendererName.orEmpty().lowercase(Locale.ROOT)
        val mimeLower = rendererMimeType.orEmpty().lowercase(Locale.ROOT)
        val isDecoderOrContainerIssue =
            codeUpper.contains("DECOD") ||
                codeUpper.contains("AUDIO_TRACK") ||
                codeUpper.contains("PARSING_CONTAINER_UNSUPPORTED") ||
                codeUpper.contains("PARSING_MANIFEST_UNSUPPORTED") ||
                codeUpper.contains("TIMEOUT") ||
                causes.any { cls ->
                    cls.contains("DecoderInitializationException", ignoreCase = true) ||
                        cls.contains("DecoderQueryException", ignoreCase = true) ||
                        cls.contains("UnrecognizedInputFormatException", ignoreCase = true) ||
                        cls.contains("MediaCodec", ignoreCase = true)
                } ||
                mimeLower.startsWith("video/") ||
                mimeLower.startsWith("audio/") ||
                rendererLower.contains("video") ||
                rendererLower.contains("audio")

        return when {
            isDecoderOrContainerIssue -> NativeRecoveryDecision.FALLBACK_TO_MPV
            isNetworkStream -> NativeRecoveryDecision.FALLBACK_TO_MPV
            else -> NativeRecoveryDecision.UNRECOVERABLE
        }
    }
}

/**
 * Debounce timings preventing brief buffering spinner flicker during seeks or adaptive transitions.
 */
object BufferingDebouncePolicy {
    const val SHOW_DELAY_MS = 280L
    const val HIDE_DELAY_MS = 220L
}
