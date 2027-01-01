package com.cmstudio.player.ui.music

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.EqualizerBottomSheet
import com.cmstudio.player.ui.player.EqualizerPresetsCatalog
import com.cmstudio.player.ui.player.MpvxSeekbarCanvas
import com.cmstudio.player.ui.player.SleepTimerBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    onTrackPlay: (String, String) -> Unit = { _, _ -> },
    onOpenNowPlaying: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }

    val tabOrder by AppSettings.musicTabOrder.collectAsState()
    val hiddenTabs by AppSettings.musicHiddenTabs.collectAsState()
    val musicSortBy by AppSettings.musicSortBy.collectAsState()
    val musicSortAsc by AppSettings.musicSortAscending.collectAsState()
    val musicGridView by AppSettings.musicGridView.collectAsState()
    val musicArtSizeDp by AppSettings.musicArtSizeDp.collectAsState()

    val visibleTabs = remember(tabOrder, hiddenTabs) {
        tabOrder.filterNot { it in hiddenTabs }.ifEmpty { listOf("SONGS") }
    }
    val pagerState = rememberPagerState(pageCount = { visibleTabs.size })

    var showSortDialog by remember { mutableStateOf(false) }
    var showTabCustomizerDialog by remember { mutableStateOf(false) }
    var showMusicEqSheet by remember { mutableStateOf(false) }
    var showMusicSleepSheet by remember { mutableStateOf(false) }

    var scannedSongs by remember { mutableStateOf<List<RealAudioTrack>>(emptyList()) }
    var scannedAlbums by remember { mutableStateOf<List<RealAudioAlbum>>(emptyList()) }
    var scannedArtists by remember { mutableStateOf<List<RealAudioArtist>>(emptyList()) }
    var scannedFolders by remember { mutableStateOf<List<RealAudioFolder>>(emptyList()) }
    var selectedGroupTitle by remember { mutableStateOf<String?>(null) }
    var selectedGroupTracks by remember { mutableStateOf<List<RealAudioTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    val activeQueue by AudioPlayerManager.playlist.collectAsState()
    val currentPlayingTrack by AudioPlayerManager.currentTrack.collectAsState()
    val isPlaying by AudioPlayerManager.isPlaying.collectAsState()
    val currentPositionMs by AudioPlayerManager.currentPositionMs.collectAsState()
    val durationMs by AudioPlayerManager.durationMs.collectAsState()
    val isShuffle by AudioPlayerManager.isShuffle.collectAsState()
    val isRepeat by AudioPlayerManager.isRepeat.collectAsState()
    val sleepRemainingMs by AudioPlayerManager.sleepTimerRemainingMs.collectAsState()

    var showNowPlayingSheet by remember { mutableStateOf(false) }
    fun openNowPlaying() {
        if (onOpenNowPlaying != null) {
            onOpenNowPlaying()
        } else {
            showNowPlayingSheet = true
        }
    }

    LaunchedEffect(Unit) {
        AudioPlayerManager.init(context)
        val result = withContext(Dispatchers.IO) {
            val s = AudioLibrary.scanAudio(context)
            Triple(
                s,
                Triple(AudioLibrary.groupAlbums(s), AudioLibrary.groupArtists(s), AudioLibrary.groupFolders(s)),
                Unit
            )
        }
        scannedSongs = result.first
        scannedAlbums = result.second.first
        scannedArtists = result.second.second
        scannedFolders = result.second.third
        isLoading = false
    }

    LaunchedEffect(visibleTabs.size) {
        val maxPage = visibleTabs.lastIndex.coerceAtLeast(0)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        selectedGroupTitle = null
        selectedGroupTracks = emptyList()
    }

    val filteredSongs = remember(scannedSongs, searchQuery, musicSortBy, musicSortAsc) {
        val base = if (searchQuery.isBlank()) scannedSongs
        else scannedSongs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                    it.artist.contains(searchQuery, ignoreCase = true) ||
                    it.album.contains(searchQuery, ignoreCase = true)
        }
        sortMusicTracks(base, musicSortBy, musicSortAsc)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .background(if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${scannedSongs.size} Tracks \u2022 ${scannedAlbums.size} Albums",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = { showSortDialog = true }) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Sort and Display",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = { searchActive = !searchActive }) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search Music",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (currentPlayingTrack != null) {
                IconButton(onClick = { openNowPlaying() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Now Playing",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Expandable Search Bar
        AnimatedVisibility(visible = searchActive) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search songs, artists, albums...") },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        // Swipe-synced Expressive Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            visibleTabs.forEachIndexed { index, tabId ->
                val label = when (tabId) {
                    "SONGS" -> "Songs (${filteredSongs.size})"
                    "QUEUE" -> "Queue (${activeQueue.size})"
                    else -> musicTabDisplayLabel(tabId)
                }
                val isSelected = pagerState.currentPage == index
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedGroupTitle = null
                        selectedGroupTracks = emptyList()
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                    },
                    label = { Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    shape = CircleShape
                )
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            modifier = Modifier.padding(top = 4.dp)
        )

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (selectedGroupTitle != null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        selectedGroupTitle = null
                        selectedGroupTracks = emptyList()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedGroupTitle.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedGroupTracks.size} Tracks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selectedGroupTracks.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                AudioPlayerManager.playQueue(selectedGroupTracks.shuffled(), 0)
                                openNowPlaying()
                            }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle", fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = {
                                AudioPlayerManager.playQueue(selectedGroupTracks, 0)
                                openNowPlaying()
                            }) {
                                Text("Play All", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = selectedGroupTracks,
                        key = { _, item -> item.id }
                    ) { index, track ->
                        val isCurrent = currentPlayingTrack?.id == track.id
                        RealAudioTrackCard(
                            track = track,
                            isPlaying = isCurrent && isPlaying,
                            isCurrent = isCurrent,
                            artSizeDp = musicArtSizeDp,
                            onClick = {
                                AudioPlayerManager.playQueue(selectedGroupTracks, index)
                                openNowPlaying()
                            }
                        )
                    }
                }
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                when (visibleTabs.getOrNull(pageIndex)) {
                    "SONGS" -> {
                        if (filteredSongs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "No audio files found on device storage",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (musicGridView) {
                            AudioTrackGrid(
                                tracks = filteredSongs,
                                currentTrackId = currentPlayingTrack?.id,
                                isPlaying = isPlaying,
                                onTrackClick = { idx ->
                                    AudioPlayerManager.playQueue(filteredSongs, idx)
                                    openNowPlaying()
                                }
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item(key = "songs_quick_actions") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = {
                                                AudioPlayerManager.playQueue(filteredSongs, 0)
                                                openNowPlaying()
                                            },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Play All", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                        Surface(
                                            onClick = {
                                                AudioPlayerManager.playQueue(filteredSongs.shuffled(), 0)
                                                openNowPlaying()
                                            },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Shuffle", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                }
                                itemsIndexed(
                                    items = filteredSongs,
                                    key = { _, item -> item.id }
                                ) { index, track ->
                                    val isCurrent = currentPlayingTrack?.id == track.id
                                    RealAudioTrackCard(
                                        track = track,
                                        isPlaying = isCurrent && isPlaying,
                                        isCurrent = isCurrent,
                                        artSizeDp = musicArtSizeDp,
                                        onClick = {
                                            AudioPlayerManager.playQueue(filteredSongs, index)
                                            openNowPlaying()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    "ALBUMS" -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = scannedAlbums,
                                key = { _, item -> item.id }
                            ) { _, album ->
                                Surface(
                                    onClick = {
                                        val albumTracks = scannedSongs.filter { it.album == album.title }
                                        selectedGroupTitle = album.title
                                        selectedGroupTracks = sortMusicTracks(albumTracks, musicSortBy, musicSortAsc)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Album, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                            if (album.artworkUri != null) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(album.artworkUri).crossfade(true).build(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(album.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${album.artist} \u2022 ${album.trackCount} Tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "ARTISTS" -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = scannedArtists,
                                key = { _, item -> item.name }
                            ) { _, artist ->
                                Surface(
                                    onClick = {
                                        val artistTracks = scannedSongs.filter { it.artist == artist.name }
                                        selectedGroupTitle = artist.name
                                        selectedGroupTracks = sortMusicTracks(artistTracks, musicSortBy, musicSortAsc)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(artist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${artist.albumCount} Albums \u2022 ${artist.trackCount} Songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "PLAYLISTS" -> {
                        MusicPlaylistsTabContent(
                            scannedSongs = scannedSongs,
                            onPlayQueue = { tracks, idx, shuffle ->
                                if (shuffle && !AudioPlayerManager.isShuffle.value) {
                                    AudioPlayerManager.toggleShuffle()
                                }
                                AudioPlayerManager.playQueue(tracks, idx)
                                openNowPlaying()
                            }
                        )
                    }
                    "FOLDERS" -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = scannedFolders,
                                key = { _, item -> item.path }
                            ) { _, folder ->
                                val folderTracks = remember(scannedSongs, folder.path) {
                                    scannedSongs.filter { track ->
                                        val parent = java.io.File(track.path).parent?.takeIf { p -> p.isNotBlank() } ?: track.folderName
                                        parent == folder.path
                                    }
                                }
                                Surface(
                                    onClick = {
                                        selectedGroupTitle = folder.name
                                        selectedGroupTracks = sortMusicTracks(folderTracks, musicSortBy, musicSortAsc)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folder.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${folder.trackCount} Audio Files", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (folder.path.isNotBlank() && folder.path != folder.name) {
                                                Text(folder.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (folderTracks.isNotEmpty()) {
                                            IconButton(onClick = {
                                                AudioPlayerManager.playQueue(folderTracks.shuffled(), 0)
                                                openNowPlaying()
                                            }) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle folder", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "QUEUE" -> {
                        if (activeQueue.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Queue is empty. Tap any song to start playing.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 132.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = activeQueue,
                                    key = { index, item -> "${item.id}_$index" }
                                ) { index, track ->
                                    val isCurrent = currentPlayingTrack?.id == track.id
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            RealAudioTrackCard(
                                                track = track,
                                                isPlaying = isCurrent && isPlaying,
                                                isCurrent = isCurrent,
                                                artSizeDp = musicArtSizeDp,
                                                onClick = {
                                                    AudioPlayerManager.playQueue(activeQueue, index)
                                                    openNowPlaying()
                                                }
                                            )
                                        }
                                        IconButton(onClick = { AudioPlayerManager.removeFromQueue(index) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove from queue",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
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

    if (showSortDialog) {
        MusicSortAndViewDialog(onDismiss = { showSortDialog = false })
    }
    if (showTabCustomizerDialog) {
        MusicTabCustomizerDialog(onDismiss = { showTabCustomizerDialog = false })
    }

    // Full-screen Now Playing in-window overlay (avoids Material3 ModalBottomSheet Dialog drag flicker)
    val activeTrackForSheet = currentPlayingTrack
    NowPlayingOverlaySheet(
        visible = showNowPlayingSheet && activeTrackForSheet != null,
        onDismiss = { showNowPlayingSheet = false }
    ) {
        if (activeTrackForSheet != null) {
            FullNowPlayingContent(
                track = activeTrackForSheet,
                isPlaying = isPlaying,
                currentPosMs = currentPositionMs,
                durationMs = durationMs,
                isShuffle = isShuffle,
                isRepeat = isRepeat,
                sleepRemainingMs = sleepRemainingMs,
                onPlayPauseClick = { AudioPlayerManager.togglePlayPause() },
                onSeekMs = { AudioPlayerManager.seekTo(it) },
                onNextClick = { AudioPlayerManager.playNext() },
                onPrevClick = { AudioPlayerManager.playPrevious() },
                onShuffleClick = { AudioPlayerManager.toggleShuffle() },
                onRepeatClick = { AudioPlayerManager.toggleRepeat() },
                onOpenEqualizer = { showMusicEqSheet = true },
                onOpenSleepTimer = { showMusicSleepSheet = true },
                onMinimizeClick = { showNowPlayingSheet = false }
            )
        }
    }

    if (showMusicEqSheet) {
        EqualizerBottomSheet(
            sheetColor = Color(0xFF161622),
            accent = MaterialTheme.colorScheme.primary,
            onSelectPreset = { preset ->
                AppSettings.setEqualizerPreset(preset)
                AudioPlayerManager.applyAudioEffectsNow()
            },
            onCustomBandsChange = { bands ->
                AppSettings.setEqCustomBandsDb(EqualizerPresetsCatalog.serializeBands(bands))
                AppSettings.setEqualizerPreset("Custom")
                AudioPlayerManager.applyAudioEffectsNow()
            },
            onAudioChannelModeChange = { mode -> AppSettings.setAudioChannelMode(mode) },
            onDismiss = { showMusicEqSheet = false }
        )
    }

    if (showMusicSleepSheet) {
        val remTrackMins = ((durationMs - currentPositionMs) / 60_000L).toInt().coerceAtLeast(1)
        SleepTimerBottomSheet(
            remainingMs = sleepRemainingMs,
            untilEndOfVideo = false,
            sheetColor = Color(0xFF161622),
            accent = MaterialTheme.colorScheme.primary,
            onAccent = MaterialTheme.colorScheme.onPrimary,
            onSetMinutes = { AudioPlayerManager.setSleepTimerMinutes(it) },
            onSetEndOfVideo = { AudioPlayerManager.setSleepTimerMinutes(remTrackMins) },
            onCancel = { AudioPlayerManager.cancelSleepTimer() },
            onDismiss = { showMusicSleepSheet = false }
        )
    }
}

@Composable
fun RealAudioTrackCard(
    track: RealAudioTrack,
    isPlaying: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artSizeDp: Int = 56
) {
    val context = LocalContext.current

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            Color.Transparent
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Square Album Artwork
            Box(
                modifier = Modifier
                    .size(artSizeDp.coerceIn(48, 126).dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (track.isRadio) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                if (track.artworkUri != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(track.artworkUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCurrent) {
                        MiniAudioVisualizer(
                            isPlaying = isPlaying,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(width = 14.dp, height = 14.dp)
                        )
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = "${track.artist} \u2022 ${track.durationText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onClick) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Smooth in-window full-screen Now Playing overlay with GPU-only translationY drag-to-dismiss.
 * Replaces Material3 ModalBottomSheet's separate Dialog window to eliminate drag flickering/blinking.
 */
@Composable
fun NowPlayingOverlaySheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 130.dp.toPx() } }
    val offsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            offsetY.snapTo(0f)
        }
    }

    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = spring(stiffness = 380f)) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220)) + fadeOut(tween(160))
    ) {
        val bgColor = MaterialTheme.colorScheme.surface
        val dragState = rememberDraggableState { delta ->
            val next = (offsetY.value + delta).coerceAtLeast(0f)
            scope.launch { offsetY.snapTo(next) }
        }
        val dismissNestedScroll = remember(dismissThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y < 0f && offsetY.value > 0f) {
                        val consumedY = maxOf(available.y, -offsetY.value)
                        val next = (offsetY.value + consumedY).coerceAtLeast(0f)
                        scope.launch { offsetY.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        val next = (offsetY.value + available.y).coerceAtLeast(0f)
                        scope.launch { offsetY.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (offsetY.value > 0f) {
                        if (offsetY.value >= dismissThresholdPx || available.y > 900f) {
                            onDismiss()
                        } else {
                            offsetY.animateTo(0f, spring(stiffness = 460f))
                        }
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }
        val swallowInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offsetY.value
                }
                .background(bgColor)
                .clickable(interactionSource = swallowInteraction, indication = null) {}
                .nestedScroll(dismissNestedScroll)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dedicated smooth drag-to-dismiss header strip (zero nested-scroll fight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = dragState,
                            onDragStopped = { velocity ->
                                if (offsetY.value >= dismissThresholdPx || velocity > 900f) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        offsetY.animateTo(0f, spring(stiffness = 460f))
                                    }
                                }
                            }
                        )
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

@Composable
fun FullNowPlayingContent(
    track: RealAudioTrack,
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    isShuffle: Boolean,
    isRepeat: Boolean,
    sleepRemainingMs: Long = 0L,
    onPlayPauseClick: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    onOpenInVideoPlayer: ((RealAudioTrack) -> Unit)? = null,
    onMinimizeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val effectiveDurationMs = if (durationMs > 0L) durationMs else track.durationMs
    val effectiveFraction = if (isDraggingSlider) dragFraction else {
        if (effectiveDurationMs > 0) (currentPosMs.toFloat() / effectiveDurationMs).coerceIn(0f, 1f) else 0f
    }
    val infiniteTransition = rememberInfiniteTransition(label = "music_wave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "music_wave_phase"
    )

    val albumPaletteEnabled by AppSettings.albumPaletteBackground.collectAsState()
    val visualizerStyle by AppSettings.musicVisualizerStyle.collectAsState()
    val musicOrient by AppSettings.musicPlayerOrientation.collectAsState()
    val currentAudioSessionId by AudioPlayerManager.audioSessionId.collectAsState()
    val playbackError by AudioPlayerManager.lastError.collectAsState()
    var spectrumBands by remember { mutableStateOf(FloatArray(24)) }
    val trackKey = remember(track.id, track.path, track.uri) {
        track.path.ifBlank { track.uri.toString().ifBlank { track.id } }
    }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var showInlineLyrics by remember(trackKey) { mutableStateOf(false) }
    var parsedLyrics by remember(trackKey) { mutableStateOf<com.cmstudio.player.lyrics.ParsedLyrics?>(null) }
    var lyricsStatus by remember(trackKey) { mutableStateOf<com.cmstudio.player.lyrics.LyricsFetchStatus?>(null) }
    var lyricsError by remember(trackKey) { mutableStateOf<String?>(null) }
    var isFetchingLyrics by remember(trackKey) { mutableStateOf(false) }
    var lyricsOffsetMs by remember(trackKey) {
        mutableStateOf(com.cmstudio.player.lyrics.LyricsRepository.getLyricsOffsetMs(context, trackKey))
    }
    var showDriveModeDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val inlineLyricsListState = rememberLazyListState()
    val inlineSyncedLines = parsedLyrics?.synced.orEmpty()
    val effectiveLyricsPosMs = (currentPosMs - lyricsOffsetMs).coerceAtLeast(0L)
    val inlineActiveIdx = remember(inlineSyncedLines, effectiveLyricsPosMs) {
        com.cmstudio.player.lyrics.LrcParser.activeLineIndex(inlineSyncedLines, effectiveLyricsPosMs)
    }

    fun updateLyricsOffset(newOffsetMs: Long) {
        lyricsOffsetMs = com.cmstudio.player.lyrics.LyricsRepository.setLyricsOffsetMs(context, trackKey, newOffsetMs)
    }

    LaunchedEffect(showInlineLyrics, inlineActiveIdx, inlineSyncedLines.size) {
        if (showInlineLyrics && inlineActiveIdx in inlineSyncedLines.indices) {
            runCatching {
                inlineLyricsListState.animateScrollToItem((inlineActiveIdx - 1).coerceAtLeast(0))
            }
        }
    }

    fun fetchLyricsNow(forceOnline: Boolean) {
        if (track.isRadio) return
        coroutineScope.launch {
            com.cmstudio.player.lyrics.LyricsRepository.init(context)
            isFetchingLyrics = true
            lyricsError = null
            val result = com.cmstudio.player.lyrics.LyricsRepository.loadLyricsWithStatus(
                cacheKey = trackKey,
                localPath = track.path,
                rawTitle = track.title,
                rawArtist = track.artist,
                durationSec = (effectiveDurationMs / 1000L).toInt().coerceAtLeast(0),
                forceOnlineRefresh = forceOnline
            )
            parsedLyrics = result.lyrics
            lyricsStatus = result.status
            lyricsError = result.errorMessage
            isFetchingLyrics = false
        }
    }

    LaunchedEffect(trackKey, track.title, track.artist) {
        if (!track.isRadio) {
            com.cmstudio.player.lyrics.LyricsRepository.init(context)
            isFetchingLyrics = true
            lyricsError = null
            val result = com.cmstudio.player.lyrics.LyricsRepository.loadLyricsWithStatus(
                cacheKey = trackKey,
                localPath = track.path,
                rawTitle = track.title,
                rawArtist = track.artist,
                durationSec = (effectiveDurationMs / 1000L).toInt().coerceAtLeast(0),
                forceOnlineRefresh = false
            )
            parsedLyrics = result.lyrics
            lyricsStatus = result.status
            lyricsError = result.errorMessage
            isFetchingLyrics = false
        }
    }

    DisposableEffect(visualizerStyle, isPlaying, currentAudioSessionId) {
        if (visualizerStyle == "OFF" || !isPlaying || currentAudioSessionId <= 0) {
            onDispose { }
        } else {
            val hasRecordPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val visualizer = if (hasRecordPerm) {
                runCatching {
                    Visualizer(currentAudioSessionId).apply {
                        enabled = false
                        val captureRange = Visualizer.getCaptureSizeRange()
                        captureSize = captureRange[1].coerceAtMost(256)
                        setDataCaptureListener(
                            object : Visualizer.OnDataCaptureListener {
                                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
                                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                                    if (fft == null || fft.size < 4) return
                                    val bands = FloatArray(24)
                                    val binsPerBand = ((fft.size / 2) / 24).coerceAtLeast(1)
                                    for (b in 0 until 24) {
                                        var sum = 0f
                                        for (j in 0 until binsPerBand) {
                                            val k = ((b * binsPerBand + j) * 2).coerceAtMost(fft.size - 2)
                                            val re = fft[k].toFloat()
                                            val im = fft[k + 1].toFloat()
                                            sum += kotlin.math.sqrt(re * re + im * im)
                                        }
                                        val avg = sum / binsPerBand
                                        val norm = (kotlin.math.ln(1.0 + avg.toDouble()) / 5.2).toFloat().coerceIn(0f, 1f)
                                        bands[b] = norm
                                    }
                                    spectrumBands = bands
                                }
                            },
                            Visualizer.getMaxCaptureRate() / 2,
                            false,
                            true
                        )
                        enabled = true
                    }
                }.getOrNull()
            } else null
            onDispose {
                runCatching { visualizer?.enabled = false }
                runCatching { visualizer?.release() }
            }
        }
    }

    DisposableEffect(musicOrient) {
        val activity = context as? Activity
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (activity != null && musicOrient != "AUTO") {
            activity.requestedOrientation = if (musicOrient == "LANDSCAPE") {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        onDispose {
            if (activity != null && musicOrient != "AUTO") {
                activity.requestedOrientation = previousOrientation
            }
        }
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.tertiary
    val bgBrush = if (albumPaletteEnabled) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(
                primaryGlow.copy(alpha = 0.28f),
                secondaryGlow.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                Color.Transparent
            )
        )
    } else {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Transparent)
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgBrush)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle spacer (outer NowPlayingOverlaySheet handles drag handle & status/nav bars)
        Spacer(modifier = Modifier.height(6.dp))

        // Elevated Album Artwork Card with Ambient Halo (tap image to toggle inline synced lyrics)
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(252.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = if (isPlaying) 0.30f else 0.14f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Surface(
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 6.dp,
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .size(256.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable {
                        val next = !showInlineLyrics
                        showInlineLyrics = next
                        if (next && (parsedLyrics == null || !parsedLyrics!!.isValid) && !isFetchingLyrics) {
                            fetchLyricsNow(forceOnline = true)
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = showInlineLyrics,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "artwork_lyrics_toggle",
                    modifier = Modifier.fillMaxSize()
                ) { showingLyrics ->
                    if (!showingLyrics) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (track.isRadio) Icons.Rounded.Radio else Icons.Rounded.Album,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(96.dp)
                            )
                            if (track.artworkUri != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(track.artworkUri)
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = "Tap for lyrics",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (!track.isRadio) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.56f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = "Tap for lyrics",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (parsedLyrics?.isValid == true) "Lyrics" else "Tap",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF14131E))
                                .padding(14.dp)
                        ) {
                            when {
                                isFetchingLyrics -> {
                                    Column(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        Text(
                                            text = "Loading lyrics...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                inlineSyncedLines.isNotEmpty() -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        LazyColumn(
                                            state = inlineLyricsListState,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            contentPadding = PaddingValues(top = 18.dp, bottom = 12.dp, end = 26.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            itemsIndexed(inlineSyncedLines) { idx, line ->
                                                val isActive = idx == inlineActiveIdx
                                                Text(
                                                    text = line.text.ifBlank { "\u266A" },
                                                    style = if (isActive) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent)
                                                        .clickable { onSeekMs((line.timeMs + lyricsOffsetMs).coerceAtLeast(0L)) }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        // Compact sync offset strip for YouTube/alt-intro MP3 timing
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "-0.5s",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFB794F4),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { updateLyricsOffset(lyricsOffsetMs - 500L) }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                            Text(
                                                text = String.format(Locale.US, "Sync %+.1fs", lyricsOffsetMs / 1000.0),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.78f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { updateLyricsOffset(0L) }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                            Text(
                                                text = "+0.5s",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFB794F4),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { updateLyricsOffset(lyricsOffsetMs + 500L) }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                parsedLyrics?.isValid == true -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(parsedLyrics!!.plain) { line ->
                                            Text(
                                                text = line,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.88f)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Column(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = if (lyricsStatus == com.cmstudio.player.lyrics.LyricsFetchStatus.NETWORK_ERROR) {
                                                "Offline / LRCLIB unreachable"
                                            } else {
                                                "No lyrics found"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.82f)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { fetchLyricsNow(forceOnline = true) }) {
                                                Text("Retry", color = Color(0xFFB794F4))
                                            }
                                            TextButton(onClick = { showLyricsDialog = true }) {
                                                Text("Search", color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .clickable { showLyricsDialog = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Full lyrics & search",
                                    tint = Color.White,
                                    modifier = Modifier.padding(6.dp).size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Track Title & Artist
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${track.artist} \u2022 ${track.album}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Seekbar & Timestamp row
        if (!track.isRadio) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .pointerInput(effectiveDurationMs) {
                        detectTapGestures { offset ->
                            if (size.width > 0 && effectiveDurationMs > 0L) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeekMs((frac * effectiveDurationMs).toLong())
                            }
                        }
                    }
                    .pointerInput(effectiveDurationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDraggingSlider = true
                                if (size.width > 0) {
                                    dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (size.width > 0) {
                                    dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = {
                                isDraggingSlider = false
                                if (effectiveDurationMs > 0L) {
                                    onSeekMs((dragFraction * effectiveDurationMs).toLong())
                                }
                            },
                            onDragCancel = { isDraggingSlider = false }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                MpvxSeekbarCanvas(
                    seekbarStyle = "WAVY",
                    progressFraction = effectiveFraction,
                    bufferedFraction = 1f,
                    durationMs = effectiveDurationMs,
                    accentColor = MaterialTheme.colorScheme.primary,
                    wavePhase = if (isPlaying) wavePhase else 0f,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val currentSec = (if (isDraggingSlider) (dragFraction * effectiveDurationMs).toLong() else currentPosMs) / 1000
                val totalSec = effectiveDurationMs / 1000
                Text(
                    text = String.format(Locale.US, "%02d:%02d", currentSec / 60, currentSec % 60),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // Live stream indicator
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF10B981).copy(alpha = 0.18f),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Text(
                    text = "\u26A1 LIVE AUDIO STREAM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF10B981),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Elevated Pill Transport Controls Pod
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShuffleClick) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onPrevClick) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous Track",
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Big Play/Pause Button
                Surface(
                    onClick = onPlayPauseClick,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                IconButton(onClick = onNextClick) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next Track",
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(onClick = onRepeatClick) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (isRepeat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!playbackError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            AudioPlayerManager.clearError()
                            AudioPlayerManager.playTrack(track)
                        }) {
                            Text("Retry")
                        }
                        if (onOpenInVideoPlayer != null) {
                            TextButton(onClick = {
                                AudioPlayerManager.clearError()
                                onOpenInVideoPlayer(track)
                            }) {
                                Text("Open in MPV Engine")
                            }
                        }
                    }
                }
            }
        }

        if (visualizerStyle != "OFF") {
            MusicAudioVisualizerCanvas(
                style = visualizerStyle,
                isPlaying = isPlaying,
                wavePhase = wavePhase,
                spectrumBands = spectrumBands
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        MusicNowPlayingQuickToolsRow(
            sleepRemainingMs = sleepRemainingMs,
            onOpenEqualizer = onOpenEqualizer,
            onOpenSleepTimer = onOpenSleepTimer
        )

        val currentAudioSpeed by AudioPlayerManager.playbackSpeed.collectAsState()
        val skipSilenceEnabled by AppSettings.musicSkipSilence.collectAsState()
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0.75f to "0.75x", 1.0f to "1x", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2x").forEach { (spd, lbl) ->
                FilterChip(
                    selected = kotlin.math.abs(currentAudioSpeed - spd) < 0.02f,
                    onClick = { AudioPlayerManager.setPlaybackSpeed(spd) },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                )
            }
            FilterChip(
                selected = skipSilenceEnabled,
                onClick = { AudioPlayerManager.applySkipSilence(!skipSilenceEnabled) },
                label = { Text("Skip Silence", style = MaterialTheme.typography.labelSmall) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { showLyricsDialog = true }, shape = CircleShape) {
                Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                val lyricsBtnText = when {
                    isFetchingLyrics -> "Fetching Lyrics..."
                    parsedLyrics?.isSynced == true -> "Synced Lyrics"
                    parsedLyrics?.isValid == true -> "Lyrics (Available)"
                    else -> "Lyrics (LRCLIB)"
                }
                Text(lyricsBtnText, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(onClick = { showDriveModeDialog = true }, shape = CircleShape) {
                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Drive Mode", style = MaterialTheme.typography.labelMedium)
            }
        }

        if (showDriveModeDialog) {
            MusicDriveModeDialog(
                track = track,
                isPlaying = isPlaying,
                currentPosMs = currentPosMs,
                durationMs = effectiveDurationMs,
                onPlayPauseClick = onPlayPauseClick,
                onSeekMs = onSeekMs,
                onPrevClick = onPrevClick,
                onNextClick = onNextClick,
                onDismiss = { showDriveModeDialog = false }
            )
        }

        Spacer(modifier = Modifier.navigationBarsPadding().height(20.dp))
    }

    if (showLyricsDialog) {
        SyncedLyricsBottomSheet(
            track = track,
            trackKey = trackKey,
            currentPosMs = currentPosMs,
            lyricsOffsetMs = lyricsOffsetMs,
            onChangeOffsetMs = { updateLyricsOffset(it) },
            parsedLyrics = parsedLyrics,
            lyricsStatus = lyricsStatus,
            lyricsError = lyricsError,
            isFetching = isFetchingLyrics,
            onLyricsUpdated = { updated ->
                parsedLyrics = updated
                lyricsStatus = if (updated?.isValid == true) {
                    com.cmstudio.player.lyrics.LyricsFetchStatus.FOUND
                } else {
                    com.cmstudio.player.lyrics.LyricsFetchStatus.NOT_FOUND
                }
                lyricsError = null
            },
            onSeekMs = onSeekMs,
            onRefreshOnline = {
                fetchLyricsNow(forceOnline = true)
            },
            onDismiss = { showLyricsDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncedLyricsBottomSheet(
    track: RealAudioTrack,
    trackKey: String,
    currentPosMs: Long,
    lyricsOffsetMs: Long,
    onChangeOffsetMs: (Long) -> Unit,
    parsedLyrics: com.cmstudio.player.lyrics.ParsedLyrics?,
    lyricsStatus: com.cmstudio.player.lyrics.LyricsFetchStatus?,
    lyricsError: String?,
    isFetching: Boolean,
    onLyricsUpdated: (com.cmstudio.player.lyrics.ParsedLyrics?) -> Unit,
    onSeekMs: (Long) -> Unit,
    onRefreshOnline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember(trackKey) {
        mutableStateOf(
            com.cmstudio.player.lyrics.LyricsRepository.cleanQueryForManualSearch(
                track.title,
                track.artist
            )
        )
    }
    var searchResults by remember(trackKey) { mutableStateOf<List<com.cmstudio.player.lyrics.LyricsSearchCandidate>>(emptyList()) }
    var searchError by remember(trackKey) { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val saveLyricsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        val current = parsedLyrics ?: return@rememberLauncherForActivityResult
        if (destUri == null || !current.isValid) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val content = com.cmstudio.player.lyrics.LyricsRepository.formatAsLrc(
                        parsed = current,
                        title = track.title,
                        artist = track.artist
                    )
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            android.widget.Toast.makeText(
                context,
                if (saved) "Lyrics saved" else "Failed to save lyrics",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun runManualSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        scope.launch {
            isSearching = true
            searchError = null
            val resp = com.cmstudio.player.lyrics.LyricsRepository.searchCandidatesWithStatus(q)
            searchResults = resp.candidates
            searchError = resp.networkError
            isSearching = false
        }
    }

    val syncedLines = parsedLyrics?.synced.orEmpty()
    val effectiveLyricsPosMs = (currentPosMs - lyricsOffsetMs).coerceAtLeast(0L)
    val activeIdx = remember(syncedLines, effectiveLyricsPosMs) {
        com.cmstudio.player.lyrics.LrcParser.activeLineIndex(syncedLines, effectiveLyricsPosMs)
    }

    LaunchedEffect(activeIdx, showSearchBar, syncedLines.size) {
        if (!showSearchBar && activeIdx in syncedLines.indices) {
            runCatching {
                listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = parsedLyrics?.let {
                            if (it.isSynced) "Karaoke Synced \u2022 ${it.sourceType.label} (Tap line to seek)"
                            else "Plain Lyrics \u2022 ${it.sourceType.label}"
                        } ?: if (lyricsStatus == com.cmstudio.player.lyrics.LyricsFetchStatus.NETWORK_ERROR) {
                            "Offline or LRCLIB unreachable"
                        } else {
                            "Search LRCLIB or place .lrc next to file"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (parsedLyrics?.isValid == true) {
                    IconButton(onClick = {
                        val safeName = track.title
                            .replace(Regex("""[\\/:*?"<>|]"""), "_")
                            .trim()
                            .ifBlank { "lyrics" }
                        val ext = if (parsedLyrics.isSynced) "lrc" else "txt"
                        runCatching { saveLyricsLauncher.launch("$safeName.$ext") }
                    }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Save Lyrics")
                    }
                }
                IconButton(onClick = { showSearchBar = !showSearchBar }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search Lyrics")
                }
                IconButton(onClick = onRefreshOnline, enabled = !isFetching) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload Online Lyrics")
                }
            }

            if (showSearchBar) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Track name & artist") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runManualSearch() }),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { runManualSearch() }) { Text("Find") }
                }
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(24.dp))
                } else if (!searchError.isNullOrBlank()) {
                    Text(
                        text = "Search failed: $searchError",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else if (searchResults.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp).padding(vertical = 8.dp)) {
                        itemsIndexed(searchResults, key = { idx, item -> "${idx}_${item.id}" }) { _, item ->
                            val durSec = item.durationSec.toInt().coerceAtLeast(0)
                            val durLabel = if (durSec > 0) {
                                String.format(Locale.US, " \u2022 %02d:%02d", durSec / 60, durSec % 60)
                            } else ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        scope.launch {
                                            com.cmstudio.player.lyrics.LyricsRepository.init(context)
                                            val selected = withContext(Dispatchers.IO) {
                                                com.cmstudio.player.lyrics.LyricsRepository.cacheManualSelection(trackKey, item)
                                            }
                                            if (selected != null) {
                                                onLyricsUpdated(selected)
                                                showSearchBar = false
                                            }
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.trackName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val albumPart = item.albumName.takeIf { it.isNotBlank() }?.let { " \u2022 $it" }.orEmpty()
                                    Text(
                                        "${item.artistName}$albumPart$durLabel ${if (!item.syncedLyrics.isNullOrBlank()) "\u2022 Synced" else "\u2022 Plain"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!item.syncedLyrics.isNullOrBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            if (syncedLines.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onChangeOffsetMs(lyricsOffsetMs - 1000L) }) { Text("-1s") }
                    TextButton(onClick = { onChangeOffsetMs(lyricsOffsetMs - 500L) }) { Text("-0.5s") }
                    Text(
                        text = String.format(Locale.US, "Sync %+.1fs", lyricsOffsetMs / 1000.0),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onChangeOffsetMs(0L) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    TextButton(onClick = { onChangeOffsetMs(lyricsOffsetMs + 500L) }) { Text("+0.5s") }
                    TextButton(onClick = { onChangeOffsetMs(lyricsOffsetMs + 1000L) }) { Text("+1s") }
                }
            }

            when {
                isFetching -> {
                    Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                parsedLyrics == null || !parsedLyrics.isValid -> {
                    val isNetErr = lyricsStatus == com.cmstudio.player.lyrics.LyricsFetchStatus.NETWORK_ERROR
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isNetErr) {
                                "Could not reach LRCLIB (${lyricsError ?: "check internet"}). Tap Retry."
                            } else {
                                "No lyrics found automatically for \"${track.title}\""
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isNetErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isNetErr) {
                                OutlinedButton(onClick = onRefreshOnline) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                            OutlinedButton(onClick = { showSearchBar = true }) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Search LRCLIB Manually")
                            }
                        }
                    }
                }
                syncedLines.isNotEmpty() -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(syncedLines) { idx, line ->
                            val isActive = idx == activeIdx
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable { onSeekMs((line.timeMs + lyricsOffsetMs).coerceAtLeast(0L)) }
                                    .padding(vertical = 6.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = line.text.ifBlank { "\u266A" },
                                    style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                                line.translation?.takeIf { it.isNotBlank() }?.let { trans ->
                                    Text(
                                        text = trans,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(parsedLyrics.plain) { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
