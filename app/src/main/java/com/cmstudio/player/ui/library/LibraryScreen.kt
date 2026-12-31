package com.cmstudio.player.ui.library

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import com.cmstudio.player.Utils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.core.content.FileProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.R
import com.cmstudio.player.download.StreamDownloadManager
import com.cmstudio.player.library.MediaQualityFilterType
import com.cmstudio.player.library.SmartCollectionsAndStats
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.net.StreamTitleResolver
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.theme.AppShapeScale
import com.cmstudio.player.ui.model.MediaFolderItem
import com.cmstudio.player.ui.model.MediaVideoItem
import com.cmstudio.player.ui.streams.TorrentFilesSheet
import com.cmstudio.player.ui.streams.YtdlpStreamResolverSheet
import com.cmstudio.player.ytdlp.YtdlpManager
import com.cmstudio.player.ui.model.WatchStreakGoal
import com.cmstudio.player.ui.servers.MediaServerKind
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import com.cmstudio.player.ui.settings.ModernSettingsActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun <T> sortByMediaOption(
    items: List<T>,
    sortOption: String,
    sortAscending: Boolean,
    titleOf: (T) -> String,
    dateAddedOf: (T) -> Long,
    dateModifiedOf: (T) -> Long,
    durationOf: (T) -> Long,
    sizeOf: (T) -> Long,
    recentPlayedOf: (T) -> Long = { dateModifiedOf(it) }
): List<T> {
    val comparator = when (sortOption) {
        "DATE_ADDED" -> compareBy<T> { dateAddedOf(it) }.thenBy { titleOf(it).lowercase(Locale.US) }
        "DATE" -> compareBy<T> { dateModifiedOf(it) }.thenBy { titleOf(it).lowercase(Locale.US) }
        "RECENTLY_PLAYED" -> compareBy<T> { recentPlayedOf(it) }.thenBy { dateModifiedOf(it) }.thenBy { titleOf(it).lowercase(Locale.US) }
        "DURATION" -> compareBy<T> { durationOf(it) }.thenBy { titleOf(it).lowercase(Locale.US) }
        "SIZE" -> compareBy<T> { sizeOf(it) }.thenBy { titleOf(it).lowercase(Locale.US) }
        else -> compareBy { titleOf(it).lowercase(Locale.US) }
    }
    return if (sortAscending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
}

internal fun sortVideoList(
    videos: List<MediaVideoItem>,
    sortOption: String,
    sortAscending: Boolean,
    recentPlayedById: Map<String, Long> = emptyMap()
): List<MediaVideoItem> = sortByMediaOption(
    items = videos,
    sortOption = sortOption,
    sortAscending = sortAscending,
    titleOf = { it.title },
    dateAddedOf = { it.dateAddedTimestamp },
    dateModifiedOf = { it.modifiedTimestamp },
    durationOf = { it.durationMs },
    sizeOf = { it.sizeBytes },
    recentPlayedOf = { recentPlayedById[it.id] ?: it.modifiedTimestamp }
)

internal fun sortFolderList(
    folders: List<MediaFolderItem>,
    pinnedIds: Set<String>,
    sortOption: String,
    sortAscending: Boolean
): List<MediaFolderItem> {
    val sorted = sortByMediaOption(
        items = folders,
        sortOption = sortOption,
        sortAscending = sortAscending,
        titleOf = { it.name },
        dateAddedOf = { it.dateAddedTimestamp },
        dateModifiedOf = { it.modifiedTimestamp },
        durationOf = { it.totalDurationMs },
        sizeOf = { it.totalSizeBytes }
    )
    return if (pinnedIds.isEmpty()) sorted else sorted.sortedByDescending { it.id in pinnedIds }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    continueWatchingVideos: List<MediaVideoItem> = emptyList(),
    recentlyAddedVideos: List<MediaVideoItem> = emptyList(),
    allVideos: List<MediaVideoItem> = emptyList(),
    folders: List<MediaFolderItem> = emptyList(),
    watchStreakGoal: WatchStreakGoal = WatchStreakGoal(),
    onVideoClick: (MediaVideoItem) -> Unit = {},
    onVideoQueuePlay: (MediaVideoItem, List<MediaVideoItem>) -> Unit = { v, _ -> onVideoClick(v) },
    onPlayNetworkStreamClick: (String) -> Unit = {},
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit = { url, _, _, _ -> onPlayNetworkStreamClick(url) },
    isMiniPlayerActive: Boolean = false,
    hasFloatingNavBar: Boolean = true,
    onRefreshClick: () -> Unit = {},
    onNavigateTab: (String) -> Unit = {},
    onDeleteVideoClick: (MediaVideoItem) -> Unit = {},
    onDeleteVideosBatch: (List<MediaVideoItem>) -> Unit = { list -> list.firstOrNull()?.let(onDeleteVideoClick) },
    onToggleVideoWatched: (MediaVideoItem) -> Unit = {},
    onToggleFolderWatched: (String) -> Unit = {},
    onOpenVaultClick: () -> Unit = { onNavigateTab("VAULT") },
    onSelectionModeChange: (Boolean) -> Unit = {},
    onFolderOpenChanged: (Boolean) -> Unit = {},
    onOpenSystemPickerFile: (Uri) -> Unit = { uri -> onPlayNetworkStreamClick(uri.toString()) },
    onOpenMenuClick: (() -> Unit)? = null,
    requestedQuickFilter: String? = null,
    requestedQuickFilterSeq: Int = 0,
    isLoading: Boolean = false,
    onRequestMediaPermission: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val haptic = LocalHapticFeedback.current
    val hapticEnabled by AppSettings.hapticFeedback.collectAsState()

    // AppSettings reactive state
    val darkModePref by AppSettings.darkMode.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (darkModePref.uppercase(Locale.ROOT)) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemDark
    }
    var themeToggleCenter by remember { mutableStateOf(0f to 0f) }
    val sortOption by AppSettings.sortOption.collectAsState()
    val sortAscending by AppSettings.sortAscending.collectAsState()
    val folderViewMode by AppSettings.folderViewMode.collectAsState() // "FOLDER", "TREE", "MEDIA"
    val layoutMode by AppSettings.viewMode.collectAsState() // "LIST", "GRID"
    val showFolderSize by AppSettings.showFolderSize.collectAsState()
    val showFolderPath by AppSettings.showFolderPath.collectAsState()
    val showDateModified by AppSettings.showDateModified.collectAsState()
    val showResolutionBadge by AppSettings.showResolutionBadge.collectAsState()
    val unlimitedNameLines by AppSettings.unlimitedNameLines.collectAsState()
    val showExtensionField by AppSettings.showExtensionField.collectAsState()
    val showDurationField by AppSettings.showDurationField.collectAsState()
    val showProgressBar by AppSettings.showProgressBar.collectAsState()
    val centerGridTitles by AppSettings.centerGridTitles.collectAsState()
    val showTotalVideosChip by AppSettings.showTotalVideosChip.collectAsState()
    val showTotalDurationChip by AppSettings.showTotalDurationChip.collectAsState()
    val showFolderThumbnails by AppSettings.showFolderThumbnails.collectAsState()
    val showVideoThumbnails by AppSettings.showVideoThumbnails.collectAsState()
    val thumbnailQuality by AppSettings.thumbnailQuality.collectAsState()
    val tapThumbnailToSelect by AppSettings.tapThumbnailToSelect.collectAsState()
    val showNewBadge by AppSettings.showNewBadge.collectAsState()
    val showQuickPlayFab by AppSettings.showQuickPlayFab.collectAsState()
    val quickPlayFabDirect by AppSettings.quickPlayFabDirect.collectAsState()
    val dualPaneTablet by AppSettings.dualPaneTablet.collectAsState()
    val folderGridColsPortrait by AppSettings.folderGridColumnsPortrait.collectAsState()
    val folderGridColsLandscape by AppSettings.folderGridColumnsLandscape.collectAsState()
    val videoGridColsPortrait by AppSettings.videoGridColumnsPortrait.collectAsState()
    val videoGridColsLandscape by AppSettings.videoGridColumnsLandscape.collectAsState()
    val mediaQualityFilter by AppSettings.mediaQualityFilter.collectAsState()
    val onlyShowFoldersInHome by AppSettings.onlyShowFoldersInHome.collectAsState()
    val cleanHomeLayout by AppSettings.cleanHomeLayout.collectAsState()
    val homeCompactGrid by AppSettings.homeCompactGrid.collectAsState()
    val mediaServers by AppSettings.mediaServers.collectAsState()
    val safTreeUris by AppSettings.safMediaTreeUris.collectAsState()
    val showHiddenMediaFolders by AppSettings.showHiddenMediaFolders.collectAsState()
    val treeFlattenDepth by AppSettings.treeFlattenDepth.collectAsState()
    val autoScrollToLastPlayed by AppSettings.autoScrollToLastPlayed.collectAsState()

    var hasObservedFilterInit by remember { mutableStateOf(false) }
    LaunchedEffect(showHiddenMediaFolders, safTreeUris) {
        if (hasObservedFilterInit) {
            onRefreshClick()
        } else {
            hasObservedFilterInit = true
        }
    }

    val isTablet = remember(context) { Utils.isTablet(context) }
    val activeFolderCols = run {
        var base = if (isLandscape) folderGridColsLandscape else folderGridColsPortrait
        if (isTablet) {
            base = if (isLandscape) Math.max(base, 4) else Math.max(base, 3)
        }
        if (homeCompactGrid && layoutMode == "GRID") (base + 1).coerceAtMost(if (isLandscape || isTablet) 8 else 4) else base
    }
    val activeVideoCols = run {
        var base = if (isLandscape) videoGridColsLandscape else videoGridColsPortrait
        if (isTablet) {
            base = if (isLandscape) Math.max(base, 4) else Math.max(base, 3)
        }
        if (homeCompactGrid && layoutMode == "GRID") (base + 1).coerceAtMost(if (isLandscape || isTablet) 8 else 4) else base
    }
    val activeQualityFilters = remember(mediaQualityFilter) {
        SmartCollectionsAndStats.parseQualityFilters(mediaQualityFilter)
    }
    val recentPlayedById by produceState(initialValue = emptyMap<String, Long>(), allVideos, sortOption) {
        value = if (sortOption == "RECENTLY_PLAYED") {
            withContext(Dispatchers.IO) {
                PlaybackHistoryBridge.loadHistory(context.applicationContext)
                    .associate { it.uri.toString() to it.lastPlayedAtMs }
            }
        } else {
            emptyMap()
        }
    }

    val favoriteUris by AppSettings.favoriteVideoUris.collectAsState()
    val pinnedFolderIds by AppSettings.pinnedFolderIds.collectAsState()
    val userPlaylists by AppSettings.userPlaylists.collectAsState()
    val savedStreams by AppSettings.savedStreams.collectAsState()
    val thumbRevision by StreamThumbnailStore.revision.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var activeQuickFilter by rememberSaveable { mutableStateOf("NONE") } // "NONE", "ALL_VIDEOS", "FAVORITES"
    var showSortSheet by remember { mutableStateOf(false) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var ytdlpResolveTargetUrl by remember { mutableStateOf<String?>(null) }
    var ytdlpResolveCustomTitle by remember { mutableStateOf("") }
    var pendingTorrentLink by remember { mutableStateOf<String?>(null) }
    var isFabMenuExpanded by remember { mutableStateOf(false) }
    var treeSegments by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(requestedQuickFilterSeq) {
        if (requestedQuickFilterSeq > 0 && !requestedQuickFilter.isNullOrBlank()) {
            activeQuickFilter = requestedQuickFilter
            if (requestedQuickFilter == "NONE") {
                treeSegments = emptyList()
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            StreamDownloadManager.ensureInitialized(context.applicationContext)
        }
    }

    // Multi-selection state
    var selectedVideoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedVideoIds.isNotEmpty()
    LaunchedEffect(inSelectionMode) {
        onSelectionModeChange(inSelectionMode)
        if (inSelectionMode) isFabMenuExpanded = false
    }

    // Video / Folder action menus & dialogs
    var contextMenuVideo by remember { mutableStateOf<MediaVideoItem?>(null) }
    var infoDialogVideo by remember { mutableStateOf<MediaVideoItem?>(null) }
    var deleteConfirmVideos by remember { mutableStateOf<List<MediaVideoItem>>(emptyList()) }
    var addToPlaylistVideos by remember { mutableStateOf<List<MediaVideoItem>>(emptyList()) }
    var contextMenuFolder by remember { mutableStateOf<MediaFolderItem?>(null) }
    var showWatchInsightsDialog by remember { mutableStateOf(false) }
    var folderProfileDialogTarget by remember { mutableStateOf<MediaFolderItem?>(null) }

    // Folder drill-down state
    var selectedFolder by remember { mutableStateOf<MediaFolderItem?>(null) }
    var tabletSelectedFolder by remember { mutableStateOf<MediaFolderItem?>(null) }

    LaunchedEffect(folderViewMode) {
        if (folderViewMode != "TREE" && treeSegments.isNotEmpty()) {
            treeSegments = emptyList()
        }
    }

    val isFolderOrSubfolderOpen = selectedFolder != null || (folderViewMode == "TREE" && treeSegments.isNotEmpty())
    LaunchedEffect(isFolderOrSubfolderOpen) {
        onFolderOpenChanged(isFolderOrSubfolderOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onFolderOpenChanged(false) }
    }

    // Open File system video picker for Quick Play FAB (with GetContent fallback for tablets)
    val fallbackOpenFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri ->
        if (pickedUri != null) {
            onOpenSystemPickerFile(pickedUri)
        }
    }
    val openFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onOpenSystemPickerFile(pickedUri)
        }
    }
    val launchVideoPickerSafe: () -> Unit = {
        val mimes = arrayOf("video/*", "application/x-matroska", "application/octet-stream")
        val opened = runCatching { openFilePickerLauncher.launch(mimes) }.isSuccess
        if (!opened) {
            val fallbackOpened = runCatching { fallbackOpenFileLauncher.launch("video/*") }.isSuccess
            if (!fallbackOpened) {
                Toast.makeText(context, "No file picker available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Filter + sort videos cleanly with real numeric metrics
    val sortedVideos = remember(allVideos, sortOption, sortAscending, searchQuery, activeQuickFilter, favoriteUris, activeQualityFilters, recentPlayedById) {
        var list = SmartCollectionsAndStats.filterByQualities(allVideos, activeQualityFilters)
        if (activeQuickFilter == "FAVORITES") {
            list = list.filter { it.id in favoriteUris }
        }
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            list = list.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.folderName.contains(q, ignoreCase = true)
            }
        }
        sortVideoList(list, sortOption, sortAscending, recentPlayedById)
    }

    val sortedFolders = remember(folders, searchQuery, sortOption, sortAscending, pinnedFolderIds, activeQualityFilters, allVideos) {
        val allowedFolderIds = if (activeQualityFilters.isEmpty()) {
            null
        } else {
            SmartCollectionsAndStats.filterByQualities(allVideos, activeQualityFilters).map { it.folderId }.toHashSet()
        }
        val base = folders.filter { f ->
            val qualityOk = allowedFolderIds == null || f.id in allowedFolderIds
            val searchOk = searchQuery.isBlank() ||
                f.name.contains(searchQuery.trim(), ignoreCase = true) ||
                f.path.contains(searchQuery.trim(), ignoreCase = true)
            qualityOk && searchOk
        }
        sortFolderList(base, pinnedFolderIds, sortOption, sortAscending)
    }

    val matchingSavedStreams = remember(savedStreams, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) {
            emptyList()
        } else {
            savedStreams.filter { s ->
                val resolvedTitle = StreamTitleResolver.resolveBestTitle(
                    explicitTitle = s.title.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
                    uriString = s.url,
                    contentDisposition = null,
                    fallback = s.url
                )
                resolvedTitle.contains(q, ignoreCase = true) ||
                    s.title.contains(q, ignoreCase = true) ||
                    s.url.contains(q, ignoreCase = true) ||
                    s.streamType.contains(q, ignoreCase = true)
            }
        }
    }

    val treeLevel = remember(sortedVideos, treeSegments, folderViewMode, treeFlattenDepth) {
        if (folderViewMode == "TREE") {
            MediaTreeResolver.resolveDirectoryLevel(sortedVideos, treeSegments, flattenDepth = treeFlattenDepth)
        } else {
            MediaTreeLevel(emptyList(), emptyList(), emptyList())
        }
    }

    val currentSelectableVideos = remember(selectedFolder, folderViewMode, treeLevel, sortedVideos, allVideos, sortOption, sortAscending) {
        when {
            selectedFolder != null -> sortVideoList(allVideos.filter { it.folderId == selectedFolder!!.id }, sortOption, sortAscending)
            folderViewMode == "TREE" -> treeLevel.videos
            else -> sortedVideos
        }
    }

    fun toggleVideoSelection(videoId: String) {
        selectedVideoIds = if (videoId in selectedVideoIds) selectedVideoIds - videoId else selectedVideoIds + videoId
    }

    fun handleVideoCardClick(video: MediaVideoItem, queue: List<MediaVideoItem>) {
        if (inSelectionMode) toggleVideoSelection(video.id) else onVideoQueuePlay(video, queue)
    }

    fun handleVideoCardLongClick(video: MediaVideoItem) {
        if (inSelectionMode) toggleVideoSelection(video.id) else selectedVideoIds = selectedVideoIds + video.id
    }

    BackHandler(enabled = inSelectionMode) {
        selectedVideoIds = emptySet()
    }
    BackHandler(enabled = !inSelectionMode && selectedFolder != null) {
        selectedFolder = null
    }
    BackHandler(enabled = !inSelectionMode && selectedFolder == null && folderViewMode == "TREE" && treeSegments.isNotEmpty()) {
        treeSegments = treeSegments.dropLast(1)
    }

    if (selectedFolder != null) {
        Box(modifier = modifier.fillMaxSize()) {
            FolderVideosDetailView(
                folder = selectedFolder!!,
                allVideos = allVideos,
                layoutMode = layoutMode,
                gridColumns = activeVideoCols,
                sortOption = sortOption,
                sortAscending = sortAscending,
                showResolutionBadge = showResolutionBadge,
                showDateModified = showDateModified,
                showSize = showFolderSize,
                showDuration = showDurationField,
                showExtension = showExtensionField,
                showProgressBar = showProgressBar,
                centerGridTitles = centerGridTitles,
                unlimitedLines = unlimitedNameLines,
                favoriteUris = favoriteUris,
                selectedVideoIds = selectedVideoIds,
                selectionBar = if (inSelectionMode) {
                    {
                        val chosenTop = currentSelectableVideos.filter { it.id in selectedVideoIds }
                        SelectionTopBar(
                            selectedCount = selectedVideoIds.size,
                            totalCount = currentSelectableVideos.size,
                            onClearSelection = { selectedVideoIds = emptySet() },
                            onSelectAll = { selectedVideoIds = currentSelectableVideos.map { it.id }.toSet() },
                            onInvertSelection = {
                                val allSet = currentSelectableVideos.map { it.id }.toSet()
                                selectedVideoIds = allSet - selectedVideoIds
                            },
                            onInfoClick = if (chosenTop.size == 1) {
                                { infoDialogVideo = chosenTop.firstOrNull() }
                            } else null,
                            onPlayClick = {
                                chosenTop.firstOrNull()?.let { first -> onVideoQueuePlay(first, chosenTop) }
                                selectedVideoIds = emptySet()
                            },
                            onShareClick = {
                                shareVideoUris(context, chosenTop)
                                selectedVideoIds = emptySet()
                            },
                            onVaultClick = {
                                chosenTop.forEach { AppSettings.addVaultVideo(it.id) }
                                selectedVideoIds = emptySet()
                                onRefreshClick()
                            }
                        )
                    }
                } else null,
                onBackClick = { selectedFolder = null },
                onOpenSortSheet = { showSortSheet = true },
                onShuffleFolder = { list ->
                    if (list.isNotEmpty()) {
                        val shuffled = list.shuffled()
                        handleVideoCardClick(shuffled.first(), shuffled)
                    }
                },
                onAddFolderToPlaylist = { list ->
                    if (list.isNotEmpty()) addToPlaylistVideos = list
                },
                onVideoClick = { clicked, folderQueue -> handleVideoCardClick(clicked, folderQueue) },
                onVideoLongClick = { handleVideoCardLongClick(it) },
                onVideoMoreClick = { v -> contextMenuVideo = v },
                autoScrollToLastPlayed = autoScrollToLastPlayed,
                onToggleVideoWatched = onToggleVideoWatched
            )
            if (inSelectionMode) {
                val chosen = currentSelectableVideos.filter { it.id in selectedVideoIds }
                FloatingBottomActionBar(
                    selectedCount = chosen.size,
                    onPlaySelected = {
                        chosen.firstOrNull()?.let { first -> onVideoQueuePlay(first, chosen) }
                        selectedVideoIds = emptySet()
                    },
                    onAddToPlaylist = { addToPlaylistVideos = chosen },
                    onFavoriteSelected = {
                        chosen.forEach { AppSettings.toggleFavoriteVideo(it.id) }
                        selectedVideoIds = emptySet()
                    },
                    onVaultSelected = {
                        chosen.forEach { AppSettings.addVaultVideo(it.id) }
                        selectedVideoIds = emptySet()
                        onRefreshClick()
                    },
                    onShareSelected = { shareVideoUris(context, chosen); selectedVideoIds = emptySet() },
                    onDeleteSelected = { deleteConfirmVideos = chosen },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                )
            }
        }
    } else {
        val isTabletDualPane = dualPaneTablet &&
            configuration.smallestScreenWidthDp >= 600 &&
            folderViewMode == "FOLDER" &&
            searchQuery.isBlank() &&
            activeQuickFilter == "NONE"

        val activeDualFolder = remember(tabletSelectedFolder, sortedFolders) {
            sortedFolders.firstOrNull { it.id == tabletSelectedFolder?.id } ?: sortedFolders.firstOrNull()
        }

        val listState = rememberLazyListState()
        var isFabVisible by remember { mutableStateOf(true) }
        LaunchedEffect(listState) {
            var prevIndex = 0
            var prevOffset = 0
            androidx.compose.runtime.snapshotFlow {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }.collect { (idx, off) ->
                val scrollingDown = idx > prevIndex || (idx == prevIndex && off > prevOffset + 14)
                val scrollingUp = idx < prevIndex || (idx == prevIndex && off < prevOffset - 14)
                if (idx == 0 && off == 0) isFabVisible = true
                else if (scrollingDown && !isFabMenuExpanded) isFabVisible = false
                else if (scrollingUp) isFabVisible = true
                prevIndex = idx
                prevOffset = off
            }
        }

        val bottomNavInsetDp = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        val dockClearanceDp = (if (hasFloatingNavBar && !inSelectionMode) 92.dp else 14.dp) +
            (if (isMiniPlayerActive && !inSelectionMode) 76.dp else 0.dp) +
            bottomNavInsetDp

        val hasWallpaper = com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current
        val libBg = if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background
        val headerBg = if (hasWallpaper) MaterialTheme.colorScheme.background.copy(alpha = 0.52f) else MaterialTheme.colorScheme.background
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(libBg)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Sticky Top Header + Expandable Search Bar (never scrolls away with folders)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (inSelectionMode) {
                        val chosenTop = currentSelectableVideos.filter { it.id in selectedVideoIds }
                        SelectionTopBar(
                            selectedCount = selectedVideoIds.size,
                            totalCount = currentSelectableVideos.size,
                            onClearSelection = { selectedVideoIds = emptySet() },
                            onSelectAll = { selectedVideoIds = currentSelectableVideos.map { it.id }.toSet() },
                            onInvertSelection = {
                                val allSet = currentSelectableVideos.map { it.id }.toSet()
                                selectedVideoIds = allSet - selectedVideoIds
                            },
                            onInfoClick = if (chosenTop.size == 1) {
                                { infoDialogVideo = chosenTop.firstOrNull() }
                            } else null,
                            onPlayClick = {
                                chosenTop.firstOrNull()?.let { first -> onVideoQueuePlay(first, chosenTop) }
                                selectedVideoIds = emptySet()
                            },
                            onShareClick = {
                                shareVideoUris(context, chosenTop)
                                selectedVideoIds = emptySet()
                            },
                            onVaultClick = {
                                chosenTop.forEach { AppSettings.addVaultVideo(it.id) }
                                selectedVideoIds = emptySet()
                                onRefreshClick()
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .onGloballyPositioned { coords ->
                                            val center = coords.localToWindow(
                                                Offset(coords.size.width / 2f, coords.size.height / 2f)
                                            )
                                            themeToggleCenter = center.x to center.y
                                        }
                                        .combinedClickable(
                                            onClick = {
                                                if (hapticEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                AppSettings.setThemeTransitionOrigin(themeToggleCenter)
                                                AppSettings.setDarkMode(if (isDarkTheme) "LIGHT" else "DARK")
                                                AppSettings.setDarkTheme(!isDarkTheme)
                                            },
                                            onDoubleClick = onOpenVaultClick,
                                            onLongClick = onOpenVaultClick
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_mpvx_splash_logo),
                                        contentDescription = "MPVX Player Logo",
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "MPVX",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.5).sp
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(onClick = { isSearchExpanded = !isSearchExpanded }) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = if (isSearchExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(onClick = { showWatchInsightsDialog = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "Watch Insights & Health",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(onClick = { showSortSheet = true }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort and filter",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(onClick = {
                                context.startActivity(Intent(context, ModernSettingsActivity::class.java))
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = isSearchExpanded && !inSelectionMode,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = {
                                        Text(
                                            text = "Search videos, folders, or paste URL...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            val trimmedQuery = searchQuery.trim()
                            if (TorrentMagnetParser.isTorrentOrMagnet(trimmedQuery)) {
                                QuickStripChip(
                                    icon = Icons.Rounded.Link,
                                    label = "Open Torrent / Magnet",
                                    onClick = { pendingTorrentLink = trimmedQuery }
                                )
                            } else if (trimmedQuery.startsWith("http://", ignoreCase = true) ||
                                trimmedQuery.startsWith("https://", ignoreCase = true) ||
                                trimmedQuery.startsWith("rtsp://", ignoreCase = true)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuickStripChip(
                                        icon = Icons.Rounded.PlayCircleOutline,
                                        label = "Play URL",
                                        onClick = {
                                            if (YtdlpManager.isYtdlCandidateUrl(trimmedQuery)) {
                                                ytdlpResolveCustomTitle = ""
                                                ytdlpResolveTargetUrl = trimmedQuery
                                            } else {
                                                onPlayNetworkStreamClick(trimmedQuery)
                                            }
                                        }
                                    )
                                    if (!trimmedQuery.startsWith("rtsp://", ignoreCase = true)) {
                                        QuickStripChip(
                                            icon = Icons.Rounded.Download,
                                            label = "Download",
                                            onClick = {
                                                val dlTitle = StreamTitleResolver.resolveBestTitle(
                                                    explicitTitle = null,
                                                    uriString = trimmedQuery,
                                                    contentDisposition = null,
                                                    fallback = StreamTitleResolver.safeSourceLabel(trimmedQuery, null)
                                                )
                                                StreamDownloadManager.enqueueDownload(
                                                    context = context,
                                                    url = trimmedQuery,
                                                    title = dlTitle,
                                                    qualityHeight = AppSettings.ytdlMaxHeight.value
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Queued download: $dlTitle",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .then(if (isTabletDualPane) Modifier.weight(0.42f) else Modifier.fillMaxSize()),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = dockClearanceDp + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                // 3. Home Dashboard Header (Hidden when Clean Folders-Only Home is ON so top stays pure Folders)
                val showDashboardHero = !cleanHomeLayout && !inSelectionMode && searchQuery.isBlank() &&
                    activeQuickFilter == "NONE" && treeSegments.isEmpty()

                // Library leads with the browsing entry points (all videos,
                // folders, favorites, playlists, streams, storage). Resume/
                // recently-played context follows further down.
                if (showDashboardHero) {
                    item(key = "home_quick_access_bento") {
                        QuickAccessBentoSection(
                            allVideosCount = allVideos.size,
                            foldersCount = folders.size,
                            favoritesCount = allVideos.count { it.id in favoriteUris },
                            playlistsCount = userPlaylists.size,
                            activeQuickFilter = activeQuickFilter,
                            onAllVideosClick = {
                                activeQuickFilter = if (activeQuickFilter == "ALL_VIDEOS") "NONE" else "ALL_VIDEOS"
                            },
                            onFoldersClick = {
                                activeQuickFilter = "NONE"
                                AppSettings.setFolderViewMode("FOLDER")
                            },
                            onFavoritesClick = {
                                activeQuickFilter = if (activeQuickFilter == "FAVORITES") "NONE" else "FAVORITES"
                            },
                            onPlaylistsClick = { onNavigateTab("PLAYLISTS") },
                            onOnlineStreamClick = { onNavigateTab("STREAMS") }
                        )
                    }

                    item(key = "home_storage_locations_strip") {
                        val freeStorageGb by produceState(initialValue = "Internal Storage") {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    val stat = StatFs(Environment.getDataDirectory().path)
                                    val avail = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                                    val total = stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                                    String.format(Locale.US, "%.1f / %.0f GB free", avail, total)
                                }.getOrElse { "Internal Storage" }
                            }
                        }
                        val checkMediaPerm = {
                            val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Manifest.permission.READ_MEDIA_VIDEO
                            } else {
                                Manifest.permission.READ_EXTERNAL_STORAGE
                            }
                            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                        }
                        var hasMediaPermission by remember { mutableStateOf(checkMediaPerm()) }
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    hasMediaPermission = checkMediaPerm()
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val intent = Intent(context, ModernSettingsActivity::class.java)
                                            .putExtra(ModernSettingsActivity.EXTRA_CATEGORY, "MEDIA_LIBRARY")
                                        runCatching { context.startActivity(intent) }
                                            .onFailure { Toast.makeText(context, "Unable to open Media Library settings", Toast.LENGTH_SHORT).show() }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Storage • $freeStorageGb",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${allVideos.size} videos in ${folders.size} folders")
                                            if (safTreeUris.isNotEmpty()) append(" • ${safTreeUris.size} SAF folder(s)")
                                            if (showHiddenMediaFolders) append(" • Hidden shown")
                                            append(if (hasMediaPermission) " • Media permission OK" else " • Grant storage permission")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                    contentDescription = "Manage Storage",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Storage Section Ribbon (hidden on Clean Folders-Only Home so top shows pure Folders cleanly)
                val showFlatMediaOnly = activeQuickFilter != "NONE" || folderViewMode == "MEDIA"
                val showSectionRibbon = !(cleanHomeLayout && onlyShowFoldersInHome && activeQuickFilter == "NONE" && searchQuery.isBlank() && folderViewMode == "FOLDER")

                if (showSectionRibbon) {
                    item(key = "storage_section_ribbon") {
                        StorageSectionRibbon(
                            title = when {
                                activeQuickFilter == "FAVORITES" -> "Favorite Videos"
                                activeQuickFilter == "ALL_VIDEOS" || folderViewMode == "MEDIA" -> "All Videos"
                                folderViewMode == "TREE" -> "Storage Tree"
                                else -> "Folders"
                            },
                            countBadge = when {
                                showFlatMediaOnly -> sortedVideos.size
                                folderViewMode == "TREE" -> treeLevel.directories.size + treeLevel.videos.size
                                else -> sortedFolders.size
                            },
                            viewMode = folderViewMode,
                            layoutMode = layoutMode,
                            onOpenSortSheet = { showSortSheet = true },
                            onCycleViewMode = {
                                activeQuickFilter = "NONE"
                                val next = when (folderViewMode) {
                                    "FOLDER" -> "TREE"
                                    "TREE" -> "MEDIA"
                                    else -> "FOLDER"
                                }
                                if (next != "TREE") treeSegments = emptyList()
                                AppSettings.setFolderViewMode(next)
                            },
                            onToggleLayout = {
                                AppSettings.setViewMode(if (layoutMode == "GRID") "LIST" else "GRID")
                            },
                            showCountBadge = false
                        )
                    }
                }

                if (activeQualityFilters.isNotEmpty()) {
                    item(key = "active_quality_filter_banner") {
                        val labels = activeQualityFilters.joinToString(", ") { it.label }
                        FilterChip(
                            selected = true,
                            onClick = { AppSettings.setMediaQualityFilter(MediaQualityFilterType.ALL.id) },
                            label = { Text("Filters: $labels  ✕") }
                        )
                    }
                }

                if (showFlatMediaOnly) {
                    renderVideoCollectionItems(
                        videos = sortedVideos,
                        layoutMode = layoutMode,
                        gridColumns = activeVideoCols,
                        favoriteUris = favoriteUris,
                        selectedVideoIds = selectedVideoIds,
                        showResolutionBadge = showResolutionBadge,
                        showDateModified = showDateModified,
                        showSize = showFolderSize,
                        showDuration = showDurationField,
                        showExtension = showExtensionField,
                        showProgressBar = showProgressBar,
                        centerGridTitles = centerGridTitles,
                        unlimitedLines = unlimitedNameLines,
                        onVideoClick = { v -> handleVideoCardClick(v, sortedVideos) },
                        onVideoLongClick = { v -> handleVideoCardLongClick(v) },
                        onVideoMoreClick = { v -> contextMenuVideo = v },
                        onToggleVideoWatched = onToggleVideoWatched
                    )
                } else if (folderViewMode == "TREE") {
                    item(key = "tree_breadcrumbs") {
                        TreeBreadcrumbBar(
                            segments = treeSegments,
                            onSegmentClick = { idx ->
                                treeSegments = if (idx < 0) emptyList() else treeSegments.take(idx + 1)
                            }
                        )
                    }

                    if (treeLevel.directories.isNotEmpty()) {
                        items(
                            items = treeLevel.directories,
                            key = { "tree_dir_${it.fullSegments.joinToString("/")}" }
                        ) { dir ->
                            val asFolder = MediaFolderItem(
                                id = dir.fullSegments.joinToString("/"),
                                name = dir.name,
                                path = dir.fullSegments.joinToString("/"),
                                videoCount = dir.videoCount,
                                sizeText = formatFileSizeCompact(dir.totalSizeBytes),
                                dateModifiedText = if (dir.modifiedTimestamp > 0L) formatDate(dir.modifiedTimestamp) else "",
                                latestVideoThumbnailUri = dir.latestThumbnailUri,
                                newCount = dir.newCount,
                                totalSizeBytes = dir.totalSizeBytes,
                                modifiedTimestamp = dir.modifiedTimestamp,
                                dateAddedTimestamp = dir.modifiedTimestamp,
                                totalDurationMs = dir.totalDurationMs
                            )
                            if (layoutMode == "GRID") {
                                FolderGridCardItem(
                                    folder = asFolder,
                                    isPinned = false,
                                    showSize = showFolderSize,
                                    showDate = showDateModified,
                                    showTotalVideos = showTotalVideosChip,
                                    showTotalDuration = showTotalDurationChip,
                                    showThumbnail = showFolderThumbnails,
                                    showNewBadge = showNewBadge,
                                    unlimitedLines = unlimitedNameLines,
                                    onClick = { treeSegments = dir.fullSegments },
                                    onLongClick = {}
                                )
                            } else {
                                FolderCardItem(
                                    folder = asFolder,
                                    isPinned = false,
                                    showPath = false,
                                    showSize = showFolderSize,
                                    showDate = showDateModified,
                                    showTotalVideos = showTotalVideosChip,
                                    showTotalDuration = showTotalDurationChip,
                                    showThumbnail = showFolderThumbnails,
                                    showNewBadge = showNewBadge,
                                    unlimitedLines = unlimitedNameLines,
                                    onClick = { treeSegments = dir.fullSegments },
                                    onLongClick = {}
                                )
                            }
                        }
                    }

                    if (treeLevel.videos.isNotEmpty()) {
                        renderVideoCollectionItems(
                            videos = treeLevel.videos,
                            layoutMode = layoutMode,
                            gridColumns = activeVideoCols,
                            favoriteUris = favoriteUris,
                            selectedVideoIds = selectedVideoIds,
                            showResolutionBadge = showResolutionBadge,
                            showDateModified = showDateModified,
                            showSize = showFolderSize,
                            showDuration = showDurationField,
                            showExtension = showExtensionField,
                            showProgressBar = showProgressBar,
                            centerGridTitles = centerGridTitles,
                            unlimitedLines = unlimitedNameLines,
                            onVideoClick = { v -> handleVideoCardClick(v, treeLevel.videos) },
                            onVideoLongClick = { v -> handleVideoCardLongClick(v) },
                            onVideoMoreClick = { v -> contextMenuVideo = v },
                            onToggleVideoWatched = onToggleVideoWatched
                        )
                    }
                } else {
                    if (sortedFolders.isNotEmpty()) {
                        renderFolderCollectionItems(
                            folders = sortedFolders,
                            layoutMode = layoutMode,
                            gridColumns = activeFolderCols,
                            pinnedFolderIds = pinnedFolderIds,
                            selectedFolderId = if (isTabletDualPane) activeDualFolder?.id else null,
                            showPath = showFolderPath,
                            showSize = showFolderSize,
                            showDate = showDateModified,
                            showTotalVideos = showTotalVideosChip,
                            showTotalDuration = showTotalDurationChip,
                            showThumbnail = showFolderThumbnails,
                            showNewBadge = showNewBadge,
                            unlimitedLines = unlimitedNameLines,
                            onFolderClick = { folder ->
                                if (isTabletDualPane) tabletSelectedFolder = folder else selectedFolder = folder
                            },
                            onFolderLongClick = { folder -> contextMenuFolder = folder },
                            onToggleFolderWatched = onToggleFolderWatched
                        )
                    }

                    if (!isTabletDualPane && !onlyShowFoldersInHome && sortedVideos.isNotEmpty()) {
                        item(key = "all_videos_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "All Videos",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "${sortedVideos.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onRefreshClick,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Scan", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        renderVideoCollectionItems(
                            videos = sortedVideos,
                            layoutMode = layoutMode,
                            gridColumns = activeVideoCols,
                            favoriteUris = favoriteUris,
                            selectedVideoIds = selectedVideoIds,
                            showResolutionBadge = showResolutionBadge,
                            showDateModified = showDateModified,
                            showSize = showFolderSize,
                            showDuration = showDurationField,
                            showExtension = showExtensionField,
                            showProgressBar = showProgressBar,
                            centerGridTitles = centerGridTitles,
                            unlimitedLines = unlimitedNameLines,
                            onVideoClick = { v -> handleVideoCardClick(v, sortedVideos) },
                            onVideoLongClick = { v -> handleVideoCardLongClick(v) },
                            onVideoMoreClick = { v -> contextMenuVideo = v },
                            onToggleVideoWatched = onToggleVideoWatched
                        )
                    }
                }

                if (searchQuery.isNotBlank() && matchingSavedStreams.isNotEmpty()) {
                    item(key = "home_search_streams_header") {
                        Text(
                            text = "Saved Streams & Links (${matchingSavedStreams.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(matchingSavedStreams.size, key = { idx -> "home_saved_stream_${idx}_${matchingSavedStreams[idx].id}" }) { idx ->
                        val stream = matchingSavedStreams[idx]
                        val streamTitle = remember(stream.title, stream.url) {
                            StreamTitleResolver.resolveBestTitle(
                                explicitTitle = stream.title.takeUnless { StreamTitleResolver.isOpaqueStreamToken(it) },
                                uriString = stream.url,
                                contentDisposition = null,
                                fallback = StreamTitleResolver.safeSourceLabel(stream.url, null)
                            )
                        }
                        val sourceHost = remember(stream.url) { StreamTitleResolver.safeSourceLabel(stream.url, null) }
                        val thumbModel = remember(stream.url, thumbRevision) {
                            runCatching { Uri.parse(stream.url) }.getOrNull()?.let { u ->
                                StreamThumbnailStore.resolveThumbnailModel(context, u)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    when {
                                        TorrentMagnetParser.isTorrentOrMagnet(stream.url) -> pendingTorrentLink = stream.url
                                        YtdlpManager.isYtdlCandidateUrl(stream.url) -> {
                                            ytdlpResolveCustomTitle = streamTitle
                                            ytdlpResolveTargetUrl = stream.url
                                        }
                                        else -> onPlayNetworkStreamClick(stream.url)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 64.dp, height = 44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumbModel != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(thumbModel).crossfade(true).build(),
                                            contentDescription = streamTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Podcasts,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = streamTitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$sourceHost • ${stream.streamType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!TorrentMagnetParser.isTorrentOrMagnet(stream.url)) {
                                    IconButton(onClick = {
                                        StreamDownloadManager.enqueueDownload(
                                            context = context,
                                            url = stream.url,
                                            title = streamTitle,
                                            qualityHeight = AppSettings.ytdlMaxHeight.value
                                        )
                                        Toast.makeText(
                                            context,
                                            "Downloading $streamTitle to Downloads/MPVX",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Download Stream",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (sortedVideos.isEmpty() && sortedFolders.isEmpty() && matchingSavedStreams.isEmpty()) {
                    val isInitialHomeScan = isLoading && activeQuickFilter == "NONE" && searchQuery.isBlank()
                    if (isInitialHomeScan) {
                        item(key = "loading_videos_placeholder") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(30.dp),
                                    strokeWidth = 2.8.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Loading your videos...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        item(key = "empty_videos_card") {
                            val needsStoragePerm = remember(activeQuickFilter, searchQuery, allVideos.size) {
                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_VIDEO
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Movie,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = when {
                                            activeQuickFilter == "FAVORITES" -> "No Favorite Videos Yet"
                                            searchQuery.isNotBlank() -> "No Matches Found"
                                            needsStoragePerm -> "Allow Video Access"
                                            else -> "No Videos Yet"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            activeQuickFilter == "FAVORITES" -> "Tap the menu on any video to mark it as a favorite."
                                            searchQuery.isNotBlank() -> "Try a different keyword or paste an http(s):// stream URL."
                                            needsStoragePerm -> "Enable media permission so MPVX can show videos stored on this device."
                                            else -> "Add videos to your device or open a stream link from the Network tab."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (needsStoragePerm && activeQuickFilter == "NONE" && searchQuery.isBlank() && onRequestMediaPermission != null) {
                                            Button(onClick = onRequestMediaPermission) {
                                                Text("Allow Access")
                                            }
                                        } else {
                                            Button(onClick = onRefreshClick) {
                                                Text("Rescan Library")
                                            }
                                        }
                                        if (activeQuickFilter != "NONE") {
                                            TextButton(onClick = { activeQuickFilter = "NONE" }) {
                                                Text("Show All")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "home_bottom_spacer") {
                    Spacer(modifier = Modifier.height(36.dp))
                }
            }

            if (isTabletDualPane && activeDualFolder != null) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    FolderVideosDetailView(
                        folder = activeDualFolder,
                        allVideos = allVideos,
                        layoutMode = layoutMode,
                        gridColumns = activeVideoCols,
                        sortOption = sortOption,
                        sortAscending = sortAscending,
                        showResolutionBadge = showResolutionBadge,
                        showDateModified = showDateModified,
                        showSize = showFolderSize,
                        showDuration = showDurationField,
                        showExtension = showExtensionField,
                        showProgressBar = showProgressBar,
                        centerGridTitles = centerGridTitles,
                        unlimitedLines = unlimitedNameLines,
                        favoriteUris = favoriteUris,
                        selectedVideoIds = selectedVideoIds,
                        showHeaderBack = false,
                        onBackClick = {},
                        onOpenSortSheet = { showSortSheet = true },
                        onShuffleFolder = { list ->
                            if (list.isNotEmpty()) {
                                val shuffled = list.shuffled()
                                handleVideoCardClick(shuffled.first(), shuffled)
                            }
                        },
                        onAddFolderToPlaylist = { list ->
                            if (list.isNotEmpty()) addToPlaylistVideos = list
                        },
                        onVideoClick = { clicked, folderQueue -> handleVideoCardClick(clicked, folderQueue) },
                        onVideoLongClick = { handleVideoCardLongClick(it) },
                        onVideoMoreClick = { v -> contextMenuVideo = v },
                        autoScrollToLastPlayed = autoScrollToLastPlayed,
                        onToggleVideoWatched = onToggleVideoWatched
                    )
                }
            }
            }
            }

            if (inSelectionMode) {
                val chosen = sortedVideos.filter { it.id in selectedVideoIds }
                    .ifEmpty { allVideos.filter { it.id in selectedVideoIds } }
                FloatingBottomActionBar(
                    selectedCount = chosen.size,
                    onPlaySelected = {
                        chosen.firstOrNull()?.let { first -> onVideoQueuePlay(first, chosen) }
                        selectedVideoIds = emptySet()
                    },
                    onAddToPlaylist = { addToPlaylistVideos = chosen },
                    onFavoriteSelected = {
                        chosen.forEach { AppSettings.toggleFavoriteVideo(it.id) }
                        selectedVideoIds = emptySet()
                    },
                    onVaultSelected = {
                        chosen.forEach { AppSettings.addVaultVideo(it.id) }
                        selectedVideoIds = emptySet()
                        onRefreshClick()
                    },
                    onShareSelected = { shareVideoUris(context, chosen); selectedVideoIds = emptySet() },
                    onDeleteSelected = { deleteConfirmVideos = chosen },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                )
            } else if (showQuickPlayFab) {
                ExpandableQuickPlayFab(
                    expanded = isFabMenuExpanded,
                    directMode = quickPlayFabDirect,
                    visible = isFabVisible || isFabMenuExpanded,
                    onToggleExpand = { isFabMenuExpanded = !isFabMenuExpanded },
                    onDirectPlay = {
                        val target = continueWatchingVideos.firstOrNull() ?: sortedVideos.firstOrNull()
                        if (target != null) {
                            onVideoQueuePlay(target, sortedVideos)
                        } else {
                            launchVideoPickerSafe()
                        }
                    },
                    onOpenFile = { launchVideoPickerSafe() },
                    onOpenRecents = { onNavigateTab("RECENTS") },
                    onPlayLink = { showStreamDialog = true },
                    onOpenNetwork = { onNavigateTab("NETWORK") },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = dockClearanceDp + 6.dp)
                )
            }
        }
    }

    // Sort & View Options Sheet
    if (showSortSheet) {
        SortViewOptionsSheet(
            sortOption = sortOption,
            sortAscending = sortAscending,
            viewMode = folderViewMode,
            layoutMode = layoutMode,
            showFolderSize = showFolderSize,
            showFolderPath = showFolderPath,
            showDate = showDateModified,
            showResolutionBadge = showResolutionBadge,
            onSortOptionChange = { AppSettings.setSortOption(it) },
            onSortAscendingChange = { AppSettings.setSortAscending(it) },
            onViewModeChange = { AppSettings.setFolderViewMode(it) },
            onLayoutModeChange = { AppSettings.setViewMode(it) },
            onShowFolderSizeChange = { AppSettings.setShowFolderSize(it) },
            onShowFolderPathChange = { AppSettings.setShowFolderPath(it) },
            onShowDateChange = { AppSettings.setShowDateModified(it) },
            onShowResolutionBadgeChange = { AppSettings.setShowResolutionBadge(it) },
            onDismiss = { showSortSheet = false }
        )
    }

    // Direct URL Stream Dialog (Real URL launcher + yt-dlp resolver + bookmark saving)
    if (showStreamDialog) {
        var urlText by remember { mutableStateOf("") }
        var titleText by remember { mutableStateOf("") }
        var urlError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showStreamDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Open Online Stream", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Play direct HTTP/HLS/DASH streams or paste YouTube, Vimeo & web links to choose quality via yt-dlp:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = {
                            urlText = it
                            urlError = null
                        },
                        label = { Text("Stream or Web Video URL") },
                        placeholder = { Text("https://youtube.com/... or https://.../stream.m3u8") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        label = { Text("Optional Bookmark Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (urlError != null) {
                        Text(
                            text = urlError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            val clean = urlText.trim()
                            val parsed = runCatching { Uri.parse(clean) }.getOrNull()
                            val scheme = parsed?.scheme?.lowercase().orEmpty()
                            if (scheme !in listOf("http", "https", "rtsp", "rtmp")) {
                                urlError = "Enter a valid http://, https://, or rtsp:// URL"
                            } else {
                                showStreamDialog = false
                                ytdlpResolveTargetUrl = clean
                                ytdlpResolveCustomTitle = titleText
                            }
                        },
                        enabled = urlText.isNotBlank()
                    ) {
                        Text("Formats")
                    }
                    Button(
                        onClick = {
                            val clean = urlText.trim()
                            val parsed = runCatching { Uri.parse(clean) }.getOrNull()
                            val scheme = parsed?.scheme?.lowercase().orEmpty()
                            if (scheme !in listOf("http", "https", "rtsp", "rtmp")) {
                                urlError = "Enter a valid http://, https://, or rtsp:// URL"
                            } else {
                                showStreamDialog = false
                                if (YtdlpManager.isYtdlCandidateUrl(clean)) {
                                    ytdlpResolveTargetUrl = clean
                                    ytdlpResolveCustomTitle = titleText
                                } else {
                                    if (titleText.isNotBlank()) AppSettings.addSavedStream(titleText, clean)
                                    onPlayNetworkStreamClick(clean)
                                }
                            }
                        },
                        enabled = urlText.isNotBlank()
                    ) {
                        Text("Play")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showStreamDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    YtdlpStreamResolverSheet(
        targetUrl = ytdlpResolveTargetUrl,
        customTitle = ytdlpResolveCustomTitle,
        onDismiss = { ytdlpResolveTargetUrl = null },
        onPlayResolved = { videoUrl, title, extraAudio, headers ->
            onPlayResolvedStream(videoUrl, title, extraAudio, headers)
        }
    )

    TorrentFilesSheet(
        targetLink = pendingTorrentLink,
        onDismiss = { pendingTorrentLink = null },
        onPlayFile = { streamUrl, title, _, headers ->
            onPlayResolvedStream(streamUrl, title, null, headers)
        }
    )

    // Long-Press Video Context Bottom Sheet
    contextMenuVideo?.let { video ->
        val isFav = video.id in favoriteUris
        ModalBottomSheet(
            onDismissRequest = { contextMenuVideo = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        video.durationText.takeIf { it.isNotBlank() },
                        video.sizeText.takeIf { it.isNotBlank() },
                        video.resolutionLabel.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                ContextActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = if (video.progress > 0f) "Resume Playback" else "Play Video",
                    onClick = {
                        contextMenuVideo = null
                        onVideoQueuePlay(video, allVideos)
                    }
                )
                ContextActionRow(
                    icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isFav) "Remove from Favorites" else "Add to Favorites",
                    onClick = {
                        AppSettings.toggleFavoriteVideo(video.id)
                        contextMenuVideo = null
                    }
                )
                ContextActionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Add to Playlist",
                    onClick = {
                        addToPlaylistVideos = listOf(video)
                        contextMenuVideo = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.CheckCircle,
                    label = if (video.isWatched) "Mark Unwatched" else "Mark Watched",
                    onClick = {
                        onToggleVideoWatched(video)
                        contextMenuVideo = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.GridView,
                    label = "Select Multiple",
                    onClick = {
                        selectedVideoIds = selectedVideoIds + video.id
                        contextMenuVideo = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.Lock,
                    label = "Move to Privacy Vault",
                    onClick = {
                        AppSettings.addVaultVideo(video.id)
                        contextMenuVideo = null
                        onRefreshClick()
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.Info,
                    label = "Media File Info",
                    onClick = {
                        infoDialogVideo = video
                        contextMenuVideo = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete from Device",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        deleteConfirmVideos = listOf(video)
                        contextMenuVideo = null
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Long-Press Folder Context Sheet
    contextMenuFolder?.let { folder ->
        val isPinned = folder.id in pinnedFolderIds
        ModalBottomSheet(
            onDismissRequest = { contextMenuFolder = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${folder.videoCount} Videos • ${folder.sizeText}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                ContextActionRow(
                    icon = Icons.Rounded.PushPin,
                    label = if (isPinned) "Unpin Folder" else "Pin Folder to Top",
                    onClick = {
                        AppSettings.togglePinnedFolder(folder.id)
                        contextMenuFolder = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.CheckCircle,
                    label = "Toggle Folder Watched",
                    onClick = {
                        onToggleFolderWatched(folder.id)
                        contextMenuFolder = null
                    }
                )
                ContextActionRow(
                    icon = androidx.compose.material.icons.Icons.Rounded.Settings,
                    label = "Folder Auto-Profile",
                    onClick = {
                        folderProfileDialogTarget = folder
                        contextMenuFolder = null
                    }
                )
                ContextActionRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "Exclude Folder from Library",
                    onClick = {
                        AppSettings.addExcludedFolder(folder.id)
                        contextMenuFolder = null
                        onRefreshClick()
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Batch / Single Add to Playlist Dialog
    if (addToPlaylistVideos.isNotEmpty()) {
        val targetVideos = addToPlaylistVideos
        val plScope = androidx.compose.runtime.rememberCoroutineScope()
        var newPlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addToPlaylistVideos = emptyList() },
            title = {
                Text(
                    text = if (targetVideos.size == 1) "Add to Playlist" else "Add ${targetVideos.size} Videos to Playlist",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (userPlaylists.isNotEmpty()) {
                        userPlaylists.forEach { pl ->
                            val plUriSet = remember(pl.itemUris) { pl.itemUris.toHashSet() }
                            val allPresent = targetVideos.all { it.id in plUriSet }
                            Surface(
                                onClick = {
                                    val ids = targetVideos.map { it.id }
                                    plScope.launch {
                                        if (allPresent) {
                                            ids.forEach { AppSettings.removeVideoFromPlaylist(pl.id, it) }
                                        } else {
                                            AppSettings.addVideosToPlaylistAsync(pl.id, ids)
                                        }
                                    }
                                    addToPlaylistVideos = emptyList()
                                    selectedVideoIds = emptySet()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pl.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    if (allPresent) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("New Playlist Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            val ids = targetVideos.map { it.id }
                            val created = AppSettings.createPlaylist(newPlaylistName, ids.firstOrNull())
                            if (ids.size > 1) {
                                plScope.launch {
                                    AppSettings.addVideosToPlaylistAsync(created.id, ids.drop(1))
                                }
                            }
                            selectedVideoIds = emptySet()
                        }
                        addToPlaylistVideos = emptyList()
                    }
                ) {
                    Text(if (newPlaylistName.isNotBlank()) "Create & Add" else "Close")
                }
            },
            dismissButton = {
                TextButton(onClick = { addToPlaylistVideos = emptyList() }) { Text("Cancel") }
            }
        )
    }

    // File Info Full-Screen MediaInfoScreen
    infoDialogVideo?.let { video ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { infoDialogVideo = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            com.cmstudio.player.ui.mediainfo.MediaInfoScreen(
                uri = video.uri,
                displayName = video.title,
                sizeBytes = video.sizeBytes,
                durationMs = video.durationMs,
                onDismiss = { infoDialogVideo = null }
            )
        }
    }

    if (showWatchInsightsDialog) {
        WatchInsightsAndHealthDialog(
            allVideos = allVideos,
            onOpenRecents = { onNavigateTab("RECENTS") },
            onDismiss = { showWatchInsightsDialog = false }
        )
    }

    folderProfileDialogTarget?.let { targetFolder ->
        FolderAutoProfileDialog(
            folder = targetFolder,
            onDismiss = { folderProfileDialogTarget = null }
        )
    }

    // Confirmed Single / Batch Video Delete Dialog
    if (deleteConfirmVideos.isNotEmpty()) {
        val pendingDelete = deleteConfirmVideos
        AlertDialog(
            onDismissRequest = { deleteConfirmVideos = emptyList() },
            title = {
                Text(
                    if (pendingDelete.size == 1) "Delete Video?" else "Delete ${pendingDelete.size} Videos?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (pendingDelete.size == 1) {
                        "Permanently remove \"${pendingDelete.first().title}\" from your device? This action cannot be undone."
                    } else {
                        "Permanently remove ${pendingDelete.size} selected videos from your device? This action cannot be undone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmVideos = emptyList()
                        onDeleteVideosBatch(pendingDelete)
                        selectedVideoIds = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmVideos = emptyList() }) { Text("Cancel") }
            }
        )
    }
}

private fun shareVideoUris(context: android.content.Context, videos: List<MediaVideoItem>) {
    if (videos.isEmpty()) return
    val authority = "${context.packageName}.fileprovider"
    val shareableUris = videos.mapNotNull { item ->
        val uri = item.uri
        if ("file".equals(uri.scheme, ignoreCase = true) && !uri.path.isNullOrBlank()) {
            // Never fall back to raw file:// URI (throws FileUriExposedException on API 24+)
            runCatching {
                FileProvider.getUriForFile(context, authority, File(uri.path!!))
            }.getOrNull()
        } else {
            uri
        }
    }
    if (shareableUris.isEmpty()) {
        android.widget.Toast.makeText(context, "Unable to share selected file(s)", android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    val safeShareUris = if (shareableUris.size > 50) {
        android.widget.Toast.makeText(context, "Sharing first 50 of ${shareableUris.size} files", android.widget.Toast.LENGTH_SHORT).show()
        shareableUris.take(50)
    } else {
        shareableUris
    }
    val shareIntent = if (safeShareUris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, safeShareUris.first())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(safeShareUris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, "Share Video"))
    }.onFailure {
        android.widget.Toast.makeText(context, "No app available to share video", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun formatFileSizeCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var idx = 0
    while (v >= 1024.0 && idx < units.lastIndex) {
        v /= 1024.0
        idx++
    }
    return String.format(Locale.US, if (idx >= 2) "%.1f %s" else "%.0f %s", v, units[idx])
}

private fun formatDate(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
}

private fun LazyListScope.renderVideoCollectionItems(
    videos: List<MediaVideoItem>,
    layoutMode: String,
    gridColumns: Int,
    favoriteUris: Set<String>,
    selectedVideoIds: Set<String>,
    showResolutionBadge: Boolean,
    showDateModified: Boolean,
    showSize: Boolean,
    showDuration: Boolean,
    showExtension: Boolean,
    showProgressBar: Boolean,
    centerGridTitles: Boolean,
    unlimitedLines: Boolean,
    onVideoClick: (MediaVideoItem) -> Unit,
    onVideoLongClick: (MediaVideoItem) -> Unit,
    onVideoMoreClick: (MediaVideoItem) -> Unit,
    onToggleVideoWatched: (MediaVideoItem) -> Unit
) {
    if (layoutMode == "GRID") {
        val cols = gridColumns.coerceIn(1, 8)
        val gridRows = videos.chunked(cols)
        items(
            items = gridRows,
            key = { row -> "vgrid_row_${row.joinToString("|") { it.id }}" }
        ) { rowVideos ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowVideos.forEach { video ->
                    VideoGridCard(
                        video = video,
                        isFavorite = video.id in favoriteUris,
                        isSelected = video.id in selectedVideoIds,
                        showResolutionBadge = showResolutionBadge,
                        showDate = showDateModified,
                        showSize = showSize,
                        showDuration = showDuration,
                        showExtension = showExtension,
                        showProgressBar = showProgressBar,
                        centerTitle = centerGridTitles,
                        unlimitedLines = unlimitedLines,
                        onClick = { onVideoClick(video) },
                        onLongClick = { onVideoLongClick(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat((cols - rowVideos.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        items(
            items = videos,
            key = { "video_${it.id}" }
        ) { video ->
            SwipeToWatchWrapper(
                isWatched = video.isWatched,
                onToggleWatched = { onToggleVideoWatched(video) }
            ) {
                VideoListCard(
                    video = video,
                    isFavorite = video.id in favoriteUris,
                    isSelected = video.id in selectedVideoIds,
                    showResolutionBadge = showResolutionBadge,
                    showDate = showDateModified,
                    showSize = showSize,
                    showDuration = showDuration,
                    showExtension = showExtension,
                    showProgressBar = showProgressBar,
                    unlimitedLines = unlimitedLines,
                    onClick = { onVideoClick(video) },
                    onLongClick = { onVideoLongClick(video) },
                    onMoreClick = { onVideoMoreClick(video) }
                )
            }
        }
    }
}

private fun LazyListScope.renderFolderCollectionItems(
    folders: List<MediaFolderItem>,
    layoutMode: String,
    gridColumns: Int,
    pinnedFolderIds: Set<String>,
    selectedFolderId: String?,
    showPath: Boolean,
    showSize: Boolean,
    showDate: Boolean,
    showTotalVideos: Boolean,
    showTotalDuration: Boolean,
    showThumbnail: Boolean,
    showNewBadge: Boolean,
    unlimitedLines: Boolean,
    onFolderClick: (MediaFolderItem) -> Unit,
    onFolderLongClick: (MediaFolderItem) -> Unit,
    onToggleFolderWatched: (String) -> Unit
) {
    if (layoutMode == "GRID") {
        val cols = gridColumns.coerceIn(1, 8)
        val gridRows = folders.chunked(cols)
        items(
            items = gridRows,
            key = { row -> "fgrid_row_${row.joinToString("|") { it.id }}" }
        ) { rowFolders ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowFolders.forEach { folder ->
                    FolderGridCardItem(
                        folder = folder,
                        isPinned = folder.id in pinnedFolderIds,
                        showSize = showSize,
                        showDate = showDate,
                        showTotalVideos = showTotalVideos,
                        showTotalDuration = showTotalDuration,
                        showThumbnail = showThumbnail,
                        showNewBadge = showNewBadge,
                        unlimitedLines = unlimitedLines,
                        selectedHighlight = selectedFolderId == folder.id,
                        onClick = { onFolderClick(folder) },
                        onLongClick = { onFolderLongClick(folder) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat((cols - rowFolders.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        items(
            items = folders,
            key = { "folder_${it.id}" }
        ) { folder ->
            SwipeToWatchWrapper(
                isWatched = folder.newCount == 0,
                onToggleWatched = { onToggleFolderWatched(folder.id) }
            ) {
                FolderCardItem(
                    folder = folder,
                    isPinned = folder.id in pinnedFolderIds,
                    showPath = showPath,
                    showSize = showSize,
                    showDate = showDate,
                    showTotalVideos = showTotalVideos,
                    showTotalDuration = showTotalDuration,
                    showThumbnail = showThumbnail,
                    showNewBadge = showNewBadge,
                    unlimitedLines = unlimitedNameLinesSafe(unlimitedLines),
                    selectedHighlight = selectedFolderId == folder.id,
                    onClick = { onFolderClick(folder) },
                    onLongClick = { onFolderLongClick(folder) }
                )
            }
        }
    }
}

private fun unlimitedNameLinesSafe(unlimited: Boolean): Boolean = unlimited

@Composable
private fun ContextActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tint)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun QuickStripChip(
    icon: ImageVector,
    label: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCardItem(
    folder: MediaFolderItem,
    isPinned: Boolean,
    showPath: Boolean,
    showSize: Boolean,
    showDate: Boolean,
    showTotalVideos: Boolean = true,
    showTotalDuration: Boolean = false,
    showThumbnail: Boolean = false,
    showNewBadge: Boolean = true,
    unlimitedLines: Boolean = false,
    selectedHighlight: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = AppShapeScale.large
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (selectedHighlight) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(2.dp)
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f))
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(AppShapeScale.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    val thumbCtx = LocalContext.current
                    val thumbQualityKey by AppSettings.thumbnailQuality.collectAsState()
                    val collageRequests = remember(folder.collageThumbnailUris, folder.collageDurationsMs, folder.latestVideoThumbnailUri, folder.totalDurationMs, showThumbnail, thumbQualityKey) {
                        if (!showThumbnail) emptyList()
                        else {
                            val uris = folder.collageThumbnailUris.ifEmpty { listOfNotNull(folder.latestVideoThumbnailUri) }
                            uris.take(4).mapIndexed { idx, uri ->
                                buildVideoThumbnailRequest(
                                    thumbCtx,
                                    uri,
                                    folder.collageDurationsMs.getOrNull(idx) ?: folder.totalDurationMs
                                )
                            }.filterNotNull()
                        }
                    }
                    FolderCollageThumbnailBox(
                        requests = collageRequests,
                        folderName = folder.name,
                        fallbackIconSize = 48.dp,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isPinned) {
                        Surface(
                            shape = AppShapeScale.full,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                modifier = Modifier
                                    .padding(horizontal = 5.dp, vertical = 3.dp)
                                    .size(12.dp)
                            )
                        }
                    }

                    if (showNewBadge && folder.newCount > 0) {
                        Surface(
                            shape = AppShapeScale.full,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "+${folder.newCount} new",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    } else if (showTotalVideos && folder.videoCount > 0) {
                        Surface(
                            shape = AppShapeScale.small,
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "${folder.videoCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (unlimitedLines) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (showPath && folder.path.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = folder.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (unlimitedLines) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (showTotalVideos && folder.videoCount > 0) {
                            Text(
                                text = if (folder.videoCount == 1) "1 Video" else "${folder.videoCount} Videos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showSize && folder.sizeText.isNotBlank()) {
                            Text(
                                text = folder.sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showTotalDuration && folder.totalDurationMs > 0L) {
                            Text(
                                text = formatCompactDuration(folder.totalDurationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showDate && folder.dateModifiedText.isNotBlank()) {
                            Text(
                                text = folder.dateModifiedText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun FolderCollageThumbnailBox(
    requests: List<coil.request.ImageRequest>,
    folderName: String,
    fallbackIconSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f),
            modifier = Modifier.size(fallbackIconSize)
        )
        when {
            requests.isEmpty() -> Unit
            requests.size < 4 -> {
                AsyncImage(
                    model = requests.first(),
                    contentDescription = folderName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        AsyncImage(
                            model = requests[0],
                            contentDescription = folderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        AsyncImage(
                            model = requests[1],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        AsyncImage(
                            model = requests[2],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        AsyncImage(
                            model = requests[3],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderGridCardItem(
    folder: MediaFolderItem,
    isPinned: Boolean,
    showSize: Boolean,
    showDate: Boolean,
    showTotalVideos: Boolean = true,
    showTotalDuration: Boolean = false,
    showThumbnail: Boolean = false,
    showNewBadge: Boolean = true,
    unlimitedLines: Boolean = false,
    selectedHighlight: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = AppShapeScale.large
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (selectedHighlight) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(2.dp)
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(AppShapeScale.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    val thumbCtx = LocalContext.current
                    val thumbQualityKey by AppSettings.thumbnailQuality.collectAsState()
                    val collageRequests = remember(folder.collageThumbnailUris, folder.collageDurationsMs, folder.latestVideoThumbnailUri, folder.totalDurationMs, showThumbnail, thumbQualityKey) {
                        if (!showThumbnail) emptyList()
                        else {
                            val uris = folder.collageThumbnailUris.ifEmpty { listOfNotNull(folder.latestVideoThumbnailUri) }
                            uris.take(4).mapIndexed { idx, uri ->
                                buildVideoThumbnailRequest(
                                    thumbCtx,
                                    uri,
                                    folder.collageDurationsMs.getOrNull(idx) ?: folder.totalDurationMs
                                )
                            }.filterNotNull()
                        }
                    }
                    FolderCollageThumbnailBox(
                        requests = collageRequests,
                        folderName = folder.name,
                        fallbackIconSize = 48.dp,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isPinned) {
                        Surface(
                            shape = AppShapeScale.full,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                modifier = Modifier
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .size(12.dp)
                            )
                        }
                    }

                    if (showNewBadge && folder.newCount > 0) {
                        Surface(
                            shape = AppShapeScale.full,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "+${folder.newCount} new",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (showTotalVideos && folder.videoCount > 0) {
                        Surface(
                            shape = AppShapeScale.small,
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "${folder.videoCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (unlimitedLines) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val meta = buildString {
                    if (showTotalVideos && folder.videoCount > 0) {
                        append(if (folder.videoCount == 1) "1 Video" else "${folder.videoCount} Videos")
                    }
                    if (showSize && folder.sizeText.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(folder.sizeText)
                    }
                    if (showDate && folder.dateModifiedText.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(folder.dateModifiedText)
                    }
                }
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListCard(
    video: MediaVideoItem,
    isFavorite: Boolean,
    isSelected: Boolean = false,
    showResolutionBadge: Boolean,
    showDate: Boolean,
    showSize: Boolean,
    showDuration: Boolean = true,
    showExtension: Boolean = false,
    showProgressBar: Boolean = true,
    unlimitedLines: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayTitle = MediaTreeResolver.formatVideoTitle(video.title, video.fileNameWithExt, showExtension)
    val cardShape = AppShapeScale.large
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(2.dp)
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f))
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tapThumbSelect by AppSettings.tapThumbnailToSelect.collectAsState()
                val showVideoThumbs by AppSettings.showVideoThumbnails.collectAsState()
                val thumbQualityKey by AppSettings.thumbnailQuality.collectAsState()
                val thumbCtx = LocalContext.current
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(AppShapeScale.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(if (tapThumbSelect) Modifier.clickable(onClick = onLongClick) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    val thumbRequest = remember(video.thumbnailUri, video.durationMs, showVideoThumbs, thumbQualityKey) {
                        if (showVideoThumbs) {
                            buildVideoThumbnailRequest(thumbCtx, video.thumbnailUri, video.durationMs)
                        } else null
                    }
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(20.dp)
                        )
                    } else if (isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Favorite",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                        )
                    } else if (video.isWatched) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Watched",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                        )
                    }

                    if (showDuration && video.durationText.isNotBlank()) {
                        Surface(
                            shape = AppShapeScale.small,
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = video.durationText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (showProgressBar && video.progress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { video.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (unlimitedLines) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (showResolutionBadge && video.resolutionLabel.isNotBlank()) {
                            Text(
                                text = video.resolutionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showSize && video.sizeText.isNotBlank()) {
                            Text(
                                text = video.sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showDate && video.dateModifiedText.isNotBlank()) {
                            Text(
                                text = video.dateModifiedText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                IconButton(onClick = onMoreClick, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoGridCard(
    video: MediaVideoItem,
    isFavorite: Boolean,
    isSelected: Boolean = false,
    showResolutionBadge: Boolean,
    showDate: Boolean,
    showSize: Boolean,
    showDuration: Boolean = true,
    showExtension: Boolean = false,
    showProgressBar: Boolean = true,
    centerTitle: Boolean = true,
    unlimitedLines: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayTitle = MediaTreeResolver.formatVideoTitle(video.title, video.fileNameWithExt, showExtension)
    val cardShape = AppShapeScale.large
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(2.dp)
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = if (centerTitle) Alignment.CenterHorizontally else Alignment.Start
            ) {
                val tapThumbSelect by AppSettings.tapThumbnailToSelect.collectAsState()
                val showVideoThumbs by AppSettings.showVideoThumbnails.collectAsState()
                val thumbQualityKey by AppSettings.thumbnailQuality.collectAsState()
                val thumbCtx = LocalContext.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(AppShapeScale.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(if (tapThumbSelect) Modifier.clickable(onClick = onLongClick) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    val thumbRequest = remember(video.thumbnailUri, video.durationMs, showVideoThumbs, thumbQualityKey) {
                        if (showVideoThumbs) {
                            buildVideoThumbnailRequest(thumbCtx, video.thumbnailUri, video.durationMs)
                        } else null
                    }
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(20.dp)
                        )
                    } else if (isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Favorite",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                        )
                    }

                    if (showDuration && video.durationText.isNotBlank()) {
                        Surface(
                            shape = AppShapeScale.small,
                            color = Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = video.durationText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (showProgressBar && video.progress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { video.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (unlimitedLines) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (centerTitle) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showResolutionBadge && video.resolutionLabel.isNotBlank()) {
                        Text(
                            text = video.resolutionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (showSize && video.sizeText.isNotBlank()) {
                        Text(
                            text = video.sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (showDate && video.dateModifiedText.isNotBlank()) {
                        Text(
                            text = video.dateModifiedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, AppShapeScale.small)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderVideosDetailView(
    folder: MediaFolderItem,
    allVideos: List<MediaVideoItem>,
    layoutMode: String,
    gridColumns: Int,
    sortOption: String,
    sortAscending: Boolean,
    showResolutionBadge: Boolean,
    showDateModified: Boolean,
    showSize: Boolean,
    showDuration: Boolean,
    showExtension: Boolean,
    showProgressBar: Boolean,
    centerGridTitles: Boolean,
    unlimitedLines: Boolean,
    favoriteUris: Set<String>,
    selectedVideoIds: Set<String>,
    showHeaderBack: Boolean = true,
    selectionBar: (@Composable () -> Unit)? = null,
    onBackClick: () -> Unit,
    onOpenSortSheet: () -> Unit,
    onShuffleFolder: (List<MediaVideoItem>) -> Unit = {},
    onAddFolderToPlaylist: (List<MediaVideoItem>) -> Unit = {},
    onVideoClick: (MediaVideoItem, List<MediaVideoItem>) -> Unit,
    onVideoLongClick: (MediaVideoItem) -> Unit,
    onVideoMoreClick: (MediaVideoItem) -> Unit = onVideoLongClick,
    autoScrollToLastPlayed: Boolean = false,
    onToggleVideoWatched: (MediaVideoItem) -> Unit
) {
    val folderVideos = remember(folder, allVideos, sortOption, sortAscending) {
        val strictMatches = allVideos.filter { it.folderId == folder.id }
        sortVideoList(strictMatches, sortOption, sortAscending)
    }
    val folderListState = rememberLazyListState()
    LaunchedEffect(folder.id, autoScrollToLastPlayed, layoutMode, folderVideos.size) {
        if (autoScrollToLastPlayed && layoutMode == "LIST" && folderVideos.isNotEmpty()) {
            val lastIdx = folderVideos.indexOfFirst { it.progress > 0f && !it.isWatched }
            if (lastIdx > 0) {
                runCatching { folderListState.scrollToItem(lastIdx) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (selectionBar != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                selectionBar()
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showHeaderBack) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Folders",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${folderVideos.size} Videos • ${folder.sizeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (folderVideos.isNotEmpty()) {
                    IconButton(onClick = { onShuffleFolder(folderVideos) }) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle All in Folder",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { onAddFolderToPlaylist(folderVideos) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add Folder to Playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onOpenSortSheet) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort & View",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        if (folderVideos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No videos in this directory",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (layoutMode == "GRID") {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns.coerceIn(1, 8)),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp + bottomInset),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = folderVideos,
                    key = { it.id }
                ) { video ->
                    VideoGridCard(
                        video = video,
                        isFavorite = video.id in favoriteUris,
                        isSelected = video.id in selectedVideoIds,
                        showResolutionBadge = showResolutionBadge,
                        showDate = showDateModified,
                        showSize = showSize,
                        showDuration = showDuration,
                        showExtension = showExtension,
                        showProgressBar = showProgressBar,
                        centerTitle = centerGridTitles,
                        unlimitedLines = unlimitedLines,
                        onClick = { onVideoClick(video, folderVideos) },
                        onLongClick = { onVideoLongClick(video) }
                    )
                }
            }
        } else {
            LazyColumn(
                state = folderListState,
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = folderVideos,
                    key = { it.id }
                ) { video ->
                    SwipeToWatchWrapper(
                        isWatched = video.isWatched,
                        onToggleWatched = { onToggleVideoWatched(video) }
                    ) {
                        VideoListCard(
                            video = video,
                            isFavorite = video.id in favoriteUris,
                            isSelected = video.id in selectedVideoIds,
                            showResolutionBadge = showResolutionBadge,
                            showDate = showDateModified,
                            showSize = showSize,
                            showDuration = showDuration,
                            showExtension = showExtension,
                            showProgressBar = showProgressBar,
                            unlimitedLines = unlimitedLines,
                            onClick = { onVideoClick(video, folderVideos) },
                            onLongClick = { onVideoLongClick(video) },
                            onMoreClick = { onVideoMoreClick(video) }
                        )
                    }
                }
            }
        }
    }
}
