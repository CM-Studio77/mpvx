package com.cmstudio.player.ui.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.model.NetworkRemoteEntry
import com.cmstudio.player.ui.model.NetworkShareConfig
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

sealed class NetworkBrowseResult {
    data class Success(val entries: List<NetworkRemoteEntry>, val resolvedUrl: String) : NetworkBrowseResult()
    data class Failure(val message: String, val isAuthError: Boolean = false) : NetworkBrowseResult()
}

data class NetworkConnectionTestResult(
    val ok: Boolean,
    val statusText: String,
    val latencyMs: Long
)

/**
 * Genuine HTTP / WebDAV / M3U / SMB / FTP / SFTP browser and connection tester.
 */
object NetworkBrowserClient {

    private val HREF_PATTERN = Pattern.compile("""href\s*=\s*["']([^"']+)["']""", Pattern.CASE_INSENSITIVE)

    private val baseHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .build()
    }

    internal fun sharedHttpClient(): OkHttpClient = baseHttpClient

    private fun safeParseUri(raw: String?): Uri? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return runCatching { Uri.parse(clean) }.getOrNull()
    }

    private fun buildChildUriString(scheme: String, host: String, port: Int, defaultPort: Int, path: String): String {
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        val effectivePort = if (port != defaultPort && port > 0) port else -1
        return runCatching {
            java.net.URI(scheme, null, host, effectivePort, normalizedPath, null, null).toASCIIString()
        }.getOrElse {
            "$scheme://$host${if (effectivePort > 0) ":$effectivePort" else ""}$normalizedPath"
        }
    }

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun testConnection(
        context: Context,
        share: NetworkShareConfig,
        password: String
    ): NetworkConnectionTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        when (val res = browse(context, share, share.baseUrl, password)) {
            is NetworkBrowseResult.Success -> {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                NetworkConnectionTestResult(
                    ok = true,
                    statusText = "Connected (${res.entries.size} items, ${elapsed}ms)",
                    latencyMs = elapsed
                )
            }
            is NetworkBrowseResult.Failure -> {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                NetworkConnectionTestResult(
                    ok = false,
                    statusText = res.message,
                    latencyMs = elapsed
                )
            }
        }
    }

    suspend fun resolvePlaybackUrl(
        share: NetworkShareConfig,
        entryUrl: String,
        password: String
    ): String = withContext(Dispatchers.IO) {
        val trimmed = entryUrl.trim()
        val schemeProto = when {
            trimmed.startsWith("smb://", ignoreCase = true) -> "SMB"
            trimmed.startsWith("ftp://", ignoreCase = true) -> "FTP"
            trimmed.startsWith("sftp://", ignoreCase = true) -> "SFTP"
            else -> null
        }
        val proto = schemeProto ?: share.protocol.trim().uppercase(Locale.ROOT)
        if (proto !in setOf("SMB", "FTP", "SFTP")) {
            return@withContext entryUrl
        }

        val uri = runCatching { java.net.URI(trimmed) }.getOrNull()
            ?: runCatching {
                val schemeIdx = trimmed.indexOf("://")
                val afterScheme = if (schemeIdx >= 0) trimmed.substring(schemeIdx + 3) else trimmed
                val authority = afterScheme.substringBefore('/')
                val rawPathFallback = afterScheme.substringAfter('/', "")
                val h = authority.substringBefore(':')
                val p = authority.substringAfter(':', "").toIntOrNull() ?: -1
                if (h.isBlank()) null else Triple(h, p, "/$rawPathFallback")
            }.getOrNull()?.let { (h, p, rawP) ->
                val defaultPort = when (proto) {
                    "SMB" -> 445
                    "SFTP" -> 22
                    else -> 21
                }
                val port = if (p > 0) p else defaultPort
                val cleaned = rawP.trimStart('/')
                val shareName = if (proto == "SMB") cleaned.substringBefore('/', "") else ""
                val remotePath = if (proto == "SMB") cleaned.substringAfter('/', "") else "/$cleaned"
                return@withContext NetworkStreamProxy.registerTarget(
                    RemoteStreamTarget(
                        protocol = proto,
                        host = h,
                        port = port,
                        username = share.username,
                        password = password,
                        shareName = shareName,
                        remotePath = remotePath,
                        mimeType = guessMime(trimmed)
                    )
                )
            }
            ?: return@withContext entryUrl

        val host = uri.host ?: return@withContext entryUrl
        val defaultPort = when (proto) {
            "SMB" -> 445
            "SFTP" -> 22
            else -> 21
        }
        val port = uri.port.takeIf { it > 0 } ?: defaultPort
        val rawPath = uri.path?.trimStart('/').orEmpty()
        val shareName = if (proto == "SMB") rawPath.substringBefore('/', "") else ""
        val remotePath = if (proto == "SMB") rawPath.substringAfter('/', "") else "/$rawPath"
        val mime = guessMime(trimmed)

        NetworkStreamProxy.registerTarget(
            RemoteStreamTarget(
                protocol = proto,
                host = host,
                port = port,
                username = share.username,
                password = password,
                shareName = shareName,
                remotePath = remotePath,
                mimeType = mime
            )
        )
    }

    private fun guessMime(nameOrUrl: String): String {
        val lower = nameOrUrl.substringBefore('?').lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".mkv") || lower.endsWith(".mka") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".avi") || lower.endsWith(".divx") || lower.endsWith(".xvid") -> "video/avi"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".ts") || lower.endsWith(".m2ts") || lower.endsWith(".mts") -> "video/mp2t"
            lower.endsWith(".mpg") || lower.endsWith(".mpeg") || lower.endsWith(".vob") -> "video/mpeg"
            lower.endsWith(".wmv") || lower.endsWith(".asf") -> "video/x-ms-wmv"
            lower.endsWith(".flv") || lower.endsWith(".f4v") -> "video/x-flv"
            lower.endsWith(".3gp") || lower.endsWith(".3g2") -> "video/3gpp"
            lower.endsWith(".rm") || lower.endsWith(".rmvb") -> "application/vnd.rn-realmedia-vbr"
            lower.endsWith(".ogv") || lower.endsWith(".ogm") -> "video/ogg"
            lower.endsWith(".mxf") -> "application/mxf"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".m4a") || lower.endsWith(".m4b") || lower.endsWith(".aac") || lower.endsWith(".alac") -> "audio/mp4"
            lower.endsWith(".ogg") || lower.endsWith(".oga") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".wma") -> "audio/x-ms-wma"
            lower.endsWith(".amr") -> "audio/amr"
            lower.endsWith(".aiff") -> "audio/aiff"
            lower.endsWith(".ape") -> "audio/ape"
            lower.endsWith(".wv") -> "audio/wavpack"
            lower.endsWith(".dsf") || lower.endsWith(".dff") -> "audio/dsd"
            lower.endsWith(".mid") || lower.endsWith(".midi") -> "audio/midi"
            else -> "video/mp4"
        }
    }

    suspend fun browse(
        context: Context,
        share: NetworkShareConfig,
        targetUrl: String,
        password: String
    ): NetworkBrowseResult = withContext(Dispatchers.IO) {
        if (AppSettings.wifiOnlyNetwork.value && !isWifiConnected(context)) {
            return@withContext NetworkBrowseResult.Failure(
                "Wi-Fi-only streaming is enabled in Network settings. Connect to Wi-Fi or turn off the toggle."
            )
        }

        val cleanUrl = targetUrl.trim()
        val proto = share.protocol.trim().uppercase(Locale.ROOT)
        when {
            proto == "SMB" || cleanUrl.startsWith("smb://", ignoreCase = true) ->
                return@withContext browseSmb(cleanUrl, share.username, password)
            proto == "FTP" || cleanUrl.startsWith("ftp://", ignoreCase = true) ->
                return@withContext browseFtp(cleanUrl, share.username, password)
            proto == "SFTP" || cleanUrl.startsWith("sftp://", ignoreCase = true) ->
                return@withContext browseSftp(cleanUrl, share.username, password)
        }

        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext NetworkBrowseResult.Failure(
                "Unsupported URL scheme for '${share.protocol}'. Use http://, https://, smb://, ftp://, or sftp://."
            )
        }

        val timeout = AppSettings.networkTimeoutSec.value.toLong().coerceIn(5L, 60L)
        val client = baseHttpClient.newBuilder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        val authHeader = if (share.username.isNotBlank() || password.isNotBlank()) {
            Credentials.basic(share.username, password).also {
                val headers = buildPlaybackHeaders(share.username, password)
                NetworkPlaybackHeaders.registerForUrl(cleanUrl, headers)
                NetworkPlaybackHeaders.registerForUrl(share.baseUrl, headers)
            }
        } else {
            null
        }

        if (cleanUrl.endsWith(".m3u", ignoreCase = true) || cleanUrl.endsWith(".m3u8", ignoreCase = true)) {
            return@withContext fetchM3u(client, cleanUrl, authHeader)
        }

        if (share.protocol.equals("WebDAV", ignoreCase = true)) {
            val webDavResult = tryPropfind(client, cleanUrl, authHeader)
            if (webDavResult != null) return@withContext webDavResult
        }

        return@withContext fetchHtmlDirectory(client, cleanUrl, authHeader)
    }

    private fun browseSmb(url: String, username: String, password: String): NetworkBrowseResult {
        return try {
            val normalized = if (url.startsWith("smb://", ignoreCase = true)) url else "smb://$url"
            val parsed = safeParseUri(normalized) ?: return NetworkBrowseResult.Failure("Invalid SMB URL")
            val host = parsed.host ?: return NetworkBrowseResult.Failure("SMB URL missing host (e.g. smb://192.168.1.50/Media)")
            val port = parsed.port.takeIf { it > 0 } ?: 445
            val rawPath = parsed.path?.trim('/')?.trim().orEmpty()
            val shareName = rawPath.substringBefore('/', "")
            val subPath = rawPath.substringAfter('/', "")
            if (shareName.isBlank()) {
                return NetworkBrowseResult.Failure("Include share name in SMB URL, e.g. smb://$host/Videos")
            }

            val client = SMBClient()
            client.use { smb ->
                smb.connect(host, port).use { conn ->
                    val auth = if (username.isBlank()) AuthenticationContext.guest()
                    else AuthenticationContext(username, password.toCharArray(), "")
                    val session = conn.authenticate(auth)
                    session.use { s ->
                        val rawShare = s.connectShare(shareName)
                        val disk = rawShare as? DiskShare ?: run {
                            runCatching { rawShare.close() }
                            return NetworkBrowseResult.Failure("Target SMB share is not a disk share")
                        }
                        disk.use { d ->
                            val listPath = subPath.replace('/', '\\')
                            val items = d.list(listPath)
                            val entries = items.mapNotNull { info ->
                                val name = info.fileName
                                if (name == "." || name == "..") return@mapNotNull null
                                val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                                if (!isDir && !isMediaOrDirectory(name)) return@mapNotNull null
                                val rel = if (subPath.isBlank()) name else "$subPath/$name"
                                val childUrl = buildChildUriString("smb", host, port, 445, "$shareName/$rel")
                                NetworkRemoteEntry(
                                    name = name,
                                    url = childUrl,
                                    isDirectory = isDir,
                                    sizeBytes = info.endOfFile
                                )
                            }.sortedWith(compareByDescending<NetworkRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
                            NetworkBrowseResult.Success(entries, normalized)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "SMB connection failed"
            val authErr = msg.contains("STATUS_LOGON_FAILURE", ignoreCase = true) || msg.contains("ACCESS_DENIED", ignoreCase = true)
            NetworkBrowseResult.Failure(msg, isAuthError = authErr)
        }
    }

    private fun browseFtp(url: String, username: String, password: String): NetworkBrowseResult {
        val ftp = FTPClient()
        return try {
            val normalized = if (url.startsWith("ftp://", ignoreCase = true)) url else "ftp://$url"
            val parsed = safeParseUri(normalized) ?: return NetworkBrowseResult.Failure("Invalid FTP URL")
            val host = parsed.host ?: return NetworkBrowseResult.Failure("FTP URL missing host")
            val port = parsed.port.takeIf { it > 0 } ?: 21
            val remoteDir = parsed.path?.ifBlank { "/" } ?: "/"

            ftp.connectTimeout = 10_000
            ftp.defaultTimeout = 15_000
            ftp.connect(host, port)
            ftp.soTimeout = 15_000
            ftp.setDataTimeout(java.time.Duration.ofSeconds(15))
            val user = username.ifBlank { "anonymous" }
            val pass = if (username.isBlank()) "anonymous@" else password
            if (!ftp.login(user, pass)) {
                return NetworkBrowseResult.Failure("FTP login failed (${ftp.replyString.trim()})", isAuthError = true)
            }
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val files = ftp.listFiles(remoteDir)
            val basePrefix = remoteDir.trimEnd('/')
            val entries = files.mapNotNull { f ->
                val name = f.name
                if (name == "." || name == "..") return@mapNotNull null
                if (!f.isDirectory && !isMediaOrDirectory(name)) return@mapNotNull null
                val nextPath = "$basePrefix/$name"
                val childUrl = buildChildUriString("ftp", host, port, 21, nextPath)
                NetworkRemoteEntry(
                    name = name,
                    url = childUrl,
                    isDirectory = f.isDirectory,
                    sizeBytes = f.size.coerceAtLeast(0L)
                )
            }.sortedWith(compareByDescending<NetworkRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            NetworkBrowseResult.Success(entries, normalized)
        } catch (e: Exception) {
            NetworkBrowseResult.Failure(e.localizedMessage ?: "FTP connection failed")
        } finally {
            runCatching { if (ftp.isConnected) ftp.logout() }
            runCatching { if (ftp.isConnected) ftp.disconnect() }
        }
    }

    private fun browseSftp(url: String, username: String, password: String): NetworkBrowseResult {
        var jSession: com.jcraft.jsch.Session? = null
        var channel: ChannelSftp? = null
        return try {
            val normalized = if (url.startsWith("sftp://", ignoreCase = true)) url else "sftp://$url"
            val parsed = safeParseUri(normalized) ?: return NetworkBrowseResult.Failure("Invalid SFTP URL")
            val host = parsed.host ?: return NetworkBrowseResult.Failure("SFTP URL missing host")
            val port = parsed.port.takeIf { it > 0 } ?: 22
            val remoteDir = parsed.path?.ifBlank { "/" } ?: "/"

            val jsch = JSch()
            jSession = jsch.getSession(username.ifBlank { "root" }, host, port)
            jSession.setPassword(password)
            jSession.setConfig("StrictHostKeyChecking", "no")
            jSession.timeout = 12_000
            jSession.connect()

            channel = jSession.openChannel("sftp") as ChannelSftp
            channel.connect(12_000)

            @Suppress("UNCHECKED_CAST")
            val vector = channel.ls(remoteDir) as java.util.Vector<ChannelSftp.LsEntry>
            val basePrefix = remoteDir.trimEnd('/')
            val entries = vector.mapNotNull { entry ->
                val name = entry.filename
                if (name == "." || name == "..") return@mapNotNull null
                val isDir = entry.attrs.isDir
                if (!isDir && !isMediaOrDirectory(name)) return@mapNotNull null
                val nextPath = "$basePrefix/$name"
                val childUrl = buildChildUriString("sftp", host, port, 22, nextPath)
                NetworkRemoteEntry(
                    name = name,
                    url = childUrl,
                    isDirectory = isDir,
                    sizeBytes = entry.attrs.size.coerceAtLeast(0L)
                )
            }.sortedWith(compareByDescending<NetworkRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            NetworkBrowseResult.Success(entries, normalized)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "SFTP connection failed"
            val authErr = msg.contains("Auth fail", ignoreCase = true) || msg.contains("Auth cancel", ignoreCase = true)
            NetworkBrowseResult.Failure(msg, isAuthError = authErr)
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { jSession?.disconnect() }
        }
    }

    private fun tryPropfind(
        client: OkHttpClient,
        url: String,
        authHeader: String?
    ): NetworkBrowseResult? {
        return try {
            val normalizedUrl = if (url.endsWith("/")) url else "$url/"
            val propfindXml = """<?xml version="1.0" encoding="utf-8"?><propfind xmlns="DAV:"><prop><displayname/><getcontentlength/><getcontenttype/><resourcetype/></prop></propfind>"""
            val reqBuilder = Request.Builder()
                .url(normalizedUrl)
                .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .header("Depth", "1")
            if (authHeader != null) reqBuilder.header("Authorization", authHeader)

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return NetworkBrowseResult.Failure("Authentication required (HTTP ${resp.code}).", isAuthError = true)
                }
                if (resp.code !in 200..299) {
                    return null
                }
                val body = readBoundedText(resp.body) ?: return null
                val entries = parseWebDavXml(body, normalizedUrl)
                NetworkBrowseResult.Success(entries, normalizedUrl)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchHtmlDirectory(
        client: OkHttpClient,
        url: String,
        authHeader: String?
    ): NetworkBrowseResult {
        return try {
            val reqBuilder = Request.Builder().url(url).get()
            if (authHeader != null) reqBuilder.header("Authorization", authHeader)

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return NetworkBrowseResult.Failure("Authentication required (HTTP ${resp.code}).", isAuthError = true)
                }
                if (!resp.isSuccessful) {
                    return NetworkBrowseResult.Failure("Server returned HTTP ${resp.code} ${resp.message}.")
                }
                val contentType = resp.header("Content-Type").orEmpty()
                val body = readBoundedText(resp.body)
                    ?: return NetworkBrowseResult.Failure("Directory listing exceeded 4 MB safety limit.")
                val baseUri = safeParseUri(if (url.endsWith("/")) url else "$url/")
                    ?: return NetworkBrowseResult.Failure("Invalid server URL.")
                val entries = parseHtmlLinks(body, baseUri, contentType)
                NetworkBrowseResult.Success(entries, url)
            }
        } catch (e: Exception) {
            NetworkBrowseResult.Failure(e.localizedMessage ?: "Connection failed.")
        }
    }

    private fun fetchM3u(
        client: OkHttpClient,
        url: String,
        authHeader: String?
    ): NetworkBrowseResult {
        return try {
            val reqBuilder = Request.Builder().url(url).get()
            if (authHeader != null) reqBuilder.header("Authorization", authHeader)
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return NetworkBrowseResult.Failure("Authentication required (HTTP ${resp.code}).", isAuthError = true)
                }
                if (!resp.isSuccessful) {
                    return NetworkBrowseResult.Failure("Playlist fetch failed (HTTP ${resp.code}).")
                }
                val raw = readBoundedText(resp.body)
                    ?: return NetworkBrowseResult.Failure("Playlist exceeded 4 MB safety limit.")
                val lines = raw.lines()
                val entries = parseM3uLines(url, lines)
                NetworkBrowseResult.Success(entries, url)
            }
        } catch (e: Exception) {
            NetworkBrowseResult.Failure(e.localizedMessage ?: "Failed to read M3U playlist.")
        }
    }

    private fun readBoundedText(body: okhttp3.ResponseBody, maxBytes: Int = 4 * 1024 * 1024): String? {
        if (body.contentLength() > maxBytes) return null
        return body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return@use null
                out.write(buf, 0, n)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    internal fun parseM3uLines(baseUrl: String, lines: List<String>): List<NetworkRemoteEntry> {
        val entries = mutableListOf<NetworkRemoteEntry>()
        var pendingTitle: String? = null
        val baseJavaUri = runCatching { java.net.URI(baseUrl.replace(" ", "%20")) }.getOrNull()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingTitle = line.substringAfter(',', "").trim().ifEmpty { null }
            } else if (!line.startsWith("#")) {
                val resolved = if (baseJavaUri != null) {
                    runCatching { baseJavaUri.resolve(line.replace(" ", "%20")).toString() }.getOrDefault(line)
                } else line
                val label = pendingTitle ?: resolved.substringAfterLast('/').substringBefore('?').ifEmpty { resolved }
                entries.add(NetworkRemoteEntry(name = label, url = resolved, isDirectory = false))
                pendingTitle = null
            }
        }
        return entries
    }

    private fun parseWebDavXml(xml: String, requestUrl: String): List<NetworkRemoteEntry> {
        val results = mutableListOf<NetworkRemoteEntry>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
        val baseUri = safeParseUri(requestUrl) ?: return emptyList()
        val selfPath = baseUri.path?.trimEnd('/').orEmpty()

        var inResponse = false
        var href = ""
        var displayName = ""
        var isDir = false
        var size = 0L
        var contentType = ""
        var tagName = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    tagName = parser.name.orEmpty().lowercase()
                    when (tagName) {
                        "response" -> {
                            inResponse = true
                            href = ""
                            displayName = ""
                            isDir = false
                            size = 0L
                            contentType = ""
                        }
                        "collection" -> if (inResponse) isDir = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (tagName) {
                                "href" -> href = text
                                "displayname" -> displayName = text
                                "getcontentlength" -> size = text.toLongOrNull() ?: 0L
                                "getcontenttype" -> contentType = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.orEmpty().equals("response", ignoreCase = true) && inResponse) {
                        inResponse = false
                        val resolved = resolveUrl(baseUri, href)
                        val entryPath = safeParseUri(resolved)?.path?.trimEnd('/').orEmpty()
                        if (resolved.isNotEmpty() && entryPath != selfPath) {
                            val name = displayName.ifBlank {
                                decodedNameFromPath(entryPath).ifBlank { resolved }
                            }
                            if (isDir || isMediaOrDirectory(name)) {
                                results.add(
                                    NetworkRemoteEntry(
                                        name = name,
                                        url = resolved,
                                        isDirectory = isDir,
                                        sizeBytes = size,
                                        contentType = contentType
                                    )
                                )
                            }
                        }
                    }
                    tagName = ""
                }
            }
            eventType = parser.next()
        }
        return results.sortedWith(compareByDescending<NetworkRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun parseHtmlLinks(html: String, baseUri: Uri, contentType: String): List<NetworkRemoteEntry> {
        if (!contentType.contains("html", ignoreCase = true) && isMediaOrDirectory(baseUri.toString())) {
            return listOf(
                NetworkRemoteEntry(
                    name = decodedNameFromPath(baseUri.path.orEmpty()).ifBlank { "Stream" },
                    url = baseUri.toString(),
                    isDirectory = false,
                    contentType = contentType
                )
            )
        }
        val results = mutableListOf<NetworkRemoteEntry>()
        val seen = HashSet<String>()
        val matcher = HREF_PATTERN.matcher(html)
        val selfPath = baseUri.path?.trimEnd('/').orEmpty()
        while (matcher.find()) {
            val rawHref = matcher.group(1)?.trim().orEmpty()
            if (rawHref.isEmpty() || rawHref.startsWith("?") || rawHref.startsWith("#") ||
                rawHref == "../" || rawHref == "./" || rawHref.startsWith("javascript:")
            ) continue
            val resolved = resolveUrl(baseUri, rawHref)
            val resolvedPath = safeParseUri(resolved)?.path?.trimEnd('/').orEmpty()
            if (resolvedPath == selfPath || !seen.add(resolved)) continue
            val isDir = rawHref.endsWith("/")
            val name = decodedNameFromPath(resolvedPath)
            if (name.isEmpty()) continue
            if (isDir || isMediaOrDirectory(name)) {
                results.add(NetworkRemoteEntry(name = name, url = resolved, isDirectory = isDir))
            }
        }
        return results.sortedWith(compareByDescending<NetworkRemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun resolveUrl(base: Uri, relative: String): String {
        return try {
            java.net.URI(base.toString().replace(" ", "%20")).resolve(relative.replace(" ", "%20")).toString()
        } catch (_: Exception) {
            relative
        }
    }

    private fun decodedNameFromPath(path: String): String {
        val last = path.trimEnd('/').substringAfterLast('/')
        return try {
            URLDecoder.decode(last, "UTF-8")
        } catch (_: Exception) {
            last
        }
    }

    private val supportedMediaExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "m2ts", "mts", "m2v",
        "mpg", "mpeg", "vob", "wmv", "asf", "flv", "f4v", "3gp", "3g2",
        "divx", "xvid", "rm", "rmvb", "mxf", "ogv", "ogm", "dat", "wtv", "dvr-ms",
        "nsv", "nut", "m3u8", "mpd", "m3u",
        "mp3", "flac", "aac", "ogg", "oga", "opus", "wav", "m4a", "m4b",
        "mka", "wma", "amr", "alac", "ape", "wv", "aiff", "dsf", "dff", "mid", "midi"
    )

    internal fun isMediaOrDirectory(name: String): Boolean {
        val ext = name.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in supportedMediaExtensions
    }

    fun buildPlaybackHeaders(
        username: String? = null,
        password: String? = null,
        userAgent: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        extraHeaders.forEach { (k, v) ->
            val cleanKey = k.trim()
            if (cleanKey.isNotEmpty() && v.isNotBlank()) headers[cleanKey] = v.trim()
        }
        val cleanUser = username?.trim().orEmpty()
        val cleanPass = password.orEmpty()
        if (cleanUser.isNotEmpty() && cleanPass.isNotEmpty() && headers.keys.none { it.equals("Authorization", ignoreCase = true) }) {
            headers["Authorization"] = Credentials.basic(cleanUser, cleanPass)
        }
        val cleanUa = userAgent?.trim().orEmpty()
        if (cleanUa.isNotEmpty()) {
            headers["User-Agent"] = cleanUa
        }
        return headers
    }

    suspend fun fetchM3uWithHeaders(
        url: String,
        userAgent: String = "MPVXPlayer/1.0",
        username: String? = null,
        password: String? = null
    ): NetworkBrowseResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return@withContext NetworkBrowseResult.Failure("M3U URL is empty.")
        try {
            val client = baseHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            val hdrs = buildPlaybackHeaders(username, password, userAgent)
            val reqBuilder = Request.Builder().url(cleanUrl).get()
            hdrs.forEach { (k, v) -> reqBuilder.header(k, v) }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext NetworkBrowseResult.Failure("Playlist fetch failed (HTTP ${resp.code}).", isAuthError = resp.code == 401 || resp.code == 403)
                }
                val body = resp.body
                val text = com.cmstudio.player.Utils.readTextBounded(body.byteStream(), 4 * 1024 * 1024)
                val entries = parseM3uLines(cleanUrl, text.lines())
                val playlistOrigin = NetworkPlaybackHeaders.extractOriginPrefix(cleanUrl)
                // Register auth headers strictly for entries matching the playlist's own origin
                if (playlistOrigin.isNotEmpty()) {
                    NetworkPlaybackHeaders.registerForUrl(cleanUrl, hdrs)
                    entries.forEach { entry ->
                        if (NetworkPlaybackHeaders.extractOriginPrefix(entry.url) == playlistOrigin) {
                            NetworkPlaybackHeaders.registerForUrl(entry.url, hdrs)
                        }
                    }
                }
                NetworkBrowseResult.Success(entries, cleanUrl)
            }
        } catch (e: Exception) {
            NetworkBrowseResult.Failure(e.localizedMessage ?: "Failed to fetch M3U playlist.")
        }
    }
}

