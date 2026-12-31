package com.cmstudio.player.torrent

import fi.iki.elonen.NanoHTTPD
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response as OkHttpResponse
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ephemeral LAN HTTP/1.1 byte-range relay that bridges the localhost-only [MpvxTorrentProxy]
 * (`http://127.0.0.1:<port>/mpvx-torrent/<token>`) to a Smart TV / DLNA renderer on the same Wi-Fi.
 *
 * Security invariants:
 * - Only runs while actively casting; replaced cleanly on each [startRelay] and torn down on [stopRelay].
 * - Requires a fresh 128-bit cryptographically random route token (`/mpvx-cast/<token>`), compared in constant time.
 * - Accepts `GET` and `HEAD` only; rejects wrong paths (404), wrong methods (405), and stopped sessions (503).
 * - Strictly restricts upstream requests to `http://127.0.0.1:<port>` or `http://localhost:<port>` with redirects
 *   disabled so it can never be abused as an open SSRF proxy.
 * - Streams upstream headers and bytes directly with gzip disabled — never buffers multi-GB files in memory.
 */
object TorrentLanRelayServer {

    private const val TORRENT_ROUTE_PREFIX = "/mpvx-torrent/"
    private const val RELAY_ROUTE_PREFIX = "/mpvx-cast/"
    private const val TOKEN_BYTES = 16
    private const val SOCKET_READ_TIMEOUT_MS = 15_000
    private const val UPSTREAM_CONNECT_TIMEOUT_SEC = 10L
    // Exceeds MpvxTorrentProxy's 150s piece wait timeout so buffering large torrents never cuts off mid-piece.
    private const val UPSTREAM_READ_TIMEOUT_SEC = 180L
    private const val DEFAULT_MIME_TYPE = "video/mp4"

    private val secureRandom = SecureRandom()
    private val lock = Any()

