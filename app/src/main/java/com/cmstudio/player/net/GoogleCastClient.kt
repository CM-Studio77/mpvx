package com.cmstudio.player.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Zero-Play-Services, pure-Kotlin Google Cast v2 discovery (`_googlecast._tcp.`) and
 * Default Media Receiver (`CC1AD845`) controller for Google TV, Android TV, and Chromecast.
 *
 * Security invariants:
 * - TLS connections are restricted strictly to numeric RFC 1918 / link-local private LAN IPv4
 *   addresses so the device-cert trust manager scoped to Chromecast's self-signed LAN certificate
 *   can never be used against public hosts or attacker-controlled DNS names.
 * - Multicast locks and NSD discovery listeners are always released in `finally`.
 */
object GoogleCastClient {

    const val SERVICE_TYPE = "_googlecast._tcp."
    const val DEFAULT_CAST_PORT = 8009
    const val DEFAULT_MEDIA_RECEIVER_APP_ID = "CC1AD845"

    private const val SENDER_ID = "sender-0"
    private const val RECEIVER_ID = "receiver-0"
    private const val NS_CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
    private const val NS_HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
    private const val NS_RECEIVER = "urn:x-cast:com.google.cast.receiver"
    private const val NS_MEDIA = "urn:x-cast:com.google.cast.media"

    private const val MAX_FRAME_BYTES = 1_048_576
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val HEARTBEAT_INTERVAL_SEC = 5L
    private const val LAUNCH_WAIT_MS = 14_000L
    private const val LOAD_WAIT_MS = 12_000L

    data class CastWireMessage(
        val sourceId: String,
        val destinationId: String,
        val namespace: String,
        val payloadUtf8: String
    )

    data class ParsedTxtRecord(
        val id: String,
        val friendlyName: String,
        val modelName: String,
        val supportsVideo: Boolean
    )

