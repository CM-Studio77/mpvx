package com.cmstudio.player.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.cmstudio.player.diagnostics.AppStabilitySnapshot
import com.cmstudio.player.diagnostics.PlaybackDiagnosticEntry
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.theme.extendedColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.cmstudio.player.ui.theme.MpvxSwitch

private enum class DumpLogSourceFilter(val label: String) {
    COMBINED("Combined"),
    APP_EVENTS("App Events"),
    PROCESS_LOGCAT("System Logcat")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DumpLogsDetailScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val verboseLogging by AppSettings.verboseLogging.collectAsState()
    val liveRingEntries by PlaybackDiagnosticsLog.entries.collectAsState()

    var sourceFilter by remember { mutableStateOf(DumpLogSourceFilter.COMBINED) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLevels by remember { mutableStateOf(setOf("ERROR", "WARN", "INFO", "VERBOSE")) }
    var isPaused by remember { mutableStateOf(false) }
    var pausedSnapshot by remember { mutableStateOf<List<PlaybackDiagnosticEntry>>(emptyList()) }
    var clearedAfterMs by remember { mutableLongStateOf(0L) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var includeLogcatEntries by remember { mutableStateOf<List<PlaybackDiagnosticEntry>>(emptyList()) }
    var stabilitySnapshot by remember { mutableStateOf<AppStabilitySnapshot?>(null) }
    var lastCrashReport by remember { mutableStateOf<String?>(null) }
    var expandCrashReport by remember { mutableStateOf(false) }
    var pendingSaveText by remember { mutableStateOf<String?>(null) }
    var isBusyExport by remember { mutableStateOf(false) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri: Uri? ->
        val content = pendingSaveText
        pendingSaveText = null
        if (destUri == null || content == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                PlaybackDiagnosticsLog.saveDumpToUri(context, destUri, content)
            }
            Toast.makeText(
                context,
                if (saved) "Saved dump log successfully" else "Could not save file",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        PlaybackDiagnosticsLog.syncSubscribers()
    }

    LaunchedEffect(refreshNonce, verboseLogging) {
        val (crashText, logcatParsed, stability) = withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val crash = PlaybackDiagnosticsLog.readLastCrashReport(appCtx)?.let {
                PlaybackDiagnosticsLog.redactSensitiveInfo(it)
            }
            val rawLogcat = DeepSettingsSearchIndex.collectOwnProcessLogs(
                maxLines = if (verboseLogging) 500 else 180,
                includeVerbose = verboseLogging
            )
            val snap = PlaybackDiagnosticsLog.collectAppStabilitySnapshot(appCtx)
            Triple(crash, PlaybackDiagnosticsLog.parseProcessLogLines(rawLogcat).asReversed(), snap)
        }
        lastCrashReport = crashText
        includeLogcatEntries = logcatParsed
        stabilitySnapshot = stability
    }

    LaunchedEffect(liveRingEntries, isPaused) {
        if (!isPaused) {
            pausedSnapshot = liveRingEntries
        }
    }

    val activeRing = if (isPaused) pausedSnapshot else liveRingEntries
    val mergedEntries = remember(activeRing, includeLogcatEntries, sourceFilter, clearedAfterMs) {
        val ringFiltered = activeRing.filter { it.timestampMs >= clearedAfterMs }
        when (sourceFilter) {
            DumpLogSourceFilter.APP_EVENTS -> ringFiltered
            DumpLogSourceFilter.PROCESS_LOGCAT -> if (clearedAfterMs > 0L) emptyList() else includeLogcatEntries
            DumpLogSourceFilter.COMBINED -> ringFiltered + (if (clearedAfterMs > 0L) emptyList() else includeLogcatEntries)
        }
    }

    val filteredEntries = remember(mergedEntries, selectedLevels, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        mergedEntries.filter { entry ->
            (entry.level in selectedLevels) && (
                q.isEmpty() ||
                    entry.engine.lowercase(Locale.ROOT).contains(q) ||
                    entry.category.lowercase(Locale.ROOT).contains(q) ||
                    entry.message.lowercase(Locale.ROOT).contains(q)
                )
        }
    }

    val showJumpToTop by remember {
        derivedStateOf {
            filteredEntries.isNotEmpty() && listState.firstVisibleItemIndex > 2
        }
    }

    fun formatVisibleDumpText(
        appContext: Context,
        entriesSnapshot: List<PlaybackDiagnosticEntry>,
        sourceLabel: String,
        verboseFlag: Boolean,
        crashSnapshot: String?,
        stabilitySnap: AppStabilitySnapshot?,
        includeHeader: Boolean = true
    ): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return PlaybackDiagnosticsLog.redactSensitiveInfo(buildString {
            if (includeHeader) {
                appendLine("MPVX Player Filtered Dump Logs (${entriesSnapshot.size} lines)")
                appendLine("Source: $sourceLabel | Verbose: $verboseFlag")
                if (stabilitySnap != null) {
                    appendLine("Stability: Crashes=${stabilitySnap.javaCrashCount} Native=${stabilitySnap.nativeCrashCount} ANRs=${stabilitySnap.anrCount} OOMs=${stabilitySnap.lowMemCount} Errors=${stabilitySnap.sessionErrorCount} Warnings=${stabilitySnap.sessionWarnCount}")
                }
                runCatching { DeepSettingsSearchIndex.collectSystemStats(appContext).formatReport() }
                    .getOrNull()?.let {
                        appendLine()
                        appendLine(it)
                    }
                crashSnapshot?.takeIf { it.isNotBlank() }?.let { crash ->
                    appendLine()
                    appendLine("Last Uncaught Crash")
                    appendLine("-------------------")
                    appendLine(crash.trimEnd())
                }
                appendLine()
                appendLine("Entries (Newest First)")
                appendLine("----------------------")
            }
            entriesSnapshot.forEach { e ->
                appendLine("[${fmt.format(Date(e.timestampMs))}] ${e.level} [${e.engine}/${e.category}] ${e.message}")
            }
        })
    }

    fun triggerShareDump(fullSystemDump: Boolean) {
        if (isBusyExport) return
        val appCtx = context.applicationContext
        val entriesSnap = filteredEntries.toList()
        val srcLabel = sourceFilter.label
        val verboseFlag = verboseLogging
        val crashSnap = lastCrashReport
        val stabilitySnap = stabilitySnapshot
        isBusyExport = true
        scope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    if (fullSystemDump) {
                        PlaybackDiagnosticsLog.exportDumpFile(appCtx)
                    } else {
                        val dir = File(appCtx.cacheDir, "logs").apply { mkdirs() }
                        val file = File(dir, PlaybackDiagnosticsLog.buildDumpFileName())
                        file.writeText(
                            formatVisibleDumpText(
                                appContext = appCtx,
                                entriesSnapshot = entriesSnap,
                                sourceLabel = srcLabel,
                                verboseFlag = verboseFlag,
                                crashSnapshot = crashSnap,
                                stabilitySnap = stabilitySnap,
                                includeHeader = true
                            )
                        )
                        file
                    }
                }.getOrNull()
            }
            isBusyExport = false
            if (exported != null && exported.isFile) {
                shareDiagnosticLogFile(context, exported)
            } else {
                Toast.makeText(context, "Could not prepare log file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dump & Debug Logs",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${filteredEntries.size} entries • ${if (isPaused) "Paused" else "Live"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPaused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    isPaused = !isPaused
                    if (!isPaused) pausedSnapshot = liveRingEntries
                }) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (isPaused) "Resume live logs" else "Pause live logs"
                    )
                }
                IconButton(onClick = {
                    clearedAfterMs = 0L
                    refreshNonce++
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh logs")
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Dump log options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Share full diagnostic dump (.txt)") },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                triggerShareDump(fullSystemDump = true)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share visible logs (.txt)") },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                            enabled = filteredEntries.isNotEmpty(),
                            onClick = {
                                menuExpanded = false
                                triggerShareDump(fullSystemDump = false)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Save As .txt (Choose folder)") },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            enabled = !isBusyExport,
                            onClick = {
                                menuExpanded = false
                                if (isBusyExport) return@DropdownMenuItem
                                isBusyExport = true
                                val appCtx = context.applicationContext
                                scope.launch {
                                    val dump = withContext(Dispatchers.IO) {
                                        PlaybackDiagnosticsLog.buildFullDiagnosticDump(appCtx)
                                    }
                                    isBusyExport = false
                                    pendingSaveText = dump
                                    saveDocumentLauncher.launch(PlaybackDiagnosticsLog.buildDumpFileName())
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Save to Downloads folder") },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            enabled = !isBusyExport,
                            onClick = {
                                menuExpanded = false
                                if (isBusyExport) return@DropdownMenuItem
                                isBusyExport = true
                                val appCtx = context.applicationContext
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        saveDiagnosticDumpToDownloads(
                                            appCtx,
                                            PlaybackDiagnosticsLog.buildFullDiagnosticDump(appCtx)
                                        )
                                    }
                                    isBusyExport = false
                                    Toast.makeText(
                                        context,
                                        if (saved) "Saved mpvx_logs.txt to Downloads" else "Could not save to Downloads",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy full dump to clipboard") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            enabled = !isBusyExport,
                            onClick = {
                                menuExpanded = false
                                if (isBusyExport) return@DropdownMenuItem
                                isBusyExport = true
                                val appCtx = context.applicationContext
                                scope.launch {
                                    val dump = withContext(Dispatchers.IO) {
                                        PlaybackDiagnosticsLog.buildFullDiagnosticDump(appCtx)
                                    }
                                    isBusyExport = false
                                    val safeDump = if (dump.length > 200_000) {
                                        "...(truncated to last 200 KB — use Save .txt for full dump)\n" + dump.takeLast(200_000)
                                    } else dump
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val ok = runCatching {
                                        cm?.setPrimaryClip(ClipData.newPlainText("MPVX Full Dump", safeDump))
                                    }.isSuccess
                                    Toast.makeText(
                                        context,
                                        if (ok) {
                                            if (dump.length > 200_000) "Copied latest 200 KB (use Save .txt for full dump)"
                                            else "Full diagnostic dump copied"
                                        } else "Copy failed — use Save .txt instead",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Clear session logs") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                clearedAfterMs = System.currentTimeMillis()
                                PlaybackDiagnosticsLog.clear()
                                pausedSnapshot = emptyList()
                                includeLogcatEntries = emptyList()
                            }
                        )
                    }
                }
            }

            // Verbose switch + Search + Filters header card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.extendedColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !verboseLogging
                                AppSettings.setVerboseLogging(next)
                                MpvEngineController.setVerboseLogging(next)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Verbose logging", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Capture detailed libmpv, ExoPlayer & stream logs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        MpvxSwitch(
                            checked = verboseLogging,
                            onCheckedChange = { next ->
                                AppSettings.setVerboseLogging(next)
                                MpvEngineController.setVerboseLogging(next)
                            }
                        )
                    }
                }

                // On-device Stability Summary (Crashes, Native, ANRs, OOMs, Session counts)
                stabilitySnapshot?.let { snap ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.extendedColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "On-Device Stability (Private — secrets & emails redacted)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "Crashes" to snap.javaCrashCount,
                                    "Native" to snap.nativeCrashCount,
                                    "ANRs" to snap.anrCount,
                                    "OOMs" to snap.lowMemCount,
                                    "Errors" to snap.sessionErrorCount,
                                    "Warnings" to snap.sessionWarnCount
                                ).forEach { (lbl, count) ->
                                    val alert = count > 0 && lbl != "Warnings"
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (alert) MaterialTheme.colorScheme.errorContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "$lbl: $count",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (alert) MaterialTheme.colorScheme.onErrorContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            snap.latestExitSummary?.let { summary ->
                                Text(
                                    text = "Latest OS Exit: $summary",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Crash report banner if present
                val crashText = lastCrashReport
                if (!crashText.isNullOrBlank()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text("Last Crash Captured", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                TextButton(onClick = { expandCrashReport = !expandCrashReport }) {
                                    Text(if (expandCrashReport) "Hide" else "Inspect")
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PlaybackDiagnosticsLog.clearLastCrashReport(context) }
                                        lastCrashReport = null
                                    }
                                }) {
                                    Text("Dismiss")
                                }
                            }
                            AnimatedVisibility(visible = expandCrashReport) {
                                SelectionContainer {
                                    Text(
                                        text = crashText,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                            .verticalScroll(rememberScrollState())
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tag, engine, or message") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Source & Severity Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DumpLogSourceFilter.entries.forEach { src ->
                        FilterChip(
                            selected = sourceFilter == src,
                            onClick = { sourceFilter = src },
                            label = { Text(src.label) }
                        )
                    }
                    listOf("ERROR", "WARN", "INFO", "VERBOSE").forEach { lvl ->
                        val active = lvl in selectedLevels
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedLevels = if (active && selectedLevels.size > 1) {
                                    selectedLevels - lvl
                                } else {
                                    selectedLevels + lvl
                                }
                            },
                            label = { Text(lvl.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Scrollable Monospace Entries
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (filteredEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching log entries" else "Waiting for diagnostic events…",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Play any video or open a stream, then return here to inspect, save, or share logs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = filteredEntries,
                            key = { idx, item -> "${idx}_${item.timestampMs}_${item.level}_${item.category}" }
                        ) { _, entry ->
                            DumpLogRowCard(
                                entry = entry,
                                timeText = timeFormatter.format(Date(entry.timestampMs)),
                                onCopyEntry = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("MPVX Log Line", "[${entry.level}] [${entry.engine}/${entry.category}] ${entry.message}"))
                                    Toast.makeText(context, "Log line copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }

                if (showJumpToTop) {
                    SmallFloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Jump to latest", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Bottom quick action bar (Share / Save .txt / Copy)
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { triggerShareDump(fullSystemDump = true) },
                        enabled = !isBusyExport,
                        modifier = Modifier.weight(1.1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isBusyExport) return@OutlinedButton
                            isBusyExport = true
                            val appCtx = context.applicationContext
                            scope.launch {
                                val dump = withContext(Dispatchers.IO) {
                                    PlaybackDiagnosticsLog.buildFullDiagnosticDump(appCtx)
                                }
                                isBusyExport = false
                                pendingSaveText = dump
                                saveDocumentLauncher.launch(PlaybackDiagnosticsLog.buildDumpFileName())
                            }
                        },
                        enabled = !isBusyExport,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save .txt", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isBusyExport) return@OutlinedButton
                            isBusyExport = true
                            val appCtx = context.applicationContext
                            val entriesSnap = filteredEntries.toList()
                            val srcLabel = sourceFilter.label
                            val verboseFlag = verboseLogging
                            val crashSnap = lastCrashReport
                            val stabilitySnap = stabilitySnapshot
                            scope.launch {
                                val text = withContext(Dispatchers.IO) {
                                    if (entriesSnap.isNotEmpty()) {
                                        formatVisibleDumpText(
                                            appContext = appCtx,
                                            entriesSnapshot = entriesSnap,
                                            sourceLabel = srcLabel,
                                            verboseFlag = verboseFlag,
                                            crashSnapshot = crashSnap,
                                            stabilitySnap = stabilitySnap,
                                            includeHeader = true
                                        )
                                    } else {
                                        PlaybackDiagnosticsLog.buildFullDiagnosticDump(appCtx)
                                    }
                                }
                                isBusyExport = false
                                val safeText = if (text.length > 200_000) {
                                    "...(truncated to last 200 KB — use Save .txt for full dump)\n" + text.takeLast(200_000)
                                } else text
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val ok = runCatching {
                                    cm?.setPrimaryClip(ClipData.newPlainText("MPVX Dump Logs", safeText))
                                }.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) {
                                        if (text.length > 200_000) "Copied latest 200 KB (use Save .txt for full dump)"
                                        else "Dump logs copied"
                                    } else "Copy failed — use Save .txt instead",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        enabled = !isBusyExport,
                        modifier = Modifier.weight(0.95f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun DumpLogRowCard(
    entry: PlaybackDiagnosticEntry,
    timeText: String,
    onCopyEntry: () -> Unit
) {
    val badgeColor = when (entry.level) {
        "ERROR" -> MaterialTheme.colorScheme.error
        "WARN" -> Color(0xFFD97706)
        "VERBOSE" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.extendedColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopyEntry)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = entry.level,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "${entry.engine}/${entry.category}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                fontSize = 11.sp,
                color = if (entry.level == "ERROR") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun shareDiagnosticLogFile(context: Context, exported: File) {
    val shareUri = runCatching {
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exported
        )
    }.getOrNull()
    if (shareUri != null) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, "MPVX Diagnostic & Crash Logs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share MPVX dump logs"))
        }.onFailure {
            Toast.makeText(context, "Saved to ${exported.absolutePath}", Toast.LENGTH_LONG).show()
        }
    } else {
        Toast.makeText(context, "Saved to ${exported.absolutePath}", Toast.LENGTH_LONG).show()
    }
}

internal fun saveDiagnosticDumpToDownloads(context: Context, text: String): Boolean {
    return runCatching {
        val clean = PlaybackDiagnosticsLog.redactSensitiveInfo(text)
        val fileName = PlaybackDiagnosticsLog.buildDumpFileName()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(itemUri)?.use { os ->
                os.write(clean.toByteArray(Charsets.UTF_8))
                os.flush()
            } ?: return false
            true
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir?.mkdirs()
            val out = File(dir, fileName)
            out.writeText(clean)
            true
        }
    }.getOrDefault(false)
}