    private val upstreamClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(UPSTREAM_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(UPSTREAM_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    @Volatile
    private var activeSession: ActiveSession? = null

    private val excludedInterfacePrefixes = listOf(
        "lo", "tun", "tap", "ppp", "rmnet", "ccmni", "v4-rmnet",
        "pdp", "dummy", "docker", "veth", "br-", "utun"
    )

    private val preferredLanInterfacePrefixes = listOf(
        "wlan", "wifi", "swlan", "ap", "eth", "en"
    )

    private class ActiveSession(
        val server: RelayHttpServer,
        val relayUrl: String
    ) {
        fun shutdown() {
            server.shutdown()
        }
    }

    /**
     * Returns true when [url] is a localhost built-in torrent proxy URL
     * (`http://127.0.0.1:<port>/mpvx-torrent/<token>` or `http://localhost:<port>/mpvx-torrent/<token>`).
     */
    fun isLocalLoopbackTorrentUrl(url: String?): Boolean {
        val uri = parseAllowedLoopbackUri(url) ?: return false
        val path = uri.rawPath ?: return false
        if (!path.startsWith(TORRENT_ROUTE_PREFIX)) return false
        val token = path.removePrefix(TORRENT_ROUTE_PREFIX)
        return token.isNotEmpty() && '/' !in token && !token.contains("..")
    }

    /**
     * Resolves the phone's best non-loopback site-local LAN IPv4 address (`192.168.x.x`, `10.x.x.x`,
     * or `172.16.x.x`–`172.31.x.x`), preferring Wi-Fi/LAN interfaces and ignoring loopback, wildcard,
     * link-local, VPN, and cellular interfaces.
     */
    fun findLanIpv4Address(): String? {
        val candidates = mutableListOf<Pair<String, Inet4Address>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement() ?: continue
                val alive = runCatching { iface.isUp && !iface.isLoopback && !iface.isVirtual }.getOrDefault(false)
                if (!alive) continue
                val name = iface.name.orEmpty().lowercase(Locale.ROOT)
                val addrs = iface.inetAddresses ?: continue
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address) {
                        candidates.add(name to addr)
                    }
                }
            }
        } catch (_: Throwable) {
            return null
        }
        return selectPreferredLanIpv4(candidates)
    }

    internal fun selectPreferredLanIpv4(candidates: List<Pair<String, Inet4Address>>): String? {
        var bestAddress: String? = null
        var bestScore = Int.MIN_VALUE

        for ((rawName, addr) in candidates) {
            val host = addr.hostAddress ?: continue
            if (host == "127.0.0.1" || host == "0.0.0.0") continue
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) {
                continue
            }
            if (!isRfc1918SiteLocal(addr)) continue

            val name = rawName.lowercase(Locale.ROOT)
            if (excludedInterfacePrefixes.any { name.startsWith(it) }) continue

            val ifaceBonus = if (preferredLanInterfacePrefixes.any { name.startsWith(it) }) 10 else 0
            val octets = addr.address
            val first = octets[0].toInt() and 0xFF
            val second = octets[1].toInt() and 0xFF
            val subnetBonus = when {
                first == 192 && second == 168 -> 3
                first == 10 -> 2
                first == 172 && second in 16..31 -> 1
                else -> 0
            }
            val score = ifaceBonus + subnetBonus
            if (score > bestScore) {
                bestScore = score
                bestAddress = host
            }
        }
        return bestAddress
    }

    /**
     * Starts an ephemeral LAN relay for [localLoopbackUrl] and returns the reachable Smart TV URL
     * (`http://<lan-ip>:<port>/mpvx-cast/<token>`), cleanly replacing any previously active relay.
     *
     * Returns `null` if [localLoopbackUrl] is not a valid `http://127.0.0.1` / `http://localhost`
     * URL with an explicit port, if no LAN IPv4 address is available, or if the socket cannot bind.
     */
    fun startRelay(localLoopbackUrl: String, mimeType: String = DEFAULT_MIME_TYPE): String? {
        val upstreamUri = parseAllowedLoopbackUri(localLoopbackUrl) ?: return null
        val lanIp = findLanIpv4Address() ?: return null
        val normalizedUpstream = upstreamUri.toASCIIString()
        val token = generateTokenHex()
        val route = "$RELAY_ROUTE_PREFIX$token"
        val fallbackMime = sanitizeHeaderValue(mimeType).ifBlank { DEFAULT_MIME_TYPE }

        val previous: ActiveSession?
        val server = RelayHttpServer(
            upstreamUrl = normalizedUpstream,
            expectedRoute = route,
            defaultMimeType = fallbackMime
        )

        val newRelayUrl = try {
            server.start(SOCKET_READ_TIMEOUT_MS, true)
            val port = server.listeningPort
            if (port !in 1..65535) {
                server.shutdown()
                return null
            }
            URI("http", null, lanIp, port, route, null, null).toASCIIString()
        } catch (_: Throwable) {
            server.shutdown()
            return null
        }

        synchronized(lock) {
            previous = activeSession
            activeSession = ActiveSession(server = server, relayUrl = newRelayUrl)
        }
        previous?.shutdown()
        return newRelayUrl
    }

    /**
     * Returns the currently active LAN relay URL, or `null` if no relay is running.
     */
    fun activeRelayUrl(): String? {
        val session = activeSession ?: return null
        return if (session.server.isRunning()) session.relayUrl else null
    }

    /**
     * Stops the active relay (if any), cancels in-flight upstream requests, and closes open streams.
     */
    fun stopRelay() {
        val session = synchronized(lock) {
            activeSession.also { activeSession = null }
        }
        session?.shutdown()
    }

    internal fun parseAllowedLoopbackUri(url: String?): URI? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("http", ignoreCase = true)) return null
        if (uri.userInfo != null) return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (host != "127.0.0.1" && host != "localhost") return null
        if (uri.port !in 1..65535) return null
        val path = uri.rawPath ?: return null
        if (!path.startsWith("/")) return null
        return uri
    }

    private fun isRfc1918SiteLocal(addr: Inet4Address): Boolean {
        val octets = addr.address
        if (octets.size != 4) return false
        val first = octets[0].toInt() and 0xFF
        val second = octets[1].toInt() and 0xFF
        return (first == 192 && second == 168) ||
            first == 10 ||
            (first == 172 && second in 16..31)
    }

    private fun generateTokenHex(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        secureRandom.nextBytes(bytes)
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    private fun sanitizeHeaderValue(raw: String?): String =
        raw.orEmpty().replace("\r", "").replace("\n", "").trim()

    private fun resolveResponseMimeType(upstreamContentType: String?, fallbackMimeType: String): String {
        val cleaned = sanitizeHeaderValue(upstreamContentType)
        if (cleaned.isNotEmpty() && !cleaned.equals("application/octet-stream", ignoreCase = true)) {
            return cleaned
        }
        return fallbackMimeType.ifBlank { DEFAULT_MIME_TYPE }
    }

    private fun httpStatus(code: Int, message: String): NanoHTTPD.Response.IStatus {
        val fallbackDesc = when (code) {
            200 -> "OK"
            206 -> "Partial Content"
            304 -> "Not Modified"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            416 -> "Range Not Satisfiable"
            500 -> "Internal Server Error"
            502 -> "Bad Gateway"
            503 -> "Service Unavailable"
            else -> "Status"
        }
        val reason = sanitizeHeaderValue(message).ifBlank { fallbackDesc }
        return object : NanoHTTPD.Response.IStatus {
            override fun getRequestStatus(): Int = code
            override fun getDescription(): String = "$code $reason"
        }
    }

    private class RelayHttpServer(
        private val upstreamUrl: String,
        private val expectedRoute: String,
        private val defaultMimeType: String
    ) : NanoHTTPD(null, 0) {

        private val expectedRouteBytes = expectedRoute.toByteArray(Charsets.UTF_8)
        private val stopped = AtomicBoolean(false)
        private val activeCalls = ConcurrentHashMap.newKeySet<Call>()
        private val activeStreams = ConcurrentHashMap.newKeySet<Closeable>()

        fun isRunning(): Boolean = !stopped.get() && isAlive

        override fun useGzipWhenAccepted(r: Response?): Boolean = false

        override fun serve(session: IHTTPSession): Response {
            val headOnly = session.method == Method.HEAD
            if (stopped.get()) {
                return plainText(Response.Status.SERVICE_UNAVAILABLE, "Relay stopped", headOnly)
            }
            val requestPathBytes = session.uri.orEmpty().toByteArray(Charsets.UTF_8)
            if (!MessageDigest.isEqual(requestPathBytes, expectedRouteBytes)) {
                return plainText(Response.Status.NOT_FOUND, "Not found", headOnly)
            }
            if (session.method != Method.GET && !headOnly) {
                return plainText(Response.Status.METHOD_NOT_ALLOWED, "Method not allowed", false).apply {
                    addHeader("Allow", "GET, HEAD")
                }
            }
            // Defense in depth: re-verify upstream is still a strict loopback HTTP URL before dialing.
            if (parseAllowedLoopbackUri(upstreamUrl) == null) {
                return plainText(Response.Status.FORBIDDEN, "Invalid upstream", headOnly)
            }

            val rangeHeader = session.headers.entries
                .firstOrNull { it.key.equals("range", ignoreCase = true) }
                ?.value
                ?.let(::sanitizeHeaderValue)
                ?.takeIf { it.isNotEmpty() }

            val requestBuilder = Request.Builder()
                .url(upstreamUrl)
                .header("Accept-Encoding", "identity")
            if (rangeHeader != null) {
                requestBuilder.header("Range", rangeHeader)
            }
            if (headOnly) {
                requestBuilder.head()
            } else {
                requestBuilder.get()
            }

            val call = upstreamClient.newCall(requestBuilder.build())
            activeCalls += call
            val upstreamResponse: OkHttpResponse = try {
                call.execute()
            } catch (_: Throwable) {
                activeCalls.remove(call)
                return plainText(
                    if (stopped.get()) Response.Status.SERVICE_UNAVAILABLE else httpStatus(502, "Bad Gateway"),
                    if (stopped.get()) "Relay stopped" else "Upstream unavailable",
                    headOnly
                )
            }

            if (stopped.get()) {
                activeCalls.remove(call)
                runCatching { upstreamResponse.close() }
                return plainText(Response.Status.SERVICE_UNAVAILABLE, "Relay stopped", headOnly)
            }

            val status = httpStatus(upstreamResponse.code, upstreamResponse.message)
            val mimeType = resolveResponseMimeType(upstreamResponse.header("Content-Type"), defaultMimeType)
            val contentRange = sanitizeHeaderValue(upstreamResponse.header("Content-Range")).takeIf { it.isNotEmpty() }
            val contentLength = upstreamResponse.body.contentLength()

            val response = if (headOnly) {
                activeCalls.remove(call)
                runCatching { upstreamResponse.close() }
                HeadOnlyResponse(status, mimeType, contentLength.coerceAtLeast(0L))
            } else {
                val stream = RelayStreamingInputStream(
                    upstreamResponse = upstreamResponse,
                    call = call,
                    onClosed = { c, s ->
                        activeCalls.remove(c)
                        activeStreams.remove(s)
                    }
                )
                activeStreams += stream
                if (contentLength >= 0L) {
                    newFixedLengthResponse(status, mimeType, stream, contentLength)
                } else {
                    newChunkedResponse(status, mimeType, stream)
                }
            }

            response.addHeader("Accept-Ranges", "bytes")
            response.addHeader("Cache-Control", "no-store")
            if (contentRange != null) {
                response.addHeader("Content-Range", contentRange)
            }
            return response
        }

        fun shutdown() {
            if (!stopped.compareAndSet(false, true)) return
            activeCalls.toList().forEach { call ->
                runCatching { call.cancel() }
            }
            activeCalls.clear()
            activeStreams.toList().forEach { stream ->
                runCatching { stream.close() }
            }
            activeStreams.clear()
            runCatching { super.stop() }
        }

        private fun plainText(status: Response.IStatus, msg: String, headOnly: Boolean): Response =
            if (headOnly) {
                HeadOnlyResponse(status, MIME_PLAINTEXT, msg.toByteArray(Charsets.UTF_8).size.toLong())
            } else {
                newFixedLengthResponse(status, MIME_PLAINTEXT, msg)
            }
    }

    private class HeadOnlyResponse(
        status: NanoHTTPD.Response.IStatus,
        mimeType: String,
        contentLength: Long
    ) : NanoHTTPD.Response(status, mimeType, ByteArrayInputStream(ByteArray(0)), contentLength)

    private class RelayStreamingInputStream(
        private val upstreamResponse: OkHttpResponse,
        private val call: Call,
        private val onClosed: (Call, Closeable) -> Unit
    ) : InputStream() {

        private val delegate: InputStream = upstreamResponse.body.byteStream()
        private val closed = AtomicBoolean(false)

        override fun read(): Int {
            if (closed.get()) return -1
            return try {
                delegate.read()
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed.get()) return -1
            return try {
                delegate.read(b, off, len)
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        override fun available(): Int = if (closed.get()) 0 else runCatching { delegate.available() }.getOrDefault(0)

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { delegate.close() }
            runCatching { upstreamResponse.close() }
            onClosed(call, this)
        }
    }
}
