package com.cmstudio.player.syncplay

import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class SyncplayCredentials(
    val host: String = "syncplay.pl",
    val port: Int = 8999,
    val username: String = "",
    val room: String = "",
    val password: String = ""
) {
    val isValid: Boolean
        get() = host.isNotBlank() && port in 1..65535 && username.isNotBlank() && room.isNotBlank()
}

data class SyncplayFile(
    val durationSec: Double? = null,
    val name: String? = null,
    val sizeBytes: Long? = null
)

data class SyncplayPlaybackState(
    val positionSec: Double,
    val paused: Boolean
)

data class SyncplayState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val room: String? = null,
    val username: String? = null,
    val users: List<String> = emptyList(),
    val error: String? = null,
    val connectionFailed: Boolean = false,
    val lastRttMs: Int? = null
)

data class SyncplayPingPayload(
    val clientLatencyCalculation: Double? = null,
    val clientRtt: Double? = null,
    val serverRtt: Double? = null,
    val latencyCalculation: Double? = null,
    val senderLatency: Double? = null
)

data class SyncplayPlaystatePayload(
    val paused: Boolean? = null,
    val position: Double? = null,
    val doSeek: Boolean? = null,
    val setBy: String? = null
)

data class SyncplayChatMessage(
    val sender: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SyncplayParsedMessage(
    val helloUsername: String? = null,
    val helloRoom: String? = null,
    val errorMessage: String? = null,
    val joinedUsers: List<String> = emptyList(),
    val leftUsers: List<String> = emptyList(),
    val listUsersByRoom: Map<String, List<String>>? = null,
    val ping: SyncplayPingPayload? = null,
    val playstate: SyncplayPlaystatePayload? = null,
    val ignoringOnTheFly: Map<String, Int>? = null,
    val chatMessage: SyncplayChatMessage? = null
)

object SyncplayProtocol {
    const val LEGACY_VERSION = "1.2.255"
    const val PROTOCOL_VERSION = "1.2.7"

    fun buildHelloJson(
        username: String,
        room: String,
        password: String?
    ): String {
        val hello = JSONObject().apply {
            put("username", username)
            put("room", JSONObject().put("name", room))
            put("version", LEGACY_VERSION)
            put("realversion", PROTOCOL_VERSION)
            put("features", JSONObject())
            md5OrNull(password)?.let { put("password", it) }
        }
        return JSONObject().put("Hello", hello).toString()
    }

    fun buildSetFileJson(file: SyncplayFile): String {
        val fileObj = JSONObject().apply {
            file.durationSec?.let { put("duration", it) }
            file.name?.let { put("name", it) }
            file.sizeBytes?.let { put("size", it) }
        }
        return JSONObject().put("Set", JSONObject().put("file", fileObj)).toString()
    }

    fun buildListJson(): String = """{"List": null}"""

    fun buildChatJson(message: String): String =
        JSONObject().put("Chat", message).toString()

    fun buildInviteUri(host: String, port: Int, room: String): String {
        val h = URLEncoder.encode(host.trim().ifBlank { "syncplay.pl" }, "UTF-8")
        val p = port.coerceIn(1, 65535)
        val r = URLEncoder.encode(room.trim(), "UTF-8")
        return "mpvx://syncplay?host=$h&port=$p&room=$r"
    }

    fun parseInviteUri(rawUri: String?): SyncplayCredentials? {
        val raw = rawUri?.trim().orEmpty()
        if (!raw.startsWith("mpvx://syncplay", ignoreCase = true)) return null
        val query = raw.substringAfter('?', "")
        if (query.isBlank()) return null
        val params = linkedMapOf<String, String>()
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq).trim().lowercase()
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                params[k] = v.trim()
            }
        }
        val room = params["room"].orEmpty()
        if (room.isEmpty()) return null
        val host = params["host"].orEmpty().ifBlank { "syncplay.pl" }
        val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 8999
        return SyncplayCredentials(host = host, port = port, username = "", room = room, password = "")
    }

    fun buildStateJson(
        clientLatencyCalc: Double,
        clientRtt: Double,
        latencyCalculation: Double?,
        paused: Boolean?,
        positionSec: Double?,
        doSeek: Boolean?,
        ignoringClient: Int,
        ignoringServer: Int
    ): String {
        val pingObj = JSONObject().apply {
            put("clientLatencyCalculation", clientLatencyCalc)
            put("clientRtt", clientRtt)
            latencyCalculation?.let { put("latencyCalculation", it) }
        }
        val stateObj = JSONObject().apply {
            put("ping", pingObj)
            if (paused != null || positionSec != null || doSeek != null) {
                val playObj = JSONObject().apply {
                    paused?.let { put("paused", it) }
                    positionSec?.let { put("position", it.coerceAtLeast(0.0)) }
                    doSeek?.let { put("doSeek", it) }
                }
                put("playstate", playObj)
            }
            if (ignoringClient > 0 || ignoringServer > 0) {
                val ignObj = JSONObject().apply {
                    if (ignoringClient > 0) put("client", ignoringClient)
                    if (ignoringServer > 0) put("server", ignoringServer)
                }
                put("ignoringOnTheFly", ignObj)
            }
        }
        return JSONObject().put("State", stateObj).toString()
    }

    fun parseMessage(rawLine: String): SyncplayParsedMessage? {
        val obj = runCatching { JSONObject(rawLine) }.getOrNull() ?: return null

        var helloUser: String? = null
        var helloRoom: String? = null
        obj.optJSONObject("Hello")?.let { h ->
            helloUser = h.optString("username", "").ifEmpty { null }
            helloRoom = h.optJSONObject("room")?.optString("name", "")?.ifEmpty { null }
        }

        val errMsg = obj.optJSONObject("Error")?.optString("message", "")?.ifEmpty { null }

        val joined = mutableListOf<String>()
        val left = mutableListOf<String>()
        obj.optJSONObject("Set")?.optJSONObject("user")?.let { usersObj ->
            val keys = usersObj.keys()
            while (keys.hasNext()) {
                val user = keys.next()
                val evObj = usersObj.optJSONObject(user) ?: continue
                val eventObj = evObj.optJSONObject("event")
                if (eventObj?.optBoolean("joined", false) == true) joined += user
                if (eventObj?.optBoolean("left", false) == true) left += user
                if (evObj.has("file") && user !in joined && user !in left) joined += user
            }
        }

        var roomUsersMap: Map<String, List<String>>? = null
        obj.optJSONObject("List")?.let { roomsObj ->
            val map = linkedMapOf<String, List<String>>()
            val rKeys = roomsObj.keys()
            while (rKeys.hasNext()) {
                val rName = rKeys.next()
                val uObj = roomsObj.optJSONObject(rName) ?: continue
                val userList = mutableListOf<String>()
                val uKeys = uObj.keys()
                while (uKeys.hasNext()) userList += uKeys.next()
                map[rName] = userList
            }
            roomUsersMap = map
        }

        var pingPayload: SyncplayPingPayload? = null
        var playstatePayload: SyncplayPlaystatePayload? = null
        var ignoringMap: Map<String, Int>? = null
        obj.optJSONObject("State")?.let { sObj ->
            sObj.optJSONObject("ping")?.let { p ->
                fun safeFiniteDouble(key: String): Double? {
                    if (!p.has(key) || p.isNull(key)) return null
                    return p.optDouble(key, Double.NaN).takeIf { it.isFinite() }
                }
                pingPayload = SyncplayPingPayload(
                    clientLatencyCalculation = safeFiniteDouble("clientLatencyCalculation"),
                    clientRtt = safeFiniteDouble("clientRtt"),
                    serverRtt = safeFiniteDouble("serverRtt"),
                    latencyCalculation = safeFiniteDouble("latencyCalculation"),
                    senderLatency = safeFiniteDouble("senderLatency")
                )
            }
            sObj.optJSONObject("playstate")?.let { ps ->
                val safePos = if (ps.has("position") && !ps.isNull("position")) {
                    ps.optDouble("position", Double.NaN).takeIf { it.isFinite() && it >= 0.0 }
                } else null
                playstatePayload = SyncplayPlaystatePayload(
                    paused = if (ps.has("paused") && !ps.isNull("paused")) ps.optBoolean("paused") else null,
                    position = safePos,
                    doSeek = if (ps.has("doSeek") && !ps.isNull("doSeek")) ps.optBoolean("doSeek") else null,
                    setBy = ps.optString("setBy", "").ifEmpty { null }
                )
            }
            sObj.optJSONObject("ignoringOnTheFly")?.let { ig ->
                val map = mutableMapOf<String, Int>()
                if (ig.has("server")) map["server"] = ig.optInt("server")
                if (ig.has("client")) map["client"] = ig.optInt("client")
                ignoringMap = map
            }
        }

        var chatMsg: SyncplayChatMessage? = null
        obj.optJSONObject("Chat")?.let { cObj ->
            val sender = cObj.optString("username", "").trim()
            val text = cObj.optString("message", "").trim()
            if (sender.isNotEmpty() && text.isNotEmpty()) {
                chatMsg = SyncplayChatMessage(sender = sender, message = text)
            }
        }

        return SyncplayParsedMessage(
            helloUsername = helloUser,
            helloRoom = helloRoom,
            errorMessage = errMsg,
            joinedUsers = joined,
            leftUsers = left,
            listUsersByRoom = roomUsersMap,
            ping = pingPayload,
            playstate = playstatePayload,
            ignoringOnTheFly = ignoringMap,
            chatMessage = chatMsg
        )
    }

    /**
     * Smooth drift correction policy for watch-party playback:
     * - |drift| < 0.6s: keep normal 1.0x speed
     * - 0.6s <= |drift| < 2.5s: gently nudge speed (1.05x if behind, 0.95x if ahead)
     * - |drift| >= 2.5s: return null so caller performs a hard seek to re-align immediately
     */
    fun resolveDriftPlaybackRate(localPosSec: Double, remotePosSec: Double, isPaused: Boolean): Float? {
        if (isPaused || !localPosSec.isFinite() || !remotePosSec.isFinite()) return 1.0f
        val drift = remotePosSec - localPosSec
        val absDrift = kotlin.math.abs(drift)
        return when {
            absDrift >= 2.5 -> null
            absDrift >= 0.6 -> if (drift > 0.0) 1.05f else 0.95f
            else -> 1.0f
        }
    }

    fun md5OrNull(raw: String?): String? {
        val value = raw?.takeIf { it.isNotBlank() } ?: return null
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