object NetworkPlaybackHeaders {
    private val prefixHeaders = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()

    fun registerForUrl(urlOrBase: String, headers: Map<String, String>) {
        if (urlOrBase.isBlank() || headers.isEmpty()) return
        val origin = extractOriginPrefix(urlOrBase)
        if (origin.isNotEmpty()) {
            prefixHeaders[origin] = headers
        }
        prefixHeaders[urlOrBase.trim()] = headers
    }

    fun getHeadersForUrl(url: String?): Map<String, String> {
        if (url.isNullOrBlank()) return emptyMap()
        val clean = url.trim()
        prefixHeaders[clean]?.let { return it }
        val origin = extractOriginPrefix(clean)
        return if (origin.isNotEmpty()) prefixHeaders[origin].orEmpty() else emptyMap()
    }

    fun clearSessionHeaders() {
        prefixHeaders.clear()
    }

    internal fun extractOriginPrefix(rawUrl: String): String {
        return try {
            val parsed = java.net.URI(rawUrl.trim())
            val scheme = parsed.scheme?.lowercase(java.util.Locale.ROOT) ?: return ""
            val host = parsed.host?.lowercase(java.util.Locale.ROOT) ?: return ""
            val port = if (parsed.port > 0) ":${parsed.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            ""
        }
    }
}
