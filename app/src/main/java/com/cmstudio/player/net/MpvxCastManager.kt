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
    val isPaused: Boolean = false
)

/**
 * Helper & State Manager for Media3 Chromecast / External Display casting.
 * Manages remote playback state, stream URL conversion, and Cast UI feedback.
 */
object MpvxCastManager {

    private val _castState = MutableStateFlow(CastSessionState())
    val castState: StateFlow<CastSessionState> = _castState.asStateFlow()

    @JvmStatic
    fun isCastAvailable(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            pm.hasSystemFeature("android.hardware.type.television") ||
                    pm.hasSystemFeature("android.software.leanback") ||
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
