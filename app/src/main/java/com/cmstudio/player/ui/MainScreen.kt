package com.cmstudio.player.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.PlaybackHistoryEntry
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.dashboard.DashboardMenuSheet
import com.cmstudio.player.ui.library.CleanHomeScreen
import com.cmstudio.player.ui.library.LibraryScreen
import com.cmstudio.player.ui.model.MediaFolderItem
import com.cmstudio.player.ui.model.MediaVideoItem
import com.cmstudio.player.ui.model.NetworkRemoteEntry
import com.cmstudio.player.ui.model.NetworkShareConfig
import com.cmstudio.player.ui.model.UserPlaylist
import com.cmstudio.player.ui.model.WatchStreakGoal
import com.cmstudio.player.ui.music.AudioPlayerManager
import com.cmstudio.player.ui.music.FourArtMosaicBox
import com.cmstudio.player.ui.music.FullNowPlayingContent
import com.cmstudio.player.ui.music.MusicScreen
import com.cmstudio.player.syncplay.SyncplayManager
import com.cmstudio.player.ui.network.NetworkBrowseResult
import com.cmstudio.player.ui.network.NetworkBrowserClient
import com.cmstudio.player.ui.network.NetworkConnectionTestResult
import com.cmstudio.player.ui.network.SyncplayPanel
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.ui.servers.MediaServerKind
import com.cmstudio.player.ui.servers.MediaServerTabContent
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import com.cmstudio.player.ui.settings.ModernSettingsActivity
import com.cmstudio.player.ui.streams.CatalogsIptvPane
import com.cmstudio.player.ui.streams.DownloadsSheet
import com.cmstudio.player.ui.streams.NextDiscoverScreen
import com.cmstudio.player.ui.streams.TorrentFilesSheet
import com.cmstudio.player.ui.streams.TorrentGroupsSection
import com.cmstudio.player.ui.streams.TorrentHubScreen
import com.cmstudio.player.ui.streams.TorrentMagnetPane
import com.cmstudio.player.ui.streams.YtdlpStreamResolverSheet
import com.cmstudio.player.ytdlp.YtdlpManager
import com.cmstudio.player.ui.player.EqualizerBottomSheet
import com.cmstudio.player.ui.player.EqualizerPresetsCatalog
import com.cmstudio.player.ui.player.SleepTimerBottomSheet
import com.cmstudio.player.ui.theme.ElectricIndigo
import com.cmstudio.player.ui.theme.GlassSurface
import com.cmstudio.player.ui.theme.extendedColors
import com.cmstudio.player.ui.vault.VaultScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class MainNavDestination(
    val title: String,
    val icon: ImageVector,
    val activeWidth: Dp
) {
    // Core tabs follow NavTabRegistry order; server tabs are appended last.
    HOME("Home", Icons.Rounded.Home, 96.dp),
    MUSIC("Music", Icons.Rounded.MusicNote, 96.dp),
    RECENTS("Recents", Icons.Rounded.History, 108.dp),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Rounded.QueueMusic, 112.dp),
    LIBRARY("Library", Icons.Rounded.VideoLibrary, 104.dp),
    STREAMS("Streams", Icons.Rounded.Podcasts, 108.dp),
    NETWORK("Network", Icons.Rounded.Lan, 108.dp),
    VAULT("Vault", Icons.Rounded.Lock, 96.dp),
    TORRENT("Torrent", Icons.Rounded.DynamicFeed, 106.dp),
    JELLYFIN("Jellyfin", Icons.Rounded.Movie, 108.dp),
    NAVIDROME("Navidrome", Icons.Rounded.LibraryMusic, 116.dp),
    AUDIOBOOKS("Audiobooks", Icons.Rounded.Book, 120.dp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    continueWatchingVideos: List<MediaVideoItem>,
    recentlyAddedVideos: List<MediaVideoItem>,
    allVideos: List<MediaVideoItem> = emptyList(),
    allScannedVideos: List<MediaVideoItem> = allVideos,
    folders: List<MediaFolderItem>,
    historyEntries: List<PlaybackHistoryEntry> = emptyList(),
    watchStreakGoal: WatchStreakGoal,
    isLibraryLoading: Boolean = false,
    hasCompletedInitialLoad: Boolean = true,
    onRequestMediaPermission: (() -> Unit)? = null,
    requestedDestinationId: String? = null,
    onConsumeRequestedDestination: () -> Unit = {},
    onVideoClick: (MediaVideoItem) -> Unit,
    onVideoQueuePlay: (MediaVideoItem, List<MediaVideoItem>) -> Unit = { v, _ -> onVideoClick(v) },
    onPlayNetworkStreamClick: (String) -> Unit = {},
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit = { url, _, _, _ -> onPlayNetworkStreamClick(url) },
    onPlayResolvedQueue: (List<String>, List<String>, Int) -> Unit = { urls, _, idx -> urls.getOrNull(idx)?.let(onPlayNetworkStreamClick) },
    onPlayUriWithTitle: (Uri, String?, Long) -> Unit = { uri, _, _ -> onPlayNetworkStreamClick(uri.toString()) },
    onRefreshLibrary: () -> Unit = {},
    onRemoveHistoryEntry: (Uri) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onDeleteHistoryFiles: (List<PlaybackHistoryEntry>) -> Unit = {},
    onDeleteVideoClick: (MediaVideoItem) -> Unit = {},
    onDeleteVideosBatch: (List<MediaVideoItem>) -> Unit = { list -> list.firstOrNull()?.let(onDeleteVideoClick) },
    onToggleVideoWatched: (MediaVideoItem) -> Unit = {},
    onToggleFolderWatched: (String) -> Unit = {},
    onOpenSystemPickerFile: (Uri) -> Unit = { uri -> onPlayUriWithTitle(uri, uri.lastPathSegment, -1L) },
    modifier: Modifier = Modifier
) {
    val enabledTabIds by AppSettings.enabledNavTabs.collectAsState()
    val orderedTabIds by AppSettings.navTabOrder.collectAsState()
    val vaultEntryHidden by AppSettings.vaultEntryHidden.collectAsState()
    val mediaServers by AppSettings.mediaServers.collectAsState()
    val enabledServerTabs by AppSettings.enabledServerTabs.collectAsState()

    val destinations = remember(enabledTabIds, orderedTabIds, vaultEntryHidden, enabledServerTabs) {
        val enabledSet = enabledTabIds.toSet()
        val core = orderedTabIds.filter { it in enabledSet && !(vaultEntryHidden && it == "VAULT") }
            .mapNotNull { id -> MainNavDestination.entries.firstOrNull { it.name == id } }
        val serverDests = buildList {
            if ("TORRENT" in enabledServerTabs) add(MainNavDestination.TORRENT)
            if ("JELLYFIN" in enabledServerTabs) add(MainNavDestination.JELLYFIN)
            if ("NAVIDROME" in enabledServerTabs) add(MainNavDestination.NAVIDROME)
            if ("AUDIOBOOKS" in enabledServerTabs) add(MainNavDestination.AUDIOBOOKS)
        }
        (core + serverDests).ifEmpty { listOf(MainNavDestination.HOME) }
    }

    var selectedDestination by rememberSaveable { mutableStateOf(MainNavDestination.HOME) }
    var requestedNetworkSubTab by rememberSaveable { mutableStateOf(0) }
    var requestedNetworkServerKind by rememberSaveable { mutableStateOf(MediaServerKind.JELLYFIN) }
    var requestedLibraryQuickFilter by rememberSaveable { mutableStateOf("NONE") }
    var requestedLibraryQuickFilterSeq by rememberSaveable { mutableStateOf(0) }
    var isExpandedMusicPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var isHomeSelectionMode by remember { mutableStateOf(false) }
    var isHomeFolderOpen by remember { mutableStateOf(false) }
    var isPlaylistDetailOpen by remember { mutableStateOf(false) }
    var isNetworkSubViewOpen by remember { mutableStateOf(false) }
    var isJellyfinServerOpen by remember { mutableStateOf(false) }
    var isNavidromeServerOpen by remember { mutableStateOf(false) }
    var isAudiobooksServerOpen by remember { mutableStateOf(false) }
    var showStealthVaultOverlay by rememberSaveable { mutableStateOf(false) }
    var showDashboardMenuSheet by remember { mutableStateOf(false) }
    val mainContext = LocalContext.current
    var isNavPillDragging by remember { mutableStateOf(false) }
    var tabNavigationJob by remember { mutableStateOf<Job?>(null) }
    val navTransitionStyle by AppSettings.navTransitionStyle.collectAsState()
    val navAutoCollapseLabels by AppSettings.navAutoCollapseLabels.collectAsState()
    val navPillDragEnabled by AppSettings.navPillDragEnabled.collectAsState()
    var isNavLabelsCollapsed by remember { mutableStateOf(false) }

    val isInsideSubView = when (selectedDestination) {
        MainNavDestination.HOME -> false
        MainNavDestination.LIBRARY -> isHomeFolderOpen
        MainNavDestination.PLAYLISTS -> isPlaylistDetailOpen
        MainNavDestination.NETWORK -> isNetworkSubViewOpen
        MainNavDestination.JELLYFIN -> isJellyfinServerOpen
        MainNavDestination.NAVIDROME -> isNavidromeServerOpen
        MainNavDestination.AUDIOBOOKS -> isAudiobooksServerOpen
        else -> false
    }

    val pagerState = rememberPagerState(
        initialPage = destinations.indexOf(selectedDestination).coerceAtLeast(0),
        pageCount = { destinations.size }
    )
    val coroutineScope = rememberCoroutineScope()

    fun navigateToDestinationIndex(targetIdx: Int) {
        if (targetIdx !in destinations.indices) return
        val dest = destinations[targetIdx]
        selectedDestination = dest
        isNavLabelsCollapsed = false
        if (dest != MainNavDestination.HOME) {
            isHomeSelectionMode = false
        }
        tabNavigationJob?.cancel()
        tabNavigationJob = coroutineScope.launch {
            withFrameNanos { }
            if (navTransitionStyle == "NONE") {
                pagerState.scrollToPage(targetIdx)
            } else {
                pagerState.animateScrollToPage(
                    page = targetIdx,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    fun navigateToTabTarget(rawTarget: String) {
        val parts = rawTarget.split(":", limit = 2)
        val tabName = parts[0]
        val kindArg = parts.getOrNull(1)?.let { kindName ->
            MediaServerKind.entries.firstOrNull { it.name == kindName }
        }
        if (tabName == "VAULT" && destinations.none { it == MainNavDestination.VAULT }) {
            showStealthVaultOverlay = true
            return
        }
        if (tabName == "MUSIC" && parts.getOrNull(1).equals("NOW_PLAYING", ignoreCase = true)) {
            isExpandedMusicPlayerOpen = true
        }
        val directMatch = destinations.firstOrNull { it.name == tabName }
            ?: if (tabName == "LIBRARY") destinations.firstOrNull { it == MainNavDestination.HOME } else null
        if (directMatch != null) {
            if (directMatch == MainNavDestination.NETWORK && kindArg != null) {
                requestedNetworkSubTab = 1
                requestedNetworkServerKind = kindArg
            } else if (directMatch == MainNavDestination.LIBRARY || directMatch == MainNavDestination.HOME) {
                val rawArg = parts.getOrNull(1)?.uppercase()
                val mappedFilter = when (rawArg) {
                    "ALL_VIDEOS" -> "ALL_VIDEOS"
                    "FAVORITES" -> "FAVORITES"
                    "FOLDERS", "NONE" -> "NONE"
                    else -> null
                }
                if (mappedFilter != null) {
                    requestedLibraryQuickFilter = mappedFilter
                    requestedLibraryQuickFilterSeq++
                }
            }
            navigateToDestinationIndex(destinations.indexOf(directMatch))
        } else if (tabName == "STREAMS" || tabName in listOf("JELLYFIN", "NAVIDROME", "AUDIOBOOKS", "EMBY", "JELLYSEERR")) {
            requestedNetworkSubTab = if (tabName == "STREAMS") 0 else 1
            val resolvedKind = kindArg ?: when (tabName) {
                "JELLYFIN" -> MediaServerKind.JELLYFIN
                "NAVIDROME" -> MediaServerKind.NAVIDROME
                "AUDIOBOOKS" -> MediaServerKind.AUDIOBOOKSHELF
                "EMBY" -> MediaServerKind.EMBY
                "JELLYSEERR" -> MediaServerKind.JELLYSEERR
                else -> null
            }
            if (resolvedKind != null) {
                requestedNetworkServerKind = resolvedKind
            }
            destinations.firstOrNull { it == MainNavDestination.NETWORK }?.let { netDest ->
                navigateToDestinationIndex(destinations.indexOf(netDest))
            }
        }
    }

    LaunchedEffect(destinations) {
        if (selectedDestination !in destinations) {
            selectedDestination = destinations.first()
        }
        val idx = destinations.indexOf(selectedDestination).coerceAtLeast(0)
        if (pagerState.currentPage != idx) {
            pagerState.scrollToPage(idx)
        }
    }

    LaunchedEffect(pagerState, destinations) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            destinations.getOrNull(page)?.let { dest ->
                selectedDestination = dest
                isNavLabelsCollapsed = false
                if (dest != MainNavDestination.HOME) {
                    isHomeSelectionMode = false
                }
            }
        }
    }

    LaunchedEffect(requestedDestinationId, destinations) {
        if (!requestedDestinationId.isNullOrBlank()) {
            navigateToTabTarget(requestedDestinationId)
            onConsumeRequestedDestination()
        }
    }

    // Mini-player reactive state
    val isMiniPlayerActive by AppSettings.isMiniPlayerActive.collectAsState()
    val miniPlayerTitle by AppSettings.miniPlayerTitle.collectAsState()
    val miniPlayerSubtitle by AppSettings.miniPlayerSubtitle.collectAsState()
    val isMiniPlayerPlaying by AppSettings.isMiniPlayerPlaying.collectAsState()
    val miniPlayerProgress by AppSettings.miniPlayerProgress.collectAsState()
    val currentAudioTrack by AudioPlayerManager.currentTrack.collectAsState()
    var showMiniEqSheet by remember { mutableStateOf(false) }
    var showMiniSleepSheet by remember { mutableStateOf(false) }

    val pillCollapseNestedScroll = remember(navAutoCollapseLabels) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!navAutoCollapseLabels || source != NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y < -10f) {
                    isNavLabelsCollapsed = true
                } else if (consumed.y > 10f) {
                    isNavLabelsCollapsed = false
                }
                return Offset.Zero
            }
        }
    }
    val navLabelVisibility by animateFloatAsState(
        targetValue = if (navAutoCollapseLabels && isNavLabelsCollapsed && !isNavPillDragging) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "nav_label_visibility"
    )

    val hasWallpaper = com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current
    val surfaceBg = if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = surfaceBg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(surfaceBg)
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isHomeSelectionMode && !showStealthVaultOverlay && !isInsideSubView && !isNavPillDragging,
                beyondViewportPageCount = 0,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.2f,
                    snapAnimationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pillCollapseNestedScroll)
            ) { pageIndex ->
                val destination = destinations.getOrNull(pageIndex) ?: MainNavDestination.HOME
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (navTransitionStyle == "FADE" || navTransitionStyle == "DEPTH") {
                                val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1f, 1f)
                                val absOff = abs(pageOffset)
                                when (navTransitionStyle) {
                                    "FADE" -> {
                                        alpha = (1f - absOff * 0.55f).coerceIn(0f, 1f)
                                        translationX = pageOffset * size.width * 0.2f
                                    }
                                    "DEPTH" -> {
                                        val scale = 1f - absOff * 0.06f
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (1f - absOff * 0.35f).coerceIn(0f, 1f)
                                    }
                                }
                            }
                        }
                ) {
                when (destination) {
                    MainNavDestination.HOME, MainNavDestination.LIBRARY -> {
                        LibraryScreen(
                            continueWatchingVideos = continueWatchingVideos,
                            recentlyAddedVideos = recentlyAddedVideos,
                            allVideos = allVideos,
                            folders = folders,
                            watchStreakGoal = watchStreakGoal,
                            onVideoClick = onVideoClick,
                            onVideoQueuePlay = onVideoQueuePlay,
                            onPlayNetworkStreamClick = onPlayNetworkStreamClick,
                            onPlayResolvedStream = onPlayResolvedStream,
                            isMiniPlayerActive = isMiniPlayerActive,
                            hasFloatingNavBar = destinations.size > 1,
                            onRefreshClick = onRefreshLibrary,
                            onNavigateTab = ::navigateToTabTarget,
                            onDeleteVideoClick = onDeleteVideoClick,
                            onDeleteVideosBatch = onDeleteVideosBatch,
                            onToggleVideoWatched = onToggleVideoWatched,
                            onToggleFolderWatched = onToggleFolderWatched,
                            onOpenVaultClick = {
                                val vaultIdx = destinations.indexOf(MainNavDestination.VAULT)
                                if (vaultIdx >= 0) {
                                    navigateToDestinationIndex(vaultIdx)
                                } else {
                                    showStealthVaultOverlay = true
                                }
                            },
                            onSelectionModeChange = { active -> isHomeSelectionMode = active },
                            onFolderOpenChanged = { open -> isHomeFolderOpen = open },
                            onOpenSystemPickerFile = onOpenSystemPickerFile,
                            requestedQuickFilter = requestedLibraryQuickFilter,
                            requestedQuickFilterSeq = requestedLibraryQuickFilterSeq,
                            isLoading = isLibraryLoading || !hasCompletedInitialLoad,
                            onRequestMediaPermission = onRequestMediaPermission
                        )
                    }

                    MainNavDestination.MUSIC -> {
                        MusicScreen(
                            onTrackPlay = { title, artist ->
                                AppSettings.updateMiniPlayer(title, artist, true)
                            },
                            onOpenNowPlaying = {
                                isExpandedMusicPlayerOpen = true
                            }
                        )
                    }

                    MainNavDestination.RECENTS -> {
                        RecentsHistoryModule(
                            historyEntries = historyEntries,
                            allVideos = allVideos,
                            onResumeEntry = { entry ->
                                val localMatch = allVideos.firstOrNull { it.uri == entry.uri }
                                if (localMatch != null) {
                                    onVideoClick(localMatch)
                                } else {
                                    onPlayUriWithTitle(entry.uri, entry.title, entry.positionMs)
                                }
                            },
                            onRemoveEntry = { entry -> onRemoveHistoryEntry(entry.uri) },
                            onClearAll = onClearHistory,
                            onDeleteLocalFiles = onDeleteHistoryFiles
                        )
                    }

                    MainNavDestination.PLAYLISTS -> {
                        PlaylistsModule(
                            allVideos = allVideos,
                            onPlayQueue = { firstVideo, playlistQueue ->
                                onVideoQueuePlay(firstVideo, playlistQueue)
                            },
                            onPlayStreamUrl = onPlayNetworkStreamClick,
                            onDetailOpenChanged = { open -> isPlaylistDetailOpen = open }
                        )
                    }

                    MainNavDestination.STREAMS,
                    MainNavDestination.TORRENT -> {
                        var activeTorrentSheetLink by remember { mutableStateOf<String?>(null) }
                        NextDiscoverScreen(
                            onOpenTorrentLink = { link -> activeTorrentSheetLink = link },
                            onPlayResolvedStream = onPlayResolvedStream
                        )
                        TorrentFilesSheet(
                            targetLink = activeTorrentSheetLink,
                            onDismiss = { activeTorrentSheetLink = null },
                            onPlayFile = { streamUrl, fileTitle, _, headers ->
                                activeTorrentSheetLink = null
                                onPlayResolvedStream(streamUrl, fileTitle, null, headers)
                            }
                        )
                    }

                    MainNavDestination.NETWORK -> {
                        NetworkHubModule(
                            selectedSubTab = requestedNetworkSubTab,
                            onSelectSubTab = { requestedNetworkSubTab = it },
                            requestedMediaKind = requestedNetworkServerKind,
                            onSelectMediaKind = { requestedNetworkServerKind = it },
                            isMiniPlayerActive = isMiniPlayerActive,
                            onPlayStream = onPlayNetworkStreamClick,
                            onPlayResolvedStream = onPlayResolvedStream,
                            onPlayResolvedQueue = onPlayResolvedQueue,
                            onPlayUriWithTitle = onPlayUriWithTitle,
                            onSubViewOpenChanged = { open -> isNetworkSubViewOpen = open }
                        )
                    }

                    MainNavDestination.JELLYFIN -> {
                        MediaServerTabContent(
                            kind = MediaServerKind.JELLYFIN,
                            onPlayVideoUrl = onPlayUriWithTitle,
                            onBrowsingStateChanged = { open -> isJellyfinServerOpen = open }
                        )
                    }

                    MainNavDestination.NAVIDROME -> {
                        MediaServerTabContent(
                            kind = MediaServerKind.NAVIDROME,
                            onPlayVideoUrl = onPlayUriWithTitle,
                            onBrowsingStateChanged = { open -> isNavidromeServerOpen = open }
                        )
                    }

                    MainNavDestination.AUDIOBOOKS -> {
                        MediaServerTabContent(
                            kind = MediaServerKind.AUDIOBOOKSHELF,
                            onPlayVideoUrl = onPlayUriWithTitle,
                            onBrowsingStateChanged = { open -> isAudiobooksServerOpen = open }
                        )
                    }

                    MainNavDestination.VAULT -> {
                        VaultScreen(
                            allVideos = allScannedVideos,
                            onVideoClick = onVideoClick,
                            onPlayVideo = onVideoClick,
                            onVaultMembershipChanged = onRefreshLibrary
                        )
                    }
                }
                }
            }

            if (showStealthVaultOverlay) {
                BackHandler { showStealthVaultOverlay = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    VaultScreen(
                        allVideos = allScannedVideos,
                        onVideoClick = onVideoClick,
                        onPlayVideo = onVideoClick,
                        onCloseClick = { showStealthVaultOverlay = false },
                        onVaultMembershipChanged = onRefreshLibrary
                    )
                    IconButton(
                        onClick = { showStealthVaultOverlay = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Vault",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Floating Bottom Dock (Mini-player & Pill Navigation Bar)
            val isBottomDockVisible = (isMiniPlayerActive && !isHomeSelectionMode && !showStealthVaultOverlay) ||
                (destinations.size > 1 && !isHomeSelectionMode && !showStealthVaultOverlay && !isInsideSubView)
            val bottomDockScrimAlpha by animateFloatAsState(
                targetValue = if (isBottomDockVisible) 1f else 0f,
                animationSpec = tween(durationMillis = 200),
                label = "bottom_dock_scrim_alpha"
            )
            val bottomDockScrimColor = MaterialTheme.colorScheme.background
            val bottomDockScrimBrush = remember(bottomDockScrimColor) {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.35f to bottomDockScrimColor.copy(alpha = 0.58f),
                    0.68f to bottomDockScrimColor.copy(alpha = 0.86f),
                    1.0f to bottomDockScrimColor.copy(alpha = 0.94f)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .drawBehind {
                        if (bottomDockScrimAlpha > 0.01f) {
                            drawRect(brush = bottomDockScrimBrush, alpha = bottomDockScrimAlpha)
                        }
                    }
                    .padding(top = 28.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = isMiniPlayerActive && !isHomeSelectionMode && !showStealthVaultOverlay,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(280)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220))
                ) {
                    SwipeableMiniPlayerDock(
                        title = miniPlayerTitle,
                        subtitle = miniPlayerSubtitle,
                        isPlaying = isMiniPlayerPlaying,
                        progress = miniPlayerProgress,
                        artworkUri = currentAudioTrack?.artworkUri,
                        onPlayPauseClick = { AudioPlayerManager.togglePlayPause() },
                        onNextClick = { AudioPlayerManager.playNext() },
                        onCloseClick = { AudioPlayerManager.release() },
                        onExpandClick = { isExpandedMusicPlayerOpen = true }
                    )
                }

                AnimatedVisibility(
                    visible = destinations.size > 1 && !isHomeSelectionMode && !showStealthVaultOverlay && !isInsideSubView,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(240)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(180))
                ) {
                    MainBottomNavBarIsolated(
                        destinations = destinations,
                        selectedDestination = selectedDestination,
                        pagerState = pagerState,
                        navDragEnabled = navPillDragEnabled,
                        labelVisibility = navLabelVisibility,
                        onDragStateChanged = { dragging ->
                            isNavPillDragging = dragging
                            if (dragging) isNavLabelsCollapsed = false
                        },
                        onDestinationSelected = { dest ->
                            val targetIdx = destinations.indexOf(dest)
                            if (targetIdx >= 0) {
                                navigateToDestinationIndex(targetIdx)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // Expanded Music Player in-window overlay (avoids Material3 ModalBottomSheet Dialog drag flicker)
    val expandedTrack by AudioPlayerManager.currentTrack.collectAsState()
    val expandedSleepRemainingMs by AudioPlayerManager.sleepTimerRemainingMs.collectAsState()
    com.cmstudio.player.ui.music.NowPlayingOverlaySheet(
        visible = isExpandedMusicPlayerOpen && expandedTrack != null,
        onDismiss = { isExpandedMusicPlayerOpen = false }
    ) {
        val activeTrack = expandedTrack
        if (activeTrack != null) {
            val isMusicPlaying by AudioPlayerManager.isPlaying.collectAsState()
            val currentPosMs by AudioPlayerManager.currentPositionMs.collectAsState()
            val durationMs by AudioPlayerManager.durationMs.collectAsState()
            val isShuffle by AudioPlayerManager.isShuffle.collectAsState()
            val isRepeat by AudioPlayerManager.isRepeat.collectAsState()

            FullNowPlayingContent(
                track = activeTrack,
                isPlaying = isMusicPlaying,
                currentPosMs = currentPosMs,
                durationMs = durationMs,
                isShuffle = isShuffle,
                isRepeat = isRepeat,
                sleepRemainingMs = expandedSleepRemainingMs,
                onPlayPauseClick = { AudioPlayerManager.togglePlayPause() },
                onSeekMs = { AudioPlayerManager.seekTo(it) },
                onNextClick = { AudioPlayerManager.playNext() },
                onPrevClick = { AudioPlayerManager.playPrevious() },
                onShuffleClick = { AudioPlayerManager.toggleShuffle() },
                onRepeatClick = { AudioPlayerManager.toggleRepeat() },
                onOpenEqualizer = { showMiniEqSheet = true },
                onOpenSleepTimer = { showMiniSleepSheet = true },
                onOpenInVideoPlayer = { trackToOpen ->
                    isExpandedMusicPlayerOpen = false
                    val openUri = if (trackToOpen.isRadio && trackToOpen.streamUrl.isNotBlank()) {
                        runCatching { Uri.parse(trackToOpen.streamUrl) }.getOrDefault(trackToOpen.uri)
                    } else {
                        trackToOpen.uri
                    }
                    val videoIntent = android.content.Intent(
                        mainContext,
                        com.cmstudio.player.ui.player.ModernPlayerActivity::class.java
                    ).apply {
                        action = android.content.Intent.ACTION_VIEW
                        setDataAndType(openUri, "audio/*")
                        putExtra("video_uri", openUri.toString())
                        putExtra("video_title", trackToOpen.title)
                        putExtra("from_home", true)
                        putExtra(com.cmstudio.player.ui.music.AudioIntentHelper.EXTRA_FORCE_VIDEO_PLAYER, true)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { mainContext.startActivity(videoIntent) }
                },
                onMinimizeClick = { isExpandedMusicPlayerOpen = false }
            )
        }
    }

    if (showMiniEqSheet) {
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
            onDismiss = { showMiniEqSheet = false }
        )
    }

    if (showMiniSleepSheet) {
        val sleepRemainingMs by AudioPlayerManager.sleepTimerRemainingMs.collectAsState()
        val curPos by AudioPlayerManager.currentPositionMs.collectAsState()
        val curDur by AudioPlayerManager.durationMs.collectAsState()
        SleepTimerBottomSheet(
            remainingMs = sleepRemainingMs,
            untilEndOfVideo = false,
            sheetColor = Color(0xFF161622),
            accent = MaterialTheme.colorScheme.primary,
            onAccent = MaterialTheme.colorScheme.onPrimary,
            onSetMinutes = { AudioPlayerManager.setSleepTimerMinutes(it) },
            onSetEndOfVideo = {
                AudioPlayerManager.setSleepTimerMinutes(((curDur - curPos) / 60_000L).toInt().coerceAtLeast(1))
            },
            onCancel = { AudioPlayerManager.cancelSleepTimer() },
            onDismiss = { showMiniSleepSheet = false }
        )
    }

    if (showDashboardMenuSheet) {
        val menuSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        DashboardMenuSheet(
            sheetState = menuSheetState,
            onDismiss = { showDashboardMenuSheet = false },
            onOpenUrlStream = {
                navigateToTabTarget("STREAMS")
            },
            onResumeLastVideo = {
                val topResume = continueWatchingVideos.firstOrNull()
                if (topResume != null) {
                    onVideoClick(topResume)
                } else {
                    val lastHist = historyEntries.firstOrNull()
                    if (lastHist != null) {
                        onPlayUriWithTitle(lastHist.uri, lastHist.title, lastHist.positionMs)
                    }
                }
            },
            onOpenSecureFolder = {
                val vaultIdx = destinations.indexOf(MainNavDestination.VAULT)
                if (vaultIdx >= 0) {
                    navigateToDestinationIndex(vaultIdx)
                } else {
                    showStealthVaultOverlay = true
                }
            },
            onOpenMediaServers = {
                navigateToTabTarget("NETWORK:JELLYFIN")
            },
            onOpenTorrentSetup = {
                AppSettings.setServerTabEnabled("TORRENT", true)
                AppSettings.setTorrentSetupCompleted(false)
                navigateToTabTarget("TORRENT")
            },
            onOpenSettings = {
                mainContext.startActivity(android.content.Intent(mainContext, ModernSettingsActivity::class.java))
            },
            onOpenAbout = {
                mainContext.startActivity(
                    android.content.Intent(mainContext, ModernSettingsActivity::class.java)
                        .putExtra(ModernSettingsActivity.EXTRA_CATEGORY, "ABOUT")
                )
            }
        )
    }
}

@Composable
private fun MainBottomNavBarIsolated(
    destinations: List<MainNavDestination>,
    selectedDestination: MainNavDestination,
    pagerState: androidx.compose.foundation.pager.PagerState,
    navDragEnabled: Boolean,
    labelVisibility: Float,
    onDragStateChanged: (Boolean) -> Unit,
    onDestinationSelected: (MainNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val pageProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (destinations.size - 1).coerceAtLeast(0).toFloat())
    ExpressivePillNavigationBar(
        destinations = destinations,
        selectedDestination = selectedDestination,
        pageProgress = pageProgress,
        isPagerScrolling = pagerState.isScrollInProgress,
        navDragEnabled = navDragEnabled,
        labelVisibility = labelVisibility,
        onDragStateChanged = onDragStateChanged,
        onDestinationSelected = onDestinationSelected,
        modifier = modifier
    )
}

@Composable
private fun ExpressivePillNavigationBar(
    destinations: List<MainNavDestination>,
    selectedDestination: MainNavDestination,
    pageProgress: Float = 0f,
    isPagerScrolling: Boolean = false,
    navDragEnabled: Boolean = true,
    labelVisibility: Float = 1f,
    onDragStateChanged: (Boolean) -> Unit = {},
    onDestinationSelected: (MainNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hapticEnabled by AppSettings.hapticFeedback.collectAsState()
    val isLiquidGlass by AppSettings.isLiquidGlassEnabled.collectAsState()
    val glassOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scrollState = rememberScrollState()

    val count = destinations.size
    val selectedIndex = remember(selectedDestination, destinations) {
        destinations.indexOf(selectedDestination).coerceAtLeast(0)
    }

    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var lastHoveredIndex by remember(selectedIndex) { mutableStateOf(selectedIndex) }

    val targetIndex = dragPosition ?: if (count > 0) {
        pageProgress.coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())
    } else {
        selectedIndex.toFloat()
    }

    val pillAnim = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(targetIndex, dragPosition, isPagerScrolling, count) {
        if (count <= 0) return@LaunchedEffect
        if (dragPosition != null || isPagerScrolling) {
            pillAnim.snapTo(targetIndex)
        } else if (abs(pillAnim.value - targetIndex) > 0.001f) {
            pillAnim.animateTo(
                targetValue = targetIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }
    val effectivePos = dragPosition ?: pillAnim.value

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val maxPillWidth = (maxWidth - 8.dp).coerceAtLeast(180.dp)
            if (count == 0) return@BoxWithConstraints

            val compactWidthDp = 46.dp
            val tabGapDp = 4.dp
            val pillInnerPadDp = 6.dp
            val compactWidthPx = with(density) { compactWidthDp.toPx() }
            val gapPx = with(density) { tabGapDp.toPx() }
            val innerPadPx = with(density) { pillInnerPadDp.toPx() }
            val vis = labelVisibility.coerceIn(0f, 1f)

            val tabFractions = FloatArray(count) { idx ->
                (1f - abs(effectivePos - idx)).coerceIn(0f, 1f)
            }
            val tabWidthsPx = FloatArray(count) { idx ->
                val expandedPx = with(density) { destinations[idx].activeWidth.toPx() }
                val effectiveExpandedPx = compactWidthPx + (expandedPx - compactWidthPx) * vis
                compactWidthPx + (effectiveExpandedPx - compactWidthPx) * tabFractions[idx]
            }
            val tabStartsPx = FloatArray(count)
            val tabCentersList = ArrayList<Float>(count)
            var cursorPx = innerPadPx
            for (i in 0 until count) {
                tabStartsPx[i] = cursorPx
                tabCentersList.add(cursorPx + tabWidthsPx[i] / 2f)
                cursorPx += tabWidthsPx[i] + if (i < count - 1) gapPx else innerPadPx
            }
            val totalContentWidthDp = with(density) { cursorPx.toDp() }
            val latestCenters = rememberUpdatedState(tabCentersList.toList())

            val floorIdx = floor(effectivePos).toInt().coerceIn(0, count - 1)
            val ceilIdx = ceil(effectivePos).toInt().coerceIn(0, count - 1)
            val posFrac = (effectivePos - floorIdx).coerceIn(0f, 1f)
            val lensStartPx = tabStartsPx[floorIdx] + (tabStartsPx[ceilIdx] - tabStartsPx[floorIdx]) * posFrac
            val lensWidthPx = tabWidthsPx[floorIdx] + (tabWidthsPx[ceilIdx] - tabWidthsPx[floorIdx]) * posFrac

            LaunchedEffect(selectedIndex, count) {
                if (dragPosition == null && scrollState.maxValue > 0) {
                    val centerPx = latestCenters.value.getOrNull(selectedIndex) ?: return@LaunchedEffect
                    val marginPx = with(density) { 48.dp.toPx() }
                    val shift = MpvxNavPillMath.autoScrollDelta(
                        lensCenterPx = centerPx,
                        scrollPx = scrollState.value.toFloat(),
                        viewportPx = scrollState.viewportSize.toFloat(),
                        marginPx = marginPx
                    )
                    if (shift != 0f) {
                        scrollState.animateScrollTo(
                            (scrollState.value + shift).roundToInt().coerceIn(0, scrollState.maxValue)
                        )
                    }
                }
            }

            val pillContainerColor = if (isLiquidGlass) {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = (glassOpacity * 0.90f).coerceIn(0.58f, 0.95f))
            } else {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f)
            }
            val pillBorderColor = if (isLiquidGlass) {
                Color.White.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }

            Surface(
                shape = CircleShape,
                color = pillContainerColor,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = pillBorderColor
                )
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = maxPillWidth)
                        .height(56.dp)
                        .clip(CircleShape)
                        .then(
                            if (navDragEnabled) {
                                Modifier.mpvxNavPillDragGesture(
                                    tabCount = count,
                                    selectedIndex = selectedIndex,
                                    isRtl = isRtl,
                                    tabCenters = { latestCenters.value },
                                    scrollState = scrollState,
                                    onDragPosition = { pos ->
                                        dragPosition = pos
                                        onDragStateChanged(pos != null)
                                    },
                                    onHoverChanged = { idx ->
                                        if (idx != lastHoveredIndex) {
                                            lastHoveredIndex = idx
                                            if (hapticEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onRelease = { targetIdx ->
                                        destinations.getOrNull(targetIdx)?.let(onDestinationSelected)
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                        .horizontalScroll(scrollState),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .width(totalContentWidthDp)
                            .height(44.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        // Hardware accelerated sliding active pill lens
                        Box(
                            modifier = Modifier
                                .width(with(density) { lensWidthPx.toDp() })
                                .height(44.dp)
                                .graphicsLayer {
                                    translationX = if (isRtl) -lensStartPx else lensStartPx
                                }
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    )
                                )
                        )

                        // Tab Items Layer
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = pillInnerPadDp),
                            horizontalArrangement = Arrangement.spacedBy(tabGapDp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val unselectedNav = MaterialTheme.colorScheme.onSurfaceVariant
                            val selectedNav = MaterialTheme.colorScheme.onPrimary
                            destinations.forEachIndexed { index, dest ->
                                val progress = tabFractions[index]
                                val contentColor = androidx.compose.ui.graphics.lerp(
                                    unselectedNav,
                                    selectedNav,
                                    progress
                                )
                                val iconScale = androidx.compose.ui.util.lerp(1.0f, 1.08f, progress)

                                Box(
                                    modifier = Modifier
                                        .width(with(density) { tabWidthsPx[index].toDp() })
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                if (hapticEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onDestinationSelected(dest)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            dest.icon,
                                            contentDescription = dest.title,
                                            tint = contentColor,
                                            modifier = Modifier
                                                .size(21.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                        val labelReveal = progress * vis
                                        if (labelReveal > 0.25f) {
                                            val labelAlpha = ((labelReveal - 0.25f) / 0.75f).coerceIn(0f, 1f)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = dest.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = contentColor,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip,
                                                modifier = Modifier.graphicsLayer { alpha = labelAlpha }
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
}

@Composable
fun RecentsHistoryModule(
    historyEntries: List<PlaybackHistoryEntry>,
    allVideos: List<MediaVideoItem>,
    onResumeEntry: (PlaybackHistoryEntry) -> Unit,
    onRemoveEntry: (PlaybackHistoryEntry) -> Unit,
    onClearAll: () -> Unit,
    onDeleteLocalFiles: (List<PlaybackHistoryEntry>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeFilter by AppSettings.recentsFilter.collectAsState()
    val isGridView by AppSettings.recentsGridView.collectAsState()
    val thumbRevision by StreamThumbnailStore.revision.collectAsState()
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var deleteLocalOnClear by remember { mutableStateOf(false) }
    var pendingRemoveEntry by remember { mutableStateOf<PlaybackHistoryEntry?>(null) }
    var deleteLocalOnSingle by remember { mutableStateOf(false) }
    val localMap = remember(allVideos) { allVideos.associateBy { it.uri } }

    val filteredEntries = remember(historyEntries, activeFilter) {
        when (activeFilter) {
            "VIDEO" -> historyEntries.filterNot { it.isAudio }
            "AUDIO" -> historyEntries.filter { it.isAudio }
            else -> historyEntries
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Playback History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "${filteredEntries.size} recently played items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { AppSettings.setRecentsGridView(!isGridView) }) {
                        Icon(
                            imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            contentDescription = "Toggle Layout",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (historyEntries.isNotEmpty()) {
                        TextButton(onClick = {
                            deleteLocalOnClear = false
                            showClearConfirm = true
                        }) {
                            Text("Clear All", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All", "VIDEO" to "Video", "AUDIO" to "Audio").forEach { (id, label) ->
                        FilterChip(
                            selected = activeFilter == id,
                            onClick = { AppSettings.setRecentsFilter(id) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isGridView) 2 else 1),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

        if (filteredEntries.isEmpty()) {
            item(key = "empty_recents", span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No Recents Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Videos, audio tracks, and streams save their resume timestamps here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredEntries.size, key = { idx -> val e = filteredEntries[idx]; "${idx}_${e.uri}_${e.lastPlayedAtMs}" }) { idx ->
                val entry = filteredEntries[idx]
                val localVideo = localMap[entry.uri]
                val thumbModel = remember(entry.uri, localVideo?.thumbnailUri, thumbRevision) {
                    localVideo?.thumbnailUri ?: if (!entry.isAudio) {
                        StreamThumbnailStore.resolveThumbnailModel(context, entry.uri)
                    } else null
                }
                val displayTitle = remember(entry.uri, entry.title, entry.isNetwork) {
                    if (entry.isNetwork) {
                        StreamTitleResolver.resolveBestTitle(
                            explicitTitle = entry.title.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
                            uriString = entry.uri.toString(),
                            contentDisposition = null,
                            fallback = "Video"
                        )
                    } else {
                        entry.title
                    }
                }
                val dateStr = remember(entry.lastPlayedAtMs) {
                    if (entry.lastPlayedAtMs > 0L) {
                        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(entry.lastPlayedAtMs))
                    } else ""
                }
                val posLabel = when {
                    entry.played -> "Watched"
                    entry.positionMs > 0L -> "At ${formatDurationMs(entry.positionMs)}" +
                        if (entry.durationMs > 0L) " / ${formatDurationMs(entry.durationMs)}" else ""
                    entry.durationMs > 0L -> formatDurationMs(entry.durationMs)
                    entry.isNetwork -> StreamTitleResolver.safeSourceLabel(entry.uri.toString(), null)
                    else -> "Saved"
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onResumeEntry(entry) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    if (isGridView) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF141820)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbModel != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(thumbModel).crossfade(true).build(),
                                        contentDescription = displayTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (entry.isAudio) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(displayTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(posLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                IconButton(
                                    onClick = {
                                        deleteLocalOnSingle = false
                                        pendingRemoveEntry = entry
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove from Recents", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 92.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF141820)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbModel != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(thumbModel)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = displayTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (entry.isAudio) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    displayTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(posLabel, dateStr.takeIf { it.isNotBlank() }).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entry.progress > 0.01f && !entry.played) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { entry.progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            IconButton(onClick = {
                                deleteLocalOnSingle = false
                                pendingRemoveEntry = entry
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from Recents",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
    }

    pendingRemoveEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveEntry = null },
            title = { Text("Remove History Entry?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!target.isNetwork) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { deleteLocalOnSingle = !deleteLocalOnSingle }
                        ) {
                            Checkbox(checked = deleteLocalOnSingle, onCheckedChange = { deleteLocalOnSingle = it })
                            Text("Also delete original local file from device", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (deleteLocalOnSingle && !target.isNetwork) {
                            onDeleteLocalFiles(listOf(target))
                        }
                        onRemoveEntry(target)
                        pendingRemoveEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveEntry = null }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirm) {
        val localCount = historyEntries.count { !it.isNetwork }
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Playback History?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This removes all saved history entries and resume timestamps.")
                    if (localCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { deleteLocalOnClear = !deleteLocalOnClear }
                        ) {
                            Checkbox(checked = deleteLocalOnClear, onCheckedChange = { deleteLocalOnClear = it })
                            Text("Also delete $localCount original local media file(s)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (deleteLocalOnClear) {
                            onDeleteLocalFiles(historyEntries.filter { !it.isNetwork })
                        }
                        showClearConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun PlaylistsModule(
    allVideos: List<MediaVideoItem>,
    onPlayQueue: (MediaVideoItem, List<MediaVideoItem>) -> Unit,
    onPlayStreamUrl: (String) -> Unit,
    onDetailOpenChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlists by AppSettings.userPlaylists.collectAsState()
    val favoriteUris by AppSettings.favoriteVideoUris.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportM3uDialog by remember { mutableStateOf(false) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedVirtualId by remember { mutableStateOf<String?>(null) }
    var showAddItemsDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<UserPlaylist?>(null) }

    val videoMap = remember(allVideos) { allVideos.associateBy { it.id } }
    val favoriteVideos = remember(allVideos, favoriteUris) {
        allVideos.filter { it.id in favoriteUris || it.uri.toString() in favoriteUris }
    }
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
    val isDetailOpen = selectedPlaylist != null || selectedVirtualId != null

    LaunchedEffect(isDetailOpen) {
        onDetailOpenChanged(isDetailOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onDetailOpenChanged(false) }
    }

    val importM3uUri: (Uri) -> Unit = { pickedUri ->
        scope.launch {
            val appCtx = context.applicationContext
            val entries = withContext(Dispatchers.IO) {
                val lines = runCatching {
                    appCtx.contentResolver.openInputStream(pickedUri)?.bufferedReader()?.use { reader ->
                        val out = ArrayList<String>()
                        var bytes = 0L
                        while (out.size < 10_000) {
                            val line = reader.readLine() ?: break
                            bytes += line.length
                            if (bytes > 10L * 1024L * 1024L) break
                            out.add(line)
                        }
                        out
                    } ?: emptyList()
                }.getOrDefault(emptyList())
                NetworkBrowserClient.parseM3uLines("", lines)
            }
            if (entries.isEmpty()) {
                Toast.makeText(context, "No stream entries found in selected M3U file", Toast.LENGTH_SHORT).show()
            } else {
                val plName = pickedUri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Imported M3U" } ?: "Imported M3U"
                val target = selectedPlaylist ?: AppSettings.createPlaylist(plName)
                val added = AppSettings.addVideosToPlaylistAsync(target.id, entries.map { it.url })
                selectedPlaylistId = target.id
                Toast.makeText(context, "Imported $added entries into ${target.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val fallbackM3uPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri ->
        if (pickedUri != null) importM3uUri(pickedUri)
    }

    val m3uFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) importM3uUri(pickedUri)
    }

    val launchM3uPickerSafe: () -> Unit = {
        val opened = runCatching { m3uFilePicker.launch(arrayOf("*/*")) }.isSuccess
        if (!opened) {
            val fallbackOk = runCatching { fallbackM3uPicker.launch("*/*") }.isSuccess
            if (!fallbackOk) {
                Toast.makeText(context, "No file picker available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (selectedPlaylist != null || selectedVirtualId != null) {
        BackHandler {
            selectedPlaylistId = null
            selectedVirtualId = null
        }
        val isVirtual = selectedVirtualId != null
        val activeTitle = when {
            selectedPlaylist != null -> selectedPlaylist.name
            selectedVirtualId == "FAVORITES" -> "Favorites"
            else -> "All Videos"
        }
        val resolvedVideos = remember(selectedPlaylist, selectedVirtualId, videoMap, allVideos, favoriteVideos) {
            when {
                selectedPlaylist != null -> selectedPlaylist.itemUris.mapNotNull { uriStr ->
                    videoMap[uriStr] ?: runCatching { Uri.parse(uriStr) }.getOrNull()?.let { uri ->
                        val title = uri.lastPathSegment?.ifBlank { uriStr } ?: uriStr
                        MediaVideoItem(id = uriStr, title = title, uri = uri, sourceTag = "Playlist")
                    }
                }
                selectedVirtualId == "FAVORITES" -> favoriteVideos
                else -> allVideos
            }
        }

        Column(
            modifier = modifier
                .fillMaxSize()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        selectedPlaylistId = null
                        selectedVirtualId = null
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("${resolvedVideos.size} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!isVirtual && selectedPlaylist != null) {
                        IconButton(onClick = { launchM3uPickerSafe() }) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "Import Local M3U", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showImportM3uDialog = true }) {
                            Icon(Icons.Rounded.Link, contentDescription = "Import M3U URL", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { renameTarget = selectedPlaylist }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showAddItemsDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Videos", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {

            if (resolvedVideos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onPlayQueue(resolvedVideos.first(), resolvedVideos) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All (${resolvedVideos.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            val shuffled = resolvedVideos.shuffled()
                            onPlayQueue(shuffled.first(), shuffled)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
            }

            if (resolvedVideos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (selectedVirtualId == "FAVORITES") "No Favorites marked yet" else "Playlist is empty",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!isVirtual) {
                            OutlinedButton(onClick = { showAddItemsDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Local Videos")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    itemsIndexed(resolvedVideos, key = { idx, item -> "${idx}_${item.id}" }) { index, video ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (video.id.startsWith("http", ignoreCase = true) && video.id !in videoMap) {
                                        onPlayStreamUrl(video.id)
                                    } else {
                                        onPlayQueue(video, resolvedVideos)
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.extendedColors.cardBackground)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(video.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (video.durationText.isNotBlank()) {
                                        Text("${video.durationText} • ${video.sizeText}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (!isVirtual && selectedPlaylist != null) {
                                    IconButton(
                                        onClick = { AppSettings.moveVideoInPlaylist(selectedPlaylist.id, index, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { AppSettings.moveVideoInPlaylist(selectedPlaylist.id, index, +1) },
                                        enabled = index < resolvedVideos.lastIndex,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { AppSettings.removeVideoFromPlaylist(selectedPlaylist.id, video.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    } else {
        Column(
            modifier = modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Playlists",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${playlists.size} saved playlists",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { launchM3uPickerSafe() }) {
                        Icon(
                            Icons.Rounded.UploadFile,
                            contentDescription = "Open Local M3U File",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showImportM3uDialog = true }) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = "Import M3U URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showCreateDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item(key = "virtual_playlists") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedVirtualId = "ALL_VIDEOS" },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("All Videos", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("${allVideos.size} items", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedVirtualId = "FAVORITES" },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFE11D48).copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Favorites", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("${favoriteVideos.size} items", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                if (playlists.isEmpty()) {
                    item(key = "empty_playlists") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    "No Custom Playlists Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Create a playlist or import an .m3u/.m3u8 URL or local file.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create Playlist")
                                }
                            }
                        }
                    }
                } else {
                itemsIndexed(playlists, key = { _, it -> it.id }) { pIndex, playlist ->
                    val mosaicModels = remember(playlist, videoMap) {
                        playlist.itemUris.mapNotNull { key ->
                            videoMap[key]?.thumbnailUri ?: runCatching { Uri.parse(key) }.getOrNull()
                                ?.takeIf { it.scheme == "content" || it.scheme == "file" }
                        }.distinct().take(4)
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPlaylistId = playlist.id },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FourArtMosaicBox(models = mosaicModels, size = 54.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    if (playlist.itemUris.size == 1) "1 video" else "${playlist.itemUris.size} videos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { AppSettings.movePlaylist(playlist.id, -1) },
                                enabled = pIndex > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move playlist up", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = { AppSettings.movePlaylist(playlist.id, +1) },
                                enabled = pIndex < playlists.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move playlist down", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { AppSettings.deletePlaylist(playlist.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Playlist", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
    }

    if (showImportM3uDialog) {
        var m3uUrl by remember { mutableStateOf("") }
        var m3uUserAgent by remember { mutableStateOf("MPVXPlayer/1.0") }
        var isFetching by remember { mutableStateOf(false) }
        var fetchErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isFetching) showImportM3uDialog = false },
            title = { Text("Import M3U Playlist URL", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = m3uUrl,
                        onValueChange = { m3uUrl = it; fetchErr = null },
                        label = { Text("M3U / M3U8 URL") },
                        placeholder = { Text("https://example.com/playlist.m3u") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = m3uUserAgent,
                        onValueChange = { m3uUserAgent = it },
                        label = { Text("Custom User-Agent") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (fetchErr != null) {
                        Text(fetchErr!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = m3uUrl.isNotBlank() && !isFetching,
                    onClick = {
                        scope.launch {
                            isFetching = true
                            fetchErr = null
                            when (val res = NetworkBrowserClient.fetchM3uWithHeaders(m3uUrl.trim(), userAgent = m3uUserAgent.trim().ifBlank { "MPVXPlayer/1.0" })) {
                                is NetworkBrowseResult.Success -> {
                                    if (res.entries.isEmpty()) {
                                        fetchErr = "No stream links found inside M3U."
                                    } else {
                                        val plName = runCatching { Uri.parse(m3uUrl.trim()).lastPathSegment }.getOrNull()
                                            ?.substringBeforeLast('.')?.ifBlank { "M3U Stream" } ?: "M3U Stream"
                                        val target = selectedPlaylist ?: AppSettings.createPlaylist(plName)
                                        val added = AppSettings.addVideosToPlaylistAsync(target.id, res.entries.map { it.url })
                                        selectedPlaylistId = target.id
                                        showImportM3uDialog = false
                                        Toast.makeText(context, "Imported $added M3U links", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                is NetworkBrowseResult.Failure -> {
                                    fetchErr = res.message
                                }
                            }
                            isFetching = false
                        }
                    }
                ) {
                    Text(if (isFetching) "Importing..." else "Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isFetching) showImportM3uDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Watch Later, Action Clips...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            val created = AppSettings.createPlaylist(name)
                            showCreateDialog = false
                            selectedPlaylistId = created.id
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    AppSettings.renamePlaylist(target.id, newName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddItemsDialog && selectedPlaylist != null) {
        var addTab by remember { mutableStateOf("VIDEOS") }
        val selectedUriSet = remember(selectedPlaylist.itemUris) { selectedPlaylist.itemUris.toHashSet() }
        val videoFolderGroups = remember(allVideos) {
            allVideos.groupBy { video ->
                video.folderId.ifBlank {
                    video.relativePath.trimEnd('/').ifBlank {
                        video.folderName.ifBlank { "Videos" }
                    }
                }
            }.entries.sortedBy { entry ->
                (entry.value.firstOrNull()?.folderName?.ifBlank { entry.key.substringAfterLast('/') } ?: entry.key).lowercase(Locale.ROOT)
            }
        }
        AlertDialog(
            onDismissRequest = { showAddItemsDialog = false },
            title = { Text("Add to ${selectedPlaylist.name}", fontWeight = FontWeight.Bold) },
            text = {
                if (allVideos.isEmpty()) {
                    Text("No local videos available.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = addTab == "VIDEOS",
                                onClick = { addTab = "VIDEOS" },
                                label = { Text("Videos") }
                            )
                            FilterChip(
                                selected = addTab == "FOLDERS",
                                onClick = { addTab = "FOLDERS" },
                                label = { Text("Folders (${videoFolderGroups.size})") }
                            )
                        }
                        if (addTab == "VIDEOS") {
                            LazyColumn(modifier = Modifier.heightIn(min = 240.dp, max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(allVideos, key = { it.id }) { video ->
                                    val included = video.id in selectedUriSet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (included) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable {
                                                if (included) AppSettings.removeVideoFromPlaylist(selectedPlaylist.id, video.id)
                                                else AppSettings.addVideoToPlaylist(selectedPlaylist.id, video.id)
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(video.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (included) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(min = 240.dp, max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(videoFolderGroups, key = { it.key }) { (folderPath, folderVideos) ->
                                    val folderName = folderVideos.firstOrNull()?.folderName?.ifBlank { folderPath.substringAfterLast('/') } ?: folderPath.substringAfterLast('/')
                                    val ids = folderVideos.map { it.id }
                                    val allIncluded = ids.isNotEmpty() && ids.all { it in selectedUriSet }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (allIncluded) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable {
                                                scope.launch {
                                                    val added = AppSettings.addVideosToPlaylistAsync(selectedPlaylist.id, ids)
                                                    if (added > 0) {
                                                        Toast.makeText(context, "Added $added videos from $folderName", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folderName.ifBlank { "Videos" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${folderVideos.size} videos • Tap to add all", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                        if (allIncluded) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        } else {
                                            Icon(Icons.Rounded.Add, contentDescription = "Add folder", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAddItemsDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
fun WebStreamsModule(
    onPlayStream: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit = { url, _, _, _ -> onPlayStream(url) },
    onPlayResolvedQueue: (List<String>, List<String>, Int) -> Unit = { urls, _, idx -> urls.getOrNull(idx)?.let(onPlayStream) }
) {
    val context = LocalContext.current
    val savedStreams by AppSettings.savedStreams.collectAsState()
    val thumbRevision by StreamThumbnailStore.revision.collectAsState()
    val downloadQueue by StreamDownloadManager.downloads.collectAsState()
    val activeDownloadCount = remember(downloadQueue) { downloadQueue.count { it.isActive } }
    var activeSubTab by rememberSaveable { mutableStateOf(0) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var pendingTorrentLink by remember { mutableStateOf<String?>(null) }
    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var ytdlpTargetUrl by remember { mutableStateOf<String?>(null) }
    var ytdlpTargetTitle by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        StreamDownloadManager.ensureInitialized(context)
    }

    fun validateUrl(raw: String): String? {
        val clean = raw.trim()
        val normalizedTorrent = TorrentMagnetParser.normalizeSource(clean)
        if (normalizedTorrent != null) {
            validationError = null
            return normalizedTorrent
        }
        val scheme = runCatching { Uri.parse(clean).scheme?.lowercase() }.getOrNull()
        val isValid = clean.isNotBlank() && scheme in listOf("http", "https", "rtsp", "rtmp")
        return if (!isValid) {
            validationError = "Enter a valid http://, https://, rtsp://, magnet:, or hash link"
            null
        } else {
            validationError = null
            clean
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Podcasts, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Online Streams & yt-dlp", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("YouTube, HLS/DASH, TorrServer, Catalogs & Downloads", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showDownloadsSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Downloads", modifier = Modifier.size(16.dp))
                    if (activeDownloadCount > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("$activeDownloadCount", fontWeight = FontWeight.Bold)
                    }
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
            listOf("Streams & yt-dlp", "Torrent / Magnet", "Catalogs & IPTV").forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeSubTab == idx,
                    onClick = { activeSubTab = idx },
                    label = { Text(label) }
                )
            }
        }

        when (activeSubTab) {
            1 -> TorrentMagnetPane(
                initialMagnetLink = "",
                onOpenTorrentLink = { link -> pendingTorrentLink = link },
                onPlayResolvedStream = onPlayResolvedStream,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            2 -> CatalogsIptvPane(
                onPlayEntry = { entry ->
                    if (YtdlpManager.isYtdlCandidateUrl(entry.url)) {
                        ytdlpTargetUrl = entry.url
                        ytdlpTargetTitle = entry.title
                    } else {
                        onPlayResolvedStream(entry.url, entry.title, null, entry.headers)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            else -> LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item(key = "stream_input_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Open Web Video or Stream URL", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = streamUrl,
                        onValueChange = {
                            streamUrl = it
                            validationError = null
                        },
                        placeholder = { Text("https://youtube.com/... or https://example.com/stream.m3u8") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = streamTitle,
                        onValueChange = { streamTitle = it },
                        placeholder = { Text("Optional stream label") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (validationError != null) {
                        Text(validationError!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                validateUrl(streamUrl)?.let { valid ->
                                    AppSettings.addSavedStream(streamTitle, valid)
                                    streamUrl = ""
                                    streamTitle = ""
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                validateUrl(streamUrl)?.let { valid ->
                                    if (TorrentMagnetParser.isTorrentOrMagnet(valid)) {
                                        pendingTorrentLink = valid
                                    } else {
                                        ytdlpTargetUrl = valid
                                        ytdlpTargetTitle = streamTitle
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Formats", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                validateUrl(streamUrl)?.let { valid ->
                                    if (TorrentMagnetParser.isTorrentOrMagnet(valid)) {
                                        pendingTorrentLink = valid
                                    } else {
                                        StreamDownloadManager.enqueueDownload(
                                            context = context,
                                            url = valid,
                                            title = streamTitle.ifBlank { null },
                                            qualityHeight = AppSettings.ytdlMaxHeight.value
                                        )
                                        Toast.makeText(context, "Downloading to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download Stream", modifier = Modifier.size(16.dp))
                        }
                        Button(
                            onClick = {
                                validateUrl(streamUrl)?.let { valid ->
                                    if (TorrentMagnetParser.isTorrentOrMagnet(valid)) {
                                        pendingTorrentLink = valid
                                    } else if (YtdlpManager.isYtdlCandidateUrl(valid)) {
                                        ytdlpTargetUrl = valid
                                        ytdlpTargetTitle = streamTitle
                                    } else {
                                        onPlayStream(valid)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (savedStreams.isEmpty()) {
            item(key = "streams_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.extendedColors.cardBackground)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Bookmarked Streams", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Save any HTTP/HLS/DASH/YouTube URL above for quick playback.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(savedStreams, key = { it.id }) { stream ->
                val thumbModel = remember(stream.url, thumbRevision) {
                    runCatching { Uri.parse(stream.url) }.getOrNull()?.let { u ->
                        StreamThumbnailStore.resolveThumbnailModel(context, u)
                    }
                }
                val cleanTitle = remember(stream.title, stream.url) {
                    StreamTitleResolver.resolveBestTitle(
                        explicitTitle = stream.title.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
                        uriString = stream.url,
                        contentDisposition = null,
                        fallback = StreamTitleResolver.safeSourceLabel(stream.url, null)
                    )
                }
                val sourceHost = remember(stream.url) { StreamTitleResolver.safeSourceLabel(stream.url, null) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (TorrentMagnetParser.isTorrentOrMagnet(stream.url)) {
                                pendingTorrentLink = stream.url
                            } else if (YtdlpManager.isYtdlCandidateUrl(stream.url)) {
                                ytdlpTargetUrl = stream.url
                                ytdlpTargetTitle = cleanTitle
                            } else {
                                onPlayStream(stream.url)
                            }
                        },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 64.dp, height = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumbModel != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(thumbModel).crossfade(true).build(),
                                    contentDescription = cleanTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.Podcasts, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cleanTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sourceHost, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.extendedColors.badgeBlueBg) {
                            Text(
                                stream.streamType,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.extendedColors.badgeBlueText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (!TorrentMagnetParser.isTorrentOrMagnet(stream.url)) {
                            IconButton(onClick = {
                                StreamDownloadManager.enqueueDownload(
                                    context = context,
                                    url = stream.url,
                                    title = cleanTitle,
                                    qualityHeight = AppSettings.ytdlMaxHeight.value
                                )
                                Toast.makeText(context, "Downloading $cleanTitle to Downloads/MPVX", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download Stream", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { AppSettings.removeSavedStream(stream.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
    }
}

    YtdlpStreamResolverSheet(
        targetUrl = ytdlpTargetUrl,
        customTitle = ytdlpTargetTitle,
        onDismiss = { ytdlpTargetUrl = null },
        onPlayResolved = { videoUrl, title, extraAudio, headers ->
            onPlayResolvedStream(videoUrl, title, extraAudio, headers)
        },
        onPlayPlaylist = onPlayResolvedQueue
    )
    if (showDownloadsSheet) {
        DownloadsSheet(
            onDismiss = { showDownloadsSheet = false },
            onPlayDownloadedUri = { uri, title ->
                showDownloadsSheet = false
                onPlayResolvedStream(uri.toString(), title, null, emptyMap())
            }
        )
    }
    TorrentFilesSheet(
        targetLink = pendingTorrentLink,
        onDismiss = { pendingTorrentLink = null },
        onPlayFile = { streamUrl, title, _, headers ->
            onPlayResolvedStream(streamUrl, title, null, headers)
        }
    )
}

@Composable
fun NetworkHubModule(
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    requestedMediaKind: MediaServerKind = MediaServerKind.JELLYFIN,
    onSelectMediaKind: (MediaServerKind) -> Unit = {},
    onPlayStream: (String) -> Unit,
    onPlayUriWithTitle: (Uri, String?, Long) -> Unit,
    modifier: Modifier = Modifier,
    isMiniPlayerActive: Boolean = false,
    onSubViewOpenChanged: (Boolean) -> Unit = {},
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit = { url, _, _, _ -> onPlayStream(url) },
    onPlayResolvedQueue: (List<String>, List<String>, Int) -> Unit = { urls, _, idx -> urls.getOrNull(idx)?.let(onPlayStream) }
) {
    val context = LocalContext.current
    val savedStreams by AppSettings.savedStreams.collectAsState()
    val downloadQueue by StreamDownloadManager.downloads.collectAsState()
    var pendingTorrentLink by remember { mutableStateOf<String?>(null) }
    var showNetworkDownloadsSheet by remember { mutableStateOf(false) }
    var showNetworkMoreMenu by remember { mutableStateOf(false) }
    val syncplayState by SyncplayManager.state.collectAsState()

    LaunchedEffect(Unit) {
        StreamDownloadManager.ensureInitialized(context)
    }

    var streamUrl by rememberSaveable { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }
    var addShareTrigger by remember { mutableStateOf(0) }
    var isBrowsingActiveShare by remember { mutableStateOf(false) }
    var isMediaServerOpen by remember { mutableStateOf(false) }
    var selectedMediaKind by rememberSaveable { mutableStateOf(requestedMediaKind) }
    LaunchedEffect(requestedMediaKind) {
        selectedMediaKind = requestedMediaKind
    }
    var ytdlpTargetUrl by remember { mutableStateOf<String?>(null) }

    val isSubViewOpen = (selectedSubTab == 0 && isBrowsingActiveShare) || (selectedSubTab == 1 && isMediaServerOpen)
    LaunchedEffect(isSubViewOpen) {
        onSubViewOpenChanged(isSubViewOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onSubViewOpenChanged(false) }
    }

    fun launchStreamFromInput(raw: String) {
        val clean = raw.trim()
        val normalizedTorrent = TorrentMagnetParser.normalizeSource(clean)
        if (normalizedTorrent != null) {
            urlError = null
            pendingTorrentLink = normalizedTorrent
            return
        }
        val scheme = runCatching { Uri.parse(clean).scheme?.lowercase(Locale.ROOT) }.getOrNull()
        if (clean.isBlank() || scheme !in listOf("http", "https", "rtsp", "rtmp")) {
            urlError = "Enter a valid http://, https://, rtsp://, magnet:, or hash link"
            return
        }
        urlError = null
        if (YtdlpManager.isYtdlCandidateUrl(clean)) {
            ytdlpTargetUrl = clean
        } else {
            AppSettings.addSavedStream("", clean)
            onPlayStream(clean)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isBrowsingActiveShare) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Network",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        val activeNetDlCount = downloadQueue.count { it.isActive }
                        IconButton(onClick = { showNetworkDownloadsSheet = true }) {
                            BadgedBox(
                                badge = {
                                    if (activeNetDlCount > 0) {
                                        Badge { Text("$activeNetDlCount") }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Downloads",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(context, ModernSettingsActivity::class.java)
                                        .putExtra(ModernSettingsActivity.EXTRA_CATEGORY, "NETWORK_STREAMING")
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Network Settings",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Box {
                            IconButton(onClick = { showNetworkMoreMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More Network Options",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            DropdownMenu(
                                expanded = showNetworkMoreMenu,
                                onDismissRequest = { showNetworkMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Active Downloads (${downloadQueue.size})") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                    onClick = {
                                        showNetworkMoreMenu = false
                                        showNetworkDownloadsSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add SMB / FTP / WebDAV Share") },
                                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    onClick = {
                                        showNetworkMoreMenu = false
                                        onSelectSubTab(0)
                                        addShareTrigger++
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Browse Media Servers") },
                                    leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                                    onClick = {
                                        showNetworkMoreMenu = false
                                        onSelectSubTab(1)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Syncplay Watch Together") },
                                    leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                                    onClick = {
                                        showNetworkMoreMenu = false
                                        onSelectSubTab(2)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Network & Streaming Settings") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    onClick = {
                                        showNetworkMoreMenu = false
                                        context.startActivity(
                                            android.content.Intent(context, ModernSettingsActivity::class.java)
                                                .putExtra(ModernSettingsActivity.EXTRA_CATEGORY, "NETWORK_STREAMING")
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // 3 Sub-Tabs: Local Network | Media | Syncplay
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val subTabs = listOf("Local Network", "Media", "Syncplay")
                        subTabs.forEachIndexed { idx, label ->
                            val selected = selectedSubTab == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectSubTab(idx) }
                                    .padding(top = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (idx == 2 && syncplayState.isConnected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF10B981))
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(2.5.dp)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }

            when (selectedSubTab) {
                0 -> {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (!isBrowsingActiveShare) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (streamUrl.isEmpty()) {
                                            Text(
                                                text = "Enter stream URL...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                        BasicTextField(
                                            value = streamUrl,
                                            onValueChange = { streamUrl = it; urlError = null },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 14.sp
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                            keyboardActions = KeyboardActions(onGo = { launchStreamFromInput(streamUrl) }),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                            val clip = cm?.primaryClip
                                            val clipText = if (clip != null && clip.itemCount > 0) {
                                                clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                            } else ""
                                            if (clipText.isNotEmpty()) {
                                                streamUrl = clipText
                                                urlError = null
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "Paste URL",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    val canPlay = streamUrl.isNotBlank()
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (canPlay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = canPlay) { launchStreamFromInput(streamUrl) }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play Stream URL",
                                                tint = if (canPlay) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!urlError.isNullOrBlank()) {
                                Text(
                                    text = urlError!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                                )
                            }

                            if (savedStreams.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    items(savedStreams.take(8), key = { it.id }) { saved ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onPlayStream(saved.url) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Podcasts,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = saved.title,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.widthIn(max = 140.dp)
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { AppSettings.removeSavedStream(saved.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        NetworkSharesModule(
                            onPlayStream = onPlayStream,
                            embeddedInHub = true,
                            isMiniPlayerActive = isMiniPlayerActive,
                            externalAddTrigger = addShareTrigger,
                            onBrowsingStateChanged = { isBrowsingActiveShare = it },
                            onOpenTorrentLink = { link -> pendingTorrentLink = link },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
                1 -> {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MediaServerKind.entries.forEach { kind ->
                                FilterChip(
                                    selected = selectedMediaKind == kind,
                                    onClick = {
                                        selectedMediaKind = kind
                                        onSelectMediaKind(kind)
                                    },
                                    label = { Text(kind.label) }
                                )
                            }
                        }
                        MediaServerTabContent(
                            kind = selectedMediaKind,
                            onPlayVideoUrl = onPlayUriWithTitle,
                            embeddedInHub = true,
                            onBrowsingStateChanged = { isMediaServerOpen = it },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
                else -> {
                    SyncplayPanel(modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }

        if (selectedSubTab == 0 && !isBrowsingActiveShare) {
            SmallFloatingActionButton(
                onClick = { addShareTrigger++ },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = if (isMiniPlayerActive) 168.dp else 104.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Network Server",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    YtdlpStreamResolverSheet(
        targetUrl = ytdlpTargetUrl,
        onDismiss = { ytdlpTargetUrl = null },
        onPlayResolved = { videoUrl, title, extraAudio, headers ->
            onPlayResolvedStream(videoUrl, title, extraAudio, headers)
        },
        onPlayPlaylist = onPlayResolvedQueue
    )
    TorrentFilesSheet(
        targetLink = pendingTorrentLink,
        onDismiss = { pendingTorrentLink = null },
        onPlayFile = { streamUrl, title, _, headers ->
            onPlayResolvedStream(streamUrl, title, null, headers)
        }
    )
    if (showNetworkDownloadsSheet) {
        DownloadsSheet(
            onDismiss = { showNetworkDownloadsSheet = false },
            onPlayDownloadedUri = { uri, title ->
                showNetworkDownloadsSheet = false
                onPlayResolvedStream(uri.toString(), title, null, emptyMap())
            }
        )
    }
}

@Composable
fun NetworkSharesModule(
    onPlayStream: (String) -> Unit,
    modifier: Modifier = Modifier,
    embeddedInHub: Boolean = false,
    isMiniPlayerActive: Boolean = false,
    externalAddTrigger: Int = 0,
    onBrowsingStateChanged: (Boolean) -> Unit = {},
    onOpenTorrentLink: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedShares by AppSettings.networkShares.collectAsState()
    val networkBookmarks by AppSettings.networkBookmarks.collectAsState()
    val networkSortBy by AppSettings.networkSortBy.collectAsState()
    val networkGridView by AppSettings.networkGridView.collectAsState()

    var showAddShareDialog by remember { mutableStateOf(false) }
    var editingShare by remember { mutableStateOf<NetworkShareConfig?>(null) }
    var activeShare by remember { mutableStateOf<NetworkShareConfig?>(null) }
    val urlHistoryStack = remember { mutableStateListOf<String>() }
    var remoteEntries by remember { mutableStateOf<List<NetworkRemoteEntry>>(emptyList()) }
    var shareSearchQuery by remember { mutableStateOf("") }
    var isBrowsing by remember { mutableStateOf(false) }
    var browseError by remember { mutableStateOf<String?>(null) }
    var isAuthPromptVisible by remember { mutableStateOf(false) }

    fun loadShareUrl(share: NetworkShareConfig, url: String, pushHistory: Boolean) {
        scope.launch {
            isBrowsing = true
            browseError = null
            val pwd = AppSettings.getNetworkSharePassword(share.id)
            when (val res = NetworkBrowserClient.browse(context, share, url, pwd)) {
                is NetworkBrowseResult.Success -> {
                    if (pushHistory) urlHistoryStack.add(res.resolvedUrl)
                    remoteEntries = res.entries
                    isBrowsing = false
                }
                is NetworkBrowseResult.Failure -> {
                    isBrowsing = false
                    browseError = res.message
                    if (res.isAuthError) {
                        isAuthPromptVisible = true
                    }
                }
            }
        }
    }

    LaunchedEffect(activeShare) {
        onBrowsingStateChanged(activeShare != null)
    }

    LaunchedEffect(externalAddTrigger) {
        if (externalAddTrigger > 0) {
            editingShare = null
            showAddShareDialog = true
        }
    }

    if (activeShare != null) {
        val share = activeShare!!
        val currentUrl = urlHistoryStack.lastOrNull() ?: share.baseUrl
        val isCurrentBookmarked = networkBookmarks.any { it.url == currentUrl }
        val displayedEntries = remember(remoteEntries, shareSearchQuery, networkSortBy) {
            val searched = if (shareSearchQuery.isBlank()) remoteEntries
            else remoteEntries.filter { it.name.contains(shareSearchQuery, ignoreCase = true) }
            when (networkSortBy) {
                "NAME" -> searched.sortedBy { it.name.lowercase() }
                "TYPE" -> searched.sortedWith(compareBy<NetworkRemoteEntry> { !it.isDirectory }.thenBy { it.name.substringAfterLast('.', "").lowercase() }.thenBy { it.name.lowercase() })
                else -> searched.sortedWith(compareBy<NetworkRemoteEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }

        BackHandler {
            if (urlHistoryStack.size > 1) {
                urlHistoryStack.removeAt(urlHistoryStack.lastIndex)
                loadShareUrl(share, urlHistoryStack.last(), pushHistory = false)
            } else {
                activeShare = null
                urlHistoryStack.clear()
                remoteEntries = emptyList()
                shareSearchQuery = ""
                browseError = null
            }
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    if (urlHistoryStack.size > 1) {
                        urlHistoryStack.removeAt(urlHistoryStack.lastIndex)
                        loadShareUrl(share, urlHistoryStack.last(), pushHistory = false)
                    } else {
                        activeShare = null
                        urlHistoryStack.clear()
                        remoteEntries = emptyList()
                        shareSearchQuery = ""
                        browseError = null
                    }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(share.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(currentUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {
                    if (isCurrentBookmarked) {
                        AppSettings.removeNetworkBookmark(currentUrl)
                    } else {
                        val title = runCatching { Uri.parse(currentUrl).lastPathSegment }.getOrNull()
                            ?.ifBlank { share.name } ?: share.name
                        AppSettings.addNetworkBookmark(share.id, title, currentUrl, true)
                    }
                }) {
                    Icon(
                        imageVector = if (isCurrentBookmarked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Bookmark Folder",
                        tint = if (isCurrentBookmarked) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { AppSettings.setNetworkGridView(!networkGridView) }) {
                    Icon(
                        imageVector = if (networkGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = "Toggle Grid"
                    )
                }
                IconButton(onClick = { loadShareUrl(share, currentUrl, pushHistory = false) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                }
            }

            OutlinedTextField(
                value = shareSearchQuery,
                onValueChange = { shareSearchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search current folder...") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("FOLDERS_FIRST" to "Folders First", "NAME" to "Name", "TYPE" to "Type").forEach { (id, label) ->
                    FilterChip(
                        selected = networkSortBy == id,
                        onClick = { AppSettings.setNetworkSortBy(id) },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            when {
                isBrowsing -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                browseError != null -> {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Connection Issue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(browseError!!, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { loadShareUrl(share, currentUrl, pushHistory = false) }) {
                                    Text("Retry")
                                }
                                OutlinedButton(onClick = { isAuthPromptVisible = true }) {
                                    Text("Credentials")
                                }
                            }
                        }
                    }
                }
                displayedEntries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No playable media or subfolders match in this directory.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (networkGridView) 2 else 1),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        items(displayedEntries.size, key = { idx -> "${displayedEntries[idx].url}#$idx" }) { idx ->
                            val entry = displayedEntries[idx]
                            val cleanEntryUrl = entry.url.substringBefore('?')
                            val isM3u = entry.name.endsWith(".m3u", true) || entry.name.endsWith(".m3u8", true) ||
                                cleanEntryUrl.endsWith(".m3u", true) || cleanEntryUrl.endsWith(".m3u8", true)
                            val isHlsManifest = entry.name.endsWith(".m3u8", true) || cleanEntryUrl.endsWith(".m3u8", true)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (entry.isDirectory || isM3u) {
                                            loadShareUrl(share, entry.url, pushHistory = true)
                                        } else {
                                            scope.launch {
                                                val pwd = AppSettings.getNetworkSharePassword(share.id)
                                                val resolved = NetworkBrowserClient.resolvePlaybackUrl(share, entry.url, pwd)
                                                onPlayStream(resolved)
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when {
                                            entry.isDirectory -> Icons.Rounded.Folder
                                            isM3u -> Icons.AutoMirrored.Rounded.PlaylistPlay
                                            else -> Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        entry.name,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = if (networkGridView) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isHlsManifest) {
                                        IconButton(onClick = { onPlayStream(entry.url) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play HLS Stream", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    } else if (entry.isDirectory || isM3u) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize()
        ) {
            if (!embeddedInHub) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Network Browser", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Browse SMB, FTP, SFTP, WebDAV, HTTP, and M3U media servers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { showAddShareDialog = true },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                if (networkBookmarks.isNotEmpty()) {
                    item(key = "network_bookmarks_header") {
                        Text(
                            "Bookmarks (${networkBookmarks.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(networkBookmarks, key = { "bm_${it.id}" }) { bm ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val targetShare = savedShares.firstOrNull { it.id == bm.shareId }
                                        ?: NetworkShareConfig(id = bm.shareId, name = bm.title, protocol = "HTTP", baseUrl = bm.url)
                                    activeShare = targetShare
                                    urlHistoryStack.clear()
                                    loadShareUrl(targetShare, bm.url, pushHistory = true)
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                                    Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { AppSettings.removeNetworkBookmark(bm.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                if (savedShares.isEmpty()) {
                    item(key = "network_empty") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                                Text("No Network Servers Added", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Connect to an SMB, FTP, SFTP, WebDAV, HTTP directory, or M3U playlist server on your LAN.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = { showAddShareDialog = true }) { Text("Add Network Server") }
                            }
                        }
                    }
                } else {
                    items(savedShares, key = { it.id }) { share ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeShare = share
                                    urlHistoryStack.clear()
                                    loadShareUrl(share, share.baseUrl, pushHistory = true)
                                },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF10B981).copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Lan, contentDescription = null, tint = Color(0xFF10B981))
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(share.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.extendedColors.badgeBlueBg) {
                                            Text(share.protocol, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extendedColors.badgeBlueText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    Text(share.baseUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    editingShare = share
                                    showAddShareDialog = true
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Server", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { AppSettings.removeNetworkShare(share.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Server", tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                item {
                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .height(
                                if (embeddedInHub) {
                                    if (isMiniPlayerActive) 128.dp else 68.dp
                                } else {
                                    80.dp
                                }
                            )
                    )
                }
            }
        }
    }

    if (showAddShareDialog) {
        val targetEdit = editingShare
        var name by remember(targetEdit?.id) { mutableStateOf(targetEdit?.name.orEmpty()) }
        var protocol by remember(targetEdit?.id) { mutableStateOf(targetEdit?.protocol ?: "SMB") }
        var url by remember(targetEdit?.id) { mutableStateOf(targetEdit?.baseUrl.orEmpty()) }
        var username by remember(targetEdit?.id) { mutableStateOf(targetEdit?.username.orEmpty()) }
        var password by remember(targetEdit?.id) {
            mutableStateOf(
                if (targetEdit != null) AppSettings.getNetworkSharePassword(targetEdit.id) else ""
            )
        }
        var error by remember(targetEdit?.id) { mutableStateOf<String?>(null) }
        var isTesting by remember(targetEdit?.id) { mutableStateOf(false) }
        var testResult by remember(targetEdit?.id) { mutableStateOf<NetworkConnectionTestResult?>(null) }

        fun normalizeShareUrl(proto: String, raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.contains("://")) return trimmed
            val scheme = when (proto.uppercase(Locale.ROOT)) {
                "SMB" -> "smb://"
                "FTP" -> "ftp://"
                "SFTP" -> "sftp://"
                else -> "http://"
            }
            return "$scheme$trimmed"
        }

        fun validateShareUrl(proto: String, candidate: String): String? {
            if (candidate.isBlank()) return "Server address is required"
            return when (proto.uppercase(Locale.ROOT)) {
                "SMB" -> if (!candidate.startsWith("smb://", ignoreCase = true)) {
                    "SMB URL should start with smb:// (e.g. smb://192.168.1.50/Share)"
                } else null
                "FTP" -> if (!candidate.startsWith("ftp://", ignoreCase = true)) {
                    "FTP URL should start with ftp:// (e.g. ftp://192.168.1.50:21)"
                } else null
                "SFTP" -> if (!candidate.startsWith("sftp://", ignoreCase = true)) {
                    "SFTP URL should start with sftp:// (e.g. sftp://192.168.1.50:22/media)"
                } else null
                else -> if (!candidate.startsWith("http://", ignoreCase = true) && !candidate.startsWith("https://", ignoreCase = true)) {
                    "URL must start with http:// or https://"
                } else null
            }
        }

        val urlPlaceholder = when (protocol.uppercase(Locale.ROOT)) {
            "SMB" -> "smb://192.168.1.50/Media"
            "FTP" -> "ftp://192.168.1.50:21/videos"
            "SFTP" -> "sftp://192.168.1.50:22/home/media"
            else -> "http://192.168.1.50:8080"
        }

        AlertDialog(
            onDismissRequest = {
                showAddShareDialog = false
                editingShare = null
            },
            title = { Text(if (targetEdit != null) "Edit Network Server" else "Add Network Server", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("SMB", "FTP", "SFTP", "WebDAV", "HTTP").forEach { proto ->
                            FilterChip(
                                selected = protocol.equals(proto, ignoreCase = true),
                                onClick = {
                                    protocol = proto
                                    error = null
                                    testResult = null
                                },
                                label = { Text(proto) }
                            )
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            error = null
                            testResult = null
                        },
                        label = { Text("$protocol Server URL") },
                        placeholder = { Text(urlPlaceholder) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (Encrypted Keystore Storage)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = !isTesting,
                            onClick = {
                                val normalized = normalizeShareUrl(protocol, url)
                                val validation = validateShareUrl(protocol, normalized)
                                if (validation != null) {
                                    error = validation
                                } else {
                                    url = normalized
                                    error = null
                                    isTesting = true
                                    testResult = null
                                    scope.launch {
                                        val probeConfig = NetworkShareConfig(
                                            id = targetEdit?.id ?: "probe_${System.currentTimeMillis()}",
                                            name = name.ifBlank { normalized },
                                            protocol = protocol,
                                            baseUrl = normalized,
                                            username = username.trim()
                                        )
                                        testResult = NetworkBrowserClient.testConnection(context, probeConfig, password)
                                        isTesting = false
                                    }
                                }
                            }
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing...")
                            } else {
                                Text("Test Connection")
                            }
                        }
                        testResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (res.ok) Color(0xFF10B981).copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = res.statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (res.ok) Color(0xFF10B981) else MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    if (error != null) {
                        Text(error!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val normalized = normalizeShareUrl(protocol, url)
                    val validation = validateShareUrl(protocol, normalized)
                    if (validation != null) {
                        error = validation
                    } else {
                        if (targetEdit != null) {
                            AppSettings.updateNetworkShare(
                                shareId = targetEdit.id,
                                name = name,
                                protocol = protocol,
                                baseUrl = normalized,
                                username = username,
                                newPassword = password
                            )
                            if (activeShare?.id == targetEdit.id) {
                                activeShare = targetEdit.copy(
                                    name = name.ifBlank { normalized },
                                    protocol = protocol,
                                    baseUrl = normalized.trimEnd('/'),
                                    username = username.trim()
                                )
                            }
                        } else {
                            AppSettings.saveNetworkShare(name, protocol, normalized, username, password)
                        }
                        showAddShareDialog = false
                        editingShare = null
                    }
                }) { Text(if (targetEdit != null) "Update" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddShareDialog = false
                    editingShare = null
                }) { Text("Cancel") }
            }
        )
    }

    if (isAuthPromptVisible && activeShare != null) {
        var passwordInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { isAuthPromptVisible = false },
            title = { Text("Authentication Required", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter password for ${activeShare!!.username.ifBlank { activeShare!!.name }}:", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val share = activeShare!!
                    AppSettings.setNetworkSharePassword(share.id, passwordInput)
                    isAuthPromptVisible = false
                    val target = urlHistoryStack.lastOrNull() ?: share.baseUrl
                    loadShareUrl(share, target, pushHistory = false)
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { isAuthPromptVisible = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SwipeableMiniPlayerDock(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    progress: Float,
    artworkUri: Uri? = null,
    onPlayPauseClick: () -> Unit,
    onNextClick: (() -> Unit)? = null,
    onCloseClick: () -> Unit,
    onExpandClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLiquidGlass by AppSettings.isLiquidGlassEnabled.collectAsState()
    val glassOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val cardModifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp)
        .clickable { onExpandClick() }
        .pointerInput(Unit) {
            detectVerticalDragGestures { _, dragAmount ->
                if (dragAmount > 25f) {
                    onCloseClick()
                } else if (dragAmount < -25f) {
                    onExpandClick()
                }
            }
        }

    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                    if (artworkUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(artworkUri).crossfade(true).build(),
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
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

                IconButton(onClick = onPlayPauseClick) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                if (onNextClick != null) {
                    IconButton(onClick = onNextClick) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next Track",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(onClick = onCloseClick) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Mini-Player",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (isLiquidGlass) {
        GlassSurface(
            modifier = cardModifier,
            shape = RoundedCornerShape(18.dp),
            opacity = glassOpacity.coerceIn(0.45f, 0.92f),
            elevation = 8.dp
        ) {
            content()
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp
        ) {
            content()
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
