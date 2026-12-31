package com.cmstudio.player.net

import android.content.Context
import android.net.wifi.WifiManager
import com.cmstudio.player.torrent.TorrentLanRelayServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class CastDeviceProtocol { DLNA, GOOGLE_CAST }

data class DlnaRendererDevice(
    val usn: String,
    val friendlyName: String,
    val locationUrl: String,
    val avTransportControlUrl: String,
    val modelName: String = "",
    val protocol: CastDeviceProtocol = CastDeviceProtocol.DLNA,
    val host: String = "",
    val port: Int = 0
)

/**
 * Zero-key unified Smart TV discovery & playback bridge:
 * - SSDP/UPnP DLNA AVTransport renderers (Roku, Samsung, LG, Sony, Kodi, Android TV DLNA apps)
 * - Google Cast v2 via mDNS `_googlecast._tcp.` (Google TV, Android TV, Chromecast)
 * Works without Google Play Services or paid SDKs.
 */
object DlnaCastBridge {
    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"
    private val SSDP_SEARCH_TARGETS = listOf(
        AV_TRANSPORT_SERVICE,
        "urn:schemas-upnp-org:device:MediaRenderer:1",
        "ssdp:all"
    )
    private val SOAP_XML_MEDIA_TYPE = "text/xml; charset=\"utf-8\"".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    internal fun buildMSearchPayload(
        mxSeconds: Int = 2,
        searchTarget: String = AV_TRANSPORT_SERVICE
    ): String =
        "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: $mxSeconds\r\n" +
            "ST: $searchTarget\r\n\r\n"

