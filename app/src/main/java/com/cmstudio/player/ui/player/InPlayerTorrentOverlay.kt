package com.cmstudio.player.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.torrent.BuiltInTorrentCatalog
import com.cmstudio.player.torrent.BuiltInTorrentFile
import com.cmstudio.player.torrent.BuiltInTorrentStatus
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.torrent.TorrentGroupStorage
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Minimal box-free in-player torrent status text overlay (no cards, no borders, no stat boxes).
 */
@Composable
fun InPlayerTorrentOverlay(
    title: String,
    isResolving: Boolean,
    errorMessage: String?,
    catalog: BuiltInTorrentCatalog?,
    torrentStatus: BuiltInTorrentStatus,
    onSelectFile: (BuiltInTorrentCatalog, BuiltInTorrentFile) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val connecting = torrentStatus as? BuiltInTorrentStatus.Connecting
    val textShadow = Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 1.5f), blurRadius = 6f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (catalog != null && !isResolving) {
                    Modifier.background(Color(0xE005080D)).clickable(enabled = true, onClick = {})
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            errorMessage != null -> {
                Column(
                    modifier = Modifier.widthIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFFFB4AB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(shadow = textShadow)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = onRetry) {
                            Text("Retry", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = onClose) {
                            Text("Close", color = Color(0xCCFFFFFF))
                        }
                    }
                }
            }

            catalog != null && !isResolving -> {
                val cleanTitle = remember(catalog.title) {
                    TorrentGroupStorage.prettyTorrentTitle(catalog.title).ifBlank { catalog.title }
                }
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(horizontal = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cleanTitle,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${catalog.files.size} playable files",
                                color = Color(0xB3CBD5E1),
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        itemsIndexed(
                            items = catalog.files,
                            key = { _, f -> "${f.index}_${f.path}" }
                        ) { idx, file ->
                            val epBadge = remember(file.name, file.path) {
                                TorrentGroupStorage.extractSeasonEpisodeBadge(file.name, file.path)
                            }
                            val sizeLabel = remember(file.sizeBytes) {
                                TorrentGroupStorage.formatBytes(file.sizeBytes)
                            }
                            val fmt = remember(file.name) {
                                file.name.substringAfterLast('.', "").uppercase(Locale.ROOT)
                                    .takeIf { it.length in 2..5 }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectFile(catalog, file) }
                                    .padding(horizontal = 4.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!epBadge.isNullOrBlank()) {
                                            Text(
                                                text = epBadge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = file.name.ifBlank { "File ${idx + 1}" },
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val meta = listOfNotNull(
                                        sizeLabel.takeIf { it.isNotBlank() },
                                        fmt
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            color = Color(0x99CBD5E1),
                                            fontSize = 11.sp,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val peers = connecting?.peers ?: (torrentStatus as? BuiltInTorrentStatus.Streaming)?.peers ?: 0
                val seeds = connecting?.seeds ?: (torrentStatus as? BuiltInTorrentStatus.Streaming)?.seeds ?: 0
                val rateBytes = connecting?.downloadRateBytes
                    ?: (torrentStatus as? BuiltInTorrentStatus.Streaming)?.downloadRateBytes ?: 0L
                val phase = connecting?.phase
                    ?: if (torrentStatus is BuiltInTorrentStatus.Streaming) "Buffering..." else "Connecting..."
                val rateLabel = MpvxTorrentRangeMath.formatRateBytesPerSec(rateBytes)

                Column(
                    modifier = Modifier.widthIn(max = 380.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.4.dp,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = phase,
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        style = TextStyle(shadow = textShadow)
                    )
                    Text(
                        text = "$seeds seeds • $peers peers • $rateLabel",
                        color = Color(0xCCF1F5F9),
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontFeatureSettings = "tnum", shadow = textShadow)
                    )
                    TextButton(onClick = onClose) {
                        Text(
                            text = "Cancel",
                            color = Color(0xB3FFFFFF),
                            fontSize = 12.sp,
                            style = TextStyle(shadow = textShadow)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Rounded piece-availability heatmap bar rendered with Compose [Canvas].
 * Missing (`<= 0f`): dark translucent, partial (`0.01f..0.99f`): amber, ready (`>= 0.99f`): emerald.
 */
@Composable
fun TorrentPieceHeatmapBar(
    buckets: List<Float>,
    modifier: Modifier = Modifier,
    barHeight: Dp = 4.dp
) {
    Canvas(
        modifier = modifier
            .height(barHeight)
            .clip(RoundedCornerShape(percent = 50))
            .background(Color(0x521E293B))
    ) {
        if (buckets.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas
        val count = buckets.size
        val step = size.width / count.toFloat()
        val gap = if (step > 4f) 1f else 0f
        val drawHeight = size.height
        val missingColor = Color(0x2EFFFFFF)
        val readyColor = Color(0xFF10B981)
        val amberBase = Color(0xFFF59E0B)

        for (i in 0 until count) {
            val fraction = buckets[i].coerceIn(0f, 1f)
            val x = i * step
            val segWidth = (step - gap).coerceAtLeast(1f)
            val color = when {
                fraction >= 0.99f -> readyColor
                fraction >= 0.01f -> amberBase.copy(alpha = 0.55f + 0.45f * fraction)
                else -> missingColor
            }
            drawRect(
                color = color,
                topLeft = Offset(x, 0f),
                size = Size(segWidth, drawHeight)
            )
        }
    }
}

/**
 * Minimal box-free mobile data warning text prompt shown before streaming a torrent on metered data.
 */
@Composable
fun MeteredDataWarningBanner(
    title: String,
    onStreamAnyway: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textShadow = Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 1.5f), blurRadius = 6f)
    Column(
        modifier = modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Streaming over mobile data",
            color = Color(0xFFFCD34D),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = textShadow)
        )
        Text(
            text = "P2P playback can use significant mobile data.",
            color = Color(0xFFE2E8F0),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = textShadow)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancel", color = Color(0xCCFFFFFF))
            }
            TextButton(onClick = onStreamAnyway) {
                Text("Stream Anyway", color = Color(0xFFFCD34D), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Minimal box-free top-right live P2P telemetry text shown while buffering or controls are visible. */
@Composable
fun InPlayerTorrentHudPill(
    streamingTelemetry: BuiltInTorrentStatus.Streaming,
    isBuffering: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val speedLabel = MpvxTorrentRangeMath.formatRateBytesPerSec(streamingTelemetry.downloadRateBytes)
    val bufferPct = (streamingTelemetry.bufferProgress * 100f).roundToInt().coerceIn(0, 100)
    val prefix = if (isBuffering) "Buffering • " else "P2P "
    val hasHeatmap = streamingTelemetry.pieceBuckets.isNotEmpty()
    val textShadow = Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 1.5f), blurRadius = 5f)

    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 56.dp, end = 16.dp)
            .width(IntrinsicSize.Max)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${prefix}↓ $speedLabel • ${streamingTelemetry.seeds}/${streamingTelemetry.peers} • $bufferPct%",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum", shadow = textShadow),
                maxLines = 1
            )
            if (streamingTelemetry.isPrefetchingNext) {
                Text(
                    text = "Next...",
                    color = Color(0xFF6EE7B7),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(shadow = textShadow),
                    maxLines = 1
                )
            }
        }
        if (hasHeatmap) {
            TorrentPieceHeatmapBar(
                buckets = streamingTelemetry.pieceBuckets,
                barHeight = 2.5.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
