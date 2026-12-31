package com.cmstudio.player.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.torrent.BuiltInTorrentStatus
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.torrent.TorrentCacheManager
import com.cmstudio.player.torrent.TorrentGroupStorage
import com.cmstudio.player.torrent.TorrentPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val TorrentSheetBackground = Color(0xFF0D121B)
private val TorrentCardBackground = Color(0xFF141B29)
private val TorrentCardBorder = Color(0x1EFFFFFF)
private val TorrentMutedText = Color(0xFF94A3B8)
private val TorrentSecondaryText = Color(0xFFCBD5E1)
private val TorrentEmerald = Color(0xFF10B981)
private val TorrentAmber = Color(0xFFF59E0B)

private val CacheLimitOptionsGb = listOf(2, 5, 10)
private val RetentionOptions = listOf(
    "24h" to 24,
    "7d" to 168
)
private val UploadCapOptions = listOf(
    "Unlimited" to 0L,
    "1 MB/s" to 1_048_576L,
    "512 KB/s" to 524_288L,
    "128 KB/s" to 131_072L,
    "0 KB/s" to 1L
)

/**
 * Compact dark cinema quick-settings sheet opened by tapping the in-player P2P HUD pill.
 * Surfaces live piece availability, cache retention/cleanup, upload cap, peer limit,
 * mobile data warning, and automatic next-episode prefetch controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentQuickSettingsSheet(
    streamingTelemetry: BuiltInTorrentStatus.Streaming?,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = MaterialTheme.colorScheme.primary

    LaunchedEffect(appContext) {
        TorrentPrefs.init(appContext)
    }

    val keepCacheEnabled by TorrentPrefs.keepCacheEnabled.collectAsState()
    val cacheLimitGb by TorrentPrefs.cacheLimitGb.collectAsState()
    val cacheRetentionHours by TorrentPrefs.cacheRetentionHours.collectAsState()
    val uploadCapBytesPerSec by TorrentPrefs.uploadCapBytesPerSec.collectAsState()
    val batteryFriendlyPeers by TorrentPrefs.batteryFriendlyPeers.collectAsState()
    val wifiOnlyWarning by TorrentPrefs.wifiOnlyWarning.collectAsState()
    val autoPrefetchNextEpisode by TorrentPrefs.autoPrefetchNextEpisode.collectAsState()

    var cacheUsageBytes by remember { mutableLongStateOf(0L) }
    var isClearingCache by remember { mutableStateOf(false) }

    LaunchedEffect(appContext, streamingTelemetry?.downloadedBytes) {
        cacheUsageBytes = withContext(Dispatchers.IO) {
            runCatching { TorrentCacheManager.computeCacheUsageBytes(appContext) }.getOrDefault(0L)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = TorrentSheetBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Torrent Stream Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                IconButton(onClick = onDismissRequest, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = TorrentSecondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Live status & piece heatmap header
            if (streamingTelemetry != null) {
                TorrentLiveStatusCard(telemetry = streamingTelemetry)
            }

            // Cache & Resume section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TorrentCardBackground,
                border = BorderStroke(1.dp, TorrentCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TorrentSettingSwitchRow(
                        title = "Keep & Resume Cache",
                        subtitle = "Keep downloaded pieces on disk for faster resume",
                        checked = keepCacheEnabled,
                        accent = accent,
                        onCheckedChange = { TorrentPrefs.setKeepCacheEnabled(it) }
                    )

                    HorizontalDivider(color = Color(0x14FFFFFF))

                    Text(
                        text = "Cache Limit",
                        color = TorrentSecondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CacheLimitOptionsGb.forEach { limitGb ->
                            TorrentOptionChip(
                                label = "$limitGb GB",
                                selected = cacheLimitGb == limitGb,
                                accent = accent,
                                onClick = { TorrentPrefs.setCacheLimitGb(limitGb) }
                            )
                        }
                    }

                    Text(
                        text = "Retention",
                        color = TorrentSecondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RetentionOptions.forEach { (label, hours) ->
                            TorrentOptionChip(
                                label = label,
                                selected = cacheRetentionHours == hours,
                                accent = accent,
                                onClick = { TorrentPrefs.setCacheRetentionHours(hours) }
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0x14FFFFFF))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Disk Cache Used",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = TorrentGroupStorage.formatBytes(cacheUsageBytes),
                                color = TorrentMutedText,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        OutlinedButton(
                            enabled = !isClearingCache,
                            onClick = {
                                isClearingCache = true
                                val protectedHash = streamingTelemetry?.infoHash?.takeIf { it.isNotBlank() }
                                scope.launch {
                                    val updatedUsage = withContext(Dispatchers.IO) {
                                        runCatching {
                                            TorrentCacheManager.clearAllTorrentCache(
                                                context = appContext,
                                                protectedHash = protectedHash
                                            )
                                        }
                                        runCatching {
                                            TorrentCacheManager.computeCacheUsageBytes(appContext)
                                        }.getOrDefault(0L)
                                    }
                                    cacheUsageBytes = updatedUsage
                                    isClearingCache = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x38FF8A80))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isClearingCache) "Clearing..." else "Clear Cache",
                                color = Color(0xFFFF8A80),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Network & Upload Cap section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TorrentCardBackground,
                border = BorderStroke(1.dp, TorrentCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Upload Speed Cap",
                        color = TorrentSecondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UploadCapOptions.forEach { (label, capBytes) ->
                            TorrentOptionChip(
                                label = label,
                                selected = uploadCapBytesPerSec == capBytes,
                                accent = accent,
                                onClick = {
                                    TorrentPrefs.setUploadCapBytesPerSec(capBytes)
                                    MpvxTorrentEngine.applyLiveNetworkPolicy()
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0x14FFFFFF))

                    TorrentSettingSwitchRow(
                        title = "Battery-Friendly Peer Limit",
                        subtitle = "Cap active swarm at 60 max peers",
                        icon = Icons.Rounded.BatteryStd,
                        checked = batteryFriendlyPeers,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            TorrentPrefs.setBatteryFriendlyPeers(enabled)
                            MpvxTorrentEngine.applyLiveNetworkPolicy()
                        }
                    )

                    HorizontalDivider(color = Color(0x14FFFFFF))

                    TorrentSettingSwitchRow(
                        title = "Mobile Data Warning",
                        subtitle = "Ask before streaming torrents on metered networks",
                        icon = Icons.Rounded.Wifi,
                        checked = wifiOnlyWarning,
                        accent = accent,
                        onCheckedChange = { TorrentPrefs.setWifiOnlyWarning(it) }
                    )

                    HorizontalDivider(color = Color(0x14FFFFFF))

                    TorrentSettingSwitchRow(
                        title = "Auto Preload Next Episode",
                        subtitle = "Begin buffering the next episode near the end",
                        icon = Icons.Rounded.SkipNext,
                        checked = autoPrefetchNextEpisode,
                        accent = accent,
                        onCheckedChange = { TorrentPrefs.setAutoPrefetchNextEpisode(it) }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TorrentLiveStatusCard(telemetry: BuiltInTorrentStatus.Streaming) {
    val speedDown = MpvxTorrentRangeMath.formatRateBytesPerSec(telemetry.downloadRateBytes)
    val speedUp = MpvxTorrentRangeMath.formatRateBytesPerSec(telemetry.uploadRateBytes)
    val bufferPct = (telemetry.bufferProgress * 100f).roundToInt().coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TorrentCardBackground,
        border = BorderStroke(1.dp, TorrentCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TorrentMetricItem(
                    label = "Speed",
                    value = "↓ $speedDown",
                    subValue = if (telemetry.uploadRateBytes > 0L) "↑ $speedUp" else null
                )
                TorrentMetricItem(
                    label = "Seeds / Peers",
                    value = "${telemetry.seeds} / ${telemetry.peers}"
                )
                TorrentMetricItem(
                    label = "Buffer",
                    value = "$bufferPct%"
                )
            }

            if (telemetry.pieceBuckets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    TorrentPieceHeatmapBar(
                        buckets = telemetry.pieceBuckets,
                        barHeight = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeatmapLegendDot(color = TorrentEmerald, label = "Ready")
                        HeatmapLegendDot(color = TorrentAmber, label = "Partial")
                        HeatmapLegendDot(color = Color(0x40FFFFFF), label = "Missing")
                    }
                }
            }

            if (telemetry.isPrefetchingNext || !telemetry.nextEpisodeName.isNullOrBlank()) {
                val label = when {
                    telemetry.isPrefetchingNext && !telemetry.nextEpisodeName.isNullOrBlank() ->
                        "Preloading next: ${telemetry.nextEpisodeName}"
                    telemetry.isPrefetchingNext -> "Preloading next episode..."
                    else -> "Up next: ${telemetry.nextEpisodeName}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (telemetry.isPrefetchingNext) TorrentEmerald else TorrentMutedText)
                    )
                    Text(
                        text = label,
                        color = if (telemetry.isPrefetchingNext) Color(0xFF6EE7B7) else TorrentMutedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TorrentMetricItem(
    label: String,
    value: String,
    subValue: String? = null
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            color = TorrentMutedText,
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        if (!subValue.isNullOrBlank()) {
            Text(
                text = subValue,
                color = TorrentMutedText,
                fontSize = 10.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun HeatmapLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = TorrentMutedText,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun TorrentOptionChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val bg = if (selected) accent.copy(alpha = 0.22f) else Color(0xFF1B2436)
    val border = if (selected) accent.copy(alpha = 0.85f) else Color(0x1EFFFFFF)
    val textColor = if (selected) Color.White else TorrentSecondaryText

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TorrentSettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) accent else TorrentMutedText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    color = TorrentMutedText,
                    fontSize = 11.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = Color(0xFFCBD5E1),
                uncheckedTrackColor = Color(0xFF283244),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
