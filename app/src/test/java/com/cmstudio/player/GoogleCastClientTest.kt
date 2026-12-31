package com.cmstudio.player

import com.cmstudio.player.net.CastDeviceProtocol
import com.cmstudio.player.net.DlnaCastBridge
import com.cmstudio.player.net.DlnaRendererDevice
import com.cmstudio.player.net.GoogleCastClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GoogleCastClientTest {

    @Test
    fun castV2ProtobufRoundTripsUnicodePayloadWithLengthPrefix() {
        val payload = """{"type":"LOAD","title":"फिल्म • Living Room TV"}"""
        val framed = GoogleCastClient.encodeCastMessage(
            sourceId = "sender-0",
            destinationId = "transport-42",
            namespace = "urn:x-cast:com.google.cast.media",
            payloadUtf8 = payload
        )
        val length = ((framed[0].toInt() and 0xFF) shl 24) or
            ((framed[1].toInt() and 0xFF) shl 16) or
            ((framed[2].toInt() and 0xFF) shl 8) or
            (framed[3].toInt() and 0xFF)
        assertEquals(framed.size - 4, length)

        val decoded = GoogleCastClient.decodeCastMessage(framed.copyOfRange(4, framed.size))
        assertEquals("sender-0", decoded.sourceId)
        assertEquals("transport-42", decoded.destinationId)
        assertEquals("urn:x-cast:com.google.cast.media", decoded.namespace)
        assertEquals(payload, decoded.payloadUtf8)
    }

    @Test
    fun privateLanIpv4GuardAllowsOnlyLocalAddresses() {
        assertTrue(GoogleCastClient.isPrivateLanIpv4("192.168.31.120"))
        assertTrue(GoogleCastClient.isPrivateLanIpv4("10.0.0.5"))
        assertTrue(GoogleCastClient.isPrivateLanIpv4("172.16.0.1"))
        assertTrue(GoogleCastClient.isPrivateLanIpv4("172.31.255.4"))
        assertTrue(GoogleCastClient.isPrivateLanIpv4("169.254.1.2"))

        assertFalse(GoogleCastClient.isPrivateLanIpv4("8.8.8.8"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4("127.0.0.1"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4("172.15.255.255"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4("172.32.0.1"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4("evil.example.com"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4("192.168.01.5"))
        assertFalse(GoogleCastClient.isPrivateLanIpv4(""))
    }

    @Test
    fun txtAttributeParserAndMimeInferenceWorkCleanly() {
        val parsed = GoogleCastClient.parseTxtAttributes(
            attrs = mapOf(
                "id" to "abc123".toByteArray(),
                "fn" to "Bedroom Google TV".toByteArray(),
                "md" to "Google TV Streamer".toByteArray(),
                "ca" to "5".toByteArray()
            ),
            serviceName = "fallback"
        )
        assertEquals("abc123", parsed.id)
        assertEquals("Bedroom Google TV", parsed.friendlyName)
        assertEquals("Google TV Streamer", parsed.modelName)
        assertTrue(parsed.supportsVideo)

        val audioOnly = GoogleCastClient.parseTxtAttributes(
            attrs = mapOf("fn" to "Kitchen Speaker".toByteArray(), "ca" to "4".toByteArray()),
            serviceName = "Kitchen"
        )
        assertFalse(audioOnly.supportsVideo)

        assertEquals("application/x-mpegURL", GoogleCastClient.inferCastMimeType("https://cdn.example/live/master.m3u8?tok=1"))
        assertEquals("video/mp4", GoogleCastClient.inferCastMimeType("http://192.168.1.9:8080/mpvx-cast/tok.mp4"))
        assertEquals("video/x-matroska", GoogleCastClient.inferCastMimeType("http://192.168.1.9/movie.mkv"))
        assertEquals("audio/mpeg", GoogleCastClient.inferCastMimeType("http://192.168.1.9/song.mp3"))
    }

    @Test
    fun launchAndLoadJsonContainDefaultMediaReceiver() {
        val launch = JSONObject(GoogleCastClient.buildLaunchPayload(7))
        assertEquals("LAUNCH", launch.getString("type"))
        assertEquals("CC1AD845", launch.getString("appId"))
        assertEquals(7, launch.getInt("requestId"))

        val load = JSONObject(
            GoogleCastClient.buildLoadMediaPayload(
                requestId = 8,
                contentId = "http://192.168.31.9:49152/mpvx-cast/tok",
                contentType = "video/mp4",
                title = "Big Buck Bunny"
            )
        )
        assertEquals("LOAD", load.getString("type"))
        assertTrue(load.getBoolean("autoplay"))
        val media = load.getJSONObject("media")
        assertEquals("video/mp4", media.getString("contentType"))
        assertEquals("Big Buck Bunny", media.getJSONObject("metadata").getString("title"))
    }

    @Test
    fun mergePrioritizesGoogleCastAndDeduplicatesMatchingDlnaEntry() {
        val castTv = DlnaRendererDevice(
            usn = "googlecast:tv1",
            friendlyName = "Living Room TV",
            locationUrl = "cast://192.168.31.50:8009",
            avTransportControlUrl = "",
            modelName = "Google TV",
            protocol = CastDeviceProtocol.GOOGLE_CAST,
            host = "192.168.31.50",
            port = 8009
        )
        val dlnaDup = DlnaRendererDevice(
            usn = "uuid:tv1",
            friendlyName = "Living Room TV",
            locationUrl = "http://192.168.31.50:8008/desc.xml",
            avTransportControlUrl = "http://192.168.31.50:8008/ctrl",
            protocol = CastDeviceProtocol.DLNA,
            host = "192.168.31.50",
            port = 8008
        )
        val otherDlna = DlnaRendererDevice(
            usn = "uuid:lg",
            friendlyName = "Bedroom LG",
            locationUrl = "http://192.168.31.60:1900/desc.xml",
            avTransportControlUrl = "http://192.168.31.60:1900/ctrl",
            protocol = CastDeviceProtocol.DLNA,
            host = "192.168.31.60",
            port = 1900
        )
        val merged = DlnaCastBridge.mergeAndDeduplicateDevices(listOf(castTv), listOf(dlnaDup, otherDlna))
        assertEquals(2, merged.size)
        assertEquals(CastDeviceProtocol.GOOGLE_CAST, merged[0].protocol)
        assertEquals("Living Room TV", merged[0].friendlyName)
        assertEquals("Bedroom LG", merged[1].friendlyName)
    }

    @Test
    fun manifestDeclaresWifiMulticastPermissionsForTvDiscovery() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.isFile }
        val text = manifestFile.readText()
        assertTrue(text.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(text.contains("android.permission.ACCESS_WIFI_STATE"))
        assertTrue(text.contains("android.permission.CHANGE_WIFI_MULTICAST_STATE"))
    }

    @Test
    fun googleCastClientUsesSharedDaemonExecutorForNsdCallbacks() {
        val srcFile = listOf(
            File("src/main/java/com/cmstudio/player/net/GoogleCastClient.kt"),
            File("app/src/main/java/com/cmstudio/player/net/GoogleCastClient.kt")
        ).first { it.isFile }
        val text = srcFile.readText()
        assertTrue(text.contains("nsdCallbackExecutor"))
        assertFalse(text.contains("callbackExecutor?.shutdownNow()"))
    }
}
