package com.cmstudio.player.net

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastSessionState(
    val isCasting: Boolean = false,
    val deviceName: String = "",
    val activeTitle: String = "",
    val activeUri: String = "",
    val isPaused: Boolean = false,
    val activeDevice: DlnaRendererDevice? = null,
    val lastError: String? = null
)

/**
 * Unified Cast & DLNA/UPnP state manager.
 * Supports zero-key SSDP Smart TV discovery and AVTransport control across all build flavors,
 * while keeping backward-compatible hooks for Google Cast / External Display integration.
 */
object MpvxCastManager {

    private val _castState = MutableStateFlow(CastSessionState())
    val castState: StateFlow<CastSessionState> = _castState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DlnaRendererDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DlnaRendererDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    @JvmStatic
    fun isCastAvailable(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            pm.hasSystemFeature("android.hardware.type.television") ||
                pm.hasSystemFeature("android.software.leanback") ||
                pm.hasSystemFeature("android.hardware.wifi") ||
                context.getSystemService("cast") != null
        }.getOrDefault(false)
    }

    @JvmStatic
    fun prepareCastUrl(context: Context, rawUri: Uri?): String? {
        if (rawUri == null) return null
        val scheme = rawUri.scheme.orEmpty()
        return if (scheme.startsWith("http") || scheme.startsWith("rtsp")) {
            rawUri.toString()
        } else {
            // Content/File URIs rely on MPVX HTTP Proxy or Local Media Server
            com.cmstudio.player.Utils.resolvePlayableUriForMpv(context, rawUri)
        }
    }

    suspend fun scanForSmartTvs(
        context: Context? = null,
        timeoutMs: Int = 3000
    ): List<DlnaRendererDevice> {
        _isScanning.value = true
        return try {
            val found = DlnaCastBridge.discoverRenderers(timeoutMs = timeoutMs, context = context)
            _discoveredDevices.value = found
            found
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun castToDlnaDevice(
        device: DlnaRendererDevice,
        title: String,
        streamUrl: String
    ): Result<Unit> {
        val result = DlnaCastBridge.sendSetUriAndPlay(device, streamUrl, title)
        if (result.isSuccess) {
            _castState.value = CastSessionState(
                isCasting = true,
                deviceName = device.friendlyName,
                activeTitle = title,
                activeUri = streamUrl,
                isPaused = false,
                activeDevice = device,
                lastError = null
            )
        } else {
            _castState.value = _castState.value.copy(
                lastError = result.exceptionOrNull()?.localizedMessage ?: "Failed to cast to TV"
            )
        }
        return result
    }

    suspend fun toggleRemotePlayPause(): Result<Unit> {
        val current = _castState.value
        val device = current.activeDevice ?: return Result.failure(IllegalStateException("No active TV session"))
        val res = if (current.isPaused) DlnaCastBridge.sendPlay(device) else DlnaCastBridge.sendPause(device)
        if (res.isSuccess) {
            _castState.value = current.copy(isPaused = !current.isPaused, lastError = null)
        }
        return res
    }

    suspend fun stopRemoteCast() {
        val device = _castState.value.activeDevice
        try {
            if (device != null) {
                runCatching { DlnaCastBridge.sendStop(device) }
            } else {
                runCatching { GoogleCastClient.stopActiveSession() }
            }
        } finally {
            runCatching { com.cmstudio.player.torrent.TorrentLanRelayServer.stopRelay() }
            _castState.value = CastSessionState()
        }
    }

    @JvmStatic
    fun startCast(deviceName: String, title: String, uri: String) {
        _castState.value = CastSessionState(
            isCasting = true,
            deviceName = deviceName,
            activeTitle = title,
            activeUri = uri,
            isPaused = false
        )
    }

    @JvmStatic
    fun updatePauseState(isPaused: Boolean) {
        _castState.value = _castState.value.copy(isPaused = isPaused)
    }

    @JvmStatic
    fun stopCast() {
        _castState.value = CastSessionState()
    }
}
