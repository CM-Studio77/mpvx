package com.cmstudio.player.ui.streams

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.cmstudio.player.catalog.CatalogMediaItem
import com.cmstudio.player.catalog.CatalogMediaType
import com.cmstudio.player.catalog.CatalogSeason
import com.cmstudio.player.catalog.ManifestCatalogEngine
import com.cmstudio.player.catalog.ManifestCatalogSource
import com.cmstudio.player.catalog.ManifestStreamOption
import com.cmstudio.player.catalog.ResolverHealthStatus
import com.cmstudio.player.net.StreamThumbnailStore
import com.cmstudio.player.security.EncryptedCredentialStore
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.servers.TorrentMagnetParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Clean Discover & Manifest Stream Hub.
 * Ships with clean public metadata catalogs (Cinemeta / Kitsu posters & details) and lets the
 * user paste any `manifest.json` URL (or direct magnet / .torrent file) with zero bundled scrapers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextDiscoverScreen(
    onOpenTorrentLink: (String) -> Unit,
    onPlayResolvedStream: (String, String?, String?, Map<String, String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawSourcesJson by AppSettings.manifestSourcesJson.collectAsState()
    val autoBestStream by AppSettings.autoBestManifestStream.collectAsState()
    val sources = remember(rawSourcesJson) { ManifestCatalogEngine.deserializeSources(rawSourcesJson) }
    val resolverSources = remember(sources) { sources.filter { it.isEnabled && it.hasStream } }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf("All") }
    var expandedRailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedGenre by rememberSaveable { mutableStateOf("All") }
    var showManifestSheet by remember { mutableStateOf(false) }
    var showMagnetSheet by remember { mutableStateOf(false) }
    var selectedDetailItem by remember { mutableStateOf<CatalogMediaItem?>(null) }

    var catalogItems by remember { mutableStateOf<List<CatalogMediaItem>>(emptyList()) }
    var curatedItems by remember { mutableStateOf<List<CatalogMediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isCuratedLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshSeq by remember { mutableIntStateOf(0) }
    val isCuratedTab = selectedTab in ManifestCatalogEngine.GLOBAL_CURATED_TABS

    LaunchedEffect(rawSourcesJson, searchQuery, refreshSeq) {
        val trimmed = searchQuery.trim()
        if (trimmed.isNotEmpty() && trimmed.length < 2) return@LaunchedEffect
        if (trimmed.isNotEmpty()) delay(360L)
        isLoading = true
        loadError = null
        try {
            val loaded = ManifestCatalogEngine.fetchCatalogItems(
                sources = sources,
                query = trimmed,
                page = 1,
                forceRefresh = refreshSeq > 0
            )
            catalogItems = loaded
            if (loaded.isEmpty() && sources.any { it.isEnabled && it.hasCatalog }) {
                loadError = if (trimmed.isNotEmpty()) "No results found for \"$trimmed\"" else "Could not load catalog right now. Pull or tap refresh."
            }
        } catch (t: Throwable) {
            loadError = t.localizedMessage ?: "Failed to load catalog"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(rawSourcesJson, selectedTab, searchQuery, refreshSeq) {
        if (!isCuratedTab || searchQuery.isNotBlank()) {
            curatedItems = emptyList()
            isCuratedLoading = false
            return@LaunchedEffect
        }
        isCuratedLoading = true
        try {
            curatedItems = ManifestCatalogEngine.fetchCuratedCatalogItems(
                sources = sources,
                section = selectedTab,
                forceRefresh = refreshSeq > 0
            )
        } catch (_: Throwable) {
            curatedItems = emptyList()
        } finally {
            isCuratedLoading = false
        }
    }

    val tabOptions = remember(catalogItems) {
        val dynamicNames = catalogItems
            .map { it.catalogName }
            .filter {
                it.isNotBlank() &&
                    it !in listOf("Trending Movies", "Popular Series", "Top Anime") &&
                    it !in ManifestCatalogEngine.GLOBAL_CURATED_TABS
            }
            .distinct()
        listOf("All", "Latest Releases", "Top Rated", "Movies", "Series", "Anime") + dynamicNames.take(4)
    }

    val filteredByTab = remember(catalogItems, curatedItems, selectedTab, searchQuery) {
        when {
            searchQuery.isBlank() && isCuratedTab ->
                curatedItems.ifEmpty { catalogItems.filter { ManifestCatalogEngine.matchesCuratedSection(it, selectedTab) } }
            selectedTab == "All" -> catalogItems
            selectedTab == "Latest Releases" -> catalogItems.sortedByDescending { it.releaseYear?.toIntOrNull() ?: 0 }
            selectedTab == "Top Rated" -> catalogItems.sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
            selectedTab == "Movies" -> catalogItems.filter { it.type == CatalogMediaType.MOVIE }
            selectedTab == "Series" -> catalogItems.filter { it.type == CatalogMediaType.SERIES }
            selectedTab == "Anime" -> catalogItems.filter { it.type == CatalogMediaType.ANIME }
            selectedTab in ManifestCatalogEngine.GLOBAL_CURATED_TABS ->
                catalogItems.filter { ManifestCatalogEngine.matchesCuratedSection(it, selectedTab) }
            else -> catalogItems.filter { it.catalogName.equals(selectedTab, ignoreCase = true) }
        }
    }

    val groupedRails = remember(filteredByTab) {
        filteredByTab.groupBy { it.catalogName.ifBlank { "Catalog" } }
    }

    val heroItems = remember(filteredByTab) {
        filteredByTab.filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }.take(6)
    }

    val listState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) Color.Transparent else MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
    ) {
        // Clean Discover Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isSearching) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "Search movies, series, anime...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                isSearching = false
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (expandedRailKey != null) expandedRailKey!! else "Discover",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (resolverSources.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${resolverSources.size} addon${if (resolverSources.size > 1) "s" else ""}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { isSearching = true }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search catalog")
                    }
                    IconButton(onClick = { showMagnetSheet = true }) {
                        Icon(Icons.Rounded.Link, contentDescription = "Open magnet or torrent link")
                    }
                    IconButton(onClick = { showManifestSheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Manifest setup")
                    }
                }
            }
        }

        // Category Filter Pill Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabOptions.forEach { tab ->
                val selected = selectedTab == tab
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedTab = tab
                        expandedRailKey = null
                        selectedGenre = "All"
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    label = { Text(tab, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Subtle Manifest Setup Banner when user has not pasted any stream resolver manifest yet
            if (resolverSources.isEmpty() && searchQuery.isBlank() && expandedRailKey == null) {
                item(key = "manifest_cta_banner") {
                    Surface(
                        onClick = { showManifestSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Extension,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Paste Manifest URL to enable stream links",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Posters & details load automatically • Tap to add manifest.json",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            if ((isLoading && catalogItems.isEmpty()) || (isCuratedTab && isCuratedLoading && filteredByTab.isEmpty())) {
                item(key = "discover_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                "Loading Discover catalog...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (catalogItems.isEmpty()) {
                item(key = "discover_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = loadError ?: "No catalog items loaded yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { refreshSeq++ }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh")
                            }
                            OutlinedButton(onClick = { showManifestSheet = true }) {
                                Text("Manifest Setup")
                            }
                        }
                    }
                }
            } else if (searchQuery.isNotBlank() || expandedRailKey != null) {
                val activeList = if (expandedRailKey != null) {
                    groupedRails[expandedRailKey].orEmpty()
                } else {
                    filteredByTab
                }
                val genres = listOf("All") + activeList.flatMap { it.genres }.distinct().sorted().take(12)
                val visibleList = if (selectedGenre == "All") activeList else activeList.filter { selectedGenre in it.genres }
                item(key = "genre_chips_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (expandedRailKey != null) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    expandedRailKey = null
                                    selectedGenre = "All"
                                },
                                label = { Text("← All Rails") }
                            )
                        }
                        genres.forEach { g ->
                            FilterChip(
                                selected = selectedGenre == g,
                                onClick = { selectedGenre = g },
                                label = { Text(g) }
                            )
                        }
                    }
                }
                val rows = visibleList.chunked(2)
                items(
                    items = rows,
                    key = { pair -> pair.joinToString("_") { it.id } }
                ) { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { item ->
                            DiscoverPosterCard(
                                item = item,
                                onClick = { selectedDetailItem = item },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                // Hero Carousel (Featured items)
                if (heroItems.isNotEmpty()) {
                    item(key = "discover_hero_pager") {
                        DiscoverHeroCarousel(
                            items = heroItems,
                            onOpenDetails = { selectedDetailItem = it }
                        )
                    }
                }
                // Horizontal Poster Rails for Discover screen
                groupedRails.forEach { (railTitle, railItems) ->
                    item(key = "rail_$railTitle") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(18.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                    Text(
                                        text = railTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        expandedRailKey = railTitle
                                        selectedGenre = "All"
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("See All")
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = railItems.take(18),
                                    key = { it.id }
                                ) { mediaItem ->
                                    DiscoverPosterCard(
                                        item = mediaItem,
                                        onClick = { selectedDetailItem = mediaItem },
                                        modifier = Modifier.width(118.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedDetailItem?.let { detailItem ->
        DiscoverMediaDetailsSheet(
            item = detailItem,
            allSources = sources,
            resolvers = resolverSources,
            autoBestStream = autoBestStream,
            onOpenManifestSetup = { showManifestSheet = true },
            onOpenDirectMagnet = { showMagnetSheet = true },
            onSelectStream = { opt ->
                selectedDetailItem = null
                if (!opt.isDirectHttp || TorrentMagnetParser.isTorrentOrMagnet(opt.url)) {
                    onOpenTorrentLink(opt.url)
                } else {
                    detailItem.posterUrl?.let { StreamThumbnailStore.registerArtwork(context, opt.url, it) }
                    onPlayResolvedStream(opt.url, detailItem.title, null, opt.headers)
                }
            },
            onDismiss = { selectedDetailItem = null }
        )
    }

    if (showManifestSheet) {
        ManifestSourcesSetupSheet(
            sources = sources,
            autoBestStream = autoBestStream,
            onToggleAutoBest = { AppSettings.setAutoBestManifestStream(it) },
            onSaveSources = { updated ->
                AppSettings.setManifestSourcesJson(ManifestCatalogEngine.serializeSources(updated))
                ManifestCatalogEngine.clearCaches()
                refreshSeq++
            },
            onOpenDirectMagnet = {
                showManifestSheet = false
                showMagnetSheet = true
            },
            onDismiss = { showManifestSheet = false }
        )
    }

    if (showMagnetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMagnetSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Box(modifier = Modifier.fillMaxHeight(0.86f)) {
                TorrentMagnetPane(
                    initialMagnetLink = "",
                    onOpenTorrentLink = { link ->
                        showMagnetSheet = false
                        onOpenTorrentLink(link)
                    },
                    onPlayResolvedStream = { url, title, art, headers ->
                        showMagnetSheet = false
                        onPlayResolvedStream(url, title, art, headers)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun DiscoverHeroCarousel(
    items: List<CatalogMediaItem>,
    onOpenDetails: (CatalogMediaItem) -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(6000L)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage(
                    page = (pagerState.currentPage + 1) % items.size,
                    animationSpec = tween(650)
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val item = items[page]
            val imageModel = remember(item.backdropUrl, item.posterUrl) {
                ImageRequest.Builder(context)
                    .data(item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl)
                    .size(960, 560)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
            }
            Surface(
                onClick = { onOpenDetails(item) },
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0E131D),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x28070B12),
                                        Color(0x8A070B12),
                                        Color(0xF0070B12)
                                    )
                                )
                            )
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Featured",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val meta = listOfNotNull(
                            item.type.name.lowercase().replaceFirstChar { it.uppercase() },
                            item.genres.firstOrNull(),
                            item.releaseYear,
                            item.rating?.let { "★ $it" }
                        ).joinToString(" • ")
                        Text(
                            text = meta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE2E8F0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.overview.isNotBlank()) {
                            Text(
                                text = item.overview,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            onClick = { onOpenDetails(item) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("View details", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
        // Smooth indicator dots
        if (items.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(items.size) { idx ->
                    val active = pagerState.currentPage == idx
                    val color by animateColorAsState(
                        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        label = "heroDot"
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (active) 18.dp else 5.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverPosterCard(
    item: CatalogMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val model = remember(item.posterUrl, item.backdropUrl) {
        ImageRequest.Builder(context)
            .data(item.posterUrl?.takeIf { it.isNotBlank() } ?: item.backdropUrl)
            .size(320, 480)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                modifier = Modifier.size(28.dp)
            )
            if (!item.posterUrl.isNullOrBlank() || !item.backdropUrl.isNullOrBlank()) {
                AsyncImage(
                    model = model,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!item.rating.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(10.dp))
                        Text(item.rating, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        val sub = listOfNotNull(
            item.type.name.lowercase().replaceFirstChar { it.uppercase() },
            item.releaseYear
        ).joinToString(" • ")
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverMediaDetailsSheet(
    item: CatalogMediaItem,
    allSources: List<ManifestCatalogSource>,
    resolvers: List<ManifestCatalogSource>,
    autoBestStream: Boolean,
    onOpenManifestSetup: () -> Unit,
    onOpenDirectMagnet: () -> Unit = {},
    onSelectStream: (ManifestStreamOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var seasons by remember(item.id) { mutableStateOf<List<CatalogSeason>>(emptyList()) }
    var activeSeason by remember(item.id) { mutableIntStateOf(1) }
    var activeEpisode by remember(item.id) { mutableStateOf<Int?>(null) }
    var streams by remember(item.id) { mutableStateOf<List<ManifestStreamOption>>(emptyList()) }
    var isLoadingMeta by remember(item.id) { mutableStateOf(item.type != CatalogMediaType.MOVIE) }
    var isLoadingStreams by remember(item.id) { mutableStateOf(false) }
    var sourceFilter by remember { mutableStateOf("All") }
    var sourceSort by remember { mutableStateOf("Best") }
    var expandedOverview by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        if (item.type != CatalogMediaType.MOVIE) {
            isLoadingMeta = true
            val loaded = ManifestCatalogEngine.fetchSeriesSeasons(item, allSources)
            seasons = loaded
            if (loaded.isNotEmpty()) {
                activeSeason = loaded.first().number
            }
            isLoadingMeta = false
        }
    }

    LaunchedEffect(item.id, resolvers.size, activeSeason, activeEpisode) {
        if (resolvers.isEmpty()) {
            streams = emptyList()
            return@LaunchedEffect
        }
        if (item.type != CatalogMediaType.MOVIE && activeEpisode == null) return@LaunchedEffect
        isLoadingStreams = true
        val res = ManifestCatalogEngine.resolveStreams(
            item = item,
            resolvers = resolvers,
            season = if (item.type != CatalogMediaType.MOVIE) activeSeason else null,
            episode = if (item.type != CatalogMediaType.MOVIE) activeEpisode else null,
            bearerTokenProvider = { src ->
                EncryptedCredentialStore.getSecret(context, "manifest_token_${src.id}")
            }
        )
        streams = res
        isLoadingStreams = false
        if (autoBestStream && res.isNotEmpty()) {
            onSelectStream(res.first())
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Backdrop + small portrait poster in detail sheet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(Color(0xFF0A0E16))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl)
                        .size(960, 540)
                        .crossfade(false)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color(0x22070A10), Color(0x88070A10), Color(0xF5070A10)))
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = listOfNotNull(item.releaseYear, item.duration, item.rating?.let { "★ $it" }).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(meta, fontSize = 12.sp, color = Color(0xFFE2E8F0))
                        }
                    }
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(item.posterUrl)
                                .size(240, 360)
                                .crossfade(false)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(78.dp)
                                .height(114.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.genres.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.genres.take(6).forEach { g ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(g, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }

                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expandedOverview) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { expandedOverview = !expandedOverview }
                    )
                }

                // Seasons & Episodes for Series / Anime
                if (item.type != CatalogMediaType.MOVIE) {
                    Text("Seasons & Episodes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (isLoadingMeta) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    } else if (seasons.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(seasons, key = { it.number }) { s ->
                                FilterChip(
                                    selected = activeSeason == s.number,
                                    onClick = { activeSeason = s.number },
                                    label = { Text("Season ${s.number}") }
                                )
                            }
                        }
                        val eps = seasons.firstOrNull { it.number == activeSeason }?.episodes.orEmpty()
                        eps.take(60).forEach { ep ->
                            val isSelectedEp = activeEpisode == ep.number
                            Surface(
                                onClick = { activeEpisode = ep.number },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelectedEp) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, if (isSelectedEp) MaterialTheme.colorScheme.primary else Color.Transparent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp, 56.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!ep.stillUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(ep.stillUrl).size(240, 140).crossfade(false).build(),
                                                contentDescription = ep.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("E${ep.number}", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${ep.number}. ${ep.title}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val sub = listOfNotNull(ep.runtime, ep.overview.takeIf { it.isNotBlank() }).joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Choose a link", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (resolvers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("No Manifest Stream Resolver Configured", fontWeight = FontWeight.Bold)
                            Text(
                                "Catalog posters load automatically. Paste a manifest.json URL for addon streams, or open a magnet / .torrent / direct video URL below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onOpenManifestSetup()
                                    },
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Paste Manifest URL")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenDirectMagnet()
                                    },
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Magnet / Video URL")
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Direct", "P2P").forEach { f ->
                            FilterChip(selected = sourceFilter == f, onClick = { sourceFilter = f }, label = { Text(f) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Best", "Quality", "Seeders", "Size").forEach { s ->
                            FilterChip(selected = sourceSort == s, onClick = { sourceSort = s }, label = { Text(s) })
                        }
                    }
                    when {
                        item.type != CatalogMediaType.MOVIE && activeEpisode == null -> {
                            Text("Select an episode above to load links.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        isLoadingStreams -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Text("Fetching streams from configured manifests...")
                            }
                        }
                        streams.isEmpty() -> {
                            Text("No links returned by your configured manifest URLs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> {
                            val visible = streams.filter {
                                when (sourceFilter) {
                                    "Direct" -> it.isDirectHttp
                                    "P2P" -> !it.isDirectHttp
                                    else -> true
                                }
                            }.let { list ->
                                when (sourceSort) {
                                    "Quality" -> list.sortedByDescending { it.qualityRank }
                                    "Seeders" -> list.sortedByDescending { it.seeders }
                                    "Size" -> list.sortedByDescending { it.size?.filter(Char::isDigit)?.toLongOrNull() ?: 0L }
                                    else -> list.sortedWith(compareByDescending<ManifestStreamOption> { it.isDirectHttp }.thenByDescending { it.qualityRank }.thenByDescending { it.seeders })
                                }
                            }
                            visible.forEach { st ->
                                Surface(
                                    onClick = { onSelectStream(st) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (st.isDirectHttp) Color(0xFF10B981).copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = if (st.isDirectHttp) "Ready" else "P2P",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (st.isDirectHttp) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (st.qualityRank > 0) {
                                                Text(
                                                    text = if (st.qualityRank >= 2160) "4K" else "${st.qualityRank}p",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = st.sourceLabel,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = st.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val tags = listOfNotNull(
                                            st.size,
                                            st.seeders.takeIf { it > 0 }?.let { "$it seeders" },
                                            st.videoCodec,
                                            st.audioCodec
                                        ).joinToString(" • ")
                                        if (tags.isNotBlank()) {
                                            Text(tags, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManifestSourcesSetupSheet(
    sources: List<ManifestCatalogSource>,
    autoBestStream: Boolean,
    onToggleAutoBest: (Boolean) -> Unit,
    onSaveSources: (List<ManifestCatalogSource>) -> Unit,
    onOpenDirectMagnet: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var urlDraft by remember { mutableStateOf("") }
    var bearerTokenDraft by remember { mutableStateOf("") }
    var isAdding by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var healthBySourceId by remember { mutableStateOf<Map<String, ResolverHealthStatus>>(emptyMap()) }
    var pingingSourceId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Manifest & Catalog Setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Paste any addon manifest.json URL (https:// or deep-link manifest URL) to automatically load its catalogs and stream links.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = urlDraft,
                onValueChange = {
                    urlDraft = it
                    errorMsg = null
                },
                label = { Text("Manifest URL (manifest.json)") },
                placeholder = { Text("https://your-addon.example/manifest.json") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (clip.isNotEmpty()) {
                            urlDraft = clip
                            errorMsg = null
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bearerTokenDraft,
                onValueChange = { bearerTokenDraft = it },
                label = { Text("Bearer Token (optional, stored encrypted)") },
                placeholder = { Text("Only for private/self-hosted resolvers") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (errorMsg != null) {
                Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isAdding && urlDraft.isNotBlank(),
                onClick = {
                    isAdding = true
                    errorMsg = null
                    scope.launch {
                        val token = bearerTokenDraft.trim()
                        val res = ManifestCatalogEngine.inspectManifest(urlDraft, token.ifEmpty { null })
                        isAdding = false
                        res.onSuccess { info ->
                            if (token.isNotEmpty()) {
                                EncryptedCredentialStore.putSecret(context, "manifest_token_${info.id}", token)
                            }
                            val nextPriority = (sources.maxOfOrNull { it.priority } ?: -1) + 1
                            val newSource = ManifestCatalogSource(
                                id = info.id,
                                name = info.name,
                                manifestUrl = info.manifestUrl,
                                isEnabled = true,
                                hasCatalog = info.hasCatalog,
                                hasStream = info.hasStream,
                                hasSubtitles = info.hasSubtitles,
                                idPrefixes = info.idPrefixes,
                                isBuiltInMetadata = false,
                                priority = nextPriority,
                                requiresAuth = token.isNotEmpty()
                            )
                            val updated = sources.filterNot {
                                it.manifestUrl.equals(newSource.manifestUrl, ignoreCase = true) && !it.isBuiltInMetadata
                            } + newSource
                            onSaveSources(updated)
                            urlDraft = ""
                            bearerTokenDraft = ""
                            Toast.makeText(
                                context,
                                "Added ${info.name} (Catalogs: ${info.catalogCount}, Streams: ${if (info.hasStream) "Yes" else "No"}, Subs: ${if (info.hasSubtitles) "Yes" else "No"})",
                                Toast.LENGTH_LONG
                            ).show()
                        }.onFailure { err ->
                            errorMsg = err.localizedMessage ?: "Invalid or unreachable manifest.json URL"
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAdding) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Validating manifest...")
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Manifest URL", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-select best link", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Immediately launch highest-ranked direct/P2P source when available",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MpvxSwitch(checked = autoBestStream, onCheckedChange = onToggleAutoBest)
            }

            HorizontalDivider()
            Text("Configured Sources (${sources.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            sources.forEachIndexed { idx, src ->
                val health = healthBySourceId[src.id]
                val isPinging = pingingSourceId == src.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MpvxSwitch(
                            checked = src.isEnabled,
                            onCheckedChange = { checked ->
                                onSaveSources(sources.map { if (it.id == src.id) it.copy(isEnabled = checked) else it })
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val cap = buildList {
                                if (src.isBuiltInMetadata) add("Metadata")
                                if (src.hasCatalog) add("Catalog")
                                if (src.hasStream) add("Streams")
                                if (src.hasSubtitles) add("Subtitles")
                                if (src.requiresAuth) add("Auth")
                            }.joinToString(" • ")
                            Text(cap, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            if (health != null) {
                                Text(
                                    text = if (health.isReachable) "OK • ${health.latencyMs} ms" else "Offline • ${health.error ?: "Error"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (health.isReachable) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            enabled = !isPinging,
                            onClick = {
                                pingingSourceId = src.id
                                scope.launch {
                                    val tok = EncryptedCredentialStore.getSecret(context, "manifest_token_${src.id}")
                                    val status = ManifestCatalogEngine.pingManifest(src, tok.ifEmpty { null })
                                    healthBySourceId = healthBySourceId + (src.id to status)
                                    pingingSourceId = null
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = "Test resolver", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (!src.isBuiltInMetadata && idx > 0) {
                            IconButton(
                                onClick = {
                                    val mutable = sources.toMutableList()
                                    val prev = mutable[idx - 1]
                                    mutable[idx - 1] = src
                                    mutable[idx] = prev
                                    val reindexed = mutable.mapIndexed { newIdx, item -> item.copy(priority = newIdx) }
                                    onSaveSources(reindexed)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (!src.isBuiltInMetadata) {
                            IconButton(
                                onClick = {
                                    EncryptedCredentialStore.removeSecret(context, "manifest_token_${src.id}")
                                    healthBySourceId = healthBySourceId - src.id
                                    onSaveSources(sources.filterNot { it.id == src.id })
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove source", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenDirectMagnet,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Direct Magnet / .torrent File")
            }

            Text(
                "Note: MPVX bundles only public metadata catalogs (posters & info). No third-party torrent indexers are pre-installed — add only manifests you own or have rights to access.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