    internal fun parseSsdpLocation(rawResponse: String): Pair<String, String>? {
        var location = ""
        var usn = ""
        rawResponse.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim().lowercase()
            val value = line.substring(idx + 1).trim()
            if (key == "location" && value.startsWith("http")) location = value
            if (key == "usn") usn = value
        }
        return if (location.isNotBlank()) (usn.ifBlank { location } to location) else null
    }

    internal fun parseDeviceDescriptionXml(xml: String, locationUrl: String, usn: String): DlnaRendererDevice? {
        fun tagValue(source: String, tag: String): String {
            val regex = Regex("""<(?:[a-zA-Z0-9_]+:)?$tag[^>]*>([\s\S]*?)</(?:[a-zA-Z0-9_]+:)?$tag>""", RegexOption.IGNORE_CASE)
            return regex.find(source)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }
        val serviceBlocks = Regex("""<service[^>]*>([\s\S]*?)</service>""", RegexOption.IGNORE_CASE)
            .findAll(xml).map { it.groupValues[1] }
        val avBlock = serviceBlocks.firstOrNull { block ->
            tagValue(block, "serviceType").contains("AVTransport", ignoreCase = true)
        } ?: return null
        val rawControl = tagValue(avBlock, "controlURL").takeIf { it.isNotBlank() } ?: return null
        val resolvedControl = runCatching {
            URI(locationUrl).resolve(rawControl).toString()
        }.getOrDefault(rawControl)
        val friendlyName = tagValue(xml, "friendlyName").ifBlank { "Smart TV / DLNA" }
        val model = tagValue(xml, "modelName")
        return DlnaRendererDevice(
            usn = usn,
            friendlyName = friendlyName,
            locationUrl = locationUrl,
            avTransportControlUrl = resolvedControl,
            modelName = model
        )
    }

    internal fun escapeXml(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    internal fun buildSoapEnvelope(action: String, innerArgsXml: String): String =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""" +
            """<s:Body><u:$action xmlns:u="$AV_TRANSPORT_SERVICE">$innerArgsXml</u:$action></s:Body></s:Envelope>"""

    internal fun mergeAndDeduplicateDevices(
        googleCast: List<DlnaRendererDevice>,
        dlna: List<DlnaRendererDevice>
    ): List<DlnaRendererDevice> {
        val out = linkedMapOf<String, DlnaRendererDevice>()
        googleCast.forEach { d -> out.putIfAbsent(d.usn, d) }
        dlna.forEach { d ->
            val duplicateHost = d.host.isNotBlank() &&
                out.values.any { it.protocol == CastDeviceProtocol.GOOGLE_CAST && it.host == d.host && it.friendlyName.equals(d.friendlyName, ignoreCase = true) }
            if (!duplicateHost) {
                out.putIfAbsent(d.usn, d)
            }
        }
        return out.values.sortedWith(
            compareBy<DlnaRendererDevice> { if (it.protocol == CastDeviceProtocol.GOOGLE_CAST) 0 else 1 }
                .thenBy { it.friendlyName.lowercase(Locale.ROOT) }
        )
    }

    suspend fun discoverRenderers(
        timeoutMs: Int = 2800,
        context: Context? = null
    ): List<DlnaRendererDevice> = coroutineScope {
        val safeTimeout = timeoutMs.coerceIn(1000, 5500)
        val googleCastDeferred = async(Dispatchers.IO) {
            if (context != null) {
                runCatching { GoogleCastClient.discoverGoogleCastDevices(context, safeTimeout) }
                    .getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }
        val dlnaDeferred = async(Dispatchers.IO) {
            discoverDlnaSsdp(context, safeTimeout)
        }
        mergeAndDeduplicateDevices(googleCastDeferred.await(), dlnaDeferred.await())
    }

    private fun discoverDlnaSsdp(context: Context?, timeoutMs: Int): List<DlnaRendererDevice> {
        val multicastLock = context?.let { ctx ->
            runCatching {
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                wm?.createMulticastLock("mpvx-dlna-ssdp")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()
        }
        val foundLocations = linkedMapOf<String, String>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                reuseAddress = true
                soTimeout = 400
                broadcast = true
            }
            val dest = InetAddress.getByName(SSDP_ADDRESS)
            // Send two bursts across AVTransport, MediaRenderer, and ssdp:all to handle Wi-Fi UDP packet loss.
            repeat(2) { burstIdx ->
                SSDP_SEARCH_TARGETS.forEach { st ->
                    val payload = buildMSearchPayload(mxSeconds = 2, searchTarget = st).toByteArray(Charsets.UTF_8)
                    runCatching { socket.send(DatagramPacket(payload, payload.size, dest, SSDP_PORT)) }
                }
                if (burstIdx == 0) {
                    runCatching { Thread.sleep(300L) }
                }
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val recvBuf = ByteArray(8192)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val reply = DatagramPacket(recvBuf, recvBuf.size)
                    socket.receive(reply)
                    val text = String(reply.data, 0, reply.length, Charsets.UTF_8)
                    parseSsdpLocation(text)?.let { (usn, loc) ->
                        foundLocations.putIfAbsent(loc, usn)
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    // keep polling until deadline
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            runCatching { socket?.close() }
            runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
        }

        val devices = mutableListOf<DlnaRendererDevice>()
        foundLocations.forEach { (loc, usn) ->
            runCatching {
                val req = Request.Builder().url(loc).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val xml = resp.body.string()
                    parseDeviceDescriptionXml(xml, loc, usn)?.let { parsed ->
                        val host = runCatching { URI(parsed.locationUrl).host.orEmpty() }.getOrDefault("")
                        val port = runCatching { URI(parsed.locationUrl).port }.getOrDefault(0).coerceAtLeast(0)
                        devices.add(parsed.copy(host = host, port = port))
                    }
                }
            }
        }
        return devices
    }

    internal fun resolveCastStreamUrl(
        rawUrl: String,
        mimeType: String = "video/mp4",
        isLoopbackTorrent: (String?) -> Boolean = TorrentLanRelayServer::isLocalLoopbackTorrentUrl,
        startRelay: (String, String) -> String? = TorrentLanRelayServer::startRelay,
        stopRelay: () -> Unit = TorrentLanRelayServer::stopRelay
    ): String {
        return if (isLoopbackTorrent(rawUrl)) {
            startRelay(rawUrl, mimeType) ?: run {
                stopRelay()
                throw IllegalStateException("Connect phone and Smart TV to the same Wi-Fi network to relay this P2P stream.")
            }
        } else {
            stopRelay()
            rawUrl
        }
    }

    suspend fun sendSetUriAndPlay(
        device: DlnaRendererDevice,
        streamUrl: String,
        title: String,
        mimeType: String? = null
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (device.protocol == CastDeviceProtocol.GOOGLE_CAST) {
                val isLoopbackTorrent = TorrentLanRelayServer.isLocalLoopbackTorrentUrl(streamUrl)
                val res = GoogleCastClient.castMedia(device, streamUrl, title, mimeType)
                if (res.isFailure && isLoopbackTorrent) {
                    TorrentLanRelayServer.stopRelay()
                }
                return@withContext res
            }
            val effectiveMime = mimeType ?: GoogleCastClient.inferCastMimeType(streamUrl)
            val isLoopbackTorrent = TorrentLanRelayServer.isLocalLoopbackTorrentUrl(streamUrl)
            val result = runCatching {
                val targetUrl = resolveCastStreamUrl(streamUrl, effectiveMime)
                val safeUrl = escapeXml(targetUrl)
                val safeTitle = escapeXml(title.ifBlank { "MPVX Stream" })
                val metadata = escapeXml(
                    """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
                        """<item id="0" parentID="-1" restricted="1"><dc:title>$safeTitle</dc:title><res>$safeUrl</res></item></DIDL-Lite>"""
                )
                sendSoapAction(
                    device,
                    "SetAVTransportURI",
                    "<InstanceID>0</InstanceID><CurrentURI>$safeUrl</CurrentURI><CurrentURIMetaData>$metadata</CurrentURIMetaData>"
                )
                sendSoapAction(device, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>")
            }
            if (result.isFailure && isLoopbackTorrent) {
                TorrentLanRelayServer.stopRelay()
            }
            result
        }

    suspend fun sendPlay(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        if (device.protocol == CastDeviceProtocol.GOOGLE_CAST) return@withContext GoogleCastClient.sendPlay()
        runCatching { sendSoapAction(device, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>") }
    }

    suspend fun sendPause(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        if (device.protocol == CastDeviceProtocol.GOOGLE_CAST) return@withContext GoogleCastClient.sendPause()
        runCatching { sendSoapAction(device, "Pause", "<InstanceID>0</InstanceID>") }
    }

    suspend fun sendStop(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (device.protocol == CastDeviceProtocol.GOOGLE_CAST) {
                GoogleCastClient.stopActiveSession()
                Result.success(Unit)
            } else {
                runCatching { sendSoapAction(device, "Stop", "<InstanceID>0</InstanceID>") }
            }
        } finally {
            TorrentLanRelayServer.stopRelay()
        }
    }

    private fun sendSoapAction(device: DlnaRendererDevice, action: String, argsXml: String) {
        val body = buildSoapEnvelope(action, argsXml).toRequestBody(SOAP_XML_MEDIA_TYPE)
        val req = Request.Builder()
            .url(device.avTransportControlUrl)
            .header("SOAPAction", "\"$AV_TRANSPORT_SERVICE#$action\"")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("TV rejected $action (HTTP ${resp.code})")
            }
        }
    }
}
