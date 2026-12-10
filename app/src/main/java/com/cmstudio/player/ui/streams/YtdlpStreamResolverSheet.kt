package com.cmstudio.player.ui.streams

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ytdlp.YtdlpFormatOption
import com.cmstudio.player.ytdlp.YtdlpManager
import com.cmstudio.player.ytdlp.YtdlpPlaylistResult
import com.cmstudio.player.ytdlp.YtdlpResolvedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YtdlpStreamResolverSheet(
    targetUrl: String?,
    customTitle: String = "",
    onDismiss: () -> Unit,
    onPlayResolved: (videoUrl: String, title: String?, extraAudioUrl: String?, httpHeaders: Map<String, String>) -> Unit,
    onPlayPlaylist: (urls: List<String>, titles: List<String>, startIndex: Int) -> Unit = { urls, titles, idx ->
        urls.getOrNull(idx)?.let { url ->
            onPlayResolved(url, titles.getOrNull(idx), null, emptyMap())
        }
    }
) {
    val cleanUrl = targetUrl?.trim().orEmpty()
    if (cleanUrl.isEmpty()) return

    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val ytdlMaxHeight by AppSettings.ytdlMaxHeight.collectAsState()
    val ytdlCookiesPath by AppSettings.ytdlCookiesPath.collectAsState()
    val ytdlCustomUa by AppSettings.ytdlCustomUserAgent.collectAsState()
    val ytdlCustomReferer by AppSettings.ytdlCustomReferer.collectAsState()

    var extractionSeq by remember(cleanUrl) { mutableIntStateOf(0) }
    var isLoading by remember(cleanUrl) { mutableStateOf(true) }
    var resolvedMedia by remember(cleanUrl) { mutableStateOf<YtdlpResolvedMedia?>(null) }
    var errorMessage by remember(cleanUrl) { mutableStateOf<String?>(null) }
    var selectedFormat by remember(cleanUrl) { mutableStateOf<YtdlpFormatOption?>(null) }

    var showAuthHeadersPanel by remember { mutableStateOf(false) }
    var cookiesInput by remember(ytdlCookiesPath) { mutableStateOf(ytdlCookiesPath) }
    var uaInput by remember(ytdlCustomUa) { mutableStateOf(ytdlCustomUa) }
    var refererInput by remember(ytdlCustomReferer) { mutableStateOf(ytdlCustomReferer) }

    val looksLikePlaylist = remember(cleanUrl) { YtdlpManager.isPlaylistUrl(cleanUrl) }
    var showPlaylistMode by remember(cleanUrl) { mutableStateOf(false) }
    var isLoadingPlaylist by remember(cleanUrl) { mutableStateOf(false) }
    var playlistResult by remember(cleanUrl) { mutableStateOf<YtdlpPlaylistResult?>(null) }
    var playlistError by remember(cleanUrl) { mutableStateOf<String?>(null) }

    var isUpdatingYtdl by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var bookmarked by remember(cleanUrl) { mutableStateOf(false) }

    LaunchedEffect(cleanUrl, extractionSeq) {
        isLoading = true
        errorMessage = null
        val res = YtdlpManager.extractMediaFormats(
            context = appContext,
            url = cleanUrl,
            cookiesPath = ytdlCookiesPath,
            userAgent = ytdlCustomUa,
            referer = ytdlCustomReferer
        )
        isLoading = false
        res.onSuccess { media ->
            resolvedMedia = media
            val cap = if (ytdlMaxHeight > 0) ytdlMaxHeight else Int.MAX_VALUE
            val autoBest = if (ytdlMaxHeight == 0) {
                media.formats.firstOrNull { it.isAudioOnly } ?: media.formats.firstOrNull()
            } else {
                media.formats.firstOrNull { !it.isAudioOnly && (it.height <= 0 || it.height <= cap) }
                    ?: media.formats.firstOrNull()
            }
            selectedFormat = autoBest
        }.onFailure { err ->
            resolvedMedia = null
            errorMessage = err.message ?: "Failed to resolve web stream formats"
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            resolvedMedia?.let { media ->
                LaunchedEffect(media.thumbnailUrl, media.defaultVideoUrl, cleanUrl) {
                    if (media.thumbnailUrl.isNotBlank()) {
                        StreamThumbnailStore.registerArtwork(appContext, cleanUrl, media.thumbnailUrl)
                        if (media.defaultVideoUrl.isNotBlank()) {
                            StreamThumbnailStore.registerArtwork(appContext, media.defaultVideoUrl, media.thumbnailUrl)
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val thumbUrl = resolvedMedia?.thumbnailUrl?.trim().orEmpty()
                    if (thumbUrl.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF141820)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(appContext).data(thumbUrl).crossfade(true).build(),
                                contentDescription = resolvedMedia?.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resolvedMedia?.title?.ifBlank { null } ?: "Online Stream Resolver",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = when {
                            resolvedMedia != null -> buildString {
                                if (resolvedMedia!!.uploader.isNotBlank()) append(resolvedMedia!!.uploader)
                                if (resolvedMedia!!.durationSec > 0L) {
                                    if (isNotEmpty()) append(" • ")
                                    val mins = resolvedMedia!!.durationSec / 60L
                                    val secs = resolvedMedia!!.durationSec % 60L
                                    append(String.format(Locale.US, "%d:%02d", mins, secs))
                                }
                            }.ifBlank { cleanUrl }
                            else -> cleanUrl
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    enabled = !isUpdatingYtdl,
                    onClick = {
                        isUpdatingYtdl = true
                        updateStatusText = "Checking yt-dlp updates..."
                        scope.launch {
                            val ok = YtdlpManager.runUpdate(appContext) { line ->
                                scope.launch(Dispatchers.Main.immediate) {
                                    updateStatusText = line
                                }
                            }
                            isUpdatingYtdl = false
                            if (ok) extractionSeq++
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdateAlt,
                        contentDescription = "Update yt-dlp",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (!updateStatusText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = updateStatusText!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Cookies / Headers & Playlist Queue toolbar
            val hasCustomAuth = ytdlCookiesPath.isNotBlank() || ytdlCustomUa.isNotBlank() || ytdlCustomReferer.isNotBlank()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showAuthHeadersPanel || hasCustomAuth,
                    onClick = { showAuthHeadersPanel = !showAuthHeadersPanel },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (hasCustomAuth) "Cookies & Headers (Active)" else "Cookies & Headers",
                            maxLines = 1
                        )
                    }
                )
                FilterChip(
                    selected = showPlaylistMode,
                    onClick = {
                        if (showPlaylistMode) {
                            showPlaylistMode = false
                        } else {
                            showPlaylistMode = true
                            if (playlistResult == null && !isLoadingPlaylist) {
                                isLoadingPlaylist = true
                                playlistError = null
                                scope.launch {
                                    val res = YtdlpManager.extractPlaylistEntries(
                                        context = appContext,
                                        url = cleanUrl,
                                        cookiesPath = ytdlCookiesPath,
                                        userAgent = ytdlCustomUa,
                                        referer = ytdlCustomReferer
                                    )
                                    isLoadingPlaylist = false
                                    res.onSuccess { playlistResult = it }
                                        .onFailure { playlistError = it.message ?: "Failed to load playlist entries" }
                                }
                            }
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Text(
                            text = when {
                                isLoadingPlaylist -> "Loading Playlist..."
                                playlistResult != null -> "Playlist (${playlistResult!!.entries.size})"
                                looksLikePlaylist -> "Load Playlist Queue"
                                else -> "Playlist Queue"
                            },
                            maxLines = 1
                        )
                    }
                )
            }

            AnimatedVisibility(visible = showAuthHeadersPanel) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = cookiesInput,
                            onValueChange = { cookiesInput = it },
                            label = { Text("cookies.txt file path (Netscape format)") },
                            placeholder = { Text("/sdcard/Download/cookies.txt") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = uaInput,
                            onValueChange = { uaInput = it },
                            label = { Text("Custom User-Agent (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = refererInput,
                            onValueChange = { refererInput = it },
                            label = { Text("Custom Referer URL (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    cookiesInput = ""
                                    uaInput = ""
                                    refererInput = ""
                                    AppSettings.setYtdlCookiesPath("")
                                    AppSettings.setYtdlCustomUserAgent("")
                                    AppSettings.setYtdlCustomReferer("")
                                    playlistResult = null
                                    extractionSeq++
                                }
                            ) {
                                Text("Clear")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    AppSettings.setYtdlCookiesPath(cookiesInput)
                                    AppSettings.setYtdlCustomUserAgent(uaInput)
                                    AppSettings.setYtdlCustomReferer(refererInput)
                                    showAuthHeadersPanel = false
                                    playlistResult = null
                                    extractionSeq++
                                }
                            ) {
                                Text("Apply & Resolve")
                            }
                        }
                    }
                }
            }

            // Preferred max height quick selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val presets = listOf(
                    -1 to "Best Auto",
                    2160 to "4K",
                    1080 to "1080p",
                    720 to "720p",
                    480 to "480p",
                    0 to "Audio Only"
                )
                presets.forEach { (heightVal, label) ->
                    FilterChip(
                        selected = ytdlMaxHeight == heightVal,
                        onClick = {
                            AppSettings.setYtdlMaxHeight(heightVal)
                            resolvedMedia?.let { media ->
                                val match = if (heightVal == 0) {
                                    media.formats.firstOrNull { it.isAudioOnly } ?: media.formats.firstOrNull()
                                } else {
                                    val cap = if (heightVal > 0) heightVal else Int.MAX_VALUE
                                    media.formats.firstOrNull { !it.isAudioOnly && (it.height <= 0 || it.height <= cap) }
                                        ?: media.formats.firstOrNull()
                                }
                                if (match != null) selectedFormat = match
                            }
                        },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            when {
                showPlaylistMode -> {
                    when {
                        isLoadingPlaylist -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Extracting playlist items via yt-dlp...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        playlistError != null || playlistResult == null -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Could not extract playlist entries",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = playlistError ?: "No playlist items found",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(
                                            onClick = { showPlaylistMode = false },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Single Stream")
                                        }
                                        Button(
                                            onClick = {
                                                isLoadingPlaylist = true
                                                playlistError = null
                                                scope.launch {
                                                    val res = YtdlpManager.extractPlaylistEntries(
                                                        context = appContext,
                                                        url = cleanUrl,
                                                        cookiesPath = ytdlCookiesPath,
                                                        userAgent = ytdlCustomUa,
                                                        referer = ytdlCustomReferer
                                                    )
                                                    isLoadingPlaylist = false
                                                    res.onSuccess { playlistResult = it }
                                                        .onFailure { playlistError = it.message ?: "Failed to load playlist entries" }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            val pl = playlistResult!!
                            val entries = pl.entries
                            Text(
                                text = "${pl.playlistTitle} • ${entries.size} entries",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(entries.size, key = { idx -> "${idx}_${entries[idx].webpageUrl}" }) { index ->
                                    val entry = entries[index]
                                    val durLabel = if (entry.durationSec > 0L) {
                                        val mins = entry.durationSec / 60L
                                        val secs = entry.durationSec % 60L
                                        String.format(Locale.US, "%d:%02d", mins, secs)
                                    } else ""
                                    val subMeta = listOfNotNull(
                                        entry.uploader.takeIf { it.isNotBlank() },
                                        durLabel.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                val urls = entries.map { it.webpageUrl }
                                                val titles = entries.map { it.title }
                                                onDismiss()
                                                onPlayPlaylist(urls, titles, index)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "${index + 1}.",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (subMeta.isNotBlank()) {
                                                    Text(
                                                        text = subMeta,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play from here",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Button(
                                onClick = {
                                    val urls = entries.map { it.webpageUrl }
                                    val titles = entries.map { it.title }
                                    onDismiss()
                                    onPlayPlaylist(urls, titles, 0)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Queue All (${entries.size})", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Extracting stream qualities via yt-dlp...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onPlayResolved(
                                    cleanUrl,
                                    customTitle.ifBlank { null },
                                    null,
                                    emptyMap()
                                )
                            }
                        ) {
                            Text("Play Directly via Engine")
                        }
                    }
                }
                errorMessage != null || resolvedMedia == null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Could not extract format list",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = errorMessage ?: "No formats returned",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { extractionSeq++ },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onPlayResolved(cleanUrl, customTitle.ifBlank { null }, null, emptyMap())
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Direct Play")
                                }
                            }
                        }
                    }
                }
                else -> {
                    val media = resolvedMedia!!
                    val formats = media.formats
                    if (formats.isEmpty()) {
                        Button(
                            onClick = {
                                onDismiss()
                                onPlayResolved(
                                    media.defaultVideoUrl,
                                    customTitle.ifBlank { media.title },
                                    media.defaultAudioUrl,
                                    media.httpHeaders
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Stream Now", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(formats, key = { "${it.formatId}_${it.height}_${it.fps}_${it.ext}_${it.isAudioOnly}" }) { opt ->
                                val isSelected = selectedFormat?.formatId == opt.formatId &&
                                    selectedFormat?.isAudioOnly == opt.isAudioOnly
                                val sizeLabel = if (opt.filesizeBytes > 0L) {
                                    Formatter.formatShortFileSize(context, opt.filesizeBytes)
                                } else ""
                                val metaParts = buildList {
                                    if (!opt.isAudioOnly) {
                                        add(if (opt.isMuxed) "Video + Audio" else if (opt.pairedAudioUrl != null) "Merged HD" else "Video Track")
                                    } else {
                                        add("Audio Only")
                                    }
                                    if (opt.vcodec.isNotBlank() && !opt.vcodec.equals("none", ignoreCase = true)) {
                                        add(opt.vcodec.substringBefore('.').uppercase(Locale.US))
                                    } else if (opt.acodec.isNotBlank() && !opt.acodec.equals("none", ignoreCase = true)) {
                                        add(opt.acodec.substringBefore('.').uppercase(Locale.US))
                                    }
                                    if (sizeLabel.isNotBlank()) add(sizeLabel)
                                }.joinToString(" • ")

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { selectedFormat = opt }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (opt.isAudioOnly) Icons.Rounded.MusicNote else Icons.Rounded.VideoLibrary,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = opt.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (metaParts.isNotBlank()) {
                                                Text(
                                                    text = metaParts,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val dlTitle = customTitle.ifBlank { media.title }.ifBlank { "Video" }
                                                val fmtSelector = when {
                                                    opt.isAudioOnly || opt.isMuxed -> opt.formatId
                                                    else -> "${opt.formatId}+bestaudio[ext=m4a]/${opt.formatId}+bestaudio/${opt.formatId}"
                                                }
                                                StreamDownloadManager.enqueueDownload(
                                                    context = appContext,
                                                    url = cleanUrl,
                                                    title = dlTitle,
                                                    artworkUrl = media.thumbnailUrl,
                                                    headers = opt.httpHeaders.takeIf { it.isNotEmpty() } ?: media.httpHeaders,
                                                    formatSelector = fmtSelector,
                                                    qualityHeight = opt.height.takeIf { it > 0 } ?: -1,
                                                    audioOnly = opt.isAudioOnly,
                                                    preferredExt = if (opt.isAudioOnly) opt.ext.ifBlank { "m4a" } else "mp4",
                                                    forceYtdlp = true
                                                )
                                                Toast.makeText(appContext, "Downloading ${opt.label} to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download ${opt.label}",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    AppSettings.addSavedStream(
                                        customTitle.ifBlank { media.title },
                                        cleanUrl
                                    )
                                    bookmarked = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (bookmarked) "Saved" else "Save")
                            }

                            OutlinedButton(
                                onClick = {
                                    val chosen = selectedFormat
                                    val dlTitle = customTitle.ifBlank { media.title }.ifBlank { "Video" }
                                    val fmtSelector = if (chosen != null) {
                                        if (chosen.isAudioOnly || chosen.isMuxed) chosen.formatId
                                        else "${chosen.formatId}+bestaudio[ext=m4a]/${chosen.formatId}+bestaudio/${chosen.formatId}"
                                    } else ""
                                    StreamDownloadManager.enqueueDownload(
                                        context = appContext,
                                        url = cleanUrl,
                                        title = dlTitle,
                                        artworkUrl = media.thumbnailUrl,
                                        headers = chosen?.httpHeaders?.takeIf { it.isNotEmpty() } ?: media.httpHeaders,
                                        formatSelector = fmtSelector,
                                        qualityHeight = chosen?.height?.takeIf { it > 0 } ?: ytdlMaxHeight,
                                        audioOnly = chosen?.isAudioOnly == true || ytdlMaxHeight == 0,
                                        preferredExt = if (chosen?.isAudioOnly == true || ytdlMaxHeight == 0) "m4a" else "mp4",
                                        forceYtdlp = true
                                    )
                                    Toast.makeText(appContext, "Queued download in Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Download")
                            }

                            Button(
                                onClick = {
                                    val chosen = selectedFormat
                                    val playVideoUrl = chosen?.streamUrl?.takeIf { it.isNotBlank() } ?: media.defaultVideoUrl
                                    val playAudioUrl = if (chosen != null && !chosen.isAudioOnly) {
                                        chosen.pairedAudioUrl ?: if (chosen.isMuxed) null else media.defaultAudioUrl
                                    } else {
                                        null
                                    }
                                    val headers = chosen?.httpHeaders?.takeIf { it.isNotEmpty() } ?: media.httpHeaders
                                    val resolvedTitle = StreamTitleResolver.resolveBestTitle(
                                        explicitTitle = customTitle.ifBlank { media.title },
                                        uriString = playVideoUrl.ifBlank { cleanUrl },
                                        contentDisposition = null,
                                        fallback = "Video"
                                    )
                                    onDismiss()
                                    onPlayResolved(playVideoUrl, resolvedTitle, playAudioUrl, headers)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedFormat?.let { "Stream ${it.label.substringBefore(' ')}" } ?: "Stream in MPVX",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
