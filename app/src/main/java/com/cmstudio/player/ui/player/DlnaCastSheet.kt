package com.cmstudio.player.ui.player

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cmstudio.player.net.CastDeviceProtocol
import com.cmstudio.player.net.MpvxCastManager
import com.cmstudio.player.torrent.TorrentLanRelayServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Zero-cost Wi-Fi Smart TV / DLNA casting picker & remote transport sheet.
 * Discovers Roku, Samsung, LG, Sony, Android TV, and Kodi UPnP AVTransport renderers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DlnaCastSheet(
    title: String,
    streamUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val castState by MpvxCastManager.castState.collectAsState()
    val devices by MpvxCastManager.discoveredDevices.collectAsState()
    val isScanning by MpvxCastManager.isScanning.collectAsState()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val openSystemCast: () -> Unit = {
        try {
            context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            } catch (_: Throwable) {
                Toast.makeText(context, "Cast settings unavailable", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val isLoopbackTorrent = remember(streamUrl) {
        TorrentLanRelayServer.isLocalLoopbackTorrentUrl(streamUrl)
    }
    var lanIpv4 by remember(streamUrl) { mutableStateOf<String?>(null) }
    var lanChecked by remember(streamUrl) { mutableStateOf(false) }
    var relayActive by remember(streamUrl) { mutableStateOf(TorrentLanRelayServer.activeRelayUrl() != null) }
    val isHttpCastable = streamUrl.startsWith("http://", ignoreCase = true) ||
        streamUrl.startsWith("https://", ignoreCase = true)

    LaunchedEffect(streamUrl, isLoopbackTorrent, isScanning) {
        if (isLoopbackTorrent) {
            lanIpv4 = withContext(Dispatchers.IO) {
                runCatching { TorrentLanRelayServer.findLanIpv4Address() }.getOrNull()
            }
            lanChecked = true
        } else {
            lanIpv4 = null
            lanChecked = false
        }
        relayActive = TorrentLanRelayServer.activeRelayUrl() != null
    }

    LaunchedEffect(appContext) {
        MpvxCastManager.scanForSmartTvs(context = appContext)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (castState.isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (castState.isCasting) "Casting to ${castState.deviceName}" else "Cast to Google TV / Smart TV",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = title.ifBlank { "Current Media" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { scope.launch { MpvxCastManager.scanForSmartTvs(context = appContext) } },
                    enabled = !isScanning
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan Smart TVs")
                }
            }

            if (castState.isCasting) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { scope.launch { MpvxCastManager.toggleRemotePlayPause() } }) {
                            Icon(
                                imageVector = if (castState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (castState.isPaused) "Resume" else "Pause")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    MpvxCastManager.stopRemoteCast()
                                    relayActive = TorrentLanRelayServer.activeRelayUrl() != null
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop Casting")
                        }
                    }
                }
            }

            if (isLoopbackTorrent && lanChecked && lanIpv4 == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Wi-Fi disconnected. Connect your phone and Smart TV to the same Wi-Fi to relay this P2P stream.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (relayActive) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { TorrentLanRelayServer.stopRelay() }
                                        relayActive = TorrentLanRelayServer.activeRelayUrl() != null
                                    }
                                }
                            ) {
                                Text("Stop Relay", maxLines = 1)
                            }
                        }
                    }
                }
            } else if (isLoopbackTorrent) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Direct P2P TV Relay ready (same Wi-Fi)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (relayActive) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { TorrentLanRelayServer.stopRelay() }
                                        relayActive = TorrentLanRelayServer.activeRelayUrl() != null
                                    }
                                }
                            ) {
                                Text("Stop Relay", maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (!isHttpCastable) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tip: Google TV & DLNA cast direct Wi-Fi / HTTP(S) streams and torrents. Use System Cast to mirror local files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            HorizontalDivider()

            when {
                isScanning && devices.isEmpty() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Scanning Wi-Fi for Smart TVs...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                devices.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No Google TV or DLNA Smart TV found on this Wi-Fi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Make sure your phone and TV (Google TV, Chromecast, Android TV, Samsung, LG, Sony, Roku, Kodi) are on the same Wi-Fi.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = openSystemCast) {
                            Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open System Cast")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(devices, key = { it.usn }) { device ->
                            val isSelected = castState.isCasting && castState.activeDevice?.usn == device.usn
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (!isHttpCastable) {
                                            statusMessage = "Direct HTTP(S) URL required for this TV renderer."
                                            return@clickable
                                        }
                                        statusMessage = null
                                        scope.launch {
                                            if (isLoopbackTorrent) {
                                                val currentLanIp = withContext(Dispatchers.IO) {
                                                    runCatching { TorrentLanRelayServer.findLanIpv4Address() }.getOrNull()
                                                }
                                                lanIpv4 = currentLanIp
                                                lanChecked = true
                                                if (currentLanIp == null) {
                                                    statusMessage = "Connect phone and Smart TV to the same Wi-Fi network first."
                                                    return@launch
                                                }
                                            }
                                            val res = MpvxCastManager.castToDlnaDevice(device, title, streamUrl)
                                            relayActive = TorrentLanRelayServer.activeRelayUrl() != null
                                            if (res.isFailure) {
                                                statusMessage = res.exceptionOrNull()?.localizedMessage ?: "Cast failed"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.friendlyName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    val subtitle = listOfNotNull(
                                        if (device.protocol == CastDeviceProtocol.GOOGLE_CAST) "Google Cast" else "DLNA",
                                        device.modelName.takeIf { it.isNotBlank() && !it.equals("Google Cast", ignoreCase = true) }
                                    ).joinToString(" • ")
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