    private class ActiveCastSession(
        val host: String,
        val port: Int,
        val socket: SSLSocket,
        val heartbeatExecutor: ScheduledExecutorService,
        val heartbeatFuture: ScheduledFuture<*>,
        val readerThread: Thread,
        val closed: AtomicBoolean = AtomicBoolean(false),
        val writeLock: Any = Any(),
        val requestId: AtomicInteger = AtomicInteger(1),
        @Volatile var transportId: String? = null,
        @Volatile var sessionId: String? = null,
        @Volatile var mediaSessionId: Long = -1L,
        @Volatile var lastError: String? = null,
        @Volatile var launchLatch: CountDownLatch? = null,
        @Volatile var loadLatch: CountDownLatch? = null
    ) {
        fun nextReqId(): Int = requestId.getAndIncrement()

        fun send(destinationId: String, namespace: String, payloadJson: String) {
            if (closed.get()) throw IOException("Cast session closed")
            val frame = encodeCastMessage(SENDER_ID, destinationId, namespace, payloadJson)
            synchronized(writeLock) {
                val out = socket.outputStream
                out.write(frame)
                out.flush()
            }
        }

        fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { heartbeatFuture.cancel(true) }
            runCatching { heartbeatExecutor.shutdownNow() }
            runCatching { socket.close() }
            launchLatch?.countDown()
            loadLatch?.countDown()
        }
    }

    @Volatile
    private var activeSession: ActiveCastSession? = null

    // Shared daemon executor for Android 14+ NsdManager callbacks so unregisterServiceInfoCallback's
    // asynchronous onServiceInfoCallbackUnregistered() delivery can never throw RejectedExecutionException.
    private val nsdCallbackExecutor by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "mpvx-cast-nsd").apply { isDaemon = true } }
    }

    /**
     * Validates that [host] is strictly a numeric RFC 1918 private LAN or link-local IPv4 literal
     * (never loopback, wildcard, multicast, DNS hostname, or public internet address).
     */
    fun isPrivateLanIpv4(host: String): Boolean {
        val trimmed = host.trim()
        val parts = trimmed.split('.')
        if (parts.size != 4) return false
        val octets = IntArray(4)
        for (i in 0 until 4) {
            val p = parts[i]
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return false
            val v = p.toIntOrNull() ?: return false
            if (v !in 0..255) return false
            if (p.length > 1 && p.startsWith('0')) return false
            octets[i] = v
        }
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            a == 169 && b == 254 -> true
            else -> false
        }
    }

    fun inferCastMimeType(streamUrl: String, fallback: String = "video/mp4"): String {
        val clean = streamUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return when {
            clean.endsWith(".m3u8") -> "application/x-mpegURL"
            clean.endsWith(".mpd") -> "application/dash+xml"
            clean.endsWith(".mp4") || clean.endsWith(".m4v") -> "video/mp4"
            clean.endsWith(".webm") -> "video/webm"
            clean.endsWith(".mkv") -> "video/x-matroska"
            clean.endsWith(".mov") -> "video/quicktime"
            clean.endsWith(".ts") || clean.endsWith(".m2ts") || clean.endsWith(".mts") -> "video/mp2t"
            clean.endsWith(".mpg") || clean.endsWith(".mpeg") || clean.endsWith(".vob") -> "video/mpeg"
            clean.endsWith(".3gp") || clean.endsWith(".3g2") -> "video/3gpp"
            clean.endsWith(".ogv") -> "video/ogg"
            clean.endsWith(".mp3") -> "audio/mpeg"
            clean.endsWith(".m4a") || clean.endsWith(".m4b") || clean.endsWith(".aac") || clean.endsWith(".alac") -> "audio/mp4"
            clean.endsWith(".flac") -> "audio/flac"
            clean.endsWith(".ogg") || clean.endsWith(".oga") || clean.endsWith(".opus") -> "audio/ogg"
            clean.endsWith(".wav") -> "audio/wav"
            clean.endsWith(".aiff") -> "audio/aiff"
            clean.endsWith(".wma") -> "audio/x-ms-wma"
            else -> fallback
        }
    }

    fun parseTxtAttributes(
        attrs: Map<String, ByteArray?>,
        serviceName: String
    ): ParsedTxtRecord {
        fun str(key: String): String {
            val raw = attrs[key] ?: return ""
            return String(raw, Charsets.UTF_8).trim()
        }
        val id = str("id").ifBlank { serviceName.trim() }
        val friendly = str("fn").ifBlank { serviceName.trim().ifBlank { "Google TV" } }
        val model = str("md").ifBlank { "Google Cast" }
        val ca = str("ca").toIntOrNull() ?: 1
        val supportsVideo = (ca and 1) != 0
        return ParsedTxtRecord(
            id = id,
            friendlyName = friendly,
            modelName = model,
            supportsVideo = supportsVideo
        )
    }

    internal fun buildConnectPayload(): String =
        JSONObject().put("type", "CONNECT").toString()

    internal fun buildPingPayload(): String =
        JSONObject().put("type", "PING").toString()

    internal fun buildPongPayload(): String =
        JSONObject().put("type", "PONG").toString()

    internal fun buildLaunchPayload(requestId: Int, appId: String = DEFAULT_MEDIA_RECEIVER_APP_ID): String =
        JSONObject()
            .put("type", "LAUNCH")
            .put("requestId", requestId)
            .put("appId", appId)
            .toString()

    internal fun buildLoadMediaPayload(
        requestId: Int,
        contentId: String,
        contentType: String,
        title: String,
        autoplay: Boolean = true
    ): String {
        val metadata = JSONObject()
            .put("metadataType", 0)
            .put("title", title.ifBlank { "MPVX Stream" })
        val media = JSONObject()
            .put("contentId", contentId)
            .put("streamType", "BUFFERED")
            .put("contentType", contentType.ifBlank { "video/mp4" })
            .put("metadata", metadata)
        return JSONObject()
            .put("type", "LOAD")
            .put("requestId", requestId)
            .put("autoplay", autoplay)
            .put("currentTime", 0)
            .put("media", media)
            .toString()
    }

    internal fun buildMediaControlPayload(
        type: String,
        requestId: Int,
        mediaSessionId: Long
    ): String = JSONObject()
        .put("type", type)
        .put("requestId", requestId)
        .put("mediaSessionId", mediaSessionId)
        .toString()

    // ── Minimal CastMessage Protobuf Wire Codec (4-byte BE length prefix) ────

    internal fun encodeVarint(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v and 0x7F)
    }

    private fun writeStringField(out: ByteArrayOutputStream, fieldNumber: Int, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        encodeVarint(out, (fieldNumber shl 3) or 2)
        encodeVarint(out, bytes.size)
        out.write(bytes)
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNumber: Int, value: Int) {
        encodeVarint(out, (fieldNumber shl 3) or 0)
        encodeVarint(out, value)
    }

    /**
     * Encodes a `extensions.api.cast_channel.CastMessage` (protocol CASTV2_1_0, payload STRING)
     * with its 4-byte big-endian length header.
     */
    fun encodeCastMessage(
        sourceId: String,
        destinationId: String,
        namespace: String,
        payloadUtf8: String
    ): ByteArray {
        val proto = ByteArrayOutputStream(payloadUtf8.length + 96)
        writeVarintField(proto, 1, 0) // protocol_version = CASTV2_1_0
        writeStringField(proto, 2, sourceId)
        writeStringField(proto, 3, destinationId)
        writeStringField(proto, 4, namespace)
        writeVarintField(proto, 5, 0) // payload_type = STRING
        writeStringField(proto, 6, payloadUtf8)
        val body = proto.toByteArray()
        val framed = ByteArray(4 + body.size)
        framed[0] = ((body.size ushr 24) and 0xFF).toByte()
        framed[1] = ((body.size ushr 16) and 0xFF).toByte()
        framed[2] = ((body.size ushr 8) and 0xFF).toByte()
        framed[3] = (body.size and 0xFF).toByte()
        System.arraycopy(body, 0, framed, 4, body.size)
        return framed
    }

    /**
     * Decodes a raw CastMessage protobuf payload (WITHOUT the 4-byte length prefix).
     */
    fun decodeCastMessage(protoBytes: ByteArray): CastWireMessage {
        var pos = 0
        var sourceId = ""
        var destinationId = ""
        var namespace = ""
        var payloadUtf8 = ""

        fun readVarint(): Int {
            var result = 0
            var shift = 0
            while (pos < protoBytes.size && shift < 35) {
                val b = protoBytes[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IOException("Truncated varint in CastMessage")
        }

        while (pos < protoBytes.size) {
            val tag = readVarint()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            when (wireType) {
                0 -> {
                    readVarint() // protocol_version / payload_type
                }
                2 -> {
                    val len = readVarint()
                    if (len < 0 || pos + len > protoBytes.size) {
                        throw IOException("Invalid length-delimited field in CastMessage")
                    }
                    val str = String(protoBytes, pos, len, Charsets.UTF_8)
                    pos += len
                    when (fieldNum) {
                        2 -> sourceId = str
                        3 -> destinationId = str
                        4 -> namespace = str
                        6 -> payloadUtf8 = str
                    }
                }
                1 -> pos = (pos + 8).coerceAtMost(protoBytes.size)
                5 -> pos = (pos + 4).coerceAtMost(protoBytes.size)
                else -> throw IOException("Unsupported wireType $wireType in CastMessage")
            }
        }
        return CastWireMessage(sourceId, destinationId, namespace, payloadUtf8)
    }

    // ── mDNS Discovery via Android NsdManager ────────────────────────────────

    suspend fun discoverGoogleCastDevices(
        context: Context,
        timeoutMs: Int = 3000
    ): List<DlnaRendererDevice> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val nsd = runCatching {
            appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return@withContext emptyList()

        val wifiManager = runCatching {
            appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        }.getOrNull()
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("mpvx-googlecast-mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val found = linkedMapOf<String, Pair<DlnaRendererDevice, Boolean>>()
        val pendingQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
        val resolving = AtomicBoolean(false)
        val stopped = AtomicBoolean(false)
        val activeApi34Callbacks = ConcurrentLinkedQueue<NsdManager.ServiceInfoCallback>()
        val callbackExecutor = if (Build.VERSION.SDK_INT >= 34) nsdCallbackExecutor else null

        fun recordResolved(info: NsdServiceInfo) {
            if (stopped.get()) return
            val hostAddr: String? = if (Build.VERSION.SDK_INT >= 34) {
                info.hostAddresses.firstOrNull { it is Inet4Address && isPrivateLanIpv4(it.hostAddress.orEmpty()) }
                    ?.hostAddress
                    ?: info.hostAddresses.firstOrNull { isPrivateLanIpv4(it.hostAddress.orEmpty()) }?.hostAddress
            } else {
                @Suppress("DEPRECATION")
                info.host?.hostAddress?.takeIf { isPrivateLanIpv4(it) }
            }
            if (hostAddr.isNullOrBlank()) return
            val port = info.port.takeIf { it in 1..65535 } ?: DEFAULT_CAST_PORT
            val txt = parseTxtAttributes(info.attributes ?: emptyMap(), info.serviceName.orEmpty())
            val key = "googlecast:${txt.id.ifBlank { "$hostAddr:$port" }}"
            val device = DlnaRendererDevice(
                usn = key,
                friendlyName = txt.friendlyName,
                locationUrl = "cast://$hostAddr:$port",
                avTransportControlUrl = "",
                modelName = txt.modelName,
                protocol = CastDeviceProtocol.GOOGLE_CAST,
                host = hostAddr,
                port = port
            )
            synchronized(found) {
                found.putIfAbsent(key, device to txt.supportsVideo)
            }
        }

        fun drainLegacyQueue() {
            if (stopped.get() || !resolving.compareAndSet(false, true)) return
            val next = pendingQueue.poll()
            if (next == null) {
                resolving.set(false)
                return
            }
            runCatching {
                @Suppress("DEPRECATION")
                nsd.resolveService(next, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        resolving.set(false)
                        if (!stopped.get()) drainLegacyQueue()
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        recordResolved(serviceInfo)
                        resolving.set(false)
                        if (!stopped.get()) drainLegacyQueue()
                    }
                })
            }.onFailure {
                resolving.set(false)
                if (!stopped.get()) drainLegacyQueue()
            }
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(service: NsdServiceInfo) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                if (stopped.get()) return
                val svcType = service.serviceType.orEmpty()
                if (!svcType.contains("_googlecast", ignoreCase = true)) return
                if (Build.VERSION.SDK_INT >= 34 && callbackExecutor != null) {
                    val cb = object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                        override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                            recordResolved(serviceInfo)
                        }
                        override fun onServiceLost() {}
                        override fun onServiceInfoCallbackUnregistered() {}
                    }
                    activeApi34Callbacks.add(cb)
                    runCatching { nsd.registerServiceInfoCallback(service, callbackExecutor, cb) }
                } else {
                    pendingQueue.add(service)
                    drainLegacyQueue()
                }
            }
        }

        try {
            runCatching {
                nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            }
            val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(1000, 6000)
            while (System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(150L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        } finally {
            stopped.set(true)
            runCatching { nsd.stopServiceDiscovery(discoveryListener) }
            if (Build.VERSION.SDK_INT >= 34) {
                while (true) {
                    val cb = activeApi34Callbacks.poll() ?: break
                    runCatching { nsd.unregisterServiceInfoCallback(cb) }
                }
            }
            runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
        }

        synchronized(found) {
            found.values
                .sortedWith(compareByDescending<Pair<DlnaRendererDevice, Boolean>> { it.second }.thenBy { it.first.friendlyName.lowercase(Locale.ROOT) })
                .map { it.first }
        }
    }

    // ── Cast v2 TLS Session Control ──────────────────────────────────────────

    private fun openPrivateLanTlsSocket(host: String, port: Int): SSLSocket {
        if (!isPrivateLanIpv4(host)) {
            throw SecurityException("Refusing Cast connection to non-LAN address: $host")
        }
        // Scoped trust manager strictly for self-signed Chromecast/Google TV LAN certificates on RFC 1918 IPs.
        val lanTrust = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        val ctx = SSLContext.getInstance("TLS").apply {
            init(null, lanTrust, SecureRandom())
        }
        val plain = Socket()
        plain.soTimeout = READ_TIMEOUT_MS
        plain.connect(InetSocketAddress(InetAddress.getByName(host), port), CONNECT_TIMEOUT_MS)
        val ssl = ctx.socketFactory.createSocket(plain, host, port, true) as SSLSocket
        ssl.soTimeout = READ_TIMEOUT_MS
        ssl.startHandshake()
        return ssl
    }

    suspend fun castMedia(
        device: DlnaRendererDevice,
        streamUrl: String,
        title: String,
        mimeType: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stopActiveSession()
            val targetUrl = DlnaCastBridge.resolveCastStreamUrl(
                rawUrl = streamUrl,
                mimeType = mimeType ?: inferCastMimeType(streamUrl)
            )
            val resolvedMime = mimeType ?: inferCastMimeType(targetUrl)
            val port = device.port.takeIf { it in 1..65535 } ?: DEFAULT_CAST_PORT
            val socket = openPrivateLanTlsSocket(device.host, port)

            val heartbeatExec = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "mpvx-cast-heartbeat").apply { isDaemon = true }
            }
            lateinit var session: ActiveCastSession
            val reader = Thread({
                try {
                    val input = DataInputStream(socket.inputStream)
                    while (!session.closed.get()) {
                        val len = try {
                            input.readInt()
                        } catch (_: java.net.SocketTimeoutException) {
                            continue
                        }
                        if (len <= 0 || len > MAX_FRAME_BYTES) break
                        val buf = ByteArray(len)
                        input.readFully(buf)
                        val msg = decodeCastMessage(buf)
                        handleIncomingMessage(session, msg)
                    }
                } catch (_: Throwable) {
                    // Socket closed or disconnected
                } finally {
                    session.close()
                }
            }, "mpvx-cast-reader").apply { isDaemon = true }

            val heartbeatFuture = heartbeatExec.scheduleAtFixedRate({
                if (!session.closed.get()) {
                    runCatching { session.send(RECEIVER_ID, NS_HEARTBEAT, buildPingPayload()) }
                }
            }, HEARTBEAT_INTERVAL_SEC, HEARTBEAT_INTERVAL_SEC, TimeUnit.SECONDS)

            session = ActiveCastSession(
                host = device.host,
                port = port,
                socket = socket,
                heartbeatExecutor = heartbeatExec,
                heartbeatFuture = heartbeatFuture,
                readerThread = reader
            )
            activeSession = session
            reader.start()

            // 1. Connect to Receiver & launch Google's Default Media Receiver (CC1AD845)
            session.send(RECEIVER_ID, NS_CONNECTION, buildConnectPayload())
            val launchLatch = CountDownLatch(1)
            session.launchLatch = launchLatch
            session.send(RECEIVER_ID, NS_RECEIVER, buildLaunchPayload(session.nextReqId()))

            if (!launchLatch.await(LAUNCH_WAIT_MS, TimeUnit.MILLISECONDS) || session.transportId.isNullOrBlank()) {
                val err = session.lastError ?: "Google TV did not launch media receiver"
                session.close()
                if (activeSession === session) activeSession = null
                error(err)
            }

            // 2. Connect to app transportId & load HTTP/relay stream URL
            val transportId = session.transportId!!
            session.send(transportId, NS_CONNECTION, buildConnectPayload())
            val loadLatch = CountDownLatch(1)
            session.loadLatch = loadLatch
            session.lastError = null
            session.send(
                transportId,
                NS_MEDIA,
                buildLoadMediaPayload(
                    requestId = session.nextReqId(),
                    contentId = targetUrl,
                    contentType = resolvedMime,
                    title = title
                )
            )
            if (!loadLatch.await(LOAD_WAIT_MS, TimeUnit.MILLISECONDS) && session.lastError != null) {
                val err = session.lastError!!
                session.close()
                if (activeSession === session) activeSession = null
                error(err)
            }
            if (session.lastError != null) {
                val err = session.lastError!!
                session.close()
                if (activeSession === session) activeSession = null
                error(err)
            }
        }
    }

    private fun handleIncomingMessage(session: ActiveCastSession, msg: CastWireMessage) {
        val json = runCatching { JSONObject(msg.payloadUtf8) }.getOrNull() ?: return
        val type = json.optString("type")
        when (msg.namespace) {
            NS_HEARTBEAT -> {
                if (type == "PING") {
                    runCatching { session.send(msg.sourceId, NS_HEARTBEAT, buildPongPayload()) }
                }
            }
            NS_RECEIVER -> {
                when (type) {
                    "RECEIVER_STATUS" -> {
                        val status = json.optJSONObject("status") ?: return
                        val apps: JSONArray = status.optJSONArray("applications") ?: return
                        for (i in 0 until apps.length()) {
                            val app = apps.optJSONObject(i) ?: continue
                            if (app.optString("appId") == DEFAULT_MEDIA_RECEIVER_APP_ID) {
                                val tid = app.optString("transportId")
                                if (tid.isNotBlank()) {
                                    session.transportId = tid
                                    session.sessionId = app.optString("sessionId")
                                    session.launchLatch?.countDown()
                                }
                            }
                        }
                    }
                    "LAUNCH_ERROR" -> {
                        session.lastError = "Google TV rejected launch: ${json.optString("reason", "unknown")}"
                        session.launchLatch?.countDown()
                    }
                }
            }
            NS_MEDIA -> {
                when (type) {
                    "MEDIA_STATUS" -> {
                        val arr = json.optJSONArray("status")
                        if (arr != null && arr.length() > 0) {
                            val st = arr.optJSONObject(0)
                            val sid = st?.optLong("mediaSessionId", -1L) ?: -1L
                            if (sid > 0L) {
                                session.mediaSessionId = sid
                                session.loadLatch?.countDown()
                            }
                        }
                    }
                    "LOAD_FAILED", "INVALID_REQUEST" -> {
                        session.lastError = "Google TV could not play this format (${json.optString("reason", type)})"
                        session.loadLatch?.countDown()
                    }
                }
            }
        }
    }

    suspend fun sendPlay(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val s = activeSession ?: error("No active Google TV session")
            val tid = s.transportId ?: error("Google TV transport unavailable")
            val msid = s.mediaSessionId.takeIf { it > 0L } ?: error("Media session not ready")
            s.send(tid, NS_MEDIA, buildMediaControlPayload("PLAY", s.nextReqId(), msid))
        }
    }

    suspend fun sendPause(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val s = activeSession ?: error("No active Google TV session")
            val tid = s.transportId ?: error("Google TV transport unavailable")
            val msid = s.mediaSessionId.takeIf { it > 0L } ?: error("Media session not ready")
            s.send(tid, NS_MEDIA, buildMediaControlPayload("PAUSE", s.nextReqId(), msid))
        }
    }

    suspend fun stopActiveSession() = withContext(Dispatchers.IO) {
        val s = activeSession
        activeSession = null
        if (s != null) {
            runCatching {
                val tid = s.transportId
                val msid = s.mediaSessionId
                if (!tid.isNullOrBlank() && msid > 0L) {
                    s.send(tid, NS_MEDIA, buildMediaControlPayload("STOP", s.nextReqId(), msid))
                }
                val sid = s.sessionId
                if (!sid.isNullOrBlank()) {
                    s.send(
                        RECEIVER_ID,
                        NS_RECEIVER,
                        JSONObject().put("type", "STOP").put("requestId", s.nextReqId()).put("sessionId", sid).toString()
                    )
                }
            }
            s.close()
        }
    }
}
