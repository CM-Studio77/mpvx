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
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.BuildConfig
import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.R
import com.cmstudio.player.SubtitleUtils
import com.cmstudio.player.codec.CodecCapabilitiesActivity
import com.cmstudio.player.codec.CodecInspector
import com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.MainNavDestination
import com.cmstudio.player.ui.NavTabRegistry
import com.cmstudio.player.ui.theme.CustomThemeWallpaperSection
import com.cmstudio.player.ui.theme.DarkModeSegmentedRow
import com.cmstudio.player.ui.theme.StaticThemePhonePreviewCard
import com.cmstudio.player.ui.theme.ThemePreset
import com.cmstudio.player.ui.theme.ThemePreviewCarousel
import com.cmstudio.player.ui.theme.extendedColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

enum class SettingsDestinationPage {
    DASHBOARD,
    GENERAL,
    APPEARANCE,
    LIQUID_GLASS,
    NAVIGATION,
    VIDEO_PLAYER,
    PLAYBACK,
    VIDEO_RENDERING,
    DECODER_ENGINE,
    AUDIO,
    SUBTITLES,
    GESTURES,
    SCREEN_ORIENTATION,
    BACKGROUND_PLAYBACK,
    NETWORK_STREAMING,
    YTDLP_STREAMING,
    CASTING,
    MEDIA_LIBRARY,
    SECURE_FOLDER,
    AI_INTEGRATION,
    EXTRA_FEATURES,
    SUPPORTED_CODECS,
    ADVANCED,
    LUA_SCRIPTS,
    CUSTOM_BUTTONS,
    ABOUT,
    OPEN_SOURCE_LICENSES,
    DUMP_LOGS
}

data class SearchableSettingItem(
    val title: String,
    val description: String,
    val page: SettingsDestinationPage,
    val categoryName: String
)

