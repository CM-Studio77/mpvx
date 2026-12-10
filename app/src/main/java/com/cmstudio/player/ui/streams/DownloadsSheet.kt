package com.cmstudio.player.ui.streams

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.download.StreamDownloadItem
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.download.StreamDownloadStatus
import com.cmstudio.player.net.StreamThumbnailStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(
    onDismiss: () -> Unit,
    onPlayDownloadedUri: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val downloads by StreamDownloadManager.downloads.collectAsState()
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )

    LaunchedEffect(Unit) {
        StreamDownloadManager.ensureInitialized(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = {
            Surface(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp),
                shape = RoundedCornerShape(2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            ) {}
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val activeCount = downloads.count { it.isActive }
                    val completedCount = downloads.count { it.status == StreamDownloadStatus.COMPLETED }
                    Text(
                        text = when {
                            downloads.isEmpty() -> "Saved to Downloads/MPVX"
                            activeCount > 0 -> "$activeCount active • $completedCount completed"
                            else -> "$completedCount saved to Downloads/MPVX"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (downloads.any { it.isTerminal }) {
                    TextButton(onClick = { StreamDownloadManager.clearFinished(context) }) {
                        Text("Clear Done")
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (downloads.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No Downloads Yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Download YouTube, HLS/DASH, direct links, Jellyfin/Emby, or TorrServer streams for offline playback.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        DownloadQueueRow(
                            item = item,
                            onPlay = {
                                val targetUri = item.outputUriString.takeIf { it.isNotBlank() }?.let {
                                    runCatching { Uri.parse(it) }.getOrNull()
                                } ?: return@DownloadQueueRow
                                onDismiss()
                                onPlayDownloadedUri(targetUri, item.title)
                            },
                            onPause = { StreamDownloadManager.pause(context, item.id) },
                            onResume = { StreamDownloadManager.resume(context, item.id) },
                            onCancel = { StreamDownloadManager.cancel(context, item.id) },
                            onRemove = { StreamDownloadManager.remove(context, item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadQueueRow(
    item: StreamDownloadItem,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val thumbModel = item.artworkUrl.takeIf { it.isNotBlank() }
        ?: StreamThumbnailStore.resolveThumbnailModel(context, runCatching { Uri.parse(item.url) }.getOrNull())
    val canPlay = item.status == StreamDownloadStatus.COMPLETED && item.outputUriString.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canPlay) Modifier.clickable(onClick = onPlay) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 68.dp, height = 46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141820)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbModel != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(thumbModel).crossfade(true).build(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (item.status) {
                        StreamDownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
                        StreamDownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Download
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = when (item.status) {
                            StreamDownloadStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                            StreamDownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                            else -> Color.White
                        }
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title.ifBlank { item.fileName },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusSummary = when (item.status) {
                    StreamDownloadStatus.QUEUED -> "${item.engine.name.replace('_', ' ')} • Queued"
                    StreamDownloadStatus.RUNNING -> listOfNotNull(
                        if (item.progressPercent > 0f) "${item.progressPercent.toInt()}%" else null,
                        item.speedText.takeIf { it.isNotBlank() },
                        item.detailText.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { "Downloading..." }
                    StreamDownloadStatus.PAUSED -> "Paused • ${StreamDownloadManager.formatBytes(item.bytesDownloaded)}"
                    StreamDownloadStatus.COMPLETED -> "Completed • ${StreamDownloadManager.formatBytes(item.totalBytes.coerceAtLeast(item.bytesDownloaded))}".trimEnd(' ', '•')
                    StreamDownloadStatus.FAILED -> item.errorMessage.ifBlank { "Failed" }
                    StreamDownloadStatus.CANCELLED -> "Cancelled"
                }
                Text(
                    text = statusSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.status == StreamDownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isActive || item.status == StreamDownloadStatus.PAUSED) {
                    val fraction = (item.progressPercent / 100f).coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    } else if (item.status == StreamDownloadStatus.RUNNING) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                when (item.status) {
                    StreamDownloadStatus.QUEUED, StreamDownloadStatus.RUNNING -> {
                        IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                    StreamDownloadStatus.PAUSED, StreamDownloadStatus.FAILED, StreamDownloadStatus.CANCELLED -> {
                        IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (item.status == StreamDownloadStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Refresh,
                                contentDescription = "Resume",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                        }
                    }
                    StreamDownloadStatus.COMPLETED -> {
                        if (canPlay) {
                            IconButton(onClick = onPlay, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
