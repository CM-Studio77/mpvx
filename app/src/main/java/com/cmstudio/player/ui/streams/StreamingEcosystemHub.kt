package com.cmstudio.player.ui.streams

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.torrent.BuiltInTorrentCatalog
import com.cmstudio.player.torrent.BuiltInTorrentFile
import com.cmstudio.player.torrent.BuiltInTorrentStatus
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.torrent.MpvxTorrentRangeMath
import com.cmstudio.player.torrent.PersistedTorrentFile
import com.cmstudio.player.torrent.PersistedTorrentGroup
import com.cmstudio.player.torrent.TorrentArtworkInfo
import com.cmstudio.player.torrent.TorrentGroupStorage
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.servers.CatalogEntry
import com.cmstudio.player.ui.servers.CatalogFeedClient
import com.cmstudio.player.ui.servers.CatalogFeedSource
import com.cmstudio.player.ui.servers.ServerCallResult
import com.cmstudio.player.ui.servers.ShowcaseCatalogStore
import com.cmstudio.player.ui.servers.ShowcaseMediaItem
import com.cmstudio.player.ui.servers.TorrServerClient
import com.cmstudio.player.ui.servers.TorrServerTorrentInfo
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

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
                                val normalized = TorrentMagnetParser.normalizeSource(magnetInput)
                                if (normalized != null) {
                                    val meta = TorrentMagnetParser.parse(normalized)
                                    AppSettings.addSavedStream(meta.displayName ?: "Torrent Magnet", normalized, "Torrent")
                                    Toast.makeText(context, "Saved torrent link", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Paste a valid magnet:?, hash, or .torrent URL", Toast.LENGTH_SHORT).show()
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
                            val normalized = TorrentMagnetParser.normalizeSource(clean)
                            if (!isLocalUri && normalized == null) {
                                Toast.makeText(context, "Enter a magnet:?, info-hash, .torrent link, or pick a .torrent file", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onOpenTorrentLink(normalized ?: clean)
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
        item {
            TorrentGroupsSection(
                onPlayGroupFile = { source, fileIndex ->
                    onOpenTorrentLink("$source#mpvx_file_idx=$fileIndex")
                }
            )
        }
        item { Spacer(modifier = Modifier.height(84.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentFilesSheet(
    targetLink: String?,
    onDismiss: () -> Unit,
    onPlayFile: (streamUrl: String, title: String, artworkUrl: String?, headers: Map<String, String>) -> Unit,
    preselectedFileIndex: Int? = null,
    autoPlaySingleFile: Boolean = true
) {
    val rawTarget = targetLink?.trim().orEmpty()
    if (rawTarget.isEmpty()) return

    val inlineIdx = rawTarget.substringAfter("#mpvx_file_idx=", "").toIntOrNull()
    val cleanTargetWithoutFragment = rawTarget.substringBefore("#mpvx_file_idx=").trim()
    val normalizedTarget = remember(cleanTargetWithoutFragment) {
        TorrentMagnetParser.normalizeSource(cleanTargetWithoutFragment) ?: cleanTargetWithoutFragment
    }
    val effectivePreselectedIndex = preselectedFileIndex
        ?: inlineIdx
        ?: remember(normalizedTarget) { TorrentMagnetParser.parse(normalizedTarget).fileIndex }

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

    val isLocalTorrentUri = normalizedTarget.startsWith("content://", ignoreCase = true) ||
        normalizedTarget.startsWith("file://", ignoreCase = true)
    val useBuiltIn = engineMode == "BUILTIN" || isLocalTorrentUri

    var isLoading by remember(normalizedTarget, useBuiltIn, torrUrl) { mutableStateOf(true) }
    var startingFileIndex by remember(normalizedTarget, useBuiltIn) { mutableStateOf<Int?>(null) }
    var playbackStarted by remember(normalizedTarget, useBuiltIn) { mutableStateOf(false) }
    var errorMsg by remember(normalizedTarget, useBuiltIn, torrUrl) { mutableStateOf<String?>(null) }
    var builtInCatalog by remember(normalizedTarget, useBuiltIn) { mutableStateOf<BuiltInTorrentCatalog?>(null) }
    var torrentInfo by remember(normalizedTarget, useBuiltIn, torrUrl) { mutableStateOf<TorrServerTorrentInfo?>(null) }
    var artwork by remember(normalizedTarget, useBuiltIn) { mutableStateOf<TorrentArtworkInfo?>(null) }
    var isLookingUpArtwork by remember(normalizedTarget, useBuiltIn) { mutableStateOf(false) }
    var retrySeq by remember { mutableStateOf(0) }

    fun launchBuiltInFile(catalog: BuiltInTorrentCatalog, file: BuiltInTorrentFile) {
        if (startingFileIndex != null || playbackStarted) return
        startingFileIndex = file.index
        scope.launch {
            try {
                val streamUrl = MpvxTorrentEngine.startStream(catalog.preparationId, file.index)
                playbackStarted = true
                artwork?.posterUrl?.takeIf { it.isNotBlank() }?.let { poster ->
                    StreamThumbnailStore.registerArtwork(context, streamUrl, poster)
                }
                onDismiss()
                onPlayFile(streamUrl, file.name, artwork?.posterUrl, emptyMap())
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                startingFileIndex = null
                errorMsg = t.message ?: "Failed to start local torrent stream"
            }
        }
    }

    LaunchedEffect(normalizedTarget, useBuiltIn, torrUrl, torrAuth, retrySeq) {
        isLoading = true
        startingFileIndex = null
        playbackStarted = false
        errorMsg = null
        builtInCatalog = null
        torrentInfo = null
        artwork = null
        isLookingUpArtwork = false
        if (useBuiltIn) {
            try {
                val resolved = MpvxTorrentEngine.prepareTorrent(context, normalizedTarget)
                builtInCatalog = resolved
                val cleanTitle = TorrentGroupStorage.prettyTorrentTitle(resolved.title)
                artwork = TorrentArtworkInfo(
                    title = cleanTitle,
                    releaseYear = TorrentGroupStorage.extractYearHint(resolved.title)
                )
                AppSettings.recordResolvedTorrentGroup(
                    canonicalSourceUri = resolved.source,
                    infoHash = resolved.infoHash,
                    rawTitle = resolved.title,
                    files = resolved.files
                )
                val targetFile = effectivePreselectedIndex?.let { idx ->
                    resolved.files.firstOrNull { it.index == idx }
                } ?: if (autoPlaySingleFile && resolved.files.size == 1) resolved.files.single() else null

                if (targetFile != null) {
                    isLoading = false
                    launchBuiltInFile(resolved, targetFile)
                    return@LaunchedEffect
                }

                // Multi-file torrent: look up poster, backdrop, and synopsis cleanly
                isLoading = false
                if (cleanTitle.length >= 3) {
                    isLookingUpArtwork = true
                    val matches = runCatching {
                        OnlineSubtitleClient.searchMediaCatalog(
                            cleanTitle = cleanTitle,
                            preferredYear = TorrentGroupStorage.extractYearHint(resolved.title)?.toIntOrNull(),
                            isSeriesHint = resolved.files.size > 1
                        )
                    }.getOrDefault(emptyList())
                    val best = matches.firstOrNull()
                    if (best != null) {
                        val updatedArt = TorrentArtworkInfo(
                            title = cleanTitle.ifBlank { best.title },
                            description = best.overview,
                            posterUrl = best.posterUrl,
                            backdropUrl = best.backdropUrl ?: best.posterUrl,
                            releaseYear = best.year.takeIf { it.isNotBlank() },
                            mediaType = best.mediaType
                        )
                        artwork = updatedArt
                        AppSettings.updateTorrentGroupArtwork(
                            groupIdOrHash = resolved.infoHash,
                            posterUrl = best.posterUrl,
                            backdropUrl = best.backdropUrl ?: best.posterUrl
                        )
                    }
                    isLookingUpArtwork = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                errorMsg = t.message ?: "Unable to resolve torrent metadata"
                isLoading = false
            }
        } else {
            val meta = TorrentMagnetParser.parse(normalizedTarget)
            when (val res = TorrServerClient.addOrLoadTorrent(torrUrl, normalizedTarget, meta.displayName.orEmpty(), auth = torrAuth)) {
                is ServerCallResult.Ok -> {
                    val info = res.data
                    torrentInfo = info
                    val cleanTitle = TorrentGroupStorage.prettyTorrentTitle(info.title.ifBlank { meta.displayName ?: "Torrent" })
                    artwork = TorrentArtworkInfo(
                        title = cleanTitle,
                        posterUrl = info.posterUrl.takeIf { it.isNotBlank() },
                        backdropUrl = info.posterUrl.takeIf { it.isNotBlank() }
                    )
                    val builtFiles = info.files.mapIndexed { idx, tf ->
                        BuiltInTorrentFile(
                            index = tf.id.takeIf { it > 0 } ?: idx,
                            path = tf.path.ifBlank { tf.name },
                            name = tf.name,
                            sizeBytes = tf.sizeBytes,
                            mimeType = MpvxTorrentRangeMath.inferMimeType(tf.name) ?: "video/mp4"
                        )
                    }
                    AppSettings.recordResolvedTorrentGroup(
                        canonicalSourceUri = normalizedTarget,
                        infoHash = info.hash.ifBlank { meta.infoHash },
                        rawTitle = info.title,
                        files = builtFiles,
                        posterUrl = info.posterUrl.takeIf { it.isNotBlank() }
                    )
                    val hdrs = TorrServerClient.authHeaders(torrAuth)
                    val directTarget = effectivePreselectedIndex?.let { idx ->
                        info.files.firstOrNull { it.id == idx }
                    } ?: if (autoPlaySingleFile && info.files.size == 1) info.files.single() else null
                    if (directTarget != null) {
                        if (info.posterUrl.isNotBlank()) {
                            StreamThumbnailStore.registerArtwork(context, directTarget.streamUrl, info.posterUrl)
                        }
                        isLoading = false
                        onDismiss()
                        onPlayFile(directTarget.streamUrl, directTarget.name, info.posterUrl.takeIf { it.isNotBlank() }, hdrs)
                        return@LaunchedEffect
                    }
                }
                is ServerCallResult.Err -> errorMsg = res.message
            }
            isLoading = false
        }
    }

    DisposableEffect(builtInCatalog?.preparationId) {
        val prepId = builtInCatalog?.preparationId
        onDispose {
            if (!prepId.isNullOrBlank() && !playbackStarted) {
                MpvxTorrentEngine.discardPreparation(prepId)
            }
        }
    }

    val cinemaBg = Color(0xFF07090D)
    val cinemaCard = Color(0xFF10141D)
    val cinemaBorder = Color(0x1FFFFFFF)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cinemaBg,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cinemaBg)
                .navigationBarsPadding()
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = builtInCatalog?.title?.ifBlank { null }
                                ?: TorrentMagnetParser.parse(normalizedTarget).displayName
                                ?: "Preparing Torrent Stream",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val loadingLabel = if (useBuiltIn) {
                            when (val st = builtInStatus) {
                                is BuiltInTorrentStatus.Connecting ->
                                    "${st.phase} (${st.peers} peers, ${st.seeds} seeds)"
                                else -> "Resolving torrent metadata on device..."
                            }
                        } else {
                            "Resolving torrent peers & files via TorrServer..."
                        }
                        Text(
                            text = loadingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = Color.White.copy(alpha = 0.72f))
                        }
                    }
                }
                errorMsg != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (useBuiltIn) "Couldn't Open Torrent" else "TorrServer Unreachable",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x28FF5252),
                            border = BorderStroke(1.dp, Color(0x40FF5252)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (useBuiltIn) errorMsg!! else "${errorMsg!!}\nCheck TorrServer at $torrUrl or switch to Built-in P2P Engine.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFFFB4AB),
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = { retrySeq++ }, shape = RoundedCornerShape(14.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            if (!isLocalTorrentUri) {
                                OutlinedButton(
                                    onClick = {
                                        AppSettings.setTorrentEngineMode(if (useBuiltIn) "TORRSERVER" else "BUILTIN")
                                        retrySeq++
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(if (useBuiltIn) "Use TorrServer" else "Use Built-in Engine")
                                }
                            }
                        }
                    }
                }
                useBuiltIn -> {
                    val catalog = builtInCatalog ?: return@Box
                    val art = artwork ?: TorrentArtworkInfo(title = TorrentGroupStorage.prettyTorrentTitle(catalog.title))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 640.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            TorrentCinemaHeroHeader(
                                title = art.title,
                                rawName = catalog.title,
                                posterUrl = art.posterUrl,
                                backdropUrl = art.backdropUrl ?: art.posterUrl,
                                releaseYear = art.releaseYear,
                                mediaType = art.mediaType,
                                fileCount = catalog.files.size,
                                description = art.description,
                                isLookingUpArtwork = isLookingUpArtwork,
                                engineLabel = "Built-in P2P Engine",
                                onDismiss = onDismiss
                            )
                        }
                        if (catalog.files.isEmpty()) {
                            item {
                                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("No playable media files found inside this torrent.", color = Color.White)
                                    Button(onClick = { retrySeq++ }) { Text("Refresh Metadata") }
                                }
                            }
                        } else {
                            item {
                                Text(
                                    text = "Choose File to Play",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
                                )
                            }
                            items(catalog.files.size, key = { idx -> val f = catalog.files[idx]; "${f.index}_${f.path}" }) { idx ->
                                val f = catalog.files[idx]
                                val episodeBadge = remember(f.name, f.path) {
                                    TorrentGroupStorage.extractSeasonEpisodeBadge(f.name, f.path)
                                }
                                TorrentCinemaFileRow(
                                    indexNumber = idx + 1,
                                    episodeBadge = episodeBadge,
                                    title = f.name,
                                    subPath = f.path.takeIf { it != f.name && it.isNotBlank() },
                                    sizeText = TorrentGroupStorage.formatBytes(f.sizeBytes),
                                    formatBadge = f.name.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.length in 2..5 },
                                    isStarting = startingFileIndex == f.index,
                                    enabled = startingFileIndex == null,
                                    cardColor = cinemaCard,
                                    borderColor = cinemaBorder,
                                    onClick = { launchBuiltInFile(catalog, f) }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
                else -> {
                    val info = torrentInfo ?: return@Box
                    val hdrs = TorrServerClient.authHeaders(torrAuth)
                    val art = artwork ?: TorrentArtworkInfo(
                        title = TorrentGroupStorage.prettyTorrentTitle(info.title.ifBlank { "Torrent" }),
                        posterUrl = info.posterUrl.takeIf { it.isNotBlank() }
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 640.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            TorrentCinemaHeroHeader(
                                title = art.title,
                                rawName = info.title,
                                posterUrl = art.posterUrl,
                                backdropUrl = art.backdropUrl ?: art.posterUrl,
                                releaseYear = art.releaseYear,
                                mediaType = art.mediaType,
                                fileCount = info.files.size,
                                description = art.description,
                                isLookingUpArtwork = false,
                                engineLabel = "TorrServer",
                                onDismiss = onDismiss
                            )
                        }
                        if (info.files.isEmpty()) {
                            item {
                                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("No media files found in torrent metadata yet.", color = Color.White)
                                    Button(onClick = { retrySeq++ }) { Text("Refresh Metadata") }
                                }
                            }
                        } else {
                            item {
                                Text(
                                    text = "Choose File to Play",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
                                )
                            }
                            items(info.files.size, key = { idx -> val file = info.files[idx]; "${idx}_${file.id}_${file.path}" }) { idx ->
                                val f = info.files[idx]
                                val episodeBadge = remember(f.name, f.path) {
                                    TorrentGroupStorage.extractSeasonEpisodeBadge(f.name, f.path)
                                }
                                TorrentCinemaFileRow(
                                    indexNumber = idx + 1,
                                    episodeBadge = episodeBadge,
                                    title = f.name,
                                    subPath = f.path.takeIf { it != f.name && it.isNotBlank() },
                                    sizeText = TorrentGroupStorage.formatBytes(f.sizeBytes),
                                    formatBadge = f.name.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.length in 2..5 },
                                    isStarting = false,
                                    enabled = true,
                                    cardColor = cinemaCard,
                                    borderColor = cinemaBorder,
                                    onDownloadClick = {
                                        StreamDownloadManager.enqueueDownload(
                                            context = context,
                                            url = f.streamUrl,
                                            title = f.name,
                                            artworkUrl = info.posterUrl,
                                            headers = hdrs
                                        )
                                        Toast.makeText(context, "Downloading ${f.name} to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                    },
                                    onClick = {
                                        if (info.posterUrl.isNotBlank()) {
                                            StreamThumbnailStore.registerArtwork(context, f.streamUrl, info.posterUrl)
                                        }
                                        onDismiss()
                                        onPlayFile(f.streamUrl, f.name, info.posterUrl.takeIf { it.isNotBlank() }, hdrs)
                                    }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TorrentCinemaHeroHeader(
    title: String,
    rawName: String,
    posterUrl: String?,
    backdropUrl: String?,
    releaseYear: String?,
    mediaType: String?,
    fileCount: Int,
    description: String?,
    isLookingUpArtwork: Boolean,
    engineLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cinemaBg = Color(0xFF07090D)
    Box(modifier = Modifier.fillMaxWidth()) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(backdropUrl).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                alpha = 0.30f
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            cinemaBg.copy(alpha = 0.78f),
                            cinemaBg
                        )
                    )
                )
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.85f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    modifier = Modifier
                        .width(86.dp)
                        .aspectRatio(2f / 3f),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141822),
                    border = BorderStroke(1.dp, Color(0x28FFFFFF))
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(posterUrl).crossfade(true).build(),
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title.ifBlank { rawName },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mediaType?.takeIf { it.isNotBlank() }?.let { kind ->
                            TorrentHeroPill(
                                text = kind.uppercase(java.util.Locale.ROOT),
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        releaseYear?.takeIf { it.isNotBlank() }?.let { yr ->
                            TorrentHeroPill(text = yr)
                        }
                        TorrentHeroPill(text = if (fileCount == 1) "1 playable file" else "$fileCount playable files")
                        TorrentHeroPill(text = engineLabel)
                    }
                }
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.74f),
                    lineHeight = 19.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (isLookingUpArtwork) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Fetching poster & overview...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TorrentHeroPill(
    text: String,
    containerColor: Color = Color(0x14FFFFFF),
    contentColor: Color = Color.White.copy(alpha = 0.85f)
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, Color(0x1EFFFFFF))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TorrentCinemaFileRow(
    indexNumber: Int,
    episodeBadge: String?,
    title: String,
    subPath: String?,
    sizeText: String,
    formatBadge: String?,
    isStarting: Boolean,
    enabled: Boolean,
    cardColor: Color,
    borderColor: Color,
    onDownloadClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (episodeBadge != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color(0x14FFFFFF),
                modifier = Modifier.defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = episodeBadge ?: "$indexNumber",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (episodeBadge != null) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.88f)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                subPath?.let { path ->
                    Text(
                        text = path,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (sizeText.isNotEmpty()) {
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    formatBadge?.let { fmt ->
                        Text(
                            text = fmt,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            onDownloadClick?.let { dl ->
                IconButton(onClick = dl) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download File", tint = Color.White.copy(alpha = 0.78f))
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isStarting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TorrentGroupsSection(
    searchQuery: String = "",
    onPlayGroupFile: (canonicalSourceUri: String, fileIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val torrentGroups by AppSettings.torrentGroups.collectAsState()
    val filteredGroups = remember(torrentGroups, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) torrentGroups else {
            torrentGroups.filter { grp ->
                grp.title.contains(q, ignoreCase = true) ||
                    grp.infoHash.orEmpty().contains(q, ignoreCase = true) ||
                    grp.files.any { it.fileName.contains(q, ignoreCase = true) || it.filePath.orEmpty().contains(q, ignoreCase = true) }
            }
        }
    }
    if (filteredGroups.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Torrent Files (${filteredGroups.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Tap to expand episodes",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        filteredGroups.forEach { group ->
            TorrentGroupCard(
                group = group,
                forceExpanded = searchQuery.isNotBlank(),
                onPlayFile = { file -> onPlayGroupFile(file.canonicalSourceUri, file.fileIndex) },
                onDeleteFile = { key -> AppSettings.removeTorrentGroupFile(key) },
                onDeleteGroup = { AppSettings.removeTorrentGroup(group.id) }
            )
        }
    }
}

@Composable
fun TorrentGroupCard(
    group: PersistedTorrentGroup,
    forceExpanded: Boolean = false,
    onPlayFile: (PersistedTorrentFile) -> Unit,
    onDeleteFile: (String) -> Unit,
    onDeleteGroup: () -> Unit
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(group.id) { mutableStateOf(false) }
    val showFiles = forceExpanded || expanded
    val countLabel = if (group.files.size == 1) "1 file" else "${group.files.size} files"
    val totalSize = TorrentGroupStorage.formatBytes(group.totalSizeBytes)
    val subtitle = if (totalSize.isNotEmpty()) "$countLabel · $totalSize" else countLabel

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !forceExpanded) { expanded = !expanded }
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!group.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(group.posterUrl).crossfade(true).build(),
                            contentDescription = group.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDeleteGroup) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete torrent group",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    enabled = !forceExpanded
                ) {
                    Icon(
                        imageVector = if (showFiles) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showFiles) "Collapse torrent group" else "Expand torrent group"
                    )
                }
            }

            if (showFiles) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                group.files.forEachIndexed { idx, file ->
                    TorrentGroupFileRow(
                        file = file,
                        onPlay = { onPlayFile(file) },
                        onDelete = { onDeleteFile(file.stableKey) }
                    )
                    if (idx < group.files.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 52.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TorrentGroupFileRow(
    file: PersistedTorrentFile,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val epBadge = remember(file.fileName, file.filePath) {
        TorrentGroupStorage.extractSeasonEpisodeBadge(file.fileName, file.filePath.orEmpty())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                epBadge?.let { ep ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = ep,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            file.filePath?.takeIf { it != file.fileName }?.let { sub ->
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val sizeLabel = TorrentGroupStorage.formatBytes(file.fileSizeBytes)
            if (sizeLabel.isNotEmpty()) {
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove file",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "Play torrent file",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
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

/**
 * Full-width Hero Carousel Banner + Categorized Shelves (Hollywood, Bollywood, South Cinema, Sci-Fi, Animation)
 * with Poster cards, ratings, quality tags, and interactive details modal sheet.
 * Used by both Torrent Showcase Hub and Demo/Connected Jellyfin Showcase.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShowcaseHeroCatalogBrowser(
    items: List<ShowcaseMediaItem>,
    sourceBadge: String,
    onPlayItem: (ShowcaseMediaItem) -> Unit,
    onOpenSetup: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var heroIndex by rememberSaveable { mutableStateOf(0) }
    var selectedDetailItem by remember { mutableStateOf<ShowcaseMediaItem?>(null) }

    val orderedCategories = remember(items) {
        val preferred = listOf("Hollywood", "Bollywood", "South Cinema", "Sci-Fi & Action", "Animation")
        val found = items.map { it.category }.filter { it.isNotBlank() }.distinct()
        listOf("All") + preferred.filter { it in found } + found.filterNot { it in preferred }
    }
    val heroItems = remember(items) {
        items.filter { it.featured }.ifEmpty { items.take(3) }
    }
    val activeHero = heroItems.getOrNull(heroIndex.coerceIn(0, (heroItems.size - 1).coerceAtLeast(0)))

    val filteredItems = remember(items, selectedCategory, searchQuery) {
        items.filter { entry ->
            val catMatch = selectedCategory == "All" || entry.category.equals(selectedCategory, ignoreCase = true)
            val qMatch = searchQuery.isBlank() ||
                entry.title.contains(searchQuery, ignoreCase = true) ||
                entry.genres.any { it.contains(searchQuery, ignoreCase = true) } ||
                entry.category.contains(searchQuery, ignoreCase = true) ||
                entry.description.contains(searchQuery, ignoreCase = true)
            catMatch && qMatch
        }
    }

    if (items.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Text("No Catalog Entries Configured", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Open Setup to connect a custom JSON/Addon catalog URL or load the editable Demo Showcase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onOpenSetup != null) {
                    Button(onClick = onOpenSetup) { Text("Open Setup") }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "showcase_search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search movies, genres, Hindi, South, 4K...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (searchQuery.isBlank() && selectedCategory == "All" && activeHero != null) {
            item(key = "showcase_hero_${activeHero.id}") {
                Surface(
                    onClick = { selectedDetailItem = activeHero },
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF0E131D),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(activeHero.backdropUrl.ifBlank { activeHero.posterUrl })
                                .crossfade(true)
                                .build(),
                            contentDescription = activeHero.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x33070A10),
                                            Color(0x99070A10),
                                            Color(0xF2070A10)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                    Text(
                                        text = sourceBadge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (activeHero.quality.isNotBlank()) {
                                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.58f)) {
                                        Text(
                                            text = activeHero.quality,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (heroItems.size > 1) {
                                Surface(
                                    onClick = { heroIndex = (heroIndex + 1) % heroItems.size },
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = "Next Spotlight (${(heroIndex % heroItems.size) + 1}/${heroItems.size})",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = activeHero.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaLine = listOfNotNull(
                                activeHero.category.takeIf { it.isNotBlank() },
                                activeHero.year.takeIf { it > 0 }?.toString(),
                                activeHero.rating.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" },
                                activeHero.durationText.takeIf { it.isNotBlank() },
                                activeHero.language.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            Text(
                                text = metaLine,
                                fontSize = 11.5.sp,
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeHero.description.isNotBlank()) {
                                Text(
                                    text = activeHero.description,
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Button(
                                    onClick = { onPlayItem(activeHero) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stream Now", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { selectedDetailItem = activeHero },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Details", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "showcase_category_chips") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(orderedCategories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (selectedCategory == "All" && searchQuery.isBlank()) {
            val sectionCategories = orderedCategories.drop(1)
            items(sectionCategories, key = { "sec_$it" }) { cat ->
                val catItems = remember(items, cat) { items.filter { it.category == cat } }
                if (catItems.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { selectedCategory = cat },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("See All (${catItems.size})")
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(catItems, key = { it.id }) { entry ->
                                Surface(
                                    onClick = { selectedDetailItem = entry },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    modifier = Modifier.width(142.dp)
                                ) {
                                    Column {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.74f)
                                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                .background(Color(0xFF141822))
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(entry.posterUrl.ifBlank { entry.backdropUrl })
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = entry.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (entry.rating > 0.0) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color.Black.copy(alpha = 0.72f),
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(11.dp))
                                                        Text(
                                                            text = String.format(java.util.Locale.US, "%.1f", entry.rating),
                                                            color = Color.White,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(6.dp)
                                            ) {
                                                Text(
                                                    text = entry.quality.substringBefore("•").trim(),
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sub = listOfNotNull(
                                                entry.year.takeIf { it > 0 }?.toString(),
                                                entry.language.substringBefore("•").trim().takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedDetailItem = entry },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 72.dp, height = 100.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF141822))
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(entry.posterUrl.ifBlank { entry.backdropUrl })
                                    .crossfade(true)
                                    .build(),
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = listOfNotNull(
                                    entry.category,
                                    entry.year.takeIf { it > 0 }?.toString(),
                                    entry.rating.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" },
                                    entry.quality.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.genres.isNotEmpty()) {
                                Text(
                                    text = entry.genres.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (entry.description.isNotBlank()) {
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { onPlayItem(entry) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    selectedDetailItem?.let { detail ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedDetailItem = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(detail.posterUrl.ifBlank { detail.backdropUrl })
                            .crossfade(true)
                            .build(),
                        contentDescription = detail.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 88.dp, height = 124.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(detail.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = listOfNotNull(
                                detail.category,
                                detail.year.takeIf { it > 0 }?.toString(),
                                detail.rating.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (detail.quality.isNotBlank()) {
                            Text(detail.quality, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        if (detail.genres.isNotEmpty()) {
                            Text(detail.genres.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (detail.language.isNotBlank()) {
                            Text("Audio: ${detail.language}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (detail.description.isNotBlank()) {
                    Text(detail.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            selectedDetailItem = null
                            onPlayItem(detail)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stream Now", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (detail.streamUrl.startsWith("http", ignoreCase = true)) {
                                StreamDownloadManager.enqueueDownload(
                                    context = context,
                                    url = detail.streamUrl,
                                    title = detail.title,
                                    artworkUrl = detail.posterUrl
                                )
                                Toast.makeText(context, "Downloading ${detail.title}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Resolve stream inside Torrent Files sheet first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download")
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/**
 * Dedicated two-stage Torrent Hub tab:
 * 1. Torrent & Stream Setup page (Engine choice, TorrServer/Addon URL, editable Demo loader)
 * 2. Configured Stream Hub with Discover (Hero + Hollywood/Bollywood/South Cinema shelves) & Direct Magnet/Torrent Stream.
 */
@Composable
fun TorrentHubScreen(
    onOpenTorrentLink: (String) -> Unit,
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setupDone by AppSettings.torrentSetupCompleted.collectAsState()
    val engineMode by AppSettings.torrentEngineMode.collectAsState()
    val torrUrl by AppSettings.torrServerUrl.collectAsState()
    val torrAuth by AppSettings.torrServerAuth.collectAsState()
    val feedUrl by AppSettings.torrentCatalogFeedUrl.collectAsState()
    val showcaseJson by AppSettings.torrentShowcaseJson.collectAsState()

    // 0 = Discover (Hero & Categories), 1 = Stream (Magnet / .torrent / TorrServer), 2 = Setup
    var activeSection by rememberSaveable(setupDone) { mutableStateOf(if (setupDone) 0 else 2) }
    var torrUrlDraft by remember(torrUrl) { mutableStateOf(torrUrl) }
    var torrAuthDraft by remember(torrAuth) { mutableStateOf(torrAuth) }
    var feedUrlDraft by remember(feedUrl) { mutableStateOf(feedUrl) }

    var remoteCatalogItems by remember { mutableStateOf<List<ShowcaseMediaItem>>(emptyList()) }
    var isFetchingFeed by remember { mutableStateOf(false) }

    LaunchedEffect(feedUrl) {
        if (feedUrl.startsWith("http://", true) || feedUrl.startsWith("https://", true)) {
            isFetchingFeed = true
            when (val res = CatalogFeedClient.fetchFeed(CatalogFeedSource("custom_torrent_feed", "Catalog", feedUrl, "JSON"))) {
                is ServerCallResult.Ok -> {
                    remoteCatalogItems = res.data.mapIndexed { idx, e ->
                        ShowcaseMediaItem(
                            id = e.id.ifBlank { "remote_$idx" },
                            title = e.title,
                            category = e.category.ifBlank { "Catalog" },
                            quality = "Stream",
                            language = "Online",
                            posterUrl = e.posterUrl,
                            backdropUrl = e.posterUrl,
                            streamUrl = e.url,
                            featured = idx == 0
                        )
                    }
                }
                is ServerCallResult.Err -> remoteCatalogItems = emptyList()
            }
            isFetchingFeed = false
        } else {
            remoteCatalogItems = emptyList()
        }
    }

    val showcaseItems = remember(showcaseJson) { ShowcaseCatalogStore.parseJson(showcaseJson) }
    val activeCatalogItems = if (feedUrl.isNotBlank() && remoteCatalogItems.isNotEmpty()) remoteCatalogItems else showcaseItems
    val sourceBadge = if (feedUrl.isNotBlank() && remoteCatalogItems.isNotEmpty()) "CUSTOM CATALOG" else "DEMO SHOWCASE"

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Torrent & Stream Hub", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (!setupDone) "Setup required to launch catalog & streamer" else if (engineMode == "BUILTIN") "On-Device BitTorrent Engine • Catalog Ready" else "TorrServer • $torrUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { activeSection = if (activeSection == 2) 0 else 2 },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (activeSection == 2) "Back" else "Setup")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeSection == 0,
                onClick = { activeSection = 0 },
                label = { Text("Discover & Categories") }
            )
            FilterChip(
                selected = activeSection == 1,
                onClick = { activeSection = 1 },
                label = { Text("Stream Magnet / File") }
            )
            FilterChip(
                selected = activeSection == 2,
                onClick = { activeSection = 2 },
                label = { Text("Setup") }
            )
        }

        when (activeSection) {
            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Torrent & Catalog Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Choose your streaming backend and optionally connect a JSON/Addon catalog feed, or load the editable Demo Showcase.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("1. Torrent Engine Mode", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = engineMode == "BUILTIN",
                                        onClick = { AppSettings.setTorrentEngineMode("BUILTIN") },
                                        label = { Text("Built-in P2P Engine") }
                                    )
                                    FilterChip(
                                        selected = engineMode == "TORRSERVER",
                                        onClick = { AppSettings.setTorrentEngineMode("TORRSERVER") },
                                        label = { Text("TorrServer Relay") }
                                    )
                                }
                                if (engineMode == "TORRSERVER") {
                                    OutlinedTextField(
                                        value = torrUrlDraft,
                                        onValueChange = { torrUrlDraft = it },
                                        label = { Text("TorrServer URL") },
                                        placeholder = { Text("http://192.168.1.50:8090") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = torrAuthDraft,
                                        onValueChange = { torrAuthDraft = it },
                                        label = { Text("Basic Auth (optional user:pass)") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                HorizontalDivider()
                                Text("2. Catalog / Addon Feed URL (Optional)", fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(
                                    value = feedUrlDraft,
                                    onValueChange = { feedUrlDraft = it },
                                    label = { Text("JSON / Addon Catalog URL") },
                                    placeholder = { Text("https://example.com/catalog.json") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            AppSettings.loadDefaultDemoShowcase(context)
                                            feedUrlDraft = ""
                                            AppSettings.setTorrentCatalogFeedUrl("")
                                            Toast.makeText(context, "Demo Showcase loaded into preferences", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Load Demo Showcase") }
                                    OutlinedButton(
                                        onClick = {
                                            AppSettings.setTorrentShowcaseJson("[]")
                                            AppSettings.setTorrentCatalogFeedUrl("")
                                            feedUrlDraft = ""
                                            Toast.makeText(context, "Showcase cleared", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Clear Demo") }
                                }
                                Button(
                                    onClick = {
                                        AppSettings.setTorrServerUrl(torrUrlDraft)
                                        AppSettings.setTorrServerAuth(torrAuthDraft)
                                        AppSettings.setTorrentCatalogFeedUrl(feedUrlDraft)
                                        AppSettings.setTorrentSetupCompleted(true)
                                        activeSection = 0
                                        Toast.makeText(context, "Torrent setup saved", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Save Setup & Open Stream Hub", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                TorrentMagnetPane(
                    initialMagnetLink = "",
                    onOpenTorrentLink = onOpenTorrentLink,
                    onPlayResolvedStream = onPlayResolvedStream,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                if (isFetchingFeed) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    ShowcaseHeroCatalogBrowser(
                        items = activeCatalogItems,
                        sourceBadge = sourceBadge,
                        onPlayItem = { entry ->
                            if (TorrentMagnetParser.isTorrentOrMagnet(entry.streamUrl)) {
                                onOpenTorrentLink(entry.streamUrl)
                            } else if (entry.streamUrl.isNotBlank()) {
                                if (entry.posterUrl.isNotBlank()) {
                                    StreamThumbnailStore.registerArtwork(context, entry.streamUrl, entry.posterUrl)
                                }
                                onPlayResolvedStream(entry.streamUrl, entry.title, null, emptyMap())
                            } else {
                                Toast.makeText(context, "No stream URL attached to item", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenSetup = { activeSection = 2 },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
