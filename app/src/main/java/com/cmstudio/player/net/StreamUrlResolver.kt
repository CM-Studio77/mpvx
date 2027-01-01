package com.cmstudio.player.net

import androidx.media3.common.MimeTypes
import com.cmstudio.player.ui.network.NetworkPlaybackHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

data class StreamProbeResult(
    val requestedUrl: String,
    val resolvedUrl: String,
    val contentType: String?,
    val suggestedFilename: String?,
    val inferredMimeType: String?,
    val supportsByteRanges: Boolean,
    val icyName: String? = null,
    val icyLogo: String? = null
)

/**
 * Pure Kotlin title & HTTP stream filename resolver so obfuscated stream URLs
 * (e.g. Telegram file IDs like `AgAawgX7w1801491` or `[@channel] ...` prefixes)
 * resolve cleanly for display badges and automatic online subtitle matching.
 */
object StreamTitleResolver {

    private val queryFilenameKeys = listOf(
        "filename",
        "file_name",
        "name",
        "file",
        "title",
        "fn",
        "dn"
    )

    private val genericSegments = setOf(
        "stream", "video", "play", "watch", "dl", "download", "file", "media",
        "index", "index.m3u8", "master", "master.m3u8", "playlist", "playlist.m3u8",
        "manifest", "manifest.mpd", "chunklist.m3u8",
        "network stream", "online stream", "network_stream", "online_stream",
        "network-stream", "online-stream", "live stream", "http stream",
        "direct stream", "unknown", "untitled", "default", "stream source"
    )

