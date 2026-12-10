package com.cmstudio.player.ui.library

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.model.MediaVideoItem
import com.cmstudio.player.ui.servers.MediaServerKind

/**
 * Clean Home dashboard. Heavy browsing surfaces (all videos, folders, favorites,
 * playlists, storage, streams) live in the dedicated Library tab. Home stays
 * focused on resuming and discovering recently played media.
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

    val recentItems = (recentlyAddedVideos + continueWatchingVideos)
        .distinctBy { it.id }
        .take(12)
    val libraryFallback = recentItems.isEmpty() && allVideos.isNotEmpty()
    val carouselItems = if (libraryFallback) allVideos.take(12) else recentItems
    val carouselTitle = when {
        recentlyAddedVideos.isNotEmpty() -> "Recently Added"
        continueWatchingVideos.isNotEmpty() -> "Recently Played"
        else -> "From Your Library"
    }

    val bottomNavInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
        .asPaddingValues().calculateBottomPadding()
    val dockClearance = (if (hasFloatingNavBar) 92.dp else 14.dp) +
        (if (isMiniPlayerActive) 76.dp else 0.dp) +
        bottomNavInset

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = dockClearance + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "clean_home_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Pick up where you left off",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable { onNavigateTab("LIBRARY") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            val hero = continueWatchingVideos.firstOrNull() ?: recentlyAddedVideos.firstOrNull()
            if (hero != null) {
                item(key = "clean_home_hero") {
                    ContinueWatchingHeroCard(
                        video = hero,
                        showExtension = showExtensionField,
                        showProgressBar = showProgressBar,
                        onResumeClick = {
                            onVideoQueuePlay(hero, continueWatchingVideos.ifEmpty { listOf(hero) })
                        }
                    )
                }
            }

            if (carouselItems.isNotEmpty()) {
                item(key = "clean_home_recent") {
                    RecentlyPlayedCarousel(
                        items = carouselItems,
                        showExtension = showExtensionField,
                        showProgressBar = showProgressBar,
                        onItemClick = { item -> onVideoQueuePlay(item, carouselItems) },
                        onSeeAllClick = { onNavigateTab(if (libraryFallback) "LIBRARY" else "RECENTS") },
                        title = carouselTitle
                    )
                }
            }

            if (mediaServers.isNotEmpty()) {
                item(key = "clean_home_servers") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Media Servers",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            mediaServers.forEach { srv ->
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
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = kind.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (hero == null && carouselItems.isEmpty()) {
                item(key = "clean_home_empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Nothing played yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Open the Library tab to browse all videos, folders, favorites and playlists.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "clean_home_browse_library") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateTab("LIBRARY") },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(9.dp)
                                    .size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Browse Library",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "All videos, folders, favorites, playlists, storage & streams",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            item(key = "clean_home_spacer") {
                Spacer(modifier = Modifier.size(1.dp))
            }
        }
    }
}
