package com.cmstudio.player.ui.theme

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.ui.AppSettings
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive phone mockup & accent color overview card.
 * Shows live Theme Preset, Dark/AMOLED surface, Primary & Secondary Accents, and Glass surface.
 */
@Composable
fun StaticThemePhonePreviewCard(
    currentPreset: ThemePreset,
    darkMode: String,
    isAmoled: Boolean,
    glassEffect: Boolean,
    useSystemFont: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val fontFamily = if (useSystemFont) FontFamily.SansSerif else MaterialTheme.typography.bodyMedium.fontFamily
    val modeLabel = when (darkMode.uppercase(Locale.ROOT)) {
        "DARK" -> if (isAmoled) "AMOLED Black" else "Dark"
        "LIGHT" -> "Light"
        else -> if (isAmoled) "System (AMOLED)" else "System"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Smartphone Frame Mockup
        Box(
            modifier = Modifier
                .width(196.dp)
                .height(332.dp)
                .shadow(14.dp, RoundedCornerShape(30.dp))
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFF151821))
                .border(3.dp, Color(0xFF343A4A), RoundedCornerShape(30.dp))
                .padding(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.background)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Phone status bar + punch-hole camera
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "12:41",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            color = scheme.onBackground.copy(alpha = 0.78f)
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0C10))
                        )
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(scheme.primary.copy(alpha = 0.85f))
                        )
                    }

                    // Mini app header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "MPVX",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = fontFamily,
                                color = scheme.onBackground
                            )
                            Text(
                                text = currentPreset.displayName,
                                fontSize = 8.sp,
                                fontFamily = fontFamily,
                                color = scheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(scheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = scheme.onSecondaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    // Featured Accent Palette Banner inside Mockup
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (glassEffect) scheme.primaryContainer.copy(alpha = 0.72f) else scheme.primaryContainer,
                        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Theme Preview",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = fontFamily,
                                    color = scheme.onPrimaryContainer
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(scheme.primary)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = modeLabel,
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onPrimary
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.weight(1f).height(6.dp).clip(CircleShape).background(scheme.primary))
                                Box(modifier = Modifier.weight(0.7f).height(6.dp).clip(CircleShape).background(scheme.secondary))
                                Box(modifier = Modifier.weight(0.5f).height(6.dp).clip(CircleShape).background(scheme.tertiary))
                            }
                        }
                    }

                    // Folder rows preview
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Anime" to "14 videos", "Movies" to "28 videos").forEachIndexed { idx, (folder, sub) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (glassEffect) scheme.surfaceContainerHigh.copy(alpha = 0.75f) else scheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (idx == 0) scheme.primary.copy(alpha = 0.18f) else scheme.secondary.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = if (idx == 0) scheme.primary else scheme.secondary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, color = scheme.onSurface)
                                        Text(sub, fontSize = 7.5.sp, fontFamily = fontFamily, color = scheme.onSurfaceVariant)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(scheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(10.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Quick Play FAB + Floating M3 Pill Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (glassEffect) scheme.surfaceContainerHigh.copy(alpha = 0.82f) else scheme.surfaceContainerHigh,
                        border = BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(scheme.primaryContainer)
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Icon(Icons.Rounded.Home, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(11.dp))
                            }
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(11.dp))
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(scheme.secondary))
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(scheme.tertiary))
                        }
                    }
                }
            }
        }

        // Accent Color Overview Grid
        Text(
            text = "Accent Color Overview",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val overviewTokens = listOf(
                Triple("Primary", scheme.primary, scheme.onPrimary),
                Triple("Secondary", scheme.secondary, scheme.onSecondary),
                Triple("Tertiary", scheme.tertiary, scheme.onTertiary),
                Triple("Container", scheme.primaryContainer, scheme.onPrimaryContainer),
                Triple("Surface", scheme.surfaceContainerHigh, scheme.onSurface)
            )
            items(overviewTokens) { (name, fill, textColor) ->
                val hex = String.format(Locale.US, "#%06X", fill.toArgb() and 0xFFFFFF)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = fill,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = textColor)
                        Text(hex, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = textColor.copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

/**
 * 3-way Dark Mode selector (`System` | `Dark` | `Light`) triggering circular radial reveal.
 */
@Composable
fun DarkModeSegmentedRow(
    currentMode: String,
    onModeSelected: (String, Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        Triple("SYSTEM", "System", Icons.Rounded.SettingsBrightness),
        Triple("DARK", "Dark", Icons.Rounded.DarkMode),
        Triple("LIGHT", "Light", Icons.Rounded.LightMode)
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label, icon) ->
            val selected = currentMode.equals(key, ignoreCase = true)
            var origin by remember { mutableStateOf(Offset.Zero) }
            Surface(
                shape = AppShapeScale.large,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords -> origin = coords.boundsInWindow().center }
                    .clip(AppShapeScale.large)
                    .pointerInput(key) {
                        detectTapGestures { local ->
                            onModeSelected(key, origin)
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Horizontal `90x140dp` mini-UI theme preview carousel.
 * Favorites bubble to the front; tapping any card emits global window coordinates for the reveal animation.
 */
@Composable
fun ThemePreviewCarousel(
    currentPreset: ThemePreset,
    darkMode: String,
    isAmoled: Boolean,
    favoritePresets: Set<String>,
    onToggleFavorite: (ThemePreset) -> Unit,
    onSelectTheme: (ThemePreset, Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val systemDark = isSystemInDarkTheme()
    val previewDark = when (darkMode.uppercase()) {
        "DARK" -> true
        "LIGHT" -> false
        else -> systemDark
    }
    val orderedPresets = remember(favoritePresets) {
        val favs = ThemePreset.entries.filter { it.name in favoritePresets }
        val rest = ThemePreset.entries.filterNot { it.name in favoritePresets }
        favs + rest
    }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        val idx = orderedPresets.indexOf(currentPreset)
        if (idx > 1) listState.animateScrollToItem(idx - 1)
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(orderedPresets, key = { it.name }) { preset ->
            MiniThemePreviewCard(
                preset = preset,
                isSelected = preset == currentPreset,
                isFavorite = preset.name in favoritePresets,
                isDark = previewDark,
                isAmoled = isAmoled,
                onToggleFavorite = { onToggleFavorite(preset) },
                onClick = { offset -> onSelectTheme(preset, offset) }
            )
        }
    }
}

@Composable
private fun MiniThemePreviewCard(
    preset: ThemePreset,
    isSelected: Boolean,
    isFavorite: Boolean,
    isDark: Boolean,
    isAmoled: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: (Offset) -> Unit
) {
    val context = LocalContext.current
    val previewScheme = remember(preset, isDark, isAmoled) {
        resolveAppColorScheme(context = context, themePreset = preset, darkTheme = isDark, isAmoled = isAmoled)
    }
    var cardTopLeft by remember { mutableStateOf(Offset.Zero) }
    val selectionColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .width(96.dp)
            .onGloballyPositioned { coords -> cardTopLeft = coords.boundsInWindow().topLeft }
            .pointerInput(preset) {
                detectTapGestures { local ->
                    onClick(cardTopLeft + local)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 90.dp, height = 140.dp)
                .shadow(
                    elevation = if (isSelected) 8.dp else 2.dp,
                    shape = AppShapeScale.large,
                    ambientColor = if (isSelected) selectionColor.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f),
                    spotColor = if (isSelected) selectionColor.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f)
                )
                .clip(AppShapeScale.large)
                .background(previewScheme.background)
                .border(
                    width = if (isSelected) 3.dp else 1.dp,
                    color = if (isSelected) selectionColor else previewScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = AppShapeScale.large
                )
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top bar preview + favorite star
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(AppShapeScale.extraSmall)
                            .background(previewScheme.surfaceVariant)
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) previewScheme.primary else previewScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onToggleFavorite)
                    )
                }

                // Middle expressiveness card: toggle + tertiary dot
                Surface(
                    shape = AppShapeScale.small,
                    color = previewScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 12.dp)
                                .clip(AppShapeScale.full)
                                .background(previewScheme.primary)
                        )
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(previewScheme.tertiary)
                        )
                    }
                }

                // Content placeholder lines
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(8.dp)
                            .clip(AppShapeScale.extraSmall)
                            .background(previewScheme.surfaceContainer)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(8.dp)
                            .clip(AppShapeScale.extraSmall)
                            .background(previewScheme.surfaceContainer)
                    )
                }

                // Bottom pill navigation mock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .clip(AppShapeScale.full)
                        .background(previewScheme.surfaceContainerHigh),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 8.dp)
                            .clip(AppShapeScale.full)
                            .background(previewScheme.primaryContainer)
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(previewScheme.secondary)
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(previewScheme.onSurfaceVariant.copy(alpha = 0.45f))
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = preset.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) selectionColor else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Interactive Photo / Video Wallpaper Customizer & Accent Color Swatch Editor.
 */