private data class LicenseEntry(val title: String, val fileName: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    initialCategory: String? = null
) {
    var currentPage by remember(initialCategory) {
        mutableStateOf(
            SettingsDestinationPage.entries.firstOrNull {
                it.name.equals(initialCategory, ignoreCase = true)
            } ?: SettingsDestinationPage.DASHBOARD
        )
    }
    var dumpLogsReturnPage by remember { mutableStateOf(SettingsDestinationPage.ADVANCED) }
    var searchQuery by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) Color.Transparent else MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .navigationBarsPadding()
    ) {
        val isTwoPane = maxWidth >= 600.dp
        val activeDetailPage = if (currentPage == SettingsDestinationPage.DASHBOARD) {
            SettingsDestinationPage.GENERAL
        } else {
            currentPage
        }

        if (currentPage != SettingsDestinationPage.DASHBOARD && (!isTwoPane || currentPage != SettingsDestinationPage.GENERAL)) {
            BackHandler {
                currentPage = when (currentPage) {
                    SettingsDestinationPage.OPEN_SOURCE_LICENSES -> SettingsDestinationPage.ABOUT
                    SettingsDestinationPage.DUMP_LOGS -> dumpLogsReturnPage
                    else -> SettingsDestinationPage.DASHBOARD
                }
            }
        }

        if (isTwoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                SettingsDashboardScreen(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onNavigate = { dest ->
                        if (dest == SettingsDestinationPage.DUMP_LOGS) {
                            dumpLogsReturnPage = activeDetailPage
                        }
                        currentPage = dest
                    },
                    onBackClick = onBackClick,
                    modifier = Modifier.weight(0.4f).fillMaxHeight()
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Box(modifier = Modifier.weight(0.6f).fillMaxHeight()) {
                    SettingsDetailRouter(
                        target = activeDetailPage,
                        onNavigate = { dest ->
                            if (dest == SettingsDestinationPage.DUMP_LOGS) {
                                dumpLogsReturnPage = activeDetailPage
                            }
                            currentPage = dest
                        },
                        onBack = {
                            when (activeDetailPage) {
                                SettingsDestinationPage.OPEN_SOURCE_LICENSES -> currentPage = SettingsDestinationPage.ABOUT
                                SettingsDestinationPage.DUMP_LOGS -> currentPage = dumpLogsReturnPage
                                else -> onBackClick?.invoke()
                            }
                        }
                    )
                }
            }
        } else {
            androidx.compose.animation.Crossfade(
                targetState = currentPage,
                label = "SettingsNavigation"
            ) { target ->
                if (target == SettingsDestinationPage.DASHBOARD) {
                    SettingsDashboardScreen(
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        onNavigate = { dest ->
                            if (searchQuery.isNotBlank()) AppSettings.recordSettingsSearchQuery(searchQuery)
                            if (dest == SettingsDestinationPage.DUMP_LOGS) {
                                dumpLogsReturnPage = SettingsDestinationPage.DASHBOARD
                            }
                            currentPage = dest
                        },
                        onBackClick = onBackClick
                    )
                } else {
                    SettingsDetailRouter(
                        target = target,
                        onNavigate = { dest ->
                            if (dest == SettingsDestinationPage.DUMP_LOGS) {
                                dumpLogsReturnPage = target
                            }
                            currentPage = dest
                        },
                        onBack = {
                            currentPage = when (target) {
                                SettingsDestinationPage.OPEN_SOURCE_LICENSES -> SettingsDestinationPage.ABOUT
                                SettingsDestinationPage.DUMP_LOGS -> dumpLogsReturnPage
                                else -> SettingsDestinationPage.DASHBOARD
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDetailRouter(
    target: SettingsDestinationPage,
    onNavigate: (SettingsDestinationPage) -> Unit,
    onBack: () -> Unit
) {
    when (target) {
        SettingsDestinationPage.DASHBOARD, SettingsDestinationPage.GENERAL -> GeneralDetailScreen(onBack)
        SettingsDestinationPage.APPEARANCE -> AppearanceDetailScreen(onBack = onBack, onNavigate = onNavigate)
        SettingsDestinationPage.LIQUID_GLASS -> LiquidGlassDetailScreen(onBack)
        SettingsDestinationPage.NAVIGATION -> NavigationDetailScreen(onBack)
        SettingsDestinationPage.VIDEO_PLAYER -> VideoPlayerDetailScreen(onBack = onBack, onNavigate = onNavigate)
        SettingsDestinationPage.PLAYBACK -> PlaybackDetailScreen(onBack = onBack, onNavigate = onNavigate)
        SettingsDestinationPage.VIDEO_RENDERING -> VideoRenderingDetailScreen(onBack)
        SettingsDestinationPage.DECODER_ENGINE -> DecoderEngineDetailScreen(onBack)
        SettingsDestinationPage.AUDIO -> AudioDetailScreen(onBack)
        SettingsDestinationPage.SUBTITLES -> SubtitlesDetailScreen(onBack)
        SettingsDestinationPage.GESTURES -> GesturesDetailScreen(onBack)
        SettingsDestinationPage.SCREEN_ORIENTATION -> ScreenOrientationDetailScreen(onBack)
        SettingsDestinationPage.BACKGROUND_PLAYBACK -> BackgroundPlaybackDetailScreen(onBack)
        SettingsDestinationPage.NETWORK_STREAMING -> NetworkStreamingDetailScreen(onBack = onBack, onNavigate = onNavigate)
        SettingsDestinationPage.YTDLP_STREAMING -> YtdlpStreamingDetailScreen(onBack)
        SettingsDestinationPage.CASTING -> CastingDetailScreen(onBack)
        SettingsDestinationPage.MEDIA_LIBRARY -> MediaLibraryDetailScreen(onBack)
        SettingsDestinationPage.SECURE_FOLDER -> SecureFolderDetailScreen(onBack)
        SettingsDestinationPage.AI_INTEGRATION -> AiIntegrationDetailScreen(onBack)
        SettingsDestinationPage.EXTRA_FEATURES -> ExtraFeaturesDetailScreen(onBack)
        SettingsDestinationPage.SUPPORTED_CODECS -> SupportedCodecsDetailScreen(onBack)
        SettingsDestinationPage.ADVANCED -> AdvancedDetailScreen(onBack = onBack, onNavigate = onNavigate)
        SettingsDestinationPage.LUA_SCRIPTS -> LuaScriptsManagerScreen(onBack)
        SettingsDestinationPage.CUSTOM_BUTTONS -> CustomPlayerButtonsScreen(onBack)
        SettingsDestinationPage.ABOUT -> AboutAndSystemDetailScreen(
            onOpenLicenses = { onNavigate(SettingsDestinationPage.OPEN_SOURCE_LICENSES) },
            onOpenDumpLogs = { onNavigate(SettingsDestinationPage.DUMP_LOGS) },
            onBack = onBack
        )
        SettingsDestinationPage.OPEN_SOURCE_LICENSES -> OpenSourceLicensesDetailScreen(onBack)
        SettingsDestinationPage.DUMP_LOGS -> DumpLogsDetailScreen(onBack)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDashboardScreen(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val searchHistory by AppSettings.settingsSearchHistory.collectAsState()
    val filteredSearchResults = remember(searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else DeepSettingsSearchIndex.search(searchQuery)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) Color.Transparent else MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
                Text(
                    text = "Preferences",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                tonalElevation = 2.dp
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            "Search settings...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (searchQuery.isBlank() && searchHistory.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    searchHistory.take(5).forEach { recent ->
                        FilterChip(
                            selected = false,
                            onClick = { onSearchQueryChange(recent) },
                            label = { Text(recent) }
                        )
                    }
                    TextButton(onClick = { AppSettings.clearSettingsSearchHistory() }) {
                        Text("Clear")
                    }
                }
            }
        }

        if (searchQuery.isNotBlank()) {
            item { SettingsSectionLabel("MATCHES (${filteredSearchResults.size})") }
            if (filteredSearchResults.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No matching settings found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(filteredSearchResults) { result ->
                    Surface(
                        onClick = { onNavigate(result.page) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(result.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${result.categoryName} • ${result.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        } else {
            // Exact 9-section Preferences arrangement matching Next Player
            // 1. Appearance
            item { SettingsSectionLabel("Appearance") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Appearance", "Dark mode, Material You", Icons.Rounded.Palette, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.APPEARANCE)
                    }
                }
            }

            // 2. Playback
            item { SettingsSectionLabel("Playback") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Player", "General, Seeking, Display & Controls, Screenshots", Icons.Rounded.PlayCircle, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.PLAYBACK)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Decoder", "Hardware decoding, pixel format, debanding", Icons.Rounded.DeveloperBoard, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.DECODER_ENGINE)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Audio", "Ambient mode, visualizer style, audio channels, pitch correction", Icons.AutoMirrored.Rounded.VolumeUp, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.AUDIO)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Subtitles", "Preferred languages, fonts and search", Icons.Rounded.Subtitles, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.SUBTITLES)
                    }
                }
            }

            // 3. Gestures & Controls
            item { SettingsSectionLabel("Gestures & Controls") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Gestures", "Double tap, media controls", Icons.Rounded.Gesture, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.GESTURES)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Player Layout", "Customize player button layout", Icons.Rounded.GridView, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.VIDEO_PLAYER)
                    }
                }
            }

            // 4. Storage
            item { SettingsSectionLabel("Storage") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Folders", "Manage folder blacklist and hidden media handling", Icons.Rounded.Folder, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.MEDIA_LIBRARY)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Secure Folder", "PIN-protected space for videos you want hidden from the library.", Icons.Rounded.Lock, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.SECURE_FOLDER)
                    }
                }
            }

            // 5. Network
            item { SettingsSectionLabel("Network") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Media Servers", "Manage Jellyfin, Navidrome, and Audiobookshelf connections", Icons.Rounded.CloudDone, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.NETWORK_STREAMING)
                    }
                }
            }

            // 6. AI
            item { SettingsSectionLabel("AI") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("AI Integration", "AI rename, subtitle translation, speech-to-text (OpenCode/Groq/...)", Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.AI_INTEGRATION)
                    }
                }
            }

            // 7. Extra features
            item { SettingsSectionLabel("Extra features") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Extra features", "Enable additional library tools as you need them.", Icons.Rounded.Tune, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.EXTRA_FEATURES)
                    }
                }
            }

            // 8. Advanced
            item { SettingsSectionLabel("Advanced") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("Advanced", "App language, Backup & Restore, MPV Configuration, Network", Icons.Rounded.Code, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.ADVANCED)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    CategoryNavigationRow("Supported Codecs", "Hardware acceleration vs. software decoding support on this device", Icons.Rounded.Memory, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.SUPPORTED_CODECS)
                    }
                }
            }

            // 9. About
            item { SettingsSectionLabel("About") }
            item {
                PreferenceGroupCard {
                    CategoryNavigationRow("About", "Acknowledgments, licenses", Icons.Rounded.Info, MaterialTheme.colorScheme.onSurface) {
                        onNavigate(SettingsDestinationPage.ABOUT)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

// 1. General
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneralDetailScreen(onBack: () -> Unit) {
    val rememberPos by AppSettings.rememberPosition.collectAsState()
    val autoNext by AppSettings.autoPlayNext.collectAsState()
    val repeatMode by AppSettings.playerRepeatMode.collectAsState()
    val appLanguage by AppSettings.appLanguageTag.collectAsState()

    SettingsSubScreen(title = "General", subtitle = "Startup, language and playback continuity", onBack = onBack) {
        item {
            SettingsCard {
                SwitchPreferenceRow(
                    title = "Remember Playback Position",
                    subtitle = "Automatically resume local videos and streams where you stopped",
                    checked = rememberPos,
                    onCheckedChange = { AppSettings.setRememberPosition(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Auto-Play Next Item",
                    subtitle = "Advance automatically when playing folder or playlist queues",
                    checked = autoNext,
                    onCheckedChange = { AppSettings.setAutoPlayNext(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Default Repeat Behavior", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("OFF" to "Off", "ONE" to "Repeat One", "ALL" to "Repeat All").forEach { (k, label) ->
                        FilterChip(
                            selected = repeatMode == k,
                            onClick = { AppSettings.setPlayerRepeatMode(k) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
        item {
            SettingsCard {
                val activityCtx = LocalContext.current as? android.app.Activity
                Text("App Language", fontWeight = FontWeight.Bold)
                Text(
                    "Override system UI language without affecting track audio/subtitle preferences",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "" to "System Default",
                        "en" to "English",
                        "ar" to "العربية",
                        "de" to "Deutsch",
                        "es" to "Español",
                        "fa" to "فارسی",
                        "fr" to "Français",
                        "hi" to "हिन्दी",
                        "id" to "Bahasa Indonesia",
                        "it" to "Italiano",
                        "ja" to "日本語",
                        "ko" to "한국어",
                        "pl" to "Polski",
                        "pt-BR" to "Português (Brasil)",
                        "ru" to "Русский",
                        "tr" to "Türkçe",
                        "uk" to "Українська",
                        "vi" to "Tiếng Việt",
                        "zh-CN" to "简体中文",
                        "zh-TW" to "繁體中文"
                    ).forEach { (tag, lbl) ->
                        FilterChip(
                            selected = appLanguage.equals(tag, ignoreCase = true) ||
                                (tag == "id" && appLanguage == "in") ||
                                (tag == "pt-BR" && appLanguage == "pt"),
                            onClick = {
                                AppSettings.setAppLanguageTag(tag)
                                if (activityCtx != null) {
                                    com.cmstudio.player.AppLanguage.choose(activityCtx, tag)
                                }
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
            }
        }
    }
}

// 2. Appearance (Glass Effect OFF by default; full 3-way Dark Mode, 40+ Themes, Custom Wallpaper, Browser & Thumbnails)
@Composable
private fun AppearanceDetailScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit = {}
) {
    val context = LocalContext.current
    val darkMode by AppSettings.darkMode.collectAsState()
    val isAmoled by AppSettings.isAmoled.collectAsState()
    val currentPreset by AppSettings.themePreset.collectAsState()
    val favoritePresets by AppSettings.favoriteThemePresets.collectAsState()
    val glassEffect by AppSettings.isLiquidGlassEnabled.collectAsState()
    val frostedSheets by AppSettings.isFrostedPlayerSheets.collectAsState()
    val useSystemFont by AppSettings.useSystemFont.collectAsState()
    val glassOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val uiAnimScale by AppSettings.uiAnimationScale.collectAsState()
    val showExtension by AppSettings.showExtensionField.collectAsState()
    val showDuration by AppSettings.showDurationField.collectAsState()
    val showProgressBar by AppSettings.showProgressBar.collectAsState()
    val centerGridTitles by AppSettings.centerGridTitles.collectAsState()
    val unlimitedLines by AppSettings.unlimitedNameLines.collectAsState()
    val showTotalVideos by AppSettings.showTotalVideosChip.collectAsState()
    val showTotalDuration by AppSettings.showTotalDurationChip.collectAsState()
    val showNewBadge by AppSettings.showNewBadge.collectAsState()
    val manualCols by AppSettings.manualGridColumnsEnabled.collectAsState()
    val separateLayout by AppSettings.separateFolderVideoLayout.collectAsState()
    val showFolderThumb by AppSettings.showFolderThumbnails.collectAsState()
    val showVideoThumbs by AppSettings.showVideoThumbnails.collectAsState()
    val smartEmbedThumbs by AppSettings.smartEmbedThumbnails.collectAsState()
    val thumbQuality by AppSettings.thumbnailQuality.collectAsState()
    val thumbMode by AppSettings.thumbnailMode.collectAsState()
    val thumbPositionPct by AppSettings.thumbnailPositionPct.collectAsState()
    val autoScrollLast by AppSettings.autoScrollToLastPlayed.collectAsState()
    val tapThumbSelect by AppSettings.tapThumbnailToSelect.collectAsState()
    val netThumbs by AppSettings.networkThumbnailsEnabled.collectAsState()
    val thumbCacheMb by AppSettings.thumbnailCacheSizeMb.collectAsState()
    val controlAnimStyle by AppSettings.controlAnimationStyle.collectAsState()
    val videoOpenAnim by AppSettings.videoOpeningAnimation.collectAsState()

    SettingsSubScreen(title = "Appearance", subtitle = "Dark mode, Material You & custom themes", onBack = onBack) {
        // Section 1: Theme card first matching reference video
        item { SettingsSectionLabel("Theme") }
        item {
            SettingsCard {
                Text("Theme Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                DarkModeSegmentedRow(
                    currentMode = darkMode,
                    onModeSelected = { mode, tapOrigin ->
                        AppSettings.setThemeTransitionOrigin(tapOrigin.x to tapOrigin.y)
                        AppSettings.setDarkMode(mode)
                    }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("App Theme (${ThemePreset.entries.size} Themes)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                ThemePreviewCarousel(
                    currentPreset = currentPreset,
                    darkMode = darkMode,
                    isAmoled = isAmoled,
                    favoritePresets = favoritePresets,
                    onToggleFavorite = { AppSettings.toggleFavoriteThemePreset(it.name) },
                    onSelectTheme = { preset, tapOrigin ->
                        AppSettings.setThemeTransitionOrigin(tapOrigin.x to tapOrigin.y)
                        AppSettings.setThemePreset(preset)
                    }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CustomThemeWallpaperSection()
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("AMOLED Black Mode", "Use pure black background for dark themes", isAmoled) { AppSettings.setAmoled(it) }
            }
        }

        // Card 1: Interactive Phone Mockup + Accent Color Overview
        item {
            SettingsCard {
                StaticThemePhonePreviewCard(
                    currentPreset = currentPreset,
                    darkMode = darkMode,
                    isAmoled = isAmoled,
                    glassEffect = glassEffect,
                    useSystemFont = useSystemFont
                )
            }
        }

        // Card 2: Typography & Surfaces (Liquid Glass + Frosted Sheets)
        item {
            SettingsCard {
                Text("Typography & Glass", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                CategoryNavigationRow(
                    "Liquid glass surfaces",
                    "Live preview of frost, blur radius, refraction & rim",
                    Icons.Rounded.BlurOn,
                    MaterialTheme.colorScheme.primary
                ) {
                    onNavigate(SettingsDestinationPage.LIQUID_GLASS)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Use System Font", "Use system sans-serif instead of Google Sans Rounded", useSystemFont) { AppSettings.setUseSystemFont(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Glass Effect",
                    subtitle = "Apply translucent glass blur to floating docks & player HUD (OFF by default)",
                    checked = glassEffect,
                    onCheckedChange = { AppSettings.setLiquidGlassEnabled(it) }
                )
                if (glassEffect) {
                    HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Glass Opacity", fontWeight = FontWeight.Medium)
                        Text("${(glassOpacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(value = glassOpacity.coerceIn(0.45f, 0.92f), onValueChange = { AppSettings.setGlassFrostOpacity(it) }, valueRange = 0.45f..0.92f)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Frosted Player Sheets",
                    subtitle = "Translucent background for in-player modal bottom sheets",
                    checked = frostedSheets,
                    onCheckedChange = { AppSettings.setFrostedPlayerSheets(it) }
                )
            }
        }

        // Card 3: Motion & Animations
        item {
            SettingsCard {
                Text("Animations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Controls Animation Style", fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "DEFAULT" to "Default",
                        "CINEMATIC_SCALE" to "Cinematic Scale",
                        "FLUID" to "Fluid",
                        "EXPAND" to "Expand",
                        "GENTLE" to "Gentle",
                        "BOUNCE" to "Bounce",
                        "MINIMAL" to "Minimal",
                        "FADE_IN" to "Fade In"
                    ).forEach { (id, lbl) ->
                        FilterChip(
                            selected = controlAnimStyle == id,
                            onClick = { AppSettings.setControlAnimationStyle(id) },
                            label = { Text(lbl) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Video Opening Animation", fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "DEFAULT" to "Default",
                        "ZOOM_FADE" to "Zoom Fade",
                        "SLIDE_UP" to "Slide Up",
                        "CINEMATIC" to "Cinematic",
                        "NONE" to "Instant"
                    ).forEach { (id, lbl) ->
                        FilterChip(
                            selected = videoOpenAnim == id,
                            onClick = { AppSettings.setVideoOpeningAnimation(id) },
                            label = { Text(lbl) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Animation Speed", fontWeight = FontWeight.Medium)
                    Text(if (uiAnimScale <= 0.05f) "Reduced" else "${String.format(Locale.US, "%.1fx", uiAnimScale)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(value = uiAnimScale.coerceIn(0f, 1.5f), onValueChange = { AppSettings.setUiAnimationScale(it) }, valueRange = 0f..1.5f)
            }
        }

        // Card 4: File Browser Appearance
        item {
            SettingsCard {
                Text("File Browser Layout & Badges", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow("Separate Folder & Video Layout", "Configure folders and video grids independently", separateLayout) { AppSettings.setSeparateFolderVideoLayout(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Manual Grid Columns", "Override adaptive screen width columns with fixed counts", manualCols) { AppSettings.setManualGridColumnsEnabled(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show File Extension", "Display .mkv, .mp4, .webm suffix on file titles", showExtension) { AppSettings.setShowExtensionField(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Duration Badge", "Show runtime timestamp chip on video cards", showDuration) { AppSettings.setShowDurationField(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Playback Progress Bar", "Render watch progress indicator under videos", showProgressBar) { AppSettings.setShowProgressBar(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Center Grid Titles", "Center align video titles in grid cards", centerGridTitles) { AppSettings.setCenterGridTitles(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Full Name (Unlimited Title Lines)", "Show full filename instead of truncating to 2 lines", unlimitedLines) { AppSettings.setUnlimitedNameLines(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Total Videos Chip", "Show total video count badge in folder header", showTotalVideos) { AppSettings.setShowTotalVideosChip(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Total Duration Chip", "Show cumulative playback time in folder header", showTotalDuration) { AppSettings.setShowTotalDurationChip(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Label for New Unplayed Videos", "Highlight newly added unplayed files with a NEW badge", showNewBadge) { AppSettings.setShowNewBadge(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Auto-Scroll to Last Played", "Automatically scroll folders and lists back to your last played item", autoScrollLast) { AppSettings.setAutoScrollToLastPlayed(it) }
            }
        }

        // Card 5: Thumbnails
        item {
            SettingsCard {
                Text("Thumbnails", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow("Show Video Thumbnails", "Display video frame thumbnails inside browser & folder cards", showVideoThumbs) { AppSettings.setShowVideoThumbnails(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Smart Embed Thumbnail Generator", "Extract cover frames automatically when files lack embedded artwork", smartEmbedThumbs) { AppSettings.setSmartEmbedThumbnails(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Thumbnail Extraction Mode", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "SMART" to "Smart Embed",
                        "FIRST_FRAME" to "First Frame",
                        "PERCENT" to "Frame at %",
                        "EMBEDDED" to "Embedded Cover"
                    ).forEach { (id, lbl) ->
                        FilterChip(selected = thumbMode == id, onClick = { AppSettings.setThumbnailMode(id) }, label = { Text(lbl) })
                    }
                }
                if (thumbMode == "PERCENT") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Seek Frame Position", fontWeight = FontWeight.Medium)
                        Text("$thumbPositionPct%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = thumbPositionPct.toFloat(),
                        onValueChange = { AppSettings.setThumbnailPositionPct(it.roundToInt()) },
                        valueRange = 5f..90f
                    )
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Thumbnail Quality", fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LOW" to "Fast (Low)", "MEDIUM" to "Balanced", "HIGH" to "High HD").forEach { (id, lbl) ->
                        FilterChip(selected = thumbQuality == id, onClick = { AppSettings.setThumbnailQuality(id) }, label = { Text(lbl) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Tap Thumbnail to Select", "Tap any video thumbnail to select items instead of opening playback", tapThumbSelect) { AppSettings.setTapThumbnailToSelect(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Folder Collage Thumbnails", "Preview cover frames on folder cards", showFolderThumb) { AppSettings.setShowFolderThumbnails(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Generate Network Stream Thumbnails", "Sample frames over HTTP/WebDAV (uses bandwidth)", netThumbs) { AppSettings.setNetworkThumbnailsEnabled(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Thumbnail Cache Limit", fontWeight = FontWeight.Medium)
                    Text("$thumbCacheMb MB", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = thumbCacheMb.toFloat(),
                    onValueChange = { AppSettings.setThumbnailCacheSizeMb(it.roundToInt()) },
                    onValueChangeFinished = {
                        Toast.makeText(context, "Thumbnail cache limit updated ($thumbCacheMb MB); restart applies size", Toast.LENGTH_SHORT).show()
                    },
                    valueRange = 32f..512f
                )
            }
        }

        item {
            OutlinedButton(
                onClick = { AppSettings.resetAppearancePreferences() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset Appearance Defaults")
            }
        }
    }
}

// 3. Navigation & Library Interface (Show/Hide & Reorder ALL bottom nav + Music tabs, FAB & Watched Threshold)
@Composable
private fun NavigationDetailScreen(onBack: () -> Unit) {
    val orderedIds by AppSettings.navTabOrder.collectAsState()
    val enabledIds by AppSettings.enabledNavTabs.collectAsState()
    val musicTabOrder by AppSettings.musicTabOrder.collectAsState()
    val musicHiddenTabs by AppSettings.musicHiddenTabs.collectAsState()
    val showQuickPlayFab by AppSettings.showQuickPlayFab.collectAsState()
    val quickPlayFabDirect by AppSettings.quickPlayFabDirect.collectAsState()
    val dualPaneTablet by AppSettings.dualPaneTablet.collectAsState()
    val watchedThreshold by AppSettings.watchedThresholdPct.collectAsState()

    // Derived from the shared registry + enum so labels/descriptions never drift.
    val tabMeta = remember {
        MainNavDestination.entries.associate { dest ->
            dest.name to (dest.title to NavTabRegistry.descriptions[dest.name].orEmpty())
        }
    }

    SettingsSubScreen(title = "Navigation & Home", subtitle = "Toggle ANY tab, reorder rails, Music tabs & Quick Play", onBack = onBack) {
        item {
            SettingsCard {
                Text("Bottom Navigation Tabs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("At least one destination remains active.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                orderedIds.forEachIndexed { index, tabId ->
                    val (label, desc) = tabMeta[tabId] ?: (tabId to "")
                    val isEnabled = tabId in enabledIds
                    val canDisable = !isEnabled || enabledIds.size > 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, fontWeight = FontWeight.SemiBold)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = { AppSettings.moveNavTab(tabId, -1) },
                            enabled = index > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(
                            onClick = { AppSettings.moveNavTab(tabId, 1) },
                            enabled = index < orderedIds.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down")
                        }
                        MpvxSwitch(
                            checked = isEnabled,
                            enabled = canDisable,
                            onCheckedChange = { AppSettings.setNavTabEnabled(tabId, it) }
                        )
                    }
                    if (index < orderedIds.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                    }
                }
            }
        }

        item {
            SettingsCard {
                Text("Music Sub-Tabs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                musicTabOrder.forEachIndexed { index, mTab ->
                    val visible = mTab !in musicHiddenTabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = mTab.lowercase().replaceFirstChar { it.uppercase() },
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { AppSettings.moveMusicTab(mTab, -1) },
                            enabled = index > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(
                            onClick = { AppSettings.moveMusicTab(mTab, 1) },
                            enabled = index < musicTabOrder.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down")
                        }
                        MpvxSwitch(
                            checked = visible,
                            enabled = mTab != "SONGS",
                            onCheckedChange = { AppSettings.toggleMusicTabVisibility(mTab) }
                        )
                    }
                    if (index < musicTabOrder.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                    }
                }
            }
        }

        item {
            SettingsCard {
                val enabledServers by AppSettings.enabledServerTabs.collectAsState()
                val configuredServers by AppSettings.mediaServers.collectAsState()
                val autoShowServer by AppSettings.autoShowServerTabOnConnect.collectAsState()
                Text("Optional Media Server Tabs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Shown in bottom navigation only when configured or explicitly enabled. Folders remain inside the Home browser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SwitchPreferenceRow(
                    title = "Auto-Show Server Tab After Connecting",
                    subtitle = "Automatically pin Jellyfin, Navidrome, or Audiobooks tab after connecting a server",
                    checked = autoShowServer,
                    onCheckedChange = { AppSettings.setAutoShowServerTabOnConnect(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                listOf(
                    "TORRENT" to "Torrent (Hero Showcase & Magnet Streamer)",
                    "JELLYFIN" to "Jellyfin (Movies, Shows & Libraries)",
                    "NAVIDROME" to "Navidrome (Music & Playlists)",
                    "AUDIOBOOKS" to "Audiobookshelf (Books & Chapters)"
                ).forEach { (srvId, srvLabel) ->
                    val hasProfile = configuredServers.any {
                        (srvId == "JELLYFIN" && it.kind == com.cmstudio.player.ui.servers.MediaServerKind.JELLYFIN) ||
                            (srvId == "NAVIDROME" && it.kind == com.cmstudio.player.ui.servers.MediaServerKind.NAVIDROME) ||
                            (srvId == "AUDIOBOOKS" && it.kind == com.cmstudio.player.ui.servers.MediaServerKind.AUDIOBOOKSHELF)
                    } || (srvId == "TORRENT" && AppSettings.torrentSetupCompleted.value)
                    SwitchPreferenceRow(
                        title = srvLabel,
                        subtitle = if (hasProfile) "Ready / configured — toggle to show or hide tab" else "Enable to set up & open tab",
                        checked = srvId in enabledServers,
                        onCheckedChange = { AppSettings.setServerTabEnabled(srvId, it) }
                    )
                }
            }
        }

        item {
            SettingsCard {
                val transitionStyle by AppSettings.navTransitionStyle.collectAsState()
                val autoCollapseLabels by AppSettings.navAutoCollapseLabels.collectAsState()
                val pillDragEnabled by AppSettings.navPillDragEnabled.collectAsState()

                Text("Navigation Style & Pill Behavior", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Tab Switch Transition", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SLIDE" to "Slide", "FADE" to "Fade", "DEPTH" to "Depth", "NONE" to "Instant").forEach { (id, label) ->
                        FilterChip(
                            selected = transitionStyle == id,
                            onClick = { AppSettings.setNavTransitionStyle(id) },
                            label = { Text(label) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Auto-Collapse Labels on Scroll",
                    subtitle = "Shrink bottom navigation bar tabs to compact icons when scrolling",
                    checked = autoCollapseLabels,
                    onCheckedChange = { AppSettings.setNavAutoCollapseLabels(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Drag Bottom Pill to Switch Tabs",
                    subtitle = "Slide across the bottom navigation pill to scrub between destinations",
                    checked = pillDragEnabled,
                    onCheckedChange = { AppSettings.setNavPillDragEnabled(it) }
                )
            }
        }

        item {
            SettingsCard {
                Text("Home Quick Actions & Progress", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow("Show Floating Quick Play Button", "Display expandable Quick Play FAB on Home screen", showQuickPlayFab) { AppSettings.setShowQuickPlayFab(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Direct Quick Play", "Resume last video immediately on tap without opening menu", quickPlayFabDirect) { AppSettings.setQuickPlayFabDirect(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Tablet Dual-Pane Split View", "Show folder videos beside folder rail on large screens", dualPaneTablet) { AppSettings.setDualPaneTablet(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Mark Watched Threshold", fontWeight = FontWeight.Medium)
                    Text("$watchedThreshold%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = watchedThreshold.toFloat(),
                    onValueChange = { AppSettings.setWatchedThresholdPct(it.roundToInt()) },
                    valueRange = 50f..100f
                )
            }
        }

        item {
            OutlinedButton(
                onClick = { AppSettings.resetNavigationPreferences() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore Default Navigation")
            }
        }
    }
}

// 4. Player Layout & HUD (Visual Landscape/Portrait Summary, Drag Editor, Live Seekbar Previews, Overlays)
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlayerDetailScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit = {}
) {
    var selectedSlot by remember { mutableStateOf(com.cmstudio.player.ui.player.PlayerControlCatalog.SLOT_TOP_RIGHT) }
    var editingSlotSheet by remember { mutableStateOf<String?>(null) }

    editingSlotSheet?.let { slotToEdit ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingSlotSheet = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Edit Player Layout",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { editingSlotSheet = null }) {
                        Text("Done")
                    }
                }
                ControlLayoutEditorCard(
                    activeSlot = slotToEdit,
                    onActiveSlotChange = {
                        selectedSlot = it
                        editingSlotSheet = it
                    }
                )
            }
        }
    }

    SettingsSubScreen(title = "Player Layout", subtitle = "Controls layout, seekbar styles, stats overlay & display", onBack = onBack) {
        item {
            PlayerControlsVisualSummaryCard(
                activeSlot = selectedSlot,
                onSelectSlotToEdit = {
                    selectedSlot = it
                    editingSlotSheet = it
                }
            )
        }
        item {
            SettingsCard {
                Text("Player Sub-Sections", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.VIDEO_RENDERING) }, label = { Text("Video Rendering") }, leadingIcon = { Icon(Icons.Rounded.AspectRatio, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.SCREEN_ORIENTATION) }, label = { Text("Screen & Orientation") }, leadingIcon = { Icon(Icons.Rounded.ScreenRotation, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.BACKGROUND_PLAYBACK) }, label = { Text("Background & PiP") }, leadingIcon = { Icon(Icons.Rounded.PictureInPictureAlt, null, Modifier.size(16.dp)) })
                }
            }
        }
        item {
            ControlLayoutEditorCard(
                activeSlot = selectedSlot,
                onActiveSlotChange = { selectedSlot = it }
            )
        }
        item {
            SeekbarStyleLivePreviewCard()
        }
        item {
            PlayerHudAppearanceCard()
        }
        item {
            OverlayAndScreenshotSettingsCards()
        }
        item {
            SettingsCard {
                Text("Custom Drawer Shortcut Buttons", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                CategoryNavigationRow("Manage Custom Player Buttons", "Create & toggle custom MPV command buttons in the player drawer", Icons.Rounded.AddCircleOutline, Color(0xFF0EA5E9)) {
                    onNavigate(SettingsDestinationPage.CUSTOM_BUTTONS)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { AppSettings.resetHudLayoutToDefault() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Reset All Player HUD Preferences")
            }
        }
    }
}

// 5. Playback
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackDetailScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit = {}
) {
    val context = LocalContext.current
    val speed by AppSettings.defaultSpeed.collectAsState()
    val pitchCorrection by AppSettings.audioPitchCorrection.collectAsState()
    val seekInterval by AppSettings.seekIntervalSeconds.collectAsState()
    val fastSeek by AppSettings.fastSeekKeyframes.collectAsState()
    val seekOnRelease by AppSettings.seekOnRelease.collectAsState()
    val autoNext by AppSettings.autoPlayNext.collectAsState()
    val rememberAspect by AppSettings.rememberAspectPerVideo.collectAsState()
    val closeAfterEnd by AppSettings.closeAfterEndOfPlayback.collectAsState()
    val autoplayAfterUnlock by AppSettings.autoplayAfterScreenUnlock.collectAsState()
    val introOutroEnabled by AppSettings.introOutroEnabled.collectAsState()
    val introProvider by AppSettings.introProvider.collectAsState()
    val detectIntroChapters by AppSettings.detectIntroFromChapters.collectAsState()
    val autoSkipIntro by AppSettings.autoSkipIntro.collectAsState()
    val autoSkipOutro by AppSettings.autoSkipOutro.collectAsState()
    val customIntroKw by AppSettings.customIntroKeywords.collectAsState()
    val customOutroKw by AppSettings.customOutroKeywords.collectAsState()
    val showProviderStatus by AppSettings.showProviderStatusOverlay.collectAsState()
    val sponsorBlockEnabled by AppSettings.sponsorBlockEnabled.collectAsState()
    val sponsorBlockCats by AppSettings.sponsorBlockCategories.collectAsState()
    val sponsorBlockApiUrl by AppSettings.sponsorBlockApiUrl.collectAsState()
    val autoSkipSponsor by AppSettings.autoSkipSponsor.collectAsState()
    var sbCacheCount by remember {
        mutableStateOf(com.cmstudio.player.player.IntroOutroManager.cachedSponsorBlockEntryCount())
    }
    var sbUrlDraft by remember(sponsorBlockApiUrl) { mutableStateOf(sponsorBlockApiUrl) }

    SettingsSubScreen(title = "Player", subtitle = "General, Seeking, Display & Controls, Screenshots", onBack = onBack) {
        item {
            SettingsCard {
                Text("Quick Sections", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.GENERAL) }, label = { Text("General") }, leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.VIDEO_PLAYER) }, label = { Text("Player Layout") }, leadingIcon = { Icon(Icons.Rounded.GridView, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.VIDEO_RENDERING) }, label = { Text("Display") }, leadingIcon = { Icon(Icons.Rounded.AspectRatio, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.SCREEN_ORIENTATION) }, label = { Text("Orientation") }, leadingIcon = { Icon(Icons.Rounded.ScreenRotation, null, Modifier.size(16.dp)) })
                    FilterChip(selected = false, onClick = { onNavigate(SettingsDestinationPage.BACKGROUND_PLAYBACK) }, label = { Text("Background & PiP") }, leadingIcon = { Icon(Icons.Rounded.PictureInPictureAlt, null, Modifier.size(16.dp)) })
                }
            }
        }
        item {
            SettingsCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default Speed", fontWeight = FontWeight.SemiBold)
                    Text(String.format(Locale.US, "%.2fx", speed), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = speed.coerceIn(0.5f, 2.5f),
                    onValueChange = { AppSettings.setDefaultSpeed((it * 20f).roundToInt() / 20f) },
                    valueRange = 0.5f..2.5f
                )
                SwitchPreferenceRow("Audio Pitch Correction", "Preserve vocal pitch when playing faster or slower", pitchCorrection) {
                    AppSettings.setAudioPitchCorrection(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Fast Seek (Nearest Keyframe)", "Seek faster along keyframes (OFF = frame-exact seek)", fastSeek) {
                    AppSettings.setFastSeekKeyframes(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Seek on Release (Smooth Scrub)", "Preview timestamp while dragging and seek on lift (smoother for 4K & torrents)", seekOnRelease) {
                    AppSettings.setSeekOnRelease(it)
                    com.cmstudio.player.diagnostics.MpvxTelemetry.logEvent(
                        "pref_seek_on_release",
                        mapOf("enabled" to it)
                    )
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Auto-Play Next Video", "Play next item automatically when current file finishes", autoNext) {
                    AppSettings.setAutoPlayNext(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Remember Aspect Ratio per Video", "Save custom aspect choices per file or stream", rememberAspect) {
                    AppSettings.setRememberAspectPerVideo(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Close After End of Playback", "Exit player cleanly when playback reaches the end", closeAfterEnd) {
                    AppSettings.setCloseAfterEndOfPlayback(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Autoplay After Screen Unlock", "Resume playback automatically after unlocking screen", autoplayAfterUnlock) {
                    AppSettings.setAutoplayAfterScreenUnlock(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("HUD Rewind / Forward Interval", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        FilterChip(selected = seekInterval == sec, onClick = { AppSettings.setSeekIntervalSeconds(sec) }, label = { Text("${sec}s") })
                    }
                }
            }
        }
        item {
            SettingsCard {
                Text("Intro & Outro Detection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow("Enable Intro / Outro Skipper", "Show Skip Intro & Skip Outro buttons during detected segments", introOutroEnabled) {
                    AppSettings.setIntroOutroEnabled(it)
                }
                if (introOutroEnabled) {
                    HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                    Text("Marker Provider", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "HYBRID" to "Hybrid",
                            "CHAPTERS" to "Chapters Only",
                            "SPONSORBLOCK" to "SponsorBlock",
                            "INTRODB" to "IntroDB",
                            "THEINTRODB" to "TheIntroDB",
                            "ANISKIP" to "AniSkip"
                        ).forEach { (id, lbl) ->
                            FilterChip(selected = introProvider == id, onClick = { AppSettings.setIntroProvider(id) }, label = { Text(lbl) })
                        }
                    }
                    SwitchPreferenceRow("Chapter-Title Detection", "Detect Intro/OP/Outro/ED from embedded MKV chapters", detectIntroChapters) {
                        AppSettings.setDetectIntroFromChapters(it)
                    }
                    SwitchPreferenceRow("Auto-Skip Intro", "Automatically jump past opening/intro markers", autoSkipIntro) {
                        AppSettings.setAutoSkipIntro(it)
                    }
                    SwitchPreferenceRow("Auto-Skip Outro", "Automatically jump past ending/credit markers", autoSkipOutro) {
                        AppSettings.setAutoSkipOutro(it)
                    }
                    HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                    SwitchPreferenceRow("SponsorBlock Segments", "Detect sponsored segments, self-promos & reminders on YouTube URLs", sponsorBlockEnabled) {
                        AppSettings.setSponsorBlockEnabled(it)
                    }
                    if (sponsorBlockEnabled) {
                        Text("SponsorBlock Categories", fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "sponsor" to "Sponsor",
                                "selfpromo" to "Self-Promo",
                                "interaction" to "Reminder"
                            ).forEach { (catId, catLabel) ->
                                FilterChip(
                                    selected = catId in sponsorBlockCats,
                                    onClick = { AppSettings.toggleSponsorBlockCategory(catId) },
                                    label = { Text(catLabel) }
                                )
                            }
                        }
                        SwitchPreferenceRow("Auto-Skip Sponsor Segments", "Automatically skip matched SponsorBlock intervals", autoSkipSponsor) {
                            AppSettings.setAutoSkipSponsor(it)
                        }
                        OutlinedTextField(
                            value = sbUrlDraft,
                            onValueChange = { sbUrlDraft = it },
                            label = { Text("SponsorBlock Server / Mirror URL") },
                            placeholder = { Text(com.cmstudio.player.player.IntroOutroManager.SPONSORBLOCK_API_BASE) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    AppSettings.setSponsorBlockApiUrl(sbUrlDraft)
                                    Toast.makeText(context, "Saved SponsorBlock mirror", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text("Save Mirror") }
                            )
                            FilterChip(
                                selected = sponsorBlockApiUrl == com.cmstudio.player.player.IntroOutroManager.SPONSORBLOCK_API_BASE,
                                onClick = {
                                    val defUrl = com.cmstudio.player.player.IntroOutroManager.SPONSORBLOCK_API_BASE
                                    sbUrlDraft = defUrl
                                    AppSettings.setSponsorBlockApiUrl(defUrl)
                                },
                                label = { Text("Reset Default") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    com.cmstudio.player.player.IntroOutroManager.clearSponsorBlockCache()
                                    sbCacheCount = 0
                                    Toast.makeText(context, "Cleared offline SponsorBlock cache", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text("Clear Cache ($sbCacheCount)") }
                            )
                        }
                    }
                    SwitchPreferenceRow("Show Marker Provider Status Pill", "Display lookup feedback when online markers load or fall back", showProviderStatus) {
                        AppSettings.setShowProviderStatusOverlay(it)
                    }
                    OutlinedTextField(
                        value = customIntroKw,
                        onValueChange = { AppSettings.setCustomIntroKeywords(it) },
                        label = { Text("Custom Opening Keywords (comma-separated)") },
                        placeholder = { Text("opening, op, cold open") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customOutroKw,
                        onValueChange = { AppSettings.setCustomOutroKeywords(it) },
                        label = { Text("Custom Ending Keywords (comma-separated)") },
                        placeholder = { Text("ending, ed, credits") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetPlaybackAndPlayerPreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Playback Preferences")
            }
        }
    }
}

// 6. Video Rendering
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoRenderingDetailScreen(onBack: () -> Unit) {
    val surfaceType by AppSettings.videoSurfaceType.collectAsState()
    val aspect by AppSettings.defaultAspectRatio.collectAsState()
    val smoothMotion by AppSettings.smoothMotion120fps.collectAsState()
    val dv7Map by AppSettings.mapDv7ToHevc.collectAsState()

    SettingsSubScreen(title = "Video Rendering", subtitle = "Surface output, aspect ratio & frame pacing", onBack = onBack) {
        item {
            SettingsCard {
                Text("Video Output Surface", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = surfaceType == "SURFACE_VIEW",
                        onClick = { AppSettings.setVideoSurfaceType("SURFACE_VIEW") },
                        label = { Text("SurfaceView (Recommended)") }
                    )
                    FilterChip(
                        selected = surfaceType == "TEXTURE_VIEW",
                        onClick = { AppSettings.setVideoSurfaceType("TEXTURE_VIEW") },
                        label = { Text("TextureView") }
                    )
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Default Aspect Ratio", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Fit", "Fill", "Zoom", "Stretch", "Original", "16:9", "4:3").forEach { mode ->
                        FilterChip(selected = aspect == mode, onClick = { AppSettings.setDefaultAspectRatio(mode) }, label = { Text(mode) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Match Video Frame Rate", "Hint Android 11+ Surface to match source frame rate for smoother playback", smoothMotion) {
                    AppSettings.setSmoothMotion(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Map Dolby Vision Profile 7 to HEVC", "Fallback cleanly to HEVC 10-bit base layer on devices without DV7", dv7Map) {
                    AppSettings.setMapDv7ToHevc(it)
                }
            }
        }
    }
}

// 7. Decoder & Dual Engine (MPV libmpv + Media3 ExoPlayer w/ libass, Shaders & Codec Inspector)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DecoderEngineDetailScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val defaultEngine by AppSettings.defaultEngine.collectAsState()
    val autoDv by AppSettings.autoRoutingDolbyVision.collectAsState()
    val autoStreams by AppSettings.autoRoutingHlsDash.collectAsState()
    val decoderPriority by AppSettings.decoderPriority.collectAsState()
    val mpvProfile by AppSettings.mpvProfile.collectAsState()
    val useGpuNext by AppSettings.useGpuNext.collectAsState()
    val useVulkan by AppSettings.useVulkan.collectAsState()
    val useYuv420p by AppSettings.useYuv420p.collectAsState()
    val hdrTonemap by AppSettings.hdrTonemapping.collectAsState()
    val debandMode by AppSettings.mpvDebanding.collectAsState()
    val debandIterations by AppSettings.debandIterations.collectAsState()
    val debandThreshold by AppSettings.debandThreshold.collectAsState()
    val debandRange by AppSettings.debandRange.collectAsState()
    val debandGrain by AppSettings.debandGrain.collectAsState()
    val animeMode by AppSettings.anime4kMode.collectAsState()
    val hdrToysProfile by AppSettings.hdrToysProfile.collectAsState()
    val animeQuality by AppSettings.anime4kQuality.collectAsState()
    val anime4kIn4k by AppSettings.anime4kIn4k.collectAsState()
    val anime4kDarken by AppSettings.anime4kDarken.collectAsState()
    val anime4kThin by AppSettings.anime4kThin.collectAsState()
    val anime4kDeblur by AppSettings.anime4kDeblur.collectAsState()
    val mpvConfEnabled by AppSettings.mpvConfEnabled.collectAsState()
    val mpvConfText by AppSettings.mpvConfText.collectAsState()
    val minBuf by AppSettings.minBufferMs.collectAsState()
    val maxBuf by AppSettings.maxBufferMs.collectAsState()
    val bufPlay by AppSettings.bufferForPlaybackMs.collectAsState()
    var showBufferDialog by remember { mutableStateOf(false) }
    var showGpuNextWarning by remember { mutableStateOf(false) }
    val vulkanReport = remember(context) {
        com.cmstudio.player.engine.VulkanCapabilities.inspect(context)
    }
    val ownedMpvKeys = remember(mpvConfEnabled, mpvConfText) {
        AppSettings.getMpvConfOwnedOptions()
    }
    val codecReport by produceState<CodecInspector.InspectionResult?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { runCatching { CodecInspector.inspect(context.applicationContext) }.getOrNull() }
    }

    SettingsSubScreen(title = "Decoder & Dual Engine", subtitle = "libmpv shaders, Native ExoPlayer ASS, routing & hardware codecs", onBack = onBack) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Dual Playback Pipeline Active", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        "MPVX pairs libmpv (GPU shaders, Anime4K, debanding) with AndroidX Media3 1.10.0 ExoPlayer (ass-media Canvas ASS + platform HDR/DV & adaptive streams).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Card 1: Engine Selection & Smart Routing
        item {
            SettingsCard {
                Text("One-Tap Render Presets", fontWeight = FontWeight.Bold)
                Text(
                    "Instantly tune profile, shaders, tone mapping & decoder priority",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.engine.PlayerRenderPreset.entries.forEach { preset ->
                        val active = mpvProfile == preset.mpvProfile &&
                            animeMode == preset.anime4kMode &&
                            hdrToysProfile == preset.hdrToysProfile
                        FilterChip(
                            selected = active,
                            onClick = { AppSettings.applyRenderPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Default Playback Engine", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "AUTO" to "Auto (Smart Routing)",
                        "MPV" to "MPV (libmpv)",
                        "NATIVE" to "Native (ExoPlayer)"
                    ).forEach { (id, label) ->
                        FilterChip(selected = defaultEngine == id, onClick = { AppSettings.setDefaultEngine(id) }, label = { Text(label) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Auto-Route HDR / Dolby Vision to ExoPlayer", "Uses Native SurfaceFlinger HDR/DV passthrough in Auto mode", autoDv) {
                    AppSettings.setAutoRoutingDolbyVision(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Auto-Route Network Streams to ExoPlayer", "Uses buffered HLS/DASH/RTSP Media3 sources in Auto mode", autoStreams) {
                    AppSettings.setAutoRoutingHlsDash(it)
                }
            }
        }

        // Card 2: MPV Renderer, Vulkan, Debanding & MIT Anime4K
        item {
            SettingsCard {
                Text("MPV Rendering & Backend", fontWeight = FontWeight.Bold)
                if (ownedMpvKeys.isNotEmpty()) {
                    val rendererOwned = ownedMpvKeys.intersect(setOf("profile", "vo", "gpu-api", "gpu-context", "hwdec", "vf", "deband", "glsl-shaders"))
                    if (rendererOwned.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Managed by mpv.conf: ${rendererOwned.sorted().joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Text("Quality Profile", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("fast" to "Fast", "high-quality" to "High Quality", "gpu-hq" to "GPU-HQ").forEach { (id, lbl) ->
                        FilterChip(
                            selected = mpvProfile == id,
                            enabled = "profile" !in ownedMpvKeys,
                            onClick = { AppSettings.setMpvProfile(id) },
                            label = { Text(lbl) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Use gpu-next Renderer",
                    subtitle = if (useVulkan) {
                        "Experimental libplacebo output (active with Vulkan backend)"
                    } else {
                        "Experimental libplacebo video output (conflicts with OpenGL Anime4K)"
                    },
                    checked = useGpuNext
                ) { enabled ->
                    if (com.cmstudio.player.engine.RendererBackendPolicy.shouldWarnOnGpuNextEnable(enabled, useGpuNext, useVulkan && vulkanReport.supported)) {
                        showGpuNextWarning = true
                    } else {
                        AppSettings.setUseGpuNext(enabled)
                        if (enabled && !useVulkan) {
                            AppSettings.setAnime4kMode("OFF")
                            AppSettings.setAnime4k(false)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Vulkan GPU Backend (Opt-in)", fontWeight = FontWeight.Medium)
                        Text(
                            text = vulkanReport.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (vulkanReport.supported) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    MpvxSwitch(
                        checked = useVulkan && vulkanReport.supported,
                        enabled = vulkanReport.supported && "gpu-api" !in ownedMpvKeys && "gpu-context" !in ownedMpvKeys,
                        onCheckedChange = { enabled ->
                            if (vulkanReport.supported) {
                                AppSettings.setUseVulkan(enabled)
                                if (!enabled && useGpuNext && animeMode != "OFF") {
                                    AppSettings.setUseGpuNext(false)
                                }
                            }
                        }
                    )
                }
                SwitchPreferenceRow("Force YUV420P Pixel Format", "Workaround green/washed frames on specific Mali GPUs", useYuv420p) { AppSettings.setUseYuv420p(it) }
                SwitchPreferenceRow("HDR Tone Mapping (bt.2446a)", "Dynamic HDR-to-SDR mapping on standard displays", hdrTonemap) { AppSettings.setHdrTonemapping(it) }

                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Debanding Filter", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("NONE" to "Off", "GPU" to "GPU", "CPU" to "CPU").forEach { (id, lbl) ->
                        FilterChip(selected = debandMode == id, onClick = { AppSettings.setMpvDebanding(id) }, label = { Text(lbl) })
                    }
                }
                if (debandMode != "NONE") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deband Iterations", style = MaterialTheme.typography.bodySmall)
                        Text("$debandIterations", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = debandIterations.toFloat(), onValueChange = { AppSettings.setDebandIterations(it.roundToInt()) }, valueRange = 1f..4f, steps = 2)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deband Threshold", style = MaterialTheme.typography.bodySmall)
                        Text("$debandThreshold", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = debandThreshold.toFloat(), onValueChange = { AppSettings.setDebandThreshold(it.roundToInt()) }, valueRange = 0f..256f)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deband Range", style = MaterialTheme.typography.bodySmall)
                        Text("$debandRange", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = debandRange.toFloat(), onValueChange = { AppSettings.setDebandRange(it.roundToInt()) }, valueRange = 1f..64f)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deband Grain", style = MaterialTheme.typography.bodySmall)
                        Text("$debandGrain", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = debandGrain.toFloat(), onValueChange = { AppSettings.setDebandGrain(it.roundToInt()) }, valueRange = 0f..256f)
                }

                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Anime4K GLSL Shaders (MIT)", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("OFF" to "Off", "MODE_A" to "Mode A", "MODE_B" to "Mode B", "MODE_C" to "Mode C", "MODE_AA" to "Mode A+A", "MODE_BB" to "Mode B+B", "MODE_CA" to "Mode C+A").forEach { (id, lbl) ->
                        FilterChip(
                            selected = animeMode == id,
                            enabled = "glsl-shaders" !in ownedMpvKeys,
                            onClick = {
                                AppSettings.setAnime4kMode(id)
                                val active = id != "OFF"
                                AppSettings.setAnime4k(active)
                                if (active && !(useVulkan && vulkanReport.supported)) {
                                    AppSettings.setUseGpuNext(false)
                                }
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
                if (animeMode != "OFF") {
                    Text("Shader Quality", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("FAST" to "Fast (S)", "BALANCED" to "Balanced (M)", "HQ" to "High Quality (L)").forEach { (q, lbl) ->
                            FilterChip(selected = animeQuality == q, onClick = { AppSettings.setAnime4kQuality(q) }, label = { Text(lbl) })
                        }
                    }
                    SwitchPreferenceRow(
                        title = "Use Anime4K in 4K",
                        subtitle = "Enable higher-resolution CNN upscale shaders on mid/high GPUs",
                        checked = anime4kIn4k
                    ) { AppSettings.setAnime4kIn4k(it) }
                    SwitchPreferenceRow(
                        title = "Darken Lines",
                        subtitle = "Enhance dark animation linework contrast after upscaling",
                        checked = anime4kDarken
                    ) { AppSettings.setAnime4kDarken(it) }
                    SwitchPreferenceRow(
                        title = "Thin Lines",
                        subtitle = "Refine blurry or overly thick animation outlines",
                        checked = anime4kThin
                    ) { AppSettings.setAnime4kThin(it) }
                    SwitchPreferenceRow(
                        title = "Deblur (DoG)",
                        subtitle = "Sharpen soft edges before neural upscaling",
                        checked = anime4kDeblur
                    ) { AppSettings.setAnime4kDeblur(it) }
                }
                if (showGpuNextWarning) {
                    AlertDialog(
                        onDismissRequest = { showGpuNextWarning = false },
                        title = { Text("Enable gpu-next Renderer?", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "gpu-next uses experimental libplacebo rendering on OpenGL ES. Some Mali/Adreno GPUs may show a purple tint unless you add opengl-pbo=no in mpv.conf.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Anime4K GLSL shaders over OpenGL will be disabled automatically while gpu-next is active (unless Vulkan 1.3 is enabled).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                AppSettings.setUseGpuNext(true)
                                AppSettings.setAnime4kMode("OFF")
                                AppSettings.setAnime4k(false)
                                showGpuNextWarning = false
                            }) { Text("Enable Anyway") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showGpuNextWarning = false }) { Text("Cancel") }
                        }
                    )
                }
            }
        }

        // Card 3: Decoder Priority & LoadControl Buffers
        item {
            SettingsCard {
                Text("Decoder Priority", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "AUTO" to "Auto",
                        "HW_ONLY" to "HW+ (MediaCodec)",
                        "HW_COPY" to "HW (Copy)",
                        "SW_PREFER" to "SW Prefer"
                    ).forEach { (id, label) ->
                        FilterChip(selected = decoderPriority == id, onClick = { AppSettings.setDecoderPriority(id) }, label = { Text(label) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("LoadControl Buffers", fontWeight = FontWeight.SemiBold)
                Text("Min: ${minBuf / 1000}s • Max: ${maxBuf / 1000}s • Start: ${bufPlay / 1000}s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { showBufferDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Configure Playback Buffers")
                }
            }
        }

        // Card 4: Inline Device Codec Summary & Detailed Inspector
        val report = codecReport
        if (report != null) {
            item {
                SettingsCard {
                    Text("Device Hardware Codecs", fontWeight = FontWeight.Bold)
                    Text(
                        "${report.hardwareCount} Hardware • ${report.softwareCount} Software (${report.videoCount} Video, ${report.audioCount} Audio)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    report.keySummaries.take(5).forEach { summary ->
                        HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(summary.formatName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${summary.defaultDecoderName ?: "Software"} • Max ${summary.maxResolution ?: "Unknown"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (summary.hasHardware) "HW" else "SW",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (summary.hasHardware) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    runCatching { context.startActivity(Intent(context, CodecCapabilitiesActivity::class.java)) }
                        .onFailure { Toast.makeText(context, "Unable to open Codec Inspector", Toast.LENGTH_SHORT).show() }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Open Full Hardware Codec Inspector")
            }
        }
    }

    if (showBufferDialog) {
        var localMin by remember { mutableStateOf((minBuf / 1000).toString()) }
        var localMax by remember { mutableStateOf((maxBuf / 1000).toString()) }
        var localPlay by remember { mutableStateOf((bufPlay / 1000).toString()) }
        AlertDialog(
            onDismissRequest = { showBufferDialog = false },
            title = { Text("LoadControl Buffers (Seconds)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = localMin, onValueChange = { localMin = it }, label = { Text("Min Buffer (sec)") }, singleLine = true)
                    OutlinedTextField(value = localMax, onValueChange = { localMax = it }, label = { Text("Max Buffer (sec)") }, singleLine = true)
                    OutlinedTextField(value = localPlay, onValueChange = { localPlay = it }, label = { Text("Start Playback (sec)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val mMin = (localMin.toIntOrNull() ?: 50).coerceIn(2, 120) * 1000
                    val mMax = (localMax.toIntOrNull() ?: 50).coerceIn(5, 180) * 1000
                    val mPlay = (localPlay.toIntOrNull() ?: 2).coerceIn(1, 30) * 1000
                    val mRebuffer = mPlay * 2
                    val safeMin = maxOf(mMin, mPlay, mRebuffer)
                    val safeMax = maxOf(safeMin, mMax)
                    AppSettings.setMedia3Buffers(safeMin, safeMax, mPlay, mRebuffer)
                    showBufferDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showBufferDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// 8. Audio
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioDetailScreen(onBack: () -> Unit) {
    val audioLang by AppSettings.audioLanguage.collectAsState()
    val boost by AppSettings.audioBoost.collectAsState()
    val offload by AppSettings.audioOffload.collectAsState()
    val nightMode by AppSettings.nightModeCompressor.collectAsState()
    val skipSilence by AppSettings.musicSkipSilence.collectAsState()
    val widgetUpdates by AppSettings.enableAudioWidgetUpdates.collectAsState()
    val eqPreset by AppSettings.eqPreset.collectAsState()
    val delayMs by AppSettings.audioDelayMs.collectAsState()
    val standbySec by AppSettings.audioStandbyDelaySec.collectAsState()
    val vizStyle by AppSettings.musicVisualizerStyle.collectAsState()
    val musicOrient by AppSettings.musicPlayerOrientation.collectAsState()

    SettingsSubScreen(title = "Audio", subtitle = "Language, equalizer, boost & audio sync", onBack = onBack) {
        item {
            SettingsCard {
                Text("Preferred Audio Language", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Auto" to "Auto", "en" to "English", "hi" to "Hindi", "ja" to "Japanese", "es" to "Spanish").forEach { (code, label) ->
                        FilterChip(selected = audioLang == code, onClick = { AppSettings.setAudioLanguage(code) }, label = { Text(label) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default Volume Boost", fontWeight = FontWeight.SemiBold)
                    Text("$boost%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = boost.toFloat().coerceIn(50f, 200f), onValueChange = { AppSettings.setAudioBoost(it.roundToInt()) }, valueRange = 50f..200f)
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Audio Offload", "Offload supported PCM/compressed audio to DSP for battery efficiency", offload) {
                    AppSettings.setAudioOffload(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Night Mode Limiter", "Compress sudden loud peaks (Android 9+ DynamicsProcessing)", nightMode) {
                    AppSettings.setNightModeCompressor(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Music Skip Silence", "Automatically skip silent gaps in podcasts, lectures & tracks", skipSilence) {
                    com.cmstudio.player.ui.music.AudioPlayerManager.applySkipSilence(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Audio Home Screen Widget", "Keep MPVX Audio Player home-screen widget synced with playback", widgetUpdates) {
                    AppSettings.setEnableAudioWidgetUpdates(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Equalizer Preset", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Flat", "Cinema", "Bass Boost", "Vocal Clarifier", "Rock").forEach { preset ->
                        FilterChip(selected = eqPreset == preset, onClick = { AppSettings.setEqualizerPreset(preset) }, label = { Text(preset) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                        Text("Default Audio Sync Offset", fontWeight = FontWeight.SemiBold)
                        Text("$delayMs ms", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { AppSettings.setAudioDelayMs((delayMs - 100).coerceIn(-5000, 5000)) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("-100ms", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { AppSettings.setAudioDelayMs(0) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("0", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { AppSettings.setAudioDelayMs((delayMs + 100).coerceIn(-5000, 5000)) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("+100ms", maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
        item {
            SettingsCard {
                Text("Music Player Behavior & Appearance", fontWeight = FontWeight.SemiBold)
                Text("Visualizer Style", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.ui.music.MusicVisualizerCatalog.styles.forEach { (id, lbl) ->
                        FilterChip(selected = vizStyle == id, onClick = { AppSettings.setMusicVisualizerStyle(id) }, label = { Text(lbl) })
                    }
                }
                Text("Audio Player Orientation", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTO" to "Auto", "PORTRAIT" to "Portrait", "LANDSCAPE" to "Landscape").forEach { (id, lbl) ->
                        FilterChip(selected = musicOrient == id, onClick = { AppSettings.setMusicPlayerOrientation(id) }, label = { Text(lbl) })
                    }
                }
                Text("Audio Standby Auto-Release Delay", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Never", 60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (sec, lbl) ->
                        FilterChip(selected = standbySec == sec, onClick = { AppSettings.setAudioStandbyDelaySec(sec) }, label = { Text(lbl) })
                    }
                }
                val crossfadeSec by AppSettings.audioCrossfadeSec.collectAsState()
                Text("Smooth Music Crossfade", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 2 to "2s", 4 to "4s", 6 to "6s", 8 to "8s").forEach { (sec, lbl) ->
                        FilterChip(selected = crossfadeSec == sec, onClick = { AppSettings.setAudioCrossfadeSec(sec) }, label = { Text(lbl) })
                    }
                }
            }
        }
        item {
            AdvancedAudioSettingsExtrasCard()
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetAudioPreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Audio Preferences")
            }
        }
    }
}

// 9. Subtitles
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitlesDetailScreen(onBack: () -> Unit) {
    val enabled by AppSettings.subtitlesEnabled.collectAsState()
    val lang by AppSettings.subtitleLanguage.collectAsState()
    val fontSize by AppSettings.subtitleFontSize.collectAsState()
    val edgeType by AppSettings.subtitleEdgeType.collectAsState()
    val bgOpacity by AppSettings.subtitleBgOpacity.collectAsState()
    val bottomPadding by AppSettings.subtitleBottomPaddingDp.collectAsState()
    val bold by AppSettings.subtitleBold.collectAsState()
    val delayMs by AppSettings.subtitleDelayMs.collectAsState()
    val onlineMode by AppSettings.onlineSubSearchMode.collectAsState()
    val onlineLang by AppSettings.onlineSubPreferredLang.collectAsState()
    val autoDownloadSubs by AppSettings.autoDownloadOnlineSubtitles.collectAsState()
    val autoFetchStreamSubs by AppSettings.autoFetchStreamSubtitles.collectAsState()
    var subdlKeyInput by remember { mutableStateOf(AppSettings.getSubdlApiKey()) }

    SettingsSubScreen(title = "Subtitles", subtitle = "Caption rendering, styling & delay offset", onBack = onBack) {
        item {
            SettingsCard {
                SwitchPreferenceRow("Enable Subtitles by Default", "Load embedded and matching sidecar subtitles automatically", enabled) {
                    AppSettings.setSubtitlesEnabled(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Preferred Subtitle Language", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Auto" to "Auto", "en" to "English", "hi" to "Hindi", "ja" to "Japanese", "es" to "Spanish").forEach { (code, label) ->
                        FilterChip(selected = lang == code, onClick = { AppSettings.setSubtitleLanguage(code) }, label = { Text(label) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Font Size", fontWeight = FontWeight.SemiBold)
                    Text("${fontSize.toInt()} sp", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(value = fontSize.coerceIn(12f, 44f), onValueChange = { AppSettings.setSubtitleFontSize(it) }, valueRange = 12f..44f)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Background Opacity", fontWeight = FontWeight.SemiBold)
                    Text("${(bgOpacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(value = bgOpacity.coerceIn(0f, 1f), onValueChange = { AppSettings.setSubtitleBgOpacity(it) }, valueRange = 0f..1f)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bottom Offset", fontWeight = FontWeight.SemiBold)
                    Text("${bottomPadding} dp", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(value = bottomPadding.toFloat().coerceIn(0f, 120f), onValueChange = { AppSettings.setSubtitleBottomPaddingDp(it.roundToInt()) }, valueRange = 0f..120f)

                Text("Edge Style", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("DROP_SHADOW" to "Shadow", "OUTLINE" to "Outline", "NONE" to "None", "RAISED" to "Raised").forEach { (k, label) ->
                        FilterChip(selected = edgeType == k, onClick = { AppSettings.setSubtitleEdgeType(k) }, label = { Text(label) })
                    }
                }
                SwitchPreferenceRow("Bold Subtitle Text", "Render cues in bold weight", bold) { AppSettings.setSubtitleBold(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                        Text("Default Subtitle Sync", fontWeight = FontWeight.SemiBold)
                        Text("$delayMs ms", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { AppSettings.setSubtitleDelayMs((delayMs - 100).coerceIn(-10000, 10000)) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("-100ms", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { AppSettings.setSubtitleDelayMs(0) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("0", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { AppSettings.setSubtitleDelayMs((delayMs + 100).coerceIn(-10000, 10000)) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("+100ms", maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
        item {
            SettingsCard {
                Text("Online Subtitle Search", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow("Auto-Download Preferred Online Subtitles", "Fetch the best matching online subtitle once per title if missing locally", autoDownloadSubs) {
                    AppSettings.setAutoDownloadOnlineSubtitles(it)
                }
                SwitchPreferenceRow("Auto-Fetch Stream Subtitles", "Automatically search & attach matching subtitles when streaming online videos", autoFetchStreamSubs) {
                    AppSettings.setAutoFetchStreamSubtitles(it)
                }
                Text("Search Mode", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("HYBRID" to "Hybrid", "WYZIE" to "Wyzie", "SUBHUB" to "SubHub (SubDL)").forEach { (id, lbl) ->
                        FilterChip(selected = onlineMode == id, onClick = { AppSettings.setOnlineSubSearchMode(id) }, label = { Text(lbl) })
                    }
                }
                var showSearchLangDialog by remember { mutableStateOf(false) }
                val searchLangList = com.cmstudio.player.subtitle.OnlineSubtitleClient.SUPPORTED_LANGUAGES
                val selectedSearchLabel = searchLangList.firstOrNull { it.first.equals(onlineLang, ignoreCase = true) }?.second
                    ?: onlineLang.uppercase()
                Text("Default Search Language", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "All", "en" to "English", "hi" to "Hindi", "pl" to "Polish", "es" to "Spanish", "ja" to "Japanese", "bn" to "Bengali", "ta" to "Tamil", "te" to "Telugu", "ar" to "Arabic", "fr" to "French", "de" to "German", "ru" to "Russian", "zh" to "Chinese").forEach { (code, lbl) ->
                        FilterChip(selected = onlineLang.equals(code, ignoreCase = true), onClick = { AppSettings.setOnlineSubPreferredLang(code) }, label = { Text(lbl) })
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showSearchLangDialog = true },
                        label = { Text("More (${searchLangList.size}) • $selectedSearchLabel") }
                    )
                }
                if (showSearchLangDialog) {
                    SearchableLanguagePickerDialog(
                        title = "Default Subtitle Search Language",
                        languages = searchLangList,
                        selectedCode = onlineLang,
                        onSelect = {
                            AppSettings.setOnlineSubPreferredLang(it)
                            showSearchLangDialog = false
                        },
                        onDismiss = { showSearchLangDialog = false }
                    )
                }
                OutlinedTextField(
                    value = subdlKeyInput,
                    onValueChange = {
                        subdlKeyInput = it
                        AppSettings.setSubdlApiKey(it)
                    },
                    label = { Text("SubDL API Key (Optional, encrypted)") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            SettingsCard {
                val translateEnabled by AppSettings.translateSubtitlesEnabled.collectAsState()
                val translateLang by AppSettings.translateSubtitlesLang.collectAsState()
                val aiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
                val aiEndpoint by AppSettings.subtitleAiEndpoint.collectAsState()
                val aiModel by AppSettings.subtitleAiModel.collectAsState()
                var aiKeyInput by remember { mutableStateOf(AppSettings.getSubtitleAiApiKey()) }

                Text("Live & AI Subtitle Translation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SwitchPreferenceRow(
                    title = "Translate Subtitles Live",
                    subtitle = "Translate displayed subtitle cues in real time using multi-provider fallback",
                    checked = translateEnabled,
                    onCheckedChange = { AppSettings.setTranslateSubtitlesEnabled(it) }
                )
                var showTargetLangDialog by remember { mutableStateOf(false) }
                val targetLangList = com.cmstudio.player.subtitle.OnlineSubtitleClient.TRANSLATION_LANGUAGES
                val selectedTargetLabel = targetLangList.firstOrNull { it.first.equals(translateLang, ignoreCase = true) }?.second
                    ?: translateLang.uppercase()
                Text("Target Language", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("en" to "English", "hi" to "Hindi", "bn" to "Bengali", "mr" to "Marathi", "ta" to "Tamil", "te" to "Telugu", "ml" to "Malayalam", "gu" to "Gujarati", "pa" to "Punjabi", "pl" to "Polish", "es" to "Spanish", "fr" to "French", "de" to "German", "ar" to "Arabic", "ru" to "Russian", "ja" to "Japanese", "ko" to "Korean", "zh-CN" to "Chinese").forEach { (code, label) ->
                        FilterChip(
                            selected = translateLang.equals(code, ignoreCase = true),
                            onClick = { AppSettings.setTranslateSubtitlesLang(code) },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showTargetLangDialog = true },
                        label = { Text("More (${targetLangList.size}) • $selectedTargetLabel") }
                    )
                }
                if (showTargetLangDialog) {
                    SearchableLanguagePickerDialog(
                        title = "Target Translation Language",
                        languages = targetLangList,
                        selectedCode = translateLang,
                        onSelect = {
                            AppSettings.setTranslateSubtitlesLang(it)
                            showTargetLangDialog = false
                        },
                        onDismiss = { showTargetLangDialog = false }
                    )
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Custom AI Engine Priority",
                    subtitle = "Use your OpenAI-compatible AI endpoint first when an API key is provided",
                    checked = aiEnabled,
                    onCheckedChange = { AppSettings.setSubtitleAiEnabled(it) }
                )
                if (aiEnabled) {
                    OutlinedTextField(
                        value = aiKeyInput,
                        onValueChange = {
                            aiKeyInput = it
                            AppSettings.setSubtitleAiApiKey(it)
                        },
                        label = { Text("AI API Key (Optional, encrypted)") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiEndpoint,
                        onValueChange = { AppSettings.setSubtitleAiEndpoint(it) },
                        label = { Text("Chat Completions Endpoint URL") },
                        placeholder = { Text("https://api.openai.com/v1/chat/completions") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiModel,
                        onValueChange = { AppSettings.setSubtitleAiModel(it) },
                        label = { Text("AI Model Name") },
                        placeholder = { Text("gpt-4o-mini") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        item {
            AdvancedSubtitleSettingsExtrasCard()
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetSubtitlePreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Subtitle Preferences")
            }
        }
    }
}

// 10. Gestures
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GesturesDetailScreen(onBack: () -> Unit) {
    val vol by AppSettings.volumeGesture.collectAsState()
    val bright by AppSettings.brightnessGesture.collectAsState()
    val seek by AppSettings.seekGesture.collectAsState()
    val doubleTap by AppSettings.doubleTapSeconds.collectAsState()
    val doubleTapPct by AppSettings.doubleTapAreaWidthPct.collectAsState()
    val doubleTapCenterPP by AppSettings.doubleTapCenterPlayPause.collectAsState()
    val doubleTapPauseResume by AppSettings.doubleTapPauseResume.collectAsState()
    val singleTapPause by AppSettings.useSingleTapToPause.collectAsState()
    val volOnRight by AppSettings.displayVolumeOnRight.collectAsState()
    val rememberBright by AppSettings.rememberBrightness.collectAsState()
    val longPress2x by AppSettings.longPress2x.collectAsState()
    val longPressVar by AppSettings.longPressSpeedVariable.collectAsState()
    val holdMult by AppSettings.holdSpeedMultiplier.collectAsState()
    val hSens by AppSettings.horizontalSwipeSensitivity.collectAsState()
    val showSeekHud by AppSettings.showGestureSeekOverlay.collectAsState()
    val showVbHud by AppSettings.showGestureVolBrightOverlay.collectAsState()
    val swipeUpPl by AppSettings.swipeUpOpensPlaylist.collectAsState()
    val pinchZoom by AppSettings.pinchZoomEnabled.collectAsState()
    val rememberPinchZoom by AppSettings.rememberPinchZoom.collectAsState()
    val pinchZoomSubtitles by AppSettings.pinchZoomSubtitles.collectAsState()
    val haptics by AppSettings.hapticFeedback.collectAsState()
    val allowGesturesInPanels by AppSettings.allowGesturesInPanels.collectAsState()
    val dtLeftAction by AppSettings.doubleTapLeftAction.collectAsState()
    val dtCenterAction by AppSettings.doubleTapCenterAction.collectAsState()
    val dtRightAction by AppSettings.doubleTapRightAction.collectAsState()

    SettingsSubScreen(title = "Gestures", subtitle = "3-zone touch controls, swipe sensitivity & speed hold", onBack = onBack) {
        item {
            SettingsCard {
                SwitchPreferenceRow("Volume on Right Side", "Off swaps Volume to Left and Brightness to Right", volOnRight) {
                    AppSettings.setDisplayVolumeOnRight(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    if (volOnRight) "Brightness Swipe (Left Side)" else "Brightness Swipe (Right Side)",
                    "Swipe vertically to adjust display brightness",
                    bright
                ) { AppSettings.setBrightnessGesture(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    if (volOnRight) "Volume Swipe (Right Side)" else "Volume Swipe (Left Side)",
                    "Swipe vertically to adjust media volume & boost",
                    vol
                ) { AppSettings.setVolumeGesture(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Remember Brightness", "Persist last manually adjusted brightness across videos", rememberBright) {
                    AppSettings.setRememberBrightness(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Horizontal Seek Scrub", "Drag horizontally across player to scrub timeline", seek) { AppSettings.setSeekGesture(it) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Seek Scrub Sensitivity", fontWeight = FontWeight.Medium)
                    Text(String.format(Locale.US, "%.1fx", hSens), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = hSens.coerceIn(0.4f, 2.5f),
                    onValueChange = { AppSettings.setHorizontalSwipeSensitivity(((it * 10f).roundToInt() / 10f).coerceIn(0.4f, 2.5f)) },
                    valueRange = 0.4f..2.5f
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Double-Tap Center Play/Pause", "Double-tap center zone to toggle Play/Pause", doubleTapCenterPP) {
                    AppSettings.setDoubleTapCenterPlayPause(it)
                }
                SwitchPreferenceRow("Double-Tap Pause/Resume Fallback", "Allow pause/resume when double-tapping outside skip zones", doubleTapPauseResume) {
                    AppSettings.setDoubleTapPauseResume(it)
                }
                SwitchPreferenceRow("Single-Tap Toggles Play/Pause", "Pause or resume on single screen tap", singleTapPause) {
                    AppSettings.setUseSingleTapToPause(it)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Edge Double-Tap Zone Width", fontWeight = FontWeight.Medium)
                    Text("$doubleTapPct% each side", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = doubleTapPct.toFloat().coerceIn(10f, 45f),
                    onValueChange = { AppSettings.setDoubleTapAreaWidthPct(it.roundToInt()) },
                    valueRange = 10f..45f
                )
                Text("Double-Tap Seek Step", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 20, 30).forEach { sec ->
                        FilterChip(selected = doubleTap == sec, onClick = { AppSettings.setDoubleTapSeconds(sec) }, label = { Text("${sec}s") })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Hold Speed Playback (Swipe Up to Lock)", "Press & hold for temporary fast speed; swipe up to lock", longPress2x) {
                    AppSettings.setLongPress2x(it)
                }
                SwitchPreferenceRow("Variable Hold Speed Slide", "Slide horizontally while holding to vary 0.5x–4.0x speed dynamically; swipe up to lock", longPressVar) {
                    AppSettings.setLongPressSpeedVariable(it)
                }
                Text("Hold Speed Multiplier (${String.format(Locale.US, "%.1fx", holdMult)})", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.5f, 2.0f, 2.5f, 3.0f, 4.0f).forEach { mult ->
                        FilterChip(
                            selected = kotlin.math.abs(holdMult - mult) < 0.05f,
                            onClick = { AppSettings.setHoldSpeedMultiplier(mult) },
                            label = { Text("${mult}x") }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Swipe Up Center to Open Queue", "Swipe upward in center zone to browse video playlist", swipeUpPl) {
                    AppSettings.setSwipeUpOpensPlaylist(it)
                }
                SwitchPreferenceRow("Allow Gestures in Panels", "Keep video swipe & tap gestures active while sheets are open", allowGesturesInPanels) {
                    AppSettings.setAllowGesturesInPanels(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Per-Zone Double-Tap Actions", fontWeight = FontWeight.SemiBold)
                Text("Left Zone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.ui.player.DoubleTapActionCatalog.ALL_ACTIONS.forEach { (id, lbl) ->
                        FilterChip(selected = dtLeftAction == id, onClick = { AppSettings.setDoubleTapLeftAction(id) }, label = { Text(lbl) })
                    }
                }
                Text("Center Zone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.ui.player.DoubleTapActionCatalog.ALL_ACTIONS.forEach { (id, lbl) ->
                        FilterChip(selected = dtCenterAction == id, onClick = { AppSettings.setDoubleTapCenterAction(id) }, label = { Text(lbl) })
                    }
                }
                Text("Right Zone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.ui.player.DoubleTapActionCatalog.ALL_ACTIONS.forEach { (id, lbl) ->
                        FilterChip(selected = dtRightAction == id, onClick = { AppSettings.setDoubleTapRightAction(id) }, label = { Text(lbl) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Two-Finger Pinch to Zoom", "Pinch & pan inside the video viewport", pinchZoom) { AppSettings.setPinchZoomEnabled(it) }
                SwitchPreferenceRow("Remember Pinch-to-Zoom Level", "Persist zoom level across new videos", rememberPinchZoom) { AppSettings.setRememberPinchZoom(it) }
                SwitchPreferenceRow("Pinch-to-Zoom Subtitles", "Scale subtitle viewport alongside two-finger video zoom", pinchZoomSubtitles) {
                    AppSettings.setPinchZoomSubtitles(it)
                    AppSettings.setSubScaleByWindow(it)
                }
                SwitchPreferenceRow("Show Seek Preview Card", "Display seek delta box when scrubbing", showSeekHud) { AppSettings.setShowGestureSeekOverlay(it) }
                SwitchPreferenceRow("Show Volume/Brightness Bars", "Display side meters during vertical swipes", showVbHud) { AppSettings.setShowGestureVolBrightOverlay(it) }
                SwitchPreferenceRow("Haptic Feedback", "Subtle tactile confirmation on seek and nav interactions", haptics) { AppSettings.setHapticFeedback(it) }
            }
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetGestureAndDisplayPreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Gesture Preferences")
            }
        }
    }
}

// 11. Screen & Orientation (All 8 Modes)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScreenOrientationDetailScreen(onBack: () -> Unit) {
    val orientation by AppSettings.screenOrientation.collectAsState()
    val keepOn by AppSettings.keepScreenOn.collectAsState()
    val keepOnPaused by AppSettings.keepScreenOnWhenPaused.collectAsState()
    val autoHdrBright by AppSettings.autoHdrBrightnessBoost.collectAsState()

    SettingsSubScreen(title = "Screen & Orientation", subtitle = "Auto-matches vertical/horizontal videos & 8 locks", onBack = onBack) {
        item {
            SettingsCard {
                Text("Default Player Orientation", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.cmstudio.player.ui.player.PlayerControlCatalog.ORIENTATION_MODES.forEach { mode ->
                        FilterChip(selected = orientation == mode, onClick = { AppSettings.setScreenOrientation(mode) }, label = { Text(mode) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Keep Screen On During Playback", "Prevent display sleep while video is actively playing", keepOn) {
                    AppSettings.setKeepScreenOn(it)
                }
                SwitchPreferenceRow("Keep Screen On When Paused", "Prevent screen timeout even while playback is paused", keepOnPaused) {
                    AppSettings.setKeepScreenOnWhenPaused(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    "Auto HDR Brightness Boost",
                    "Automatically boost display brightness during HDR10, HLG, or Dolby Vision playback",
                    autoHdrBright
                ) {
                    AppSettings.setAutoHdrBrightnessBoost(it)
                }
            }
        }
    }
}

// 12. Background Playback
@Composable
private fun BackgroundPlaybackDetailScreen(onBack: () -> Unit) {
    val bgPlay by AppSettings.backgroundPlayback.collectAsState()
    val autoPip by AppSettings.autoPiP.collectAsState()
    val pipHomeOnly by AppSettings.pipOnHomeGestureOnly.collectAsState()
    val miniPlayer by AppSettings.videoMiniPlayerEnabled.collectAsState()

    SettingsSubScreen(title = "Background Playback", subtitle = "Picture-in-Picture & background audio", onBack = onBack) {
        item {
            SettingsCard {
                SwitchPreferenceRow("Continue Video Audio in Background", "Keep audio playing when leaving video player without PiP", bgPlay) {
                    AppSettings.setBackgroundPlayback(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Auto Picture-in-Picture", "Enter Android PiP floating window when pressing Home while playing", autoPip) {
                    AppSettings.setAutoPiP(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("PiP on Home Gesture Only", "Only trigger Picture-in-Picture via Home / task switch", pipHomeOnly) {
                    AppSettings.setPipOnHomeGestureOnly(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Video Mini Player on Back", "Shrink active video to floating window when pressing Back", miniPlayer) {
                    AppSettings.setVideoMiniPlayerEnabled(it)
                }
            }
        }
    }
}

// 13. Network & Streaming
@Composable
private fun NetworkStreamingDetailScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit = {}
) {
    val wifiOnly by AppSettings.wifiOnlyNetwork.collectAsState()
    val timeoutSec by AppSettings.networkTimeoutSec.collectAsState()

    SettingsSubScreen(title = "Network & Casting", subtitle = "yt-dlp streaming, HTTP/WebDAV timeouts & system cast", onBack = onBack) {
        item {
            SettingsCard {
                CategoryNavigationRow("yt-dlp Stream Extractor & Cookies", "Quality cap, AV1/VP9 codec, HDR, geo-bypass, proxy & headers", Icons.Rounded.Download, Color(0xFFEA580C)) {
                    onNavigate(SettingsDestinationPage.YTDLP_STREAMING)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Casting & External Display", "Configure Android system Cast & wireless display output", Icons.Rounded.Cast, Color(0xFF78716C)) {
                    onNavigate(SettingsDestinationPage.CASTING)
                }
            }
        }
        item {
            SettingsCard {
                SwitchPreferenceRow("Browse Network Shares on Wi-Fi Only", "Prevent metered mobile data usage inside Network File Browser", wifiOnly) {
                    AppSettings.setWifiOnlyNetwork(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("HTTP / WebDAV Request Timeout", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 45).forEach { sec ->
                        FilterChip(selected = timeoutSec == sec, onClick = { AppSettings.setNetworkTimeoutSec(sec) }, label = { Text("${sec}s") })
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetNetworkPreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Network Preferences")
            }
        }
    }
}

// 13b. yt-dlp Stream Extractor & Cookies
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YtdlpStreamingDetailScreen(onBack: () -> Unit) {
    val maxHeight by AppSettings.ytdlMaxHeight.collectAsState()
    val codecPref by AppSettings.ytdlCodecPreference.collectAsState()
    val preferHdr by AppSettings.ytdlPreferHdr.collectAsState()
    val writeSubs by AppSettings.ytdlWriteSubs.collectAsState()
    val writeAutoSubs by AppSettings.ytdlWriteAutoSubs.collectAsState()
    val geoBypass by AppSettings.ytdlGeoBypass.collectAsState()
    val allowPlaylist by AppSettings.ytdlAllowPlaylist.collectAsState()
    val proxyUrl by AppSettings.ytdlProxyUrl.collectAsState()
    val cookiesPath by AppSettings.ytdlCookiesPath.collectAsState()
    val customUa by AppSettings.ytdlCustomUserAgent.collectAsState()
    val customRef by AppSettings.ytdlCustomReferer.collectAsState()
    var showCookieWebView by remember { mutableStateOf(false) }
    val cookieCtx = LocalContext.current
    val scope = rememberCoroutineScope()

    if (showCookieWebView) {
        WebsiteCookieLoginDialog(
            customUserAgent = customUa,
            onDismiss = { showCookieWebView = false },
            onCookiesSaved = { outFile ->
                AppSettings.setYtdlCookiesPath(outFile.absolutePath)
                Toast.makeText(cookieCtx, "Session cookies saved cleanly", Toast.LENGTH_SHORT).show()
            }
        )
    }

    SettingsSubScreen(title = "yt-dlp Streaming", subtitle = "Stream format selector, subtitles, proxy & auth headers", onBack = onBack) {
        item {
            SettingsCard {
                Text("Maximum Stream Resolution", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        -1 to "Best Available",
                        2160 to "2160p (4K)",
                        1440 to "1440p",
                        1080 to "1080p",
                        720 to "720p",
                        480 to "480p",
                        0 to "Audio Only"
                    ).forEach { (h, lbl) ->
                        FilterChip(selected = maxHeight == h, onClick = { AppSettings.setYtdlMaxHeight(h) }, label = { Text(lbl) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Preferred Video Codec", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTO" to "Auto", "AV1" to "AV1", "VP9" to "VP9", "AVC" to "H.264", "HEVC" to "HEVC").forEach { (id, lbl) ->
                        FilterChip(selected = codecPref == id, onClick = { AppSettings.setYtdlCodecPreference(id) }, label = { Text(lbl) })
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Prefer HDR Streams", "Prioritize HDR10 / HLG video streams when available", preferHdr) { AppSettings.setYtdlPreferHdr(it) }
                SwitchPreferenceRow("Extract Subtitles", "Fetch sidecar captions for extracted web videos", writeSubs) { AppSettings.setYtdlWriteSubs(it) }
                SwitchPreferenceRow("Include Auto-Generated Captions", "Include auto-translated / ASR subtitles if standard ones are missing", writeAutoSubs) { AppSettings.setYtdlWriteAutoSubs(it) }
                SwitchPreferenceRow("Bypass Geo-Restrictions", "Send X-Forwarded-For geo-bypass headers when resolving URLs", geoBypass) { AppSettings.setYtdlGeoBypass(it) }
                SwitchPreferenceRow("Allow Full Playlists", "Resolve playlist URLs rather than forcing single-video mode", allowPlaylist) { AppSettings.setYtdlAllowPlaylist(it) }
            }
        }
        item {
            SettingsCard {
                Text("Network Proxy & Session Headers", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = proxyUrl,
                    onValueChange = { AppSettings.setYtdlProxyUrl(it) },
                    label = { Text("HTTP / SOCKS5 Proxy URL") },
                    placeholder = { Text("http://127.0.0.1:8080") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customUa,
                    onValueChange = { AppSettings.setYtdlCustomUserAgent(it) },
                    label = { Text("Custom User-Agent (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customRef,
                    onValueChange = { AppSettings.setYtdlCustomReferer(it) },
                    label = { Text("Custom Referer Header (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cookiesPath,
                    onValueChange = { AppSettings.setYtdlCookiesPath(it) },
                    label = { Text("Netscape Cookies .txt Path (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showCookieWebView = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Sign In (WebView Cookies)", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        enabled = cookiesPath.isNotBlank(),
                        onClick = {
                            val toDelete = cookiesPath.trim()
                            AppSettings.setYtdlCookiesPath("")
                            scope.launch(Dispatchers.IO) {
                                // Only delete files strictly inside filesDir/ytdl/ to prevent arbitrary app-file deletion
                                if (toDelete.isNotBlank()) {
                                    runCatching {
                                        val allowedDir = File(cookieCtx.applicationContext.filesDir, "ytdl").canonicalFile
                                        val target = File(toDelete).canonicalFile
                                        if (target.path.startsWith(allowedDir.path + File.separator)) {
                                            target.delete()
                                        }
                                    }
                                }
                                runCatching {
                                    android.webkit.CookieManager.getInstance().removeAllCookies(null)
                                    android.webkit.CookieManager.getInstance().flush()
                                }
                            }
                            Toast.makeText(cookieCtx, "Cleared cookies", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Clear")
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { AppSettings.resetYtdlpPreferences() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Reset yt-dlp Preferences")
            }
        }
    }
}

// 14. Casting (Honest platform explanation + System Cast Settings shortcut)
@Composable
private fun CastingDetailScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    SettingsSubScreen(title = "Casting & External Displays", subtitle = "Wireless display and screencast options", onBack = onBack) {
        item {
            SettingsCard {
                Text("Built-in Chromecast / DLNA", fontWeight = FontWeight.Bold)
                Text(
                    "Google Cast SDK is not bundled inside this offline-first Media3 build. You can mirror or cast your Android screen directly using Android System Cast or HDMI / DisplayPort output.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                        } catch (_: Exception) {
                            try {
                                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Cast settings not available on this device", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Android System Cast Settings")
                }
            }
        }
    }
}

// 15. Media Library
@Composable
private fun MediaLibraryDetailScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val folderMode by AppSettings.folderViewMode.collectAsState()
    val layoutMode by AppSettings.viewMode.collectAsState()
    val showSize by AppSettings.showFolderSize.collectAsState()
    val showPath by AppSettings.showFolderPath.collectAsState()
    val showDate by AppSettings.showDateModified.collectAsState()
    val showRes by AppSettings.showResolutionBadge.collectAsState()
    val excludedFolders by AppSettings.excludedFolders.collectAsState()
    val showHidden by AppSettings.showHiddenMediaFolders.collectAsState()
    val safTrees by AppSettings.safMediaTreeUris.collectAsState()
    val includeAudio by AppSettings.includeAudioFilesInVideoLib.collectAsState()
    val minAudioDur by AppSettings.minAudioDurationSec.collectAsState()
    val albumPalette by AppSettings.albumPaletteBackground.collectAsState()
    val treeFlattenDepth by AppSettings.treeFlattenDepth.collectAsState()
    val deleteFolderAllContents by AppSettings.deleteFolderAllContents.collectAsState()

    val safFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        AppSettings.addSafMediaTreeUri(uri.toString())
        Toast.makeText(context, "SAF folder access granted & saved", Toast.LENGTH_SHORT).show()
    }

    SettingsSubScreen(title = "Media Library", subtitle = "Folders, grid/list layout, audio scan & hidden folders", onBack = onBack) {
        item {
            SettingsCard {
                Text("Folder Organization", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = folderMode == "FOLDER", onClick = { AppSettings.setFolderViewMode("FOLDER") }, label = { Text("Flat Folders") })
                    FilterChip(selected = folderMode == "TREE", onClick = { AppSettings.setFolderViewMode("TREE") }, label = { Text("Directory Tree") })
                }
                if (folderMode == "TREE") {
                    Text("Directory Tree Flatten Depth", fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Off", 1 to "1 Level", 2 to "2 Levels", 3 to "3 Levels").forEach { (depth, lbl) ->
                            FilterChip(selected = treeFlattenDepth == depth, onClick = { AppSettings.setTreeFlattenDepth(depth) }, label = { Text(lbl) })
                        }
                    }
                }
                Text("Video Display Layout", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = layoutMode == "LIST", onClick = { AppSettings.setViewMode("LIST") }, label = { Text("List") })
                    FilterChip(selected = layoutMode == "GRID", onClick = { AppSettings.setViewMode("GRID") }, label = { Text("Grid (2-Column)") })
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show File Sizes", "Show media file and folder storage sizes", showSize) { AppSettings.setShowFolderSize(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Folder Paths", "Display storage path beneath folder titles", showPath) { AppSettings.setShowFolderPath(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Date Modified", "Display file modification date on cards", showDate) { AppSettings.setShowDateModified(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Resolution Badges", "Show actual video resolution tag (1080p, 4K)", showRes) { AppSettings.setShowResolutionBadge(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Include Audio Files in Library", "Index scanned music tracks alongside folders", includeAudio) { AppSettings.setIncludeAudioFilesInVideoLib(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Album Artwork Palette Background", "Tint Now Playing music background with album accent tones", albumPalette) { AppSettings.setAlbumPaletteBackground(it) }
                Text("Minimum Music Track Duration", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "All", 10 to "10s+", 30 to "30s+", 60 to "60s+").forEach { (sec, lbl) ->
                        FilterChip(selected = minAudioDur == sec, onClick = { AppSettings.setMinAudioDurationSec(sec) }, label = { Text(lbl) })
                    }
                }
            }
        }
        item {
            SettingsCard {
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow("Show Hidden Media Folders", "Include dot-folders (e.g. .nomedia / .hidden) during scans", showHidden) {
                    AppSettings.setShowHiddenMediaFolders(it)
                }
                SwitchPreferenceRow("Delete All Folder Contents", "Also remove non-media sidecar files and subfolders when deleting a folder", deleteFolderAllContents) {
                    AppSettings.setDeleteFolderAllContents(it)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text("Excluded Folders (${excludedFolders.size})", fontWeight = FontWeight.Bold)
                if (excludedFolders.isEmpty()) {
                    Text("Long-press any folder on Home to hide it from the video library.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    excludedFolders.forEach { folderId ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(folderId, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { AppSettings.removeExcludedFolder(folderId) }) { Text("Restore") }
                        }
                    }
                }
            }
        }
        item {
            SettingsCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SAF Media Directories (${safTrees.size})", fontWeight = FontWeight.Bold)
                        Text("Grant persistent Storage Access Framework read permissions for SD cards & USB folders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = {
                        runCatching { safFolderPicker.launch(null) }
                            .onFailure { Toast.makeText(context, "No folder picker available", Toast.LENGTH_SHORT).show() }
                    }) { Text("Add Folder") }
                }
                safTrees.forEach { tree ->
                    val label = Uri.decode(tree).substringAfterLast(':').ifBlank { tree }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = {
                            runCatching {
                                context.contentResolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            AppSettings.removeSafMediaTreeUri(tree)
                        }) { Text("Revoke") }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { AppSettings.resetLibraryPreferences() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Reset Library Display Preferences")
            }
        }
    }
}

// 16. Advanced (Cache Clear + Confirmed History Clear + Non-destructive Preferences Reset)
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedDetailScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsDestinationPage) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableStateOf(0L) }
    val verboseLogging by AppSettings.verboseLogging.collectAsState()
    var dumpingLogs by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        cacheBytes = withContext(Dispatchers.IO) { computeDirSizeBytes(context.cacheDir) }
    }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showResetPrefsDialog by remember { mutableStateOf(false) }

    SettingsSubScreen(title = "Advanced", subtitle = "App language, Backup & Restore, MPV Configuration, Network", onBack = onBack) {
        item {
            SettingsCard {
                CategoryNavigationRow("General & App Language", "Default folder, resume playback, startup & app locale", Icons.Rounded.Tune, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.GENERAL)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Navigation", "Bottom bar tabs, Home library & quick FAB", Icons.Rounded.Menu, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.NAVIGATION)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Network & Casting", "WebDAV, Wi-Fi policy, yt-dlp & external cast", Icons.Rounded.Language, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.NETWORK_STREAMING)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Supported Codecs", "Hardware/software HEVC, AV1 & HDR decoder matrix", Icons.Rounded.Memory, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.SUPPORTED_CODECS)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Extra Features", "Smart collections, watch stats, library health & activity log", Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.EXTRA_FEATURES)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Lua & JS Scripts", "Author, toggle & edit MPV scripts inside mpv/scripts", Icons.Rounded.Code, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.LUA_SCRIPTS)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("Custom Player Buttons", "Quick custom MPV command shortcuts in the player drawer", Icons.Rounded.AddCircleOutline, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.CUSTOM_BUTTONS)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                CategoryNavigationRow("About", "Device Info, System Info, v${BuildConfig.VERSION_NAME} & Licenses", Icons.Rounded.Info, MaterialTheme.colorScheme.onSurface) {
                    onNavigate(SettingsDestinationPage.ABOUT)
                }
            }
        }
        item {
            SafeMpvConfCard()
        }
        item {
            val mpvRoot = remember(context) { File(context.applicationContext.filesDir, "mpv") }
            val workspaceCounts by produceState(Triple(0, 0, 0), context) {
                value = withContext(Dispatchers.IO) {
                    val appCtx = context.applicationContext
                    val root = File(appCtx.filesDir, "mpv")
                    val sc = File(root, "scripts").listFiles()?.count { it.extension.lowercase() in setOf("lua", "js") } ?: 0
                    val sh = File(root, "shaders/anime4k").listFiles()?.count { it.extension.equals("glsl", true) } ?: 0
                    val fn = File(appCtx.filesDir, "fonts").listFiles()?.size ?: 0
                    Triple(sc, sh, fn)
                }
            }
            SettingsCard {
                Text("Unified MPV Workspace Folders", fontWeight = FontWeight.Bold)
                Text(
                    "Root: ${mpvRoot.absolutePath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.AssistChip(onClick = {}, label = { Text("scripts/: ${workspaceCounts.first} Lua/JS") })
                    androidx.compose.material3.AssistChip(onClick = {}, label = { Text("shaders/: ${workspaceCounts.second} GLSL") })
                    androidx.compose.material3.AssistChip(onClick = {}, label = { Text("fonts/: ${workspaceCounts.third} Fonts") })
                    androidx.compose.material3.AssistChip(onClick = {}, label = { Text("Subtitles/ Ready") })
                }
            }
        }
        item {
            JsonBackupAndRestoreCard()
        }
        item {
            SettingsCard {
                Text(
                    text = "Logging",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                SwitchPreferenceRow(
                    title = "Verbose logging",
                    subtitle = "Helps in debugging bugs & crashes, but may hinder performance",
                    checked = verboseLogging
                ) { enabled ->
                    AppSettings.setVerboseLogging(enabled)
                    MpvEngineController.setVerboseLogging(enabled)
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(SettingsDestinationPage.DUMP_LOGS) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text("View & Dump Logs", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Inspect live engine/logcat logs, filter errors, inspect crash dump, save or share",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                        contentDescription = "Open Dump Logs",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !dumpingLogs) {
                            dumpingLogs = true
                            scope.launch {
                                val exported = withContext(Dispatchers.IO) {
                                    runCatching { PlaybackDiagnosticsLog.exportDumpFile(context) }.getOrNull()
                                }
                                dumpingLogs = false
                                if (exported != null && exported.isFile) {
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
                                            putExtra(Intent.EXTRA_SUBJECT, "MPVX Crash & Debug Logs")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(shareIntent, "Share crash logs"))
                                        }.onFailure {
                                            Toast.makeText(context, "Saved to ${exported.absolutePath}", Toast.LENGTH_LONG).show()
                                        }
                                    } else {
                                        Toast.makeText(context, "Saved to ${exported.absolutePath}", Toast.LENGTH_LONG).show()
                                    }
                                } else {
                                    Toast.makeText(context, "Could not create mpvx_logs.txt", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text("Dump logs", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Dumps and shares crash & debug logs (mpvx_logs.txt) with developers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share logs",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val text = withContext(Dispatchers.IO) {
                                    PlaybackDiagnosticsLog.buildFullDiagnosticDump(context)
                                }
                                val safeText = if (text.length > 200_000) {
                                    "...(truncated to last 200 KB — use Save .txt for full dump)\n" + text.takeLast(200_000)
                                } else text
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val ok = runCatching {
                                    cm?.setPrimaryClip(ClipData.newPlainText("MPVX Logs", safeText))
                                }.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) "Logs copied to clipboard" else "Copy failed — use Save .txt instead",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Logs", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val savedOk = withContext(Dispatchers.IO) {
                                    saveDiagnosticLogsToDownloads(context)
                                }
                                Toast.makeText(
                                    context,
                                    if (savedOk) "Saved mpvx_logs.txt to Downloads" else "Could not save to Downloads",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save .txt", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        item {
            SettingsCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Temporary & Subtitle Cache", fontWeight = FontWeight.SemiBold)
                        Text("${formatBytes(cacheBytes)} used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val appCtx = context.applicationContext
                            val nextSize = withContext(Dispatchers.IO) {
                                SubtitleUtils.clearCache(appCtx)
                                val keepNames = setOf("cacert.pem", "logs", "mpv", "online_subs", "translated_subs")
                                appCtx.cacheDir?.listFiles()?.forEach { file ->
                                    if (file.name !in keepNames) {
                                        file.deleteRecursively()
                                    }
                                }
                                computeDirSizeBytes(appCtx.cacheDir)
                            }
                            cacheBytes = nextSize
                            Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Clear Cache")
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Clear Playback History", fontWeight = FontWeight.SemiBold)
                        Text("Remove saved resume timestamps & Recents without deleting files", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { showClearHistoryDialog = true }) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Button(
                    onClick = { showResetPrefsDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Settings Preferences Only")
                }
                Text(
                    "Note: Resetting preferences keeps your watch history, playlists, saved streams, network shares, and Privacy Vault PIN intact.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear Playback History?", fontWeight = FontWeight.Bold) },
            text = { Text("All entries in Recents and saved resume positions will be cleared.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            PlaybackHistoryBridge.clearHistoryAsync(context.applicationContext)
                            showClearHistoryDialog = false
                            Toast.makeText(context, "Playback history cleared", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear History") }
            },
            dismissButton = { TextButton(onClick = { showClearHistoryDialog = false }) { Text("Cancel") } }
        )
    }

    if (showResetPrefsDialog) {
        AlertDialog(
            onDismissRequest = { showResetPrefsDialog = false },
            title = { Text("Reset UI & Playback Preferences?", fontWeight = FontWeight.Bold) },
            text = { Text("Restores theme, HUD layout, subtitle styling, audio, gesture, and navigation settings to defaults. Your history, playlists, and Vault will NOT be erased.") },
            confirmButton = {
                Button(
                    onClick = {
                        AppSettings.resetPreferencesOnly()
                        showResetPrefsDialog = false
                        Toast.makeText(context, "Preferences restored to defaults", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset Preferences") }
            },
            dismissButton = { TextButton(onClick = { showResetPrefsDialog = false }) { Text("Cancel") } }
        )
    }
}

private fun saveDiagnosticLogsToDownloads(context: Context): Boolean {
    val dump = PlaybackDiagnosticsLog.buildFullDiagnosticDump(context)
    return saveDiagnosticDumpToDownloads(context, dump)
}

// Open-Source Licenses Viewer (reads genuine bundled assets/licenses/index.txt)
@Composable
private fun OpenSourceLicensesDetailScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val licenseEntries by produceState<List<LicenseEntry>>(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.applicationContext.assets.open("licenses/index.txt").bufferedReader().useLines { lines ->
                    lines.mapNotNull { line ->
                        val idx = line.indexOf('|')
                        if (idx > 0 && idx < line.length - 1) {
                            LicenseEntry(line.substring(0, idx), line.substring(idx + 1))
                        } else null
                    }.toList()
                }
            }.getOrDefault(emptyList())
        }
    }

    var selectedEntry by remember { mutableStateOf<LicenseEntry?>(null) }

    if (selectedEntry != null) {
        BackHandler { selectedEntry = null }
        val activeEntry = selectedEntry!!
        val textContent by produceState(initialValue = "Loading license...", activeEntry) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.applicationContext.assets.open("licenses/${activeEntry.fileName}").bufferedReader().use { it.readText() }
                }.getOrElse { "Unable to load license file." }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            SubScreenHeader(selectedEntry!!.title, "License Text", onBack = { selectedEntry = null })
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.extendedColors.cardBackground)
            ) {
                Text(
                    text = textContent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }
        }
        return
    }

    SettingsSubScreen(title = "Open-Source Licenses", subtitle = "MPVX Player (GPL v3.0), libmpv / FFmpeg & open-source notices", onBack = onBack) {
        if (licenseEntries.isEmpty()) {
            item {
                Text("License notices bundled in APK assets/licenses.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(licenseEntries, key = { it.fileName }) { entry ->
                Surface(
                    onClick = { selectedEntry = entry },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(entry.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

// Reusable UI helpers
@Composable
internal fun SettingsSubScreen(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubScreenHeader(title, subtitle, onBack, trailingAction) }
        content()
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
internal fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.extendedColors.cardBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun SwitchPreferenceRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MpvxSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SettingsSectionLabel(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                modifier = Modifier.align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun PreferenceGroupCard(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun CategoryNavigationRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun SubScreenHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Preferences", tint = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

@Composable
private fun LiquidGlassDetailScreen(onBack: () -> Unit) {
    val glassEnabled by AppSettings.isLiquidGlassEnabled.collectAsState()
    val blurRadius by AppSettings.glassBlurRadius.collectAsState()
    val frostOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val frostedSheets by AppSettings.isFrostedPlayerSheets.collectAsState()

    SettingsSubScreen(
        title = "Liquid glass surfaces",
        subtitle = "Live preview of frost, refraction, lens and rim",
        onBack = onBack
    ) {
        item {
            SettingsCard {
                Text("Live Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .then(
                                if (glassEnabled && supportsRealBlur && blurRadius > 0f) {
                                    Modifier.blur(blurRadius.dp)
                                } else {
                                    Modifier
                                }
                            )
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                )
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(width = 96.dp, height = 34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f))
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface.copy(
                            alpha = if (glassEnabled) frostOpacity.coerceIn(0.45f, 0.92f) else 0.96f
                        ),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = if (glassEnabled) 0.28f else 0.08f)),
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(62.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    if (glassEnabled) "Liquid Glass Active" else "Solid Surface Mode",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    if (supportsRealBlur) "Real backdrop blur (Android 12+)" else "Frosted tint & rim (Android < 12)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "${(frostOpacity * 100).roundToInt()}% • ${blurRadius.roundToInt()}dp",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        item {
            SettingsCard {
                SwitchPreferenceRow(
                    title = "Enable Liquid Glass",
                    subtitle = "Translucent frost, rim highlights & subtle glass tint on floating bars and player HUD",
                    checked = glassEnabled,
                    onCheckedChange = { AppSettings.setLiquidGlassEnabled(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Frost Opacity", fontWeight = FontWeight.Medium)
                    Text("${(frostOpacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = frostOpacity.coerceIn(0.45f, 0.92f),
                    onValueChange = { AppSettings.setGlassFrostOpacity(it) },
                    valueRange = 0.45f..0.92f
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Blur Radius", fontWeight = FontWeight.Medium)
                    Text("${blurRadius.roundToInt()} dp", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = blurRadius.coerceIn(0f, 32f),
                    onValueChange = { AppSettings.setGlassBlurRadius(it) },
                    valueRange = 0f..32f
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Frosted Player Sheets",
                    subtitle = "Translucent backdrop for in-player modal bottom sheets",
                    checked = frostedSheets,
                    onCheckedChange = { AppSettings.setFrostedPlayerSheets(it) }
                )
            }
        }
    }
}

@Composable
private fun SecureFolderDetailScreen(onBack: () -> Unit) {
    val vaultHidden by AppSettings.vaultEntryHidden.collectAsState()
    val vaultBiometric by AppSettings.vaultBiometricEnabled.collectAsState()
    val hasPin by AppSettings.hasCustomVaultPin.collectAsState()
    val hasDecoyPin by AppSettings.hasDecoyVaultPin.collectAsState()
    val lockedVideos by AppSettings.vaultVideoUris.collectAsState()

    SettingsSubScreen(
        title = "Secure Folder",
        subtitle = "PIN-protected space for private videos",
        onBack = onBack
    ) {
        item {
            SettingsCard {
                Text("Vault Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${lockedVideos.size} locked video${if (lockedVideos.size == 1) "" else "s"} • PIN: ${if (hasPin) "Set" else "Not configured"} • Decoy PIN: ${if (hasDecoyPin) "Active" else "Off"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Open the Vault tab (or double-tap/long-press the top logo on Home in stealth mode) to manage PIN, recovery question, and locked videos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SettingsCard {
                SwitchPreferenceRow(
                    title = "Hide Vault from Bottom Bar",
                    subtitle = "Stealth mode keeps Secure Folder hidden from navigation tabs",
                    checked = vaultHidden,
                    onCheckedChange = { AppSettings.setVaultEntryHidden(it) }
                )
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                SwitchPreferenceRow(
                    title = "Biometric Unlock",
                    subtitle = "Allow fingerprint or face unlock alongside your Privacy Vault PIN",
                    checked = vaultBiometric,
                    onCheckedChange = { AppSettings.setVaultBiometricEnabled(it) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiIntegrationDetailScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val aiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
    val aiEndpoint by AppSettings.subtitleAiEndpoint.collectAsState()
    val aiModel by AppSettings.subtitleAiModel.collectAsState()
    var aiKeyInput by remember { mutableStateOf(AppSettings.getSubtitleAiApiKey()) }
    var showKey by remember { mutableStateOf(false) }

    val providers = listOf(
        Triple("OpenCode", "https://opencode.ai/zen/v1/chat/completions", "gpt-4o-mini"),
        Triple("Groq", "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile"),
        Triple("OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini")
    )

    SettingsSubScreen(
        title = "AI Integration",
        subtitle = "AI rename, subtitle translation & speech-to-text",
        onBack = onBack
    ) {
        item { SettingsSectionLabel("AI Features") }
        item {
            SettingsCard {
                SwitchPreferenceRow(
                    title = "Enable AI Features",
                    subtitle = if (aiEnabled) "AI features are active" else "AI features are disabled",
                    checked = aiEnabled,
                    onCheckedChange = { AppSettings.setSubtitleAiEnabled(it) }
                )
            }
        }
        item { SettingsSectionLabel("Provider") }
        item {
            SettingsCard {
                Text("AI Provider", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    providers.forEach { (name, url, defaultModel) ->
                        FilterChip(
                            selected = aiEndpoint.equals(url, ignoreCase = true),
                            onClick = {
                                AppSettings.setSubtitleAiEndpoint(url)
                                AppSettings.setSubtitleAiModel(defaultModel)
                            },
                            label = { Text(name) }
                        )
                    }
                }
            }
        }
        item { SettingsSectionLabel("API Configuration") }
        item {
            SettingsCard {
                OutlinedTextField(
                    value = aiKeyInput,
                    onValueChange = {
                        aiKeyInput = it
                        AppSettings.setSubtitleAiApiKey(it)
                    },
                    label = { Text("API Key (stored encrypted)") },
                    singleLine = true,
                    visualTransformation = if (showKey) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape
                    ) {
                        Icon(
                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (showKey) "Hide Key" else "Show Key")
                    }
                    Button(
                        onClick = {
                            val ok = aiKeyInput.trim().length >= 8 && aiEndpoint.startsWith("https://")
                            Toast.makeText(
                                context,
                                if (ok) "API key format & HTTPS endpoint look valid" else "Enter a valid HTTPS endpoint and API key",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape
                    ) {
                        Text("Verify Key")
                    }
                }
            }
        }
        item { SettingsSectionLabel("Model") }
        item {
            SettingsCard {
                OutlinedTextField(
                    value = aiEndpoint,
                    onValueChange = { AppSettings.setSubtitleAiEndpoint(it) },
                    label = { Text("Chat Completions Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = { AppSettings.setSubtitleAiModel(it) },
                    label = { Text("AI Model Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun computeDirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

@Composable
internal fun SearchableLanguagePickerDialog(
    title: String,
    languages: List<Pair<String, String>>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(languages, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) languages
        else languages.filter { (code, name) ->
            name.lowercase(Locale.ROOT).contains(q) || code.lowercase(Locale.ROOT).contains(q)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search language or code (e.g. Polish, hi, bn)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.first }) { (code, name) ->
                        val isSel = selectedCode.equals(code, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { onSelect(code) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSel) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
