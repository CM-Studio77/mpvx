package com.cmstudio.player.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.model.MediaVideoItem
import com.cmstudio.player.ui.servers.MediaServerKind

/**
 * Clean Material 3 Home tab using LazyVerticalGrid:
 * - Clean Header ("Home") without URL or storage clutter
 * - Separate quick-access M3 cards (All Videos, Folders, Favorites) routing to Library
 * - Continue Watching hero + horizontal resume row
 * - Optional compact Configured Media Servers strip
 * - Recently Played & Added adaptive grid
 */
@Composable
fun CleanHomeScreen(
    continueWatchingVideos: List<MediaVideoItem> = emptyList(),
    recentlyAddedVideos: List<MediaVideoItem> = emptyList(),
    allVideos: List<MediaVideoItem> = emptyList(),
    onVideoClick: (MediaVideoItem) -> Unit = {},
    onVideoQueuePlay: (MediaVideoItem, List<MediaVideoItem>) -> Unit = { v, _ -> onVideoClick(v) },
    onNavigateTab: (String) -> Unit = {},
    isMiniPlayerActive: Boolean = false,
    hasFloatingNavBar: Boolean = true,
    modifier: Modifier = Modifier
) {
    val showExtensionField by AppSettings.showExtensionField.collectAsState()
    val showProgressBar by AppSettings.showProgressBar.collectAsState()
    val mediaServers by AppSettings.mediaServers.collectAsState()
    val showQuickPlayFab by AppSettings.showQuickPlayFab.collectAsState()
    val quickPlayFabDirect by AppSettings.quickPlayFabDirect.collectAsState()
    var quickPlayExpanded by remember { mutableStateOf(false) }

    val hero = continueWatchingVideos.firstOrNull()
    val extraResumeItems = remember(continueWatchingVideos) {
        if (continueWatchingVideos.size > 1) continueWatchingVideos.drop(1) else emptyList()
    }
    val gridItems = remember(recentlyAddedVideos, continueWatchingVideos, allVideos) {
        val primary = (recentlyAddedVideos + continueWatchingVideos).distinctBy { it.id }
        if (primary.isNotEmpty()) primary.take(16) else allVideos.take(16)
    }
    val gridTitle = when {
        recentlyAddedVideos.isNotEmpty() || continueWatchingVideos.isNotEmpty() -> "Recently Played & Added"
        allVideos.isNotEmpty() -> "Library Highlights"
        else -> ""
    }

    val bottomNavInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
        .asPaddingValues().calculateBottomPadding()
    val dockClearance = (if (hasFloatingNavBar) 92.dp else 14.dp) +
        (if (isMiniPlayerActive) 74.dp else 0.dp) + bottomNavInset

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = dockClearance),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Minimal M3 Header
        item(key = "clean_home_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${allVideos.size} videos ready to watch",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    modifier = Modifier.clickable { onNavigateTab("LIBRARY") },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = "Open Library",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 2. Clean 3-Card Section: All Videos | Folders | Favorites (each clearly separated)
        item(key = "clean_home_quick_links", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HomeQuickSectionCard(
                    title = "All Videos",
                    icon = Icons.Rounded.VideoLibrary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = { onNavigateTab("LIBRARY:ALL_VIDEOS") },
                    modifier = Modifier.weight(1f)
                )
                HomeQuickSectionCard(
                    title = "Folders",
                    icon = Icons.Rounded.Folder,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onNavigateTab("LIBRARY:FOLDERS") },
                    modifier = Modifier.weight(1f)
                )
                HomeQuickSectionCard(
                    title = "Favorites",
                    icon = Icons.Rounded.FavoriteBorder,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onNavigateTab("LIBRARY:FAVORITES") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Continue Watching Hero + Horizontal Resume Row
        if (hero != null) {
            item(key = "clean_home_continue_header", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = "Continue Watching",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            item(key = "clean_home_hero_card", span = { GridItemSpan(maxLineSpan) }) {
                ContinueWatchingHeroCard(
                    video = hero,
                    showExtension = showExtensionField,
                    showProgressBar = showProgressBar,
                    onResumeClick = { onVideoQueuePlay(hero, continueWatchingVideos) }
                )
            }
            if (extraResumeItems.isNotEmpty()) {
                item(key = "clean_home_continue_row", span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(extraResumeItems, key = { "cw_${it.id}" }) { item ->
                            HomeGridVideoCard(
                                video = item,
                                showExtension = showExtensionField,
                                showProgressBar = showProgressBar,
                                onClick = { onVideoQueuePlay(item, continueWatchingVideos) },
                                modifier = Modifier.width(196.dp)
                            )
                        }
                    }
                }
            }
        } else if (recentlyAddedVideos.isNotEmpty()) {
            val latest = recentlyAddedVideos.first()
            item(key = "clean_home_featured_latest", span = { GridItemSpan(maxLineSpan) }) {
                ContinueWatchingHeroCard(
                    video = latest,
                    showExtension = showExtensionField,
                    showProgressBar = showProgressBar,
                    onResumeClick = { onVideoQueuePlay(latest, recentlyAddedVideos) }
                )
            }
        }

        // 4. Configured Media Servers (only when configured by user)
        if (mediaServers.isNotEmpty()) {
            item(key = "clean_home_servers_row", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Media Servers",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier.clickable { onNavigateTab("STREAMS") },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Streams",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.size(3.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(mediaServers, key = { it.id }) { srv ->
                            val kind = srv.kind
                            val destId = when (kind) {
                                MediaServerKind.JELLYFIN -> "JELLYFIN"
                                MediaServerKind.NAVIDROME -> "NAVIDROME"
                                MediaServerKind.AUDIOBOOKSHELF -> "AUDIOBOOKS"
                                MediaServerKind.EMBY, MediaServerKind.JELLYSEERR -> "NETWORK:${kind.name}"
                            }
                            Surface(
                                modifier = Modifier.clickable {
                                    if (destId in setOf("JELLYFIN", "NAVIDROME", "AUDIOBOOKS")) {
                                        AppSettings.setServerTabEnabled(destId, true)
                                    }
                                    onNavigateTab(destId)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = when (kind) {
                                            MediaServerKind.JELLYFIN, MediaServerKind.EMBY -> Icons.Rounded.Movie
                                            MediaServerKind.NAVIDROME -> Icons.Rounded.MusicNote
                                            MediaServerKind.AUDIOBOOKSHELF, MediaServerKind.JELLYSEERR -> Icons.Rounded.Podcasts
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = srv.name.ifBlank { kind.label },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = kind.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Material 3 LazyVerticalGrid of Recent & Highlight Videos
        if (gridItems.isNotEmpty()) {
            item(key = "clean_home_grid_header", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = gridTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.clickable { onNavigateTab("RECENTS") },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.size(3.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            items(gridItems, key = { "grid_${it.id}" }) { video ->
                HomeGridVideoCard(
                    video = video,
                    showExtension = showExtensionField,
                    showProgressBar = showProgressBar,
                    onClick = { onVideoQueuePlay(video, gridItems) }
                )
            }
        } else {
            item(key = "clean_home_empty", span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Your Home Feed is Clean & Ready",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Browse All Videos, Folders, and Favorites inside the Library tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { onNavigateTab("LIBRARY") }) {
                            Text("Open Library")
                        }
                    }
                }
            }
        }
    }
    if (showQuickPlayFab) {
        val lastVideo = hero ?: gridItems.firstOrNull() ?: allVideos.firstOrNull()
        ExpandableQuickPlayFab(
            expanded = quickPlayExpanded,
            directMode = quickPlayFabDirect,
            onToggleExpand = { quickPlayExpanded = !quickPlayExpanded },
            onDirectPlay = {
                quickPlayExpanded = false
                if (lastVideo != null) {
                    onVideoQueuePlay(lastVideo, continueWatchingVideos.ifEmpty { allVideos })
                } else {
                    onNavigateTab("LIBRARY")
                }
            },
            onOpenFile = { quickPlayExpanded = false; onNavigateTab("LIBRARY:ALL_VIDEOS") },
            onOpenRecents = { quickPlayExpanded = false; onNavigateTab("RECENTS") },
            onPlayLink = { quickPlayExpanded = false; onNavigateTab("STREAMS") },
            onOpenNetwork = { quickPlayExpanded = false; onNavigateTab("NETWORK") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = dockClearance + 4.dp)
        )
    }
    }
}

@Composable
private fun HomeQuickSectionCard(
    title: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeGridVideoCard(
    video: MediaVideoItem,
    showExtension: Boolean,
    showProgressBar: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val displayTitle = remember(video.id, video.title, video.fileNameWithExt, showExtension) {
        MediaTreeResolver.formatVideoTitle(video.title, video.fileNameWithExt, showExtension)
    }

    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                AsyncImage(
                    model = remember(video.thumbnailUri, video.durationMs) {
                        buildVideoThumbnailRequest(context, video.thumbnailUri, video.durationMs)
                    },
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (video.durationText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = video.durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (showProgressBar && video.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { video.progress.coerceIn(0f, 1f) },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    video.folderName.takeIf { it.isNotBlank() },
                    video.resolutionLabel.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