    private val knownMediaExts = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "flv", "f4v", "ts", "m2ts", "mts", "m2v",
        "mpg", "mpeg", "vob", "3gp", "3g2", "wmv", "asf", "m4v", "divx", "xvid",
        "rm", "rmvb", "mxf", "ogv", "ogm", "dat", "wtv", "dvr-ms", "nsv", "nut",
        "mp3", "aac", "flac", "opus", "ogg", "oga", "wav", "m4a", "m4b",
        "mka", "wma", "amr", "alac", "ape", "wv", "aiff", "dsf", "dff", "mid", "midi",
        "m3u8", "mpd", "m3u"
    )

    fun decodeUrlComponent(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            URLDecoder.decode(trimmed.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        }.getOrDefault(trimmed)
    }

    fun parseContentDispositionFilename(headerValue: String?): String? {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isEmpty()) return null

        // RFC 5987 / 6266: filename*=UTF-8''encoded%20name.mkv
        val extRegex = Regex("""filename\*\s*=\s*(?:[A-Za-z0-9._-]+''|)([^;\r\n]+)""", RegexOption.IGNORE_CASE)
        extRegex.find(raw)?.groupValues?.getOrNull(1)?.let { enc ->
            val cleaned = enc.trim().trim('"', '\'')
            val decoded = decodeUrlComponent(cleaned).trim()
            if (decoded.isNotBlank()) return sanitizeExtractedFilename(decoded)
        }

        // Quoted or unquoted filename="..."
        val basicRegex = Regex("""filename\s*=\s*(?:"([^"\r\n]+)"|'([^'\r\n]+)'|([^;\r\n]+))""", RegexOption.IGNORE_CASE)
        basicRegex.find(raw)?.let { m ->
            val candidate = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }.trim()
            val decoded = decodeUrlComponent(candidate).trim()
            if (decoded.isNotBlank()) return sanitizeExtractedFilename(decoded)
        }
        return null
    }

    private fun sanitizeExtractedFilename(raw: String): String {
        return raw.replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("""[\r\n\t]+"""), " ")
            .trim()
    }

    fun extractQueryFilename(uriString: String?): String? {
        val raw = uriString?.trim().orEmpty()
        val qIdx = raw.indexOf('?')
        if (qIdx < 0 || qIdx >= raw.lastIndex) return null
        val query = raw.substring(qIdx + 1).substringBefore('#')
        val pairs = query.split('&')
        val map = linkedMapOf<String, String>()
        for (pair in pairs) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = decodeUrlComponent(pair.substring(0, eq)).lowercase(Locale.ROOT)
            val v = decodeUrlComponent(pair.substring(eq + 1))
            if (v.isNotBlank()) map[k] = v
        }
        map["response-content-disposition"]?.let { disp ->
            parseContentDispositionFilename(disp)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (key in queryFilenameKeys) {
            val candidate = map[key]?.let(::sanitizeExtractedFilename).orEmpty()
            if (candidate.isNotBlank() && !isOpaqueStreamToken(candidate)) {
                return candidate
            }
        }
        return null
    }

    fun extractUrlPathFilename(uriString: String?): String? {
        val raw = uriString?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val noQuery = raw.substringBefore('?').substringBefore('#').trimEnd('/')
        val last = noQuery.substringAfterLast('/', "").trim()
        if (last.isEmpty()) return null
        return decodeUrlComponent(last).takeIf { it.isNotBlank() }
    }

    fun isOpaqueStreamToken(candidate: String?): Boolean {
        val clean = candidate?.trim().orEmpty()
        if (clean.isEmpty()) return true
        val lower = clean.lowercase(Locale.ROOT)
        if (lower == "video" || lower in genericSegments) return true

        val ext = clean.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val hasKnownExt = clean.contains('.') && ext in knownMediaExts
        val stem = if (hasKnownExt) clean.substringBeforeLast('.') else clean

        if (!hasKnownExt && Regex("""^[A-Za-z0-9_-]{8,}$""").matches(stem)) {
            val hasDigits = stem.any(Char::isDigit)
            val hasUpper = stem.any(Char::isUpperCase)
            val hasLower = stem.any(Char::isLowerCase)
            val hasWordSep = stem.contains('_') || stem.contains('-') || stem.contains('.')
            // Mixed Telegram/CDN IDs (e.g. `AgAawgX7w1801491`, `BQACAgU...`) or pure hex/digits
            if (stem.all(Char::isDigit)) return true
            if (Regex("""^[0-9a-fA-F]{12,}$""").matches(stem)) return true
            if (!hasWordSep && ((hasDigits && (hasUpper || hasLower)) || (hasUpper && hasLower && stem.length >= 10))) {
                return true
            }
        }
        return false
    }

    /**
     * Strips leading/trailing Telegram/release channel noise (`[@channel]`, `[TG - ...]`, `@channel_`)
     * for clean player header display while keeping movie/episode title + year + quality intact.
     */
    fun cleanDisplayTitle(raw: String?): String {
        val input = raw?.trim().orEmpty()
        if (input.isEmpty()) return ""
        val decoded = if ('%' in input) decodeUrlComponent(input) else input
        var clean = decoded
            // Leading bracketed channel / bot promo tags
            .replace(Regex("""^\s*(?:\[@[^\]]*\]|\[(?:TG|Telegram|Join|t\.me)[^\]]*\]|【[^】]*】)\s*[-_:|\s]*""", RegexOption.IGNORE_CASE), "")
            // Leading bare `@ChannelName` handle before actual movie name
            .replace(Regex("""^\s*@[A-Za-z0-9_.-]+\s*[-_:|\s]*"""), "")
            // Inline @handle promo tokens
            .replace(Regex("""\[?@[A-Za-z0-9_.-]{2,}\]?"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '_', '|', ':')

        if (clean.isEmpty()) {
            clean = decoded.trim()
        }
        return clean
    }

    /**
     * Produces a clean movie/show title suitable for subtitle API search, returning empty
     * when the candidate is still an opaque stream token (`AgAawgX7w1801491`).
     */
    fun cleanSubtitleSearchQuery(raw: String?): String {
        val display = cleanDisplayTitle(raw)
        if (display.isBlank() || isOpaqueStreamToken(display)) return ""
        val stem = display.substringBeforeLast('.').trim()
        if (stem.length < 2 || isOpaqueStreamToken(stem)) return ""
        return display
    }

    @JvmOverloads
    fun resolveBestTitle(
        explicitTitle: String?,
        uriString: String?,
        contentDisposition: String?,
        fallback: String = "Video",
        icyName: String? = null
    ): String {
        parseContentDispositionFilename(contentDisposition)?.let { disp ->
            val cleaned = cleanDisplayTitle(disp)
            if (cleaned.isNotBlank() && !isOpaqueStreamToken(cleaned)) return cleaned
        }
        explicitTitle?.trim()?.takeIf { it.isNotBlank() && !isOpaqueStreamToken(it) }?.let { exp ->
            val cleaned = cleanDisplayTitle(exp)
            if (cleaned.isNotBlank() && !isOpaqueStreamToken(cleaned)) return cleaned
        }
        icyName?.trim()?.takeIf { it.isNotBlank() && !isOpaqueStreamToken(it) }?.let { station ->
            val cleaned = cleanDisplayTitle(station)
            if (cleaned.isNotBlank() && !isOpaqueStreamToken(cleaned)) return cleaned
        }
        extractQueryFilename(uriString)?.let { qName ->
            val cleaned = cleanDisplayTitle(qName)
            if (cleaned.isNotBlank() && !isOpaqueStreamToken(cleaned)) return cleaned
        }
        extractUrlPathFilename(uriString)?.let { seg ->
            val cleaned = cleanDisplayTitle(seg)
            if (cleaned.isNotBlank() && !isOpaqueStreamToken(cleaned)) {
                return cleaned
            }
        }
        explicitTitle?.trim()?.takeIf { it.isNotBlank() && !isOpaqueStreamToken(it) }?.let { return it }
        return fallback
    }

    /**
     * Returns a privacy-safe source label (hostname or scheme) for stream cards without exposing
     * tokens, query parameters, or credentials.
     */
    fun safeSourceLabel(uriString: String?, providerLabel: String? = null): String {
        providerLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val raw = uriString?.trim().orEmpty()
        if (raw.isEmpty()) return "Online Stream"
        if (raw.startsWith("magnet:", ignoreCase = true)) return "Torrent Magnet"
        val parsed = runCatching { java.net.URI(raw) }.getOrNull()
        val host = parsed?.host?.trim()?.takeIf { it.isNotEmpty() }?.removePrefix("www.")
        if (host != null) return host
        val scheme = parsed?.scheme?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        return when (scheme) {
            "smb" -> "SMB Share"
            "ftp" -> "FTP Server"
            "sftp" -> "SFTP Server"
            "rtsp", "rtmp" -> "${scheme.uppercase(Locale.ROOT)} Stream"
            null -> "Remote Media"
            else -> "${scheme.uppercase(Locale.ROOT)} Stream"
        }
    }
}

/**
 * Lightweight OkHttp stream header/magic sniffer for direct online URLs.
 */
object StreamProbeClient {

    private val probeHttpClient by lazy {
        MpvxOkHttpDataSource.sharedStreamingClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun sniffContainerMime(headerBytes: ByteArray, contentType: String?, finalUrl: String?): String? {
        val urlLower = finalUrl?.substringBefore('?')?.substringBefore('#')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val ctLower = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()

        when {
            ctLower == "application/vnd.apple.mpegurl" ||
                ctLower == "application/x-mpegurl" ||
                ctLower == "audio/mpegurl" ||
                urlLower.endsWith(".m3u8") ||
                urlLower.endsWith(".m3u") -> return MimeTypes.APPLICATION_M3U8
            ctLower == "application/dash+xml" || urlLower.endsWith(".mpd") -> return MimeTypes.APPLICATION_MPD
            ctLower == "application/vnd.ms-sstr+xml" || urlLower.endsWith(".ism/manifest") -> return MimeTypes.APPLICATION_SS
        }

        if (headerBytes.isNotEmpty()) {
            val headText = String(headerBytes, 0, minOf(headerBytes.size, 64), StandardCharsets.UTF_8).trimStart()
            if (headText.startsWith("#EXTM3U", ignoreCase = true)) return MimeTypes.APPLICATION_M3U8
            if (headText.startsWith("<MPD", ignoreCase = true) || headText.contains("<MPD", ignoreCase = true)) {
                return MimeTypes.APPLICATION_MPD
            }
            // EBML header: 1A 45 DF A3 (Matroska / WebM)
            if (headerBytes.size >= 4 &&
                headerBytes[0] == 0x1A.toByte() &&
                headerBytes[1] == 0x45.toByte() &&
                headerBytes[2] == 0xDF.toByte() &&
                headerBytes[3] == 0xA3.toByte()
            ) {
                return if (ctLower == "video/webm") MimeTypes.VIDEO_WEBM else MimeTypes.APPLICATION_MATROSKA
            }
            // ISO BMFF / MP4: `ftyp` at bytes 4..7
            if (headerBytes.size >= 8 &&
                headerBytes[4] == 'f'.code.toByte() &&
                headerBytes[5] == 't'.code.toByte() &&
                headerBytes[6] == 'y'.code.toByte() &&
                headerBytes[7] == 'p'.code.toByte()
            ) {
                return MimeTypes.VIDEO_MP4
            }
        }

        return when {
            ctLower.startsWith("video/x-matroska") || ctLower == "application/x-matroska" -> MimeTypes.APPLICATION_MATROSKA
            ctLower == "video/mp4" -> MimeTypes.VIDEO_MP4
            ctLower == "video/webm" -> MimeTypes.VIDEO_WEBM
            else -> null
        }
    }

    suspend fun probeHttpStream(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): StreamProbeResult? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        val lower = cleanUrl.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return@withContext null

        runCatching {
            val reqBuilder = Request.Builder()
                .url(cleanUrl)
                .header("Range", "bytes=0-63")
                .header("Accept-Encoding", "identity")
                .header("Icy-MetaData", "1")
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?: MpvxOkHttpDataSource.DEFAULT_USER_AGENT
            reqBuilder.header("User-Agent", ua)
            headers.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true) && !k.equals("Range", ignoreCase = true)) {
                    runCatching { reqBuilder.header(k, v) }
                }
            }

            probeHttpClient.newCall(reqBuilder.get().build()).execute().use { resp ->
                val resolvedUrl = resp.request.url.toString()
                if (resolvedUrl != cleanUrl && headers.isNotEmpty()) {
                    NetworkPlaybackHeaders.registerForUrl(resolvedUrl, headers)
                }
                val contentType = resp.header("Content-Type")
                val dispHeader = resp.header("Content-Disposition")
                val icyName = resp.header("icy-name")?.trim()?.takeIf { it.isNotEmpty() }
                val icyLogo = resp.header("icy-logo")?.trim()?.takeIf { it.isNotEmpty() }
                val acceptRanges = resp.header("Accept-Ranges")
                val supportsRanges = resp.code == 206 || acceptRanges.equals("bytes", ignoreCase = true)

                val buf = ByteArray(64)
                val readCount = if (resp.isSuccessful) {
                    runCatching { resp.body.byteStream().read(buf) }.getOrDefault(0).coerceAtLeast(0)
                } else 0
                val magic = if (readCount > 0) buf.copyOf(readCount) else ByteArray(0)
                val mime = sniffContainerMime(magic, contentType, resolvedUrl)

                StreamProbeResult(
                    requestedUrl = cleanUrl,
                    resolvedUrl = resolvedUrl,
                    contentType = contentType,
                    suggestedFilename = StreamTitleResolver.parseContentDispositionFilename(dispHeader),
                    inferredMimeType = mime,
                    supportsByteRanges = supportsRanges,
                    icyName = icyName,
                    icyLogo = icyLogo
                )
            }
        }.getOrNull()
    }
}
