package com.cmstudio.player.ui.streams

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.torrent.BuiltInTorrentCatalog
import com.cmstudio.player.torrent.BuiltInTorrentStatus
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.servers.CatalogEntry
import com.cmstudio.player.ui.servers.CatalogFeedClient
import com.cmstudio.player.ui.servers.CatalogFeedSource
import com.cmstudio.player.ui.servers.ServerCallResult
import com.cmstudio.player.ui.servers.TorrServerClient
import com.cmstudio.player.ui.servers.TorrServerTorrentInfo
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun TorrentMagnetPane(
    initialMagnetLink: String = "",
    onOpenTorrentLink: (String) -> Unit,
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engineMode by AppSettings.torrentEngineMode.collectAsState()
    val torrentStatus by MpvxTorrentEngine.status.collectAsState()
    val torrUrl by AppSettings.torrServerUrl.collectAsState()
    val torrAuth by AppSettings.torrServerAuth.collectAsState()

    var magnetInput by rememberSaveable { mutableStateOf(initialMagnetLink) }
    var serverUrlDraft by remember(torrUrl) { mutableStateOf(torrUrl) }
    var serverAuthDraft by remember(torrAuth) { mutableStateOf(torrAuth) }
    var showServerSettings by remember { mutableStateOf(false) }
    var isTestingServer by remember { mutableStateOf(false) }
    var serverStatusMsg by remember { mutableStateOf<String?>(null) }
    var serverTorrents by remember { mutableStateOf<List<TorrServerTorrentInfo>>(emptyList()) }
    var isLoadingTorrents by remember { mutableStateOf(false) }

    val pickTorrentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val uriStr = uri.toString()
            magnetInput = uriStr
            AppSettings.setTorrentEngineMode("BUILTIN")
            onOpenTorrentLink(uriStr)
        }
    }

    LaunchedEffect(initialMagnetLink) {
        if (initialMagnetLink.isNotBlank()) {
            magnetInput = initialMagnetLink
        }
    }

    fun refreshTorrList() {
        scope.launch {
            isLoadingTorrents = true
            when (val res = TorrServerClient.listTorrents(torrUrl, torrAuth)) {
                is ServerCallResult.Ok -> {
                    serverTorrents = res.data
                    serverStatusMsg = if (res.data.isEmpty()) "TorrServer connected (no saved torrents)" else null
                }
                is ServerCallResult.Err -> {
                    serverStatusMsg = res.message
                }
            }
            isLoadingTorrents = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Magnet & Torrent Streaming", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (engineMode == "BUILTIN") {
                                    "On-device streamer (no external server required)"
                                } else {
                                    "TorrServer: $torrUrl"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (engineMode != "BUILTIN") {
                            IconButton(onClick = { showServerSettings = !showServerSettings }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Configure TorrServer")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = engineMode == "BUILTIN",
                            onClick = { AppSettings.setTorrentEngineMode("BUILTIN") },
                            label = { Text("Built-in Engine") }
                        )
                        FilterChip(
                            selected = engineMode == "TORRSERVER",
                            onClick = { AppSettings.setTorrentEngineMode("TORRSERVER") },
                            label = { Text("TorrServer") }
                        )
                    }

                    if (engineMode == "BUILTIN" && torrentStatus !is BuiltInTorrentStatus.Idle) {
                        val statusBg = if (torrentStatus is BuiltInTorrentStatus.Failed) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = statusBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val statusText = when (val st = torrentStatus) {
                                    is BuiltInTorrentStatus.Connecting ->
                                        "${st.phase} (${st.peers} peers, ${st.seeds} seeds)"
                                    is BuiltInTorrentStatus.Streaming ->
                                        "Streaming: ${st.fileName} • ${st.peers} peers • ${Formatter.formatShortFileSize(context, st.downloadRateBytes)}/s"
                                    is BuiltInTorrentStatus.Failed -> st.message
                                    BuiltInTorrentStatus.Idle -> ""
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(onClick = { MpvxTorrentEngine.stopActiveStream() }) {
                                    Text("Stop")
                                }
                            }
                        }
                    }

                    if (engineMode != "BUILTIN" && showServerSettings) {
                        OutlinedTextField(
                            value = serverUrlDraft,
                            onValueChange = { serverUrlDraft = it },
                            label = { Text("TorrServer Base URL") },
                            placeholder = { Text("http://127.0.0.1:8090") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = serverAuthDraft,
                            onValueChange = { serverAuthDraft = it },
                            label = { Text("Basic Auth (optional user:password)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !isTestingServer,
                                onClick = {
                                    isTestingServer = true
                                    scope.launch {
                                        val res = TorrServerClient.testConnection(serverUrlDraft, serverAuthDraft)
                                        isTestingServer = false
                                        serverStatusMsg = when (res) {
                                            is ServerCallResult.Ok -> "Connected: ${res.data}"
                                            is ServerCallResult.Err -> res.message
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isTestingServer) "Testing..." else "Test Server")
                            }
                            Button(
                                onClick = {
                                    AppSettings.setTorrServerUrl(serverUrlDraft)
                                    AppSettings.setTorrServerAuth(serverAuthDraft)
                                    showServerSettings = false
                                    refreshTorrList()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = magnetInput,
                        onValueChange = { magnetInput = it },
                        label = { Text("Magnet URI, .torrent URL, or local file") },
                        placeholder = { Text("magnet:?xt=urn:btih:...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip: ClipData? = cm?.primaryClip
                                if (clip != null && clip.itemCount > 0) {
                                    magnetInput = clip.getItemAt(0).text?.toString()?.trim().orEmpty()
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste Magnet")
                            }
                        }
                    )

                    val parsedMeta = remember(magnetInput) { TorrentMagnetParser.parse(magnetInput) }
                    if (parsedMeta.isTorrentLink && (!parsedMeta.displayName.isNullOrBlank() || !parsedMeta.infoHash.isNullOrBlank())) {
                        Text(
                            text = listOfNotNull(
                                parsedMeta.displayName,
                                parsedMeta.infoHash?.take(12)?.let { "Hash: $it…" },
                                parsedMeta.trackers.size.takeIf { it > 0 }?.let { "$it trackers" }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                pickTorrentLauncher.launch(arrayOf("application/x-bittorrent", "application/octet-stream", "*/*"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick .torrent")
                        }
                        OutlinedButton(
                            onClick = {
                                val clean = magnetInput.trim()
                                if (TorrentMagnetParser.isTorrentOrMagnet(clean)) {
                                    val meta = TorrentMagnetParser.parse(clean)
                                    AppSettings.addSavedStream(meta.displayName ?: "Torrent Magnet", clean, "Torrent")
                                    Toast.makeText(context, "Saved magnet link", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Paste a valid magnet:? or .torrent URL", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }

                    Button(
                        onClick = {
                            val clean = magnetInput.trim()
                            val isLocalUri = clean.startsWith("content://", ignoreCase = true) ||
                                clean.startsWith("file://", ignoreCase = true)
                            if (!isLocalUri && !TorrentMagnetParser.isTorrentOrMagnet(clean)) {
                                Toast.makeText(context, "Enter a magnet:?, .torrent link, or pick a .torrent file", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onOpenTorrentLink(clean)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Torrent Files")
                    }

                    if (engineMode != "BUILTIN") {
                        serverStatusMsg?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (engineMode == "BUILTIN") {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("On-Device Sequential Streamer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Paste a magnet link or open a local .torrent file to browse and stream video/audio files directly via localhost sequential piece buffering. Temporary cache is cleared automatically when playback stops.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TorrServer Library", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { refreshTorrList() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isLoadingTorrents) "Loading..." else "Load Server Torrents")
                    }
                }
            }

            items(serverTorrents, key = { it.hash }) { tor ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val firstVideo = tor.files.firstOrNull {
                            it.name.substringAfterLast('.', "").lowercase() in setOf("mp4", "mkv", "avi", "webm", "mov", "m4v", "ts")
                        } ?: tor.files.firstOrNull()
                        if (firstVideo != null) {
                            if (tor.posterUrl.isNotBlank()) {
                                StreamThumbnailStore.registerArtwork(context, firstVideo.streamUrl, tor.posterUrl)
                            }
                            onPlayResolvedStream(
                                firstVideo.streamUrl,
                                firstVideo.name,
                                null,
                                TorrServerClient.authHeaders(torrAuth)
                            )
                        } else {
                            onOpenTorrentLink("magnet:?xt=urn:btih:${tor.hash}")
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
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
                            .size(width = 56.dp, height = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF141820)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (tor.posterUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(tor.posterUrl).crossfade(true).build(),
                                contentDescription = tor.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = Color.White)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tor.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${tor.files.size} file(s) • ${tor.hash.take(10)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onOpenTorrentLink("magnet:?xt=urn:btih:${tor.hash}") }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Browse Files", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        }
        item { Spacer(modifier = Modifier.height(84.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentFilesSheet(
    targetLink: String?,
    onDismiss: () -> Unit,
    onPlayFile: (streamUrl: String, title: String, artworkUrl: String?, headers: Map<String, String>) -> Unit
) {
    val cleanLink = targetLink?.trim().orEmpty()
    if (cleanLink.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engineMode by AppSettings.torrentEngineMode.collectAsState()
    val builtInStatus by MpvxTorrentEngine.status.collectAsState()
    val torrUrl by AppSettings.torrServerUrl.collectAsState()
    val torrAuth by AppSettings.torrServerAuth.collectAsState()
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    val isLocalTorrentUri = cleanLink.startsWith("content://", ignoreCase = true) ||
        cleanLink.startsWith("file://", ignoreCase = true)
    val useBuiltIn = engineMode == "BUILTIN" || isLocalTorrentUri

    var isLoading by remember(cleanLink, useBuiltIn, torrUrl) { mutableStateOf(true) }
    var startingFileIndex by remember(cleanLink, useBuiltIn) { mutableStateOf<Int?>(null) }
    var playbackStarted by remember(cleanLink, useBuiltIn) { mutableStateOf(false) }
    var errorMsg by remember(cleanLink, useBuiltIn, torrUrl) { mutableStateOf<String?>(null) }
    var builtInCatalog by remember(cleanLink, useBuiltIn) { mutableStateOf<BuiltInTorrentCatalog?>(null) }
    var torrentInfo by remember(cleanLink, useBuiltIn, torrUrl) { mutableStateOf<TorrServerTorrentInfo?>(null) }
    var retrySeq by remember { mutableStateOf(0) }

    LaunchedEffect(cleanLink, useBuiltIn, torrUrl, torrAuth, retrySeq) {
        isLoading = true
        startingFileIndex = null
        playbackStarted = false
        errorMsg = null
        builtInCatalog = null
        torrentInfo = null
        if (useBuiltIn) {
            try {
                builtInCatalog = MpvxTorrentEngine.prepareTorrent(context, cleanLink)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                errorMsg = t.message ?: "Unable to resolve torrent metadata"
            }
        } else {
            val meta = TorrentMagnetParser.parse(cleanLink)
            when (val res = TorrServerClient.addOrLoadTorrent(torrUrl, cleanLink, meta.displayName.orEmpty(), auth = torrAuth)) {
                is ServerCallResult.Ok -> torrentInfo = res.data
                is ServerCallResult.Err -> errorMsg = res.message
            }
        }
        isLoading = false
    }

    DisposableEffect(builtInCatalog?.preparationId) {
        val prepId = builtInCatalog?.preparationId
        onDispose {
            if (!prepId.isNullOrBlank() && !playbackStarted) {
                MpvxTorrentEngine.discardPreparation(prepId)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = builtInCatalog?.title?.ifBlank { null }
                            ?: torrentInfo?.title?.ifBlank { null }
                            ?: TorrentMagnetParser.parse(cleanLink).displayName
                            ?: "Torrent Files",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (useBuiltIn) "Built-in On-Device Engine" else "TorrServer • $torrUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            when {
                isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        val loadingLabel = if (useBuiltIn) {
                            when (val st = builtInStatus) {
                                is BuiltInTorrentStatus.Connecting ->
                                    "${st.phase} (${st.peers} peers, ${st.seeds} seeds)"
                                else -> "Resolving torrent metadata on device..."
                            }
                        } else {
                            "Resolving torrent peers & files via TorrServer..."
                        }
                        Text(loadingLabel, style = MaterialTheme.typography.bodySmall)
                    }
                }
                errorMsg != null -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (useBuiltIn) "Built-in torrent metadata failed" else "TorrServer unreachable or failed",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = if (useBuiltIn) {
                                    errorMsg!!
                                } else {
                                    "${errorMsg!!}\nStart TorrServer at $torrUrl or switch to Built-in Engine."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { retrySeq++ }) {
                                    Text("Retry")
                                }
                                if (!isLocalTorrentUri) {
                                    OutlinedButton(onClick = {
                                        AppSettings.setTorrentEngineMode(if (useBuiltIn) "TORRSERVER" else "BUILTIN")
                                        retrySeq++
                                    }) {
                                        Text(if (useBuiltIn) "Use TorrServer" else "Use Built-in Engine")
                                    }
                                }
                            }
                        }
                    }
                }
                useBuiltIn -> {
                    val catalog = builtInCatalog!!
                    if (catalog.files.isEmpty()) {
                        Text("No playable media files found inside this torrent.")
                        Button(onClick = { retrySeq++ }) { Text("Refresh Metadata") }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(catalog.files.size, key = { idx -> val f = catalog.files[idx]; "${f.index}_${f.path}" }) { idx ->
                                val f = catalog.files[idx]
                                val isStartingThis = startingFileIndex == f.index
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = startingFileIndex == null) {
                                            startingFileIndex = f.index
                                            scope.launch {
                                                try {
                                                    val streamUrl = MpvxTorrentEngine.startStream(catalog.preparationId, f.index)
                                                    playbackStarted = true
                                                    onDismiss()
                                                    onPlayFile(streamUrl, f.name, null, emptyMap())
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (t: Throwable) {
                                                    startingFileIndex = null
                                                    errorMsg = t.message ?: "Failed to start local stream"
                                                }
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${Formatter.formatShortFileSize(context, f.sizeBytes)} • ${f.mimeType}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isStartingThis) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val info = torrentInfo!!
                    val hdrs = TorrServerClient.authHeaders(torrAuth)
                    if (info.files.isEmpty()) {
                        Text("No media files found in torrent metadata yet. Try refreshing shortly.")
                        Button(onClick = { retrySeq++ }) { Text("Refresh Metadata") }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(info.files.size, key = { idx -> val file = info.files[idx]; "${idx}_${file.id}_${file.path}" }) { idx ->
                                val f = info.files[idx]
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (info.posterUrl.isNotBlank()) {
                                                StreamThumbnailStore.registerArtwork(context, f.streamUrl, info.posterUrl)
                                            }
                                            onDismiss()
                                            onPlayFile(f.streamUrl, f.name, info.posterUrl.takeIf { it.isNotBlank() }, hdrs)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (f.sizeBytes > 0L) {
                                                Text(
                                                    Formatter.formatShortFileSize(context, f.sizeBytes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                StreamDownloadManager.enqueueDownload(
                                                    context = context,
                                                    url = f.streamUrl,
                                                    title = f.name,
                                                    artworkUrl = info.posterUrl,
                                                    headers = hdrs
                                                )
                                                Toast.makeText(context, "Downloading ${f.name} to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Download File")
                                        }
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CatalogsIptvPane(
    onPlayEntry: (CatalogEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawFeedsJson by AppSettings.catalogFeedsJson.collectAsState()
    val savedFeeds = remember(rawFeedsJson) { CatalogFeedClient.deserializeFeeds(rawFeedsJson) }

    val builtInSampleFeed = remember {
        CatalogFeedSource(
            id = "builtin_open_cinema",
            name = "Open Cinema Showcase",
            url = "",
            feedType = "JSON"
        )
    }
    val builtInSampleEntries = remember {
        listOf(
            CatalogEntry(
                id = "sample_sintel",
                title = "Sintel (Open Movie 1080p)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                category = "Open Cinema",
                posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg"
            ),
            CatalogEntry(
                id = "sample_tears",
                title = "Tears of Steel (Sci-Fi Short)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                category = "Open Cinema",
                posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg"
            ),
            CatalogEntry(
                id = "sample_bbb",
                title = "Big Buck Bunny (Animation)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                category = "Open Cinema",
                posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg"
            )
        )
    }

    var activeFeedId by rememberSaveable { mutableStateOf("builtin_open_cinema") }
    var loadedEntries by remember { mutableStateOf(builtInSampleEntries) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeFeedId, savedFeeds) {
        if (activeFeedId == "builtin_open_cinema") {
            loadedEntries = builtInSampleEntries
            selectedCategory = "All"
            errorText = null
            return@LaunchedEffect
        }
        val target = savedFeeds.firstOrNull { it.id == activeFeedId } ?: return@LaunchedEffect
        isLoading = true
        errorText = null
        when (val res = CatalogFeedClient.fetchFeed(target)) {
            is ServerCallResult.Ok -> {
                loadedEntries = res.data
                selectedCategory = "All"
            }
            is ServerCallResult.Err -> {
                loadedEntries = emptyList()
                errorText = res.message
            }
        }
        isLoading = false
    }

    val categories = remember(loadedEntries) {
        listOf("All") + loadedEntries.map { it.category }.filter { it.isNotBlank() }.distinct().take(24)
    }
    val visibleEntries = remember(loadedEntries, selectedCategory, searchQuery) {
        loadedEntries.filter { entry ->
            (selectedCategory == "All" || entry.category == selectedCategory) &&
                (searchQuery.isBlank() || entry.title.contains(searchQuery, ignoreCase = true))
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = activeFeedId == builtInSampleFeed.id,
                onClick = { activeFeedId = builtInSampleFeed.id },
                leadingIcon = { Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(builtInSampleFeed.name) }
            )
            savedFeeds.forEach { feed ->
                FilterChip(
                    selected = activeFeedId == feed.id,
                    onClick = { activeFeedId = feed.id },
                    leadingIcon = { Icon(Icons.Rounded.LiveTv, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(feed.name) },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove feed",
                            modifier = Modifier
                                .size(15.dp)
                                .clickable {
                                    val updated = savedFeeds.filterNot { it.id == feed.id }
                                    AppSettings.setCatalogFeedsJson(CatalogFeedClient.serializeFeeds(updated))
                                    if (activeFeedId == feed.id) activeFeedId = builtInSampleFeed.id
                                }
                        )
                    }
                )
            }
            OutlinedButton(onClick = { showAddDialog = true }, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add M3U / JSON")
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search channels or catalog items") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (categories.size > 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        when {
            isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            errorText != null -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(visibleEntries, key = { it.id }) { entry ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.posterUrl.isNotBlank()) {
                                        StreamThumbnailStore.registerArtwork(context, entry.url, entry.posterUrl)
                                    }
                                    onPlayEntry(entry)
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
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
                                        .size(width = 74.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF141820)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = entry.posterUrl.takeIf { it.isNotBlank() }
                                        ?: StreamThumbnailStore.resolveThumbnailModel(
                                            context,
                                            runCatching { android.net.Uri.parse(entry.url) }.getOrNull()
                                        )
                                    if (thumb != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = Color.White)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        entry.category.ifBlank { "Stream" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        StreamDownloadManager.enqueueDownload(
                                            context = context,
                                            url = entry.url,
                                            title = entry.title,
                                            artworkUrl = entry.posterUrl,
                                            headers = entry.headers
                                        )
                                        Toast.makeText(context, "Downloading ${entry.title} to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download")
                                }
                                IconButton(
                                    onClick = {
                                        if (entry.posterUrl.isNotBlank()) {
                                            StreamThumbnailStore.registerArtwork(context, entry.url, entry.posterUrl)
                                        }
                                        AppSettings.addSavedStream(entry.title, entry.url)
                                        Toast.makeText(context, "Saved '${entry.title}'", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var feedName by remember { mutableStateOf("") }
        var feedUrl by remember { mutableStateOf("") }
        var feedType by remember { mutableStateOf("M3U") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add IPTV M3U or JSON Catalog") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feedName,
                        onValueChange = { feedName = it },
                        label = { Text("Catalog / Playlist Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = feedUrl,
                        onValueChange = { feedUrl = it },
                        label = { Text("Feed URL (http/https)") },
                        placeholder = { Text("https://example.com/playlist.m3u") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("M3U", "JSON").forEach { tp ->
                            FilterChip(
                                selected = feedType == tp,
                                onClick = { feedType = tp },
                                label = { Text(tp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanUrl = feedUrl.trim()
                        if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                            val newFeed = CatalogFeedSource(
                                id = "feed_${System.currentTimeMillis()}",
                                name = feedName.trim().ifBlank { "Custom Feed" },
                                url = cleanUrl,
                                feedType = feedType
                            )
                            val updated = listOf(newFeed) + savedFeeds
                            AppSettings.setCatalogFeedsJson(CatalogFeedClient.serializeFeeds(updated))
                            activeFeedId = newFeed.id
                            showAddDialog = false
                        } else {
                            Toast.makeText(context, "Enter a valid http(s) URL", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Add Feed")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}
