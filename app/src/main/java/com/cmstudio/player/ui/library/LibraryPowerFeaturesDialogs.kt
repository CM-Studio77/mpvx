package com.cmstudio.player.ui.library

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.PlaybackHistoryEntry
import com.cmstudio.player.library.SmartCollectionsAndStats
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.FolderPlaybackProfile
import com.cmstudio.player.ui.model.MediaFolderItem
import com.cmstudio.player.ui.model.MediaVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WatchInsightsAndHealthDialog(
    allVideos: List<MediaVideoItem>,
    onOpenRecents: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reloadNonce by remember { mutableIntStateOf(0) }

    val history by produceState(initialValue = emptyList<PlaybackHistoryEntry>(), reloadNonce) {
        value = PlaybackHistoryBridge.loadHistoryAsync(context.applicationContext)
    }
    val stats by produceState(
        initialValue = SmartCollectionsAndStats.computeWatchStatistics(emptyList()),
        history
    ) {
        value = withContext(Dispatchers.IO) {
            SmartCollectionsAndStats.computeWatchStatistics(history)
        }
    }
    val health by produceState(
        initialValue = SmartCollectionsAndStats.computeLibraryHealth(emptyList(), emptyList()),
        allVideos,
        history
    ) {
        value = withContext(Dispatchers.IO) {
            SmartCollectionsAndStats.computeLibraryHealth(allVideos, history)
        }
    }
    val tvShowGroups by produceState(
        initialValue = emptyList<com.cmstudio.player.library.TvShowGroup>(),
        allVideos
    ) {
        value = withContext(Dispatchers.Default) {
            com.cmstudio.player.library.TvShowGroupingHelper.groupMediaVideos(allVideos)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Watch Insights & Library Health", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Watch totals
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Playback Activity", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Watch Time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatWatchHoursMinutes(stats.totalWatchTimeMs), fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Last 7 Days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatWatchHoursMinutes(stats.weeklyWatchTimeMs), fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Videos Played / Completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${stats.videosPlayedCount} / ${stats.completedCount}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 7-day chart
                val maxMins = (stats.dailyBreakdown.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(1)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("7-Day Trend (Minutes)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            stats.dailyBreakdown.forEach { day ->
                                val barRatio = (day.minutes.toFloat() / maxMins.toFloat()).coerceIn(0f, 1f)
                                val barDp = (8 + (barRatio * 36f)).dp
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .height(barDp)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(
                                                if (day.minutes > 0) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(day.dayLabel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                // Health diagnostics
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Library Health", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Indexed Videos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${health.totalIndexedVideos}", fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Stale Missing-File History", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${health.missingFileEntries.size}", fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Duplicate Paths / Unprobed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${health.duplicatePathCount} / ${health.zeroDurationCount}", fontWeight = FontWeight.SemiBold)
                        }
                        if (health.missingFileEntries.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val uris = health.missingFileEntries.map { it.uri }
                                        PlaybackHistoryBridge.removeHistoryEntriesAsync(context.applicationContext, uris)
                                        reloadNonce++
                                        Toast.makeText(context, "Cleaned ${uris.size} missing history entries", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clean ${health.missingFileEntries.size} Missing Entries")
                            }
                        }
                    }
                }

                if (tvShowGroups.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Detected TV Shows (${tvShowGroups.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            tvShowGroups.take(6).forEach { show ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = show.showTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${show.seasons.size}S • ${show.episodes.size} Ep",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); onOpenRecents() }) { Text("Open Recents") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderAutoProfileDialog(
    folder: MediaFolderItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val profiles by AppSettings.folderProfiles.collectAsState()
    val existing = profiles[folder.id] ?: profiles[folder.path] ?: profiles[folder.name]
        ?: FolderPlaybackProfile(folderId = folder.id)

    var decoderPriority by remember(folder.id) { mutableStateOf(existing.decoderPriority) }
    var speed by remember(folder.id) { mutableFloatStateOf(existing.speed) }
    var translateSub by remember(folder.id) { mutableStateOf(existing.translateSubtitles) }
    var hdrPreset by remember(folder.id) { mutableStateOf(existing.hdrPreset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Folder Auto-Profile", fontWeight = FontWeight.Bold)
                    Text(folder.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Decoder Priority", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("INHERIT" to "Inherit", "HW_PREFER" to "Hardware+", "SW_PREFER" to "Software").forEach { (id, lbl) ->
                        FilterChip(selected = decoderPriority == id, onClick = { decoderPriority = id }, label = { Text(lbl) })
                    }
                }

                HorizontalDivider()
                Text("Default Playback Speed", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0f to "Inherit", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2.0x").forEach { (spd, lbl) ->
                        FilterChip(selected = kotlin.math.abs(speed - spd) < 0.05f, onClick = { speed = spd }, label = { Text(lbl) })
                    }
                }

                HorizontalDivider()
                Text("Live Subtitle Translation", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to "Inherit", true to "Force ON", false to "Force OFF").forEach { (flag, lbl) ->
                        FilterChip(selected = translateSub == flag, onClick = { translateSub = flag }, label = { Text(lbl) })
                    }
                }

                HorizontalDivider()
                Text("MPV HDR-Toys Shader Preset", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "INHERIT" to "Inherit",
                        "OFF" to "Off",
                        "BT_2100_PQ" to "BT.2100 PQ",
                        "BT_2100_HLG" to "BT.2100 HLG",
                        "BT_2020" to "BT.2020"
                    ).forEach { (id, lbl) ->
                        FilterChip(selected = hdrPreset == id, onClick = { hdrPreset = id }, label = { Text(lbl) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                AppSettings.setFolderProfile(
                    FolderPlaybackProfile(
                        folderId = folder.id,
                        decoderPriority = decoderPriority,
                        speed = speed,
                        translateSubtitles = translateSub,
                        hdrPreset = hdrPreset
                    )
                )
                Toast.makeText(context, "Saved Auto-Profile for ${folder.name}", Toast.LENGTH_SHORT).show()
                onDismiss()
            }) {
                Text("Save Profile")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    AppSettings.removeFolderProfile(folder.id)
                    Toast.makeText(context, "Reset folder profile", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

private fun formatWatchHoursMinutes(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val hrs = totalMin / 60L
    val mins = totalMin % 60L
    return if (hrs > 0L) "${hrs}h ${mins}m" else "${mins}m"
}
