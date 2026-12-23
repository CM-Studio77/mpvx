package com.cmstudio.player.syncplay

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

internal class SyncplayTcpClient {
    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var reader: BufferedReader? = null
    @Volatile
    private var writer: BufferedWriter? = null
    private val writeMutex = Mutex()
    private val closeLock = Any()

    internal data class DetachedResources(
        val socket: Socket?,
        val reader: BufferedReader?,
        val writer: BufferedWriter?
    )

    private val _messages = MutableSharedFlow<SyncplayParsedMessage>(extraBufferCapacity = 64)
    val messages: SharedFlow<SyncplayParsedMessage> = _messages.asSharedFlow()

    suspend fun connect(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        val s = Socket()
        try {
            s.connect(InetSocketAddress(host, port), 10_000)
            s.tcpNoDelay = true
            socket = s
            reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
            true
        } catch (_: Exception) {
            runCatching { s.close() }
            disconnectBlocking()
            false
        }
    }

    suspend fun listen() = withContext(Dispatchers.IO) {
        try {
            val r = reader ?: return@withContext
            val sb = StringBuilder()
            val maxLineChars = 64 * 1024
            while (true) {
                sb.setLength(0)
                var eof = false
                var overflow = false
                while (true) {
                    val ch = r.read()
                    if (ch == -1) {
                        eof = true
                        break
                    }
                    if (ch == '\n'.code) break
                    if (ch == '\r'.code) continue
                    if (sb.length < maxLineChars) {
                        sb.append(ch.toChar())
                    } else {
                        overflow = true
                    }
                }
                if (!overflow && sb.isNotEmpty()) {
                    SyncplayProtocol.parseMessage(sb.toString())?.let { _messages.tryEmit(it) }
                }
                if (eof) break
            }
        } catch (_: Exception) {
        }
    }

    suspend fun sendRaw(jsonLine: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                writer?.let { w ->
                    w.write(jsonLine)
                    w.write("\r\n")
                    w.flush()
                }
            }
        }
    }

    fun isConnected(): Boolean {
        val s = socket ?: return false
        return s.isConnected && !s.isClosed
    }

    internal fun detachResources(): DetachedResources = synchronized(closeLock) {
        DetachedResources(socket, reader, writer).also {
            socket = null
            reader = null
            writer = null
        }
    }

    internal fun closeDetached(res: DetachedResources) {
        // Close socket first so any blocked reader.readLine() unblocks immediately without lock contention.
        runCatching { res.socket?.close() }
        runCatching { res.reader?.close() }
        runCatching { res.writer?.close() }
    }

    fun disconnectBlocking() {
        closeDetached(detachResources())
    }

    fun disconnectAsync(ioScope: CoroutineScope) {
        val detached = detachResources()
        if (detached.socket == null && detached.reader == null && detached.writer == null) return
        ioScope.launch(Dispatchers.IO) {
            closeDetached(detached)
        }
    }
}

/**
 * Singleton Watch-Together Syncplay coordinator compatible with official Syncplay rooms.
 */
object SyncplayManager {
    private const val PREFS_NAME = "mpvx_syncplay_prefs"
    private const val KEY_HOST = "host"
    private const val KEY_PORT = "port"
    private const val KEY_USERNAME = "username"
    private const val KEY_ROOM = "room"
    private const val KEY_PASSWORD = "password"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = SyncplayTcpClient()
    @Volatile
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(SyncplayState())
    val state: StateFlow<SyncplayState> = _state.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<SyncplayChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<SyncplayChatMessage>> = _chatMessages.asStateFlow()

    private val _latestToastChat = MutableStateFlow<SyncplayChatMessage?>(null)
    val latestToastChat: StateFlow<SyncplayChatMessage?> = _latestToastChat.asStateFlow()

    @Volatile
    var playbackStateProvider: (() -> SyncplayPlaybackState)? = null
    @Volatile
    var fileInfoProvider: (() -> SyncplayFile?)? = null
    @Volatile
    var onRemotePause: ((Boolean) -> Unit)? = null
    @Volatile
    var onRemoteSeek: ((Double) -> Unit)? = null