@Composable
fun CustomThemeWallpaperSection(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wallpaperUri by AppSettings.customThemeWallpaperUri.collectAsState()
    val wallpaperEnabled by AppSettings.customWallpaperEnabled.collectAsState()
    val wallpaperIsVideo by AppSettings.customThemeWallpaperIsVideo.collectAsState()
    val blurDp by AppSettings.customThemeWallpaperBlur.collectAsState()
    val brightness by AppSettings.customThemeWallpaperBrightness.collectAsState()
    val saturation by AppSettings.customThemeWallpaperSaturation.collectAsState()
    val scrimAlpha by AppSettings.customThemeWallpaperScrimAlpha.collectAsState()
    val surfaceOpacity by AppSettings.customThemeSurfaceOpacity.collectAsState()
    val customPrimary by AppSettings.customPrimaryColor.collectAsState()
    val customAccent by AppSettings.customAccentColor.collectAsState()
    val customBg by AppSettings.customBackgroundColor.collectAsState()
    val customSurface by AppSettings.customSurfaceColor.collectAsState()

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val mime = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            }
            val isVid = mime.startsWith("video/")
            val copiedPath = CustomThemeMediaHelper.copyMediaToAppStorage(context, uri, isVid)
            val target = copiedPath ?: uri.toString()
            AppSettings.setCustomThemeWallpaper(target, isVid)
            AppSettings.setCustomWallpaperEnabled(true)
            CustomThemeMediaHelper.samplePrimaryColorArgb(target, isVid)?.let { sampled ->
                AppSettings.setCustomPrimaryColor(sampled)
            }
        }
    }

    val swatches = listOf(
        null to "Preset",
        0xFF70ECE4L to "Cyan",
        0xFF3B82F6L to "Cobalt",
        0xFFA855F7L to "Violet",
        0xFFF43F5EL to "Crimson",
        0xFF10B981L to "Emerald",
        0xFFF59E0BL to "Amber"
    )
    var customColorTarget by remember { mutableStateOf<String?>(null) } // "PRIMARY" or "SECONDARY"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Primary Accent Color",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = { customColorTarget = "PRIMARY" }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Custom Color")
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(swatches) { (argb, label) ->
                val selected = customPrimary == argb
                val circleColor = if (argb != null) Color(argb) else MaterialTheme.colorScheme.primary
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(circleColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable { AppSettings.setCustomPrimaryColor(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = label,
                                tint = if (circleColor.toArgb() == Color.Black.toArgb()) Color.White else Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Custom Secondary / Surface Overrides + Live Custom Theme Preview
        val secondarySwatches = listOf(
            null to "Auto",
            0xFF38BDF8L to "Sky",
            0xFFC084FCL to "Orchid",
            0xFF34D399L to "Mint",
            0xFFFB7185L to "Rose",
            0xFFFBBF24L to "Gold"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Secondary Accent Color",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = { customColorTarget = "SECONDARY" }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Custom Secondary")
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(secondarySwatches) { (argb, label) ->
                val selected = customAccent == argb
                val circleColor = if (argb != null) Color(argb) else MaterialTheme.colorScheme.secondary
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(circleColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.2f),
                                shape = CircleShape
                            )
                            .clickable { AppSettings.setCustomAccentColor(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = label, tint = Color.Black, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                null to "Preset Surface",
                0xFF0B0E14L to "Midnight",
                0xFF14111FL to "Plum",
                0xFFF5F3FFL to "Soft Lilac"
            ).forEach { (bgVal, lbl) ->
                val active = customBg == bgVal
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.weight(1f).clickable {
                        AppSettings.setCustomBackgroundColor(bgVal)
                        AppSettings.setCustomSurfaceColor(bgVal)
                    }
                ) {
                    Text(
                        text = lbl,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Custom Theme Preview", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Contrast & surface preview updates instantaneously", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
                    Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val ctaBrush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(ctaBrush)
                    .clickable { mediaPicker.launch(arrayOf("image/*", "video/*")) }
                    .padding(vertical = 13.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (wallpaperIsVideo) Icons.Rounded.Wallpaper else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (wallpaperUri.isBlank()) "Add photo or video theme" else "Change photo or video theme",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            if (wallpaperUri.isNotBlank()) {
                IconButton(
                    onClick = {
                        AppSettings.setCustomThemeWallpaper("", false)
                        AppSettings.setCustomPrimaryColor(null)
                    }
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Remove wallpaper", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (wallpaperUri.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Custom Wallpaper", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Toggle backdrop on or off without removing it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(
                    checked = wallpaperEnabled,
                    onCheckedChange = { AppSettings.setCustomWallpaperEnabled(it) }
                )
            }
            WallpaperSliderRow("Wallpaper Blur", "${blurDp.roundToInt()} dp", blurDp, 0f..32f) {
                AppSettings.setCustomThemeWallpaperBlur(it)
            }
            WallpaperSliderRow("Brightness", "${(brightness * 100).roundToInt()}%", brightness, 0.35f..1.45f) {
                AppSettings.setCustomThemeWallpaperBrightness(it)
            }
            WallpaperSliderRow("Saturation", "${(saturation * 100).roundToInt()}%", saturation, 0f..1.8f) {
                AppSettings.setCustomThemeWallpaperSaturation(it)
            }
            WallpaperSliderRow("Scrim Darkness", "${(scrimAlpha * 100).roundToInt()}%", scrimAlpha, 0f..0.85f) {
                AppSettings.setCustomThemeWallpaperScrimAlpha(it)
            }
            WallpaperSliderRow("Panel Opacity", "${(surfaceOpacity * 100).roundToInt()}%", surfaceOpacity, 0.35f..1.0f) {
                AppSettings.setCustomThemeSurfaceOpacity(it)
            }
        }
    }

    customColorTarget?.let { target ->
        val seedArgb = if (target == "PRIMARY") {
            customPrimary ?: MaterialTheme.colorScheme.primary.toArgb().toLong()
        } else {
            customAccent ?: MaterialTheme.colorScheme.secondary.toArgb().toLong()
        }
        var red by remember(target) { mutableIntStateOf(((seedArgb shr 16) and 0xFFL).toInt()) }
        var green by remember(target) { mutableIntStateOf(((seedArgb shr 8) and 0xFFL).toInt()) }
        var blue by remember(target) { mutableIntStateOf((seedArgb and 0xFFL).toInt()) }
        val composedArgb = (0xFFL shl 24) or ((red.toLong() and 0xFFL) shl 16) or ((green.toLong() and 0xFFL) shl 8) or (blue.toLong() and 0xFFL)
        val hexLabel = String.format(Locale.US, "#%02X%02X%02X", red, green, blue)

        AlertDialog(
            onDismissRequest = { customColorTarget = null },
            title = {
                Text(
                    if (target == "PRIMARY") "Custom Primary Accent" else "Custom Secondary Accent",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(composedArgb))
                                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                        Column {
                            Text(hexLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("RGB($red, $green, $blue)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    WallpaperSliderRow("Red", "$red", red.toFloat(), 0f..255f) { red = it.roundToInt() }
                    WallpaperSliderRow("Green", "$green", green.toFloat(), 0f..255f) { green = it.roundToInt() }
                    WallpaperSliderRow("Blue", "$blue", blue.toFloat(), 0f..255f) { blue = it.roundToInt() }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (target == "PRIMARY") AppSettings.setCustomPrimaryColor(composedArgb)
                    else AppSettings.setCustomAccentColor(composedArgb)
                    customColorTarget = null
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        if (target == "PRIMARY") AppSettings.setCustomPrimaryColor(null)
                        else AppSettings.setCustomAccentColor(null)
                        customColorTarget = null
                    }) { Text("Reset") }
                    TextButton(onClick = { customColorTarget = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun WallpaperSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
