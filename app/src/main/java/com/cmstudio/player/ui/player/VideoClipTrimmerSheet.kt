package com.cmstudio.player.ui.player

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cmstudio.player.player.LocalClipTrimmer
import kotlinx.coroutines.launch
import kotlin.math.roundToLong
import com.cmstudio.player.ui.theme.MpvxSwitch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun VideoClipTrimmerSheet(
    sheetState: SheetState,
    sheetColor: Color,
    accent: Color,
    videoUri: Uri?,
    videoTitle: String,
    currentPositionMs: Long,
    durationMs: Long,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeDuration = durationMs.coerceAtLeast(1_000L)
    val initialStart = if (abLoopStartMs in 0L until safeDuration) {
        abLoopStartMs
    } else {
        currentPositionMs.coerceIn(0L, (safeDuration - 5_000L).coerceAtLeast(0L))
    }
    val initialEnd = if (abLoopEndMs > initialStart && abLoopEndMs <= safeDuration) {
        abLoopEndMs
    } else {
        (initialStart + 15_000L).coerceAtMost(safeDuration)
    }

    var startMs by remember(videoUri) { mutableStateOf(initialStart) }
    var endMs by remember(videoUri) { mutableStateOf(initialEnd.coerceAtLeast((initialStart + 500L).coerceAtMost(safeDuration))) }
    var includeAudio by remember { mutableStateOf(true) }
    var exporting by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }
    val uriString = videoUri?.toString().orEmpty()
    val validationIssue = remember(uriString, startMs, endMs) {
        LocalClipTrimmer.validateTrimRequest(uriString, startMs, endMs)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clip Video Trimmer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(videoTitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.08f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Start", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                        Text(formatDuration(startMs), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Length", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                        Text(formatDuration((endMs - startMs).coerceAtLeast(0L)), color = accent, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("End", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                        Text(formatDuration(endMs), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            val startFrac = (startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            val endFrac = (endMs.toFloat() / safeDuration.toFloat()).coerceIn(startFrac, 1f)
            RangeSlider(
                value = startFrac..endFrac,
                onValueChange = { range ->
                    val nextStart = (range.start * safeDuration).roundToLong().coerceIn(0L, safeDuration)
                    val nextEnd = (range.endInclusive * safeDuration).roundToLong().coerceIn(nextStart, safeDuration)
                    startMs = nextStart
                    endMs = nextEnd
                    exportStatus = null
                }
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = false,
                    onClick = { startMs = currentPositionMs.coerceIn(0L, (endMs - 250L).coerceAtLeast(0L)) },
                    label = { Text("Start = Current") }
                )
                FilterChip(
                    selected = false,
                    onClick = { endMs = currentPositionMs.coerceIn((startMs + 250L).coerceAtMost(safeDuration), safeDuration) },
                    label = { Text("End = Current") }
                )
                if (abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            startMs = abLoopStartMs.coerceIn(0L, safeDuration)
                            endMs = abLoopEndMs.coerceIn(startMs, safeDuration)
                        },
                        label = { Text("Use A-B Loop") }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { endMs = (endMs + 5_000L).coerceAtMost(safeDuration) },
                    label = { Text("+5s End") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Include Audio Track", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                MpvxSwitch(
                    checked = includeAudio,
                    onCheckedChange = { includeAudio = it },
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }

            if (validationIssue != null) {
                Text(validationIssue, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFCA5A5))
            }
            if (exporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
            }
            if (!exportStatus.isNullOrBlank()) {
                Text(exportStatus!!, style = MaterialTheme.typography.bodySmall, color = accent)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !exporting && validationIssue == null,
                    onClick = {
                        exporting = true
                        exportStatus = "Exporting MP4 clip cleanly on-device..."
                        exportedUri = null
                        scope.launch {
                            val result = LocalClipTrimmer.exportAbClip(
                                context = context.applicationContext,
                                sourceUri = videoUri,
                                videoTitle = videoTitle,
                                startMs = startMs,
                                endMs = endMs,
                                includeAudio = includeAudio
                            )
                            exporting = false
                            exportStatus = result.message
                            exportedUri = result.outputPathOrUri
                                .takeIf { result.success && it.isNotBlank() }
                                ?.let { pathOrUri ->
                                    if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                                        Uri.parse(pathOrUri)
                                    } else {
                                        runCatching {
                                            androidx.core.content.FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                java.io.File(pathOrUri)
                                            )
                                        }.getOrNull()
                                    }
                                }
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (exporting) "Exporting..." else "Export MP4 Clip")
                }

                if (exportedUri != null) {
                    OutlinedButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, exportedUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Video Clip")) }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share Clip", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