    @Volatile
    private var pingJob: Job? = null
    @Volatile
    private var listenJob: Job? = null
    @Volatile
    private var collectorJob: Job? = null
    internal val sessionGen = AtomicLong(0L)
    @Volatile
    private var loggedIn = false
    @Volatile
    private var lastLocalPlayback = SyncplayPlaybackState(0.0, true)
    @Volatile
    private var lastLocalFile: SyncplayFile? = null
    @Volatile
    private var lastServerLatencyCalculation: Double? = null
    @Volatile
    private var lastClientRtt = 0.0
    @Volatile
    private var averagedClientRtt = 0.0
    @Volatile
    private var lastForwardDelay = 0.0
    private val clientIgnoringOnTheFly = AtomicInteger(0)
    private val serverIgnoringOnTheFly = AtomicInteger(0)
    @Volatile
    private var appContextRef: Context? = null

    fun init(context: Context) {
        appContextRef = context.applicationContext
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun loadSavedCredentials(context: Context? = null): SyncplayCredentials {
        context?.let { init(it) }
        val p = prefs ?: return SyncplayCredentials()
        val ctx = appContextRef
        val legacyPwd = p.getString(KEY_PASSWORD, "").orEmpty()
        val storedPwd = if (ctx != null) {
            val enc = com.cmstudio.player.security.EncryptedCredentialStore.getSecret(ctx, "syncplay_room_password")
            if (enc.isEmpty() && legacyPwd.isNotEmpty()) {
                com.cmstudio.player.security.EncryptedCredentialStore.putSecret(ctx, "syncplay_room_password", legacyPwd)
                p.edit().remove(KEY_PASSWORD).apply()
                legacyPwd
            } else {
                enc
            }
        } else {
            legacyPwd
        }
        return SyncplayCredentials(
            host = p.getString(KEY_HOST, "syncplay.pl") ?: "syncplay.pl",
            port = p.getInt(KEY_PORT, 8999),
            username = p.getString(KEY_USERNAME, "") ?: "",
            room = p.getString(KEY_ROOM, "") ?: "",
            password = storedPwd
        )
    }

    private fun saveCredentials(creds: SyncplayCredentials) {
        val ctx = appContextRef
        val editor = prefs?.edit()
            ?.putString(KEY_HOST, creds.host)
            ?.putInt(KEY_PORT, creds.port)
            ?.putString(KEY_USERNAME, creds.username)
            ?.putString(KEY_ROOM, creds.room)
        if (ctx != null) {
            com.cmstudio.player.security.EncryptedCredentialStore.putSecret(ctx, "syncplay_room_password", creds.password)
            editor?.remove(KEY_PASSWORD)?.apply()
        } else {
            editor?.putString(KEY_PASSWORD, creds.password)?.apply()
        }
    }

    fun connect(
        context: Context,
        host: String,
        port: Int,
        username: String,
        room: String,
        password: String?
    ) {
        init(context)
        if (_state.value.isConnecting) return
        val creds = SyncplayCredentials(
            host = host.trim(),
            port = port,
            username = username.trim(),
            room = room.trim(),
            password = password.orEmpty()
        )
        if (!creds.isValid) return
        saveCredentials(creds)
        _state.value = SyncplayState(isConnecting = true, room = creds.room, username = creds.username)

        scope.launch {
            stopSession(asyncClose = false)
            val gen = sessionGen.get()
            val connected = client.connect(creds.host, creds.port)
            if (sessionGen.get() != gen) {
                client.disconnectBlocking()
                return@launch
            }
            if (!connected) {
                _state.value = SyncplayState(connectionFailed = true, error = "Could not connect to ${creds.host}:${creds.port}")
                return@launch
            }
            _state.value = SyncplayState(isConnected = true, room = creds.room, username = creds.username)

            collectorJob = scope.launch {
                client.messages.collect {
                    if (sessionGen.get() == gen) handleMessage(it)
                }
            }
            listenJob = scope.launch {
                client.listen()
                if (sessionGen.get() == gen) {
                    loggedIn = false
                    pingJob?.cancel()
                    _state.value = _state.value.copy(
                        isConnected = false,
                        isConnecting = false,
                        connectionFailed = true,
                        error = _state.value.error ?: "Disconnected from Syncplay server"
                    )
                }
            }
            client.sendRaw(SyncplayProtocol.buildHelloJson(creds.username, creds.room, creds.password))
        }
    }

    fun updatePlayerState(positionSec: Double, paused: Boolean, doSeek: Boolean? = null) {
        lastLocalPlayback = SyncplayPlaybackState(positionSec.coerceAtLeast(0.0), paused)
        if (!client.isConnected() || !loggedIn) return
        scope.launch {
            sendState(lastLocalPlayback, forced = doSeek != null, doSeek = doSeek)
        }
    }

    fun updateFileInfo(file: SyncplayFile?) {
        lastLocalFile = file
        if (!client.isConnected() || !loggedIn || file == null) return
        scope.launch {
            client.sendRaw(SyncplayProtocol.buildSetFileJson(file))
            client.sendRaw(SyncplayProtocol.buildListJson())
        }
    }

    fun saveCredentialsFromInvite(context: Context, inviteCreds: SyncplayCredentials) {
        init(context)
        val existing = loadSavedCredentials(context)
        val merged = existing.copy(
            host = inviteCreds.host.ifBlank { existing.host },
            port = if (inviteCreds.port in 1..65535) inviteCreds.port else existing.port,
            room = inviteCreds.room.ifBlank { existing.room }
        )
        saveCredentials(merged)
    }

    fun sendChatMessage(rawMessage: String) {
        val clean = rawMessage.trim().take(240)
        if (clean.isEmpty() || !client.isConnected() || !loggedIn) return
        scope.launch {
            client.sendRaw(SyncplayProtocol.buildChatJson(clean))
        }
    }

    fun dismissToastChat() {
        _latestToastChat.value = null
    }

    fun clearPlayerBindings() {
        onRemotePause = null
        onRemoteSeek = null
        playbackStateProvider = null
        fileInfoProvider = null
    }

    fun disconnect(error: String? = null) {
        stopSession(asyncClose = true)
        _chatMessages.value = emptyList()
        _latestToastChat.value = null
        _state.value = SyncplayState(error = error)
    }

    private fun stopSession(asyncClose: Boolean = true) {
        sessionGen.incrementAndGet()
        loggedIn = false
        pingJob?.cancel()
        listenJob?.cancel()
        collectorJob?.cancel()
        pingJob = null
        listenJob = null
        collectorJob = null
        clientIgnoringOnTheFly.set(0)
        serverIgnoringOnTheFly.set(0)
        lastServerLatencyCalculation = null
        lastClientRtt = 0.0
        averagedClientRtt = 0.0
        lastForwardDelay = 0.0
        if (asyncClose) {
            client.disconnectAsync(scope)
        } else {
            client.disconnectBlocking()
        }
    }

    private fun handleMessage(msg: SyncplayParsedMessage) {
        msg.errorMessage?.let { err ->
            disconnect(err)
            return
        }

        msg.helloUsername?.let { acceptedUser ->
            loggedIn = true
            val acceptedRoom = msg.helloRoom ?: _state.value.room
            _state.value = _state.value.copy(
                isConnected = true,
                isConnecting = false,
                username = acceptedUser,
                room = acceptedRoom,
                users = (_state.value.users + acceptedUser).distinct()
            )
            startPingLoop()
            scope.launch {
                val file = fileInfoProvider?.invoke() ?: lastLocalFile
                if (file != null) client.sendRaw(SyncplayProtocol.buildSetFileJson(file))
                client.sendRaw(SyncplayProtocol.buildListJson())
                sendState(currentPlaybackState(), forced = false, doSeek = null)
            }
        }

        if (msg.joinedUsers.isNotEmpty() || msg.leftUsers.isNotEmpty()) {
            val updated = (_state.value.users + msg.joinedUsers - msg.leftUsers.toSet()).distinct()
            _state.value = _state.value.copy(users = updated)
        }

        msg.listUsersByRoom?.let { rooms ->
            val targetRoom = _state.value.room
            val users = targetRoom?.let { rooms[it] } ?: rooms.values.firstOrNull()
            if (users != null) {
                _state.value = _state.value.copy(users = users)
            }
        }

        msg.ignoringOnTheFly?.let { ignoring ->
            ignoring["server"]?.let { s ->
                serverIgnoringOnTheFly.set(s)
                clientIgnoringOnTheFly.set(0)
            } ?: ignoring["client"]?.let { c ->
                clientIgnoringOnTheFly.compareAndSet(c, 0)
            }
        }

        msg.ping?.let { ping ->
            lastServerLatencyCalculation = ping.latencyCalculation ?: lastServerLatencyCalculation
            ping.clientLatencyCalculation?.let { clientTs ->
                val rtt = (nowSeconds() - clientTs).coerceAtLeast(0.0)
                lastClientRtt = rtt
                averagedClientRtt = if (averagedClientRtt <= 0.0) rtt else (averagedClientRtt * 0.85 + rtt * 0.15)
                _state.value = _state.value.copy(lastRttMs = (averagedClientRtt * 1000.0).toInt())
            }
            val senderRtt = ping.serverRtt ?: ping.senderLatency
            if (senderRtt != null) {
                lastForwardDelay = if (senderRtt > 0.0 && senderRtt < lastClientRtt) {
                    averagedClientRtt / 2.0 + (lastClientRtt - senderRtt)
                } else {
                    averagedClientRtt / 2.0
                }.coerceIn(0.0, 2.0)
            }
        }

        msg.chatMessage?.let { incoming ->
            _chatMessages.value = (_chatMessages.value + incoming).takeLast(60)
            _latestToastChat.value = incoming
        }

        if (clientIgnoringOnTheFly.get() == 0) {
            handleRemotePlaystate(msg.playstate)
        }
    }

    private fun handleRemotePlaystate(playstate: SyncplayPlaystatePayload?) {
        if (playstate == null) return
        if (playstate.setBy != null && playstate.setBy == _state.value.username) return
        if (playstate.setBy == "Nobody" && _state.value.users.size <= 1) return

        playstate.paused?.let { paused ->
            if (paused != lastLocalPlayback.paused) {
                lastLocalPlayback = lastLocalPlayback.copy(paused = paused)
                onRemotePause?.invoke(paused)
            }
        }

        val remotePos = playstate.position ?: return
        val adjustedPos = (if (playstate.paused == false) remotePos + lastForwardDelay else remotePos).coerceAtLeast(0.0)
        if (playstate.doSeek == true || abs(lastLocalPlayback.positionSec - adjustedPos) > 2.0) {
            lastLocalPlayback = lastLocalPlayback.copy(positionSec = adjustedPos)
            onRemoteSeek?.invoke(adjustedPos)
        }
    }

    private fun currentPlaybackState(): SyncplayPlaybackState =
        playbackStateProvider?.invoke()?.also { lastLocalPlayback = it } ?: lastLocalPlayback

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (client.isConnected() && loggedIn) {
                sendState(currentPlaybackState(), forced = false, doSeek = null)
                delay(1000L)
            }
        }
    }

    private suspend fun sendState(playbackState: SyncplayPlaybackState, forced: Boolean, doSeek: Boolean?) {
        if (!client.isConnected() || !loggedIn) return
        val clientIgn = if (forced) clientIgnoringOnTheFly.incrementAndGet() else clientIgnoringOnTheFly.get()
        val serverIgn = serverIgnoringOnTheFly.getAndSet(0)
        val canSendPlaystate = clientIgn == 0 || serverIgn != 0
        val payload = SyncplayProtocol.buildStateJson(
            clientLatencyCalc = nowSeconds(),
            clientRtt = lastClientRtt,
            latencyCalculation = lastServerLatencyCalculation,
            paused = if (canSendPlaystate) playbackState.paused else null,
            positionSec = if (canSendPlaystate) playbackState.positionSec else null,
            doSeek = if (canSendPlaystate) doSeek else null,
            ignoringClient = clientIgn,
            ignoringServer = serverIgn
        )
        client.sendRaw(payload)
    }

    private fun nowSeconds(): Double = System.currentTimeMillis() / 1000.0
}
