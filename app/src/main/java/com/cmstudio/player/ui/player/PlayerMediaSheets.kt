package com.cmstudio.player.ui.player

import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.subtitle.OnlineMediaMatch
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.OnlineSubtitleResult
import com.cmstudio.player.subtitle.OnlineSubtitleSearchOutcome
import com.cmstudio.player.ui.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Clean frosted Subtitles sheet featuring external track picker, live online search trigger,
 * embedded translation switch, P/S dual-subtitle selectors, appearance styling & sync delay.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrostedSubtitlesSheet(
    sheetState: SheetState,
    sheetColor: Color,
    accent: Color,
    onAccent: Color,
    subtitleTrackOptions: List<PlayerTrackOption>,
    subtitlesDisabled: Boolean,
    secondarySubtitleTitle: String,
    subtitleDelayMs: Int,
    subtitleFontSize: Float,
    subtitleBgOpacity: Float,
    subtitleBottomPaddingDp: Int,
    subtitleEdgeType: String,
    subtitleBold: Boolean,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onSelectSecondarySubtitleTrack: (PlayerTrackOption) -> Unit,
    onDisableSubtitles: () -> Unit,
    onRequestSubtitleFile: () -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onSubtitleDelayChange: (Int) -> Unit,
    onSubtitleSpeedChange: (Int) -> Unit,
    onRequestSecondarySubtitleFile: () -> Unit,
    onClearSecondarySubtitle: () -> Unit,
    onRequestCustomSubtitleFont: () -> Unit,
    onClearCustomSubtitleFont: () -> Unit,
    onOpenWordLookup: () -> Unit = {},
    onOpenBatchTranslateSrt: () -> Unit = {},
    onOpenVocabDeck: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0: Tracks, 1: Appearance, 2: Sync/Timing
    val translateEnabled by AppSettings.translateSubtitlesEnabled.collectAsState()
    val translateLang by AppSettings.translateSubtitlesLang.collectAsState()
    val tapLookupEnabled by AppSettings.subtitleTapLookupEnabled.collectAsState()
    val savedVocab by AppSettings.savedVocabCards.collectAsState()
    val autoDownloadSubs by AppSettings.autoDownloadOnlineSubtitles.collectAsState()
    val autoFetchStreamSubs by AppSettings.autoFetchStreamSubtitles.collectAsState()
    val onlinePreferredLang by AppSettings.onlineSubPreferredLang.collectAsState()
    val subsEnabledDefault by AppSettings.subtitlesEnabled.collectAsState()
    val preferredSubLang by AppSettings.subtitleLanguage.collectAsState()
    val subtitleColorLong by AppSettings.subtitleColor.collectAsState()
    val subtitleBgLong by AppSettings.subtitleBackground.collectAsState()
    val subtitleItalic by AppSettings.subtitleItalic.collectAsState()
    val subtitleAlign by AppSettings.subtitleAlignment.collectAsState()
    val overrideAssMode by AppSettings.subOverrideAssMode.collectAsState()
    val scaleByWindow by AppSettings.subScaleByWindow.collectAsState()

    val isLandscapeSheet = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    AdaptivePlayerSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        title = "Subtitles & CC"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isLandscapeSheet) 4.dp else 16.dp, vertical = 10.dp)
        ) {
            // Top actions row: + Add external subtitles + Search Online button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        onDismiss()
                        onRequestSubtitleFile()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add external subtitles",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = {
                        onDismiss()
                        onOpenOnlineSearch()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.18f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search Online Subtitles", tint = accent, modifier = Modifier.size(17.dp))
                        Text(
                            text = "Search",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Centered equal-width tab bar: Tracks | Style | Sync
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple(0, "Tracks", Icons.Rounded.Subtitles),
                    Triple(1, "Style", Icons.Rounded.Palette),
                    Triple(2, "Sync", Icons.Rounded.Timer)
                ).forEach { (tabIdx, tabLabel, tabIcon) ->
                    val selected = activeTab == tabIdx
                    Surface(
                        onClick = { activeTab = tabIdx },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) accent.copy(alpha = 0.24f) else Color.Transparent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tabIcon,
                                contentDescription = tabLabel,
                                tint = if (selected) accent else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (activeTab) {
                0 -> {
                    // Master Enable / Disable + Preferred & Online Search Language right inside controller
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subtitles enabled",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        MpvxSwitch(
                            checked = subsEnabledDefault && !subtitlesDisabled,
                            onCheckedChange = { enable ->
                                if (!enable) {
                                    onDisableSubtitles()
                                } else {
                                    AppSettings.setSubtitlesEnabled(true)
                                    val firstTrack = subtitleTrackOptions.firstOrNull()
                                    if (firstTrack != null) {
                                        onSelectSubtitleTrack(firstTrack.groupIndex, firstTrack.trackIndex)
                                    }
                                }
                            },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Lang:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                        (listOf("Auto" to "Auto") + OnlineSubtitleClient.TRANSLATION_LANGUAGES.map { (c, _) -> c to c.uppercase(Locale.US) }).forEach { (code, lbl) ->
                            val sel = preferredSubLang.equals(code, ignoreCase = true)
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    AppSettings.setSubtitleLanguage(code)
                                    if (code != "Auto") AppSettings.setOnlineSubPreferredLang(code)
                                },
                                label = { Text(lbl, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                )
                            )
                        }
                    }

                    // Auto-download / Auto-fetch online subtitles quick toggles
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Auto-download online subtitles",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Auto-fetch ${onlinePreferredLang.uppercase(Locale.US)} subs when missing",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        MpvxSwitch(
                            checked = autoDownloadSubs,
                            onCheckedChange = {
                                AppSettings.setAutoDownloadOnlineSubtitles(it)
                                if (it) AppSettings.setAutoFetchStreamSubtitles(true)
                            },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auto-fetch subtitles on streams",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        MpvxSwitch(
                            checked = autoFetchStreamSubs,
                            onCheckedChange = { AppSettings.setAutoFetchStreamSubtitles(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    // Translate subtitles row + quick language selector
                    val subtitleAiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
                    val subtitleAiKeyPresent by produceState(initialValue = false, translateEnabled, subtitleAiEnabled) {
                        value = if (!subtitleAiEnabled) false else withContext(Dispatchers.IO) {
                            AppSettings.getSubtitleAiApiKey().isNotBlank()
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Translate, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Translate embedded subtitles",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                                Text(
                                    text = if (subtitleAiKeyPresent) "Custom AI Model + Auto Fallback" else "Auto Multi-Provider Translation",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f)
                                )
                            }
                        }
                        MpvxSwitch(
                            checked = translateEnabled,
                            onCheckedChange = { AppSettings.setTranslateSubtitlesEnabled(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    if (translateEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OnlineSubtitleClient.TRANSLATION_LANGUAGES.forEach { (code, name) ->
                                FilterChip(
                                    selected = translateLang.equals(code, ignoreCase = true),
                                    onClick = { AppSettings.setTranslateSubtitlesLang(code) },
                                    label = { Text(name, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent,
                                        selectedLabelColor = onAccent,
                                        containerColor = Color.White.copy(alpha = 0.08f),
                                        labelColor = Color.White.copy(alpha = 0.85f)
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Interactive Word Lookup Chips",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                            Text(
                                text = "Show tappable words on screen to define & save flashcards",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                        MpvxSwitch(
                            checked = tapLookupEnabled,
                            onCheckedChange = { AppSettings.setSubtitleTapLookupEnabled(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenWordLookup() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Word Lookup", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenBatchTranslateSrt() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Translate .srt", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenVocabDeck() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cards (${savedVocab.size})", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Off row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onDisableSubtitles() }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (subtitlesDisabled) accent else Color.Transparent,
                            border = BorderStroke(1.5.dp, if (subtitlesDisabled) accent else Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier.size(20.dp)
                        ) {
                            if (subtitlesDisabled) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = onAccent, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Off", color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }

                    val embeddedTracks = subtitleTrackOptions.filter { !it.isExternal }
                    val externalTracks = subtitleTrackOptions.filter { it.isExternal }

                    if (embeddedTracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Embedded Subtitles",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        embeddedTracks.forEachIndexed { idx, sub ->
                            SubtitleDualTrackRow(
                                indexNum = idx + 1,
                                track = sub,
                                accent = accent,
                                onAccent = onAccent,
                                onSelectPrimary = { onSelectSubtitleTrack(sub.groupIndex, sub.trackIndex) },
                                onSelectSecondary = { onSelectSecondarySubtitleTrack(sub) }
                            )
                        }
                    }

                    if (externalTracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "External Subtitles",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        externalTracks.forEachIndexed { idx, sub ->
                            SubtitleDualTrackRow(
                                indexNum = idx + 1,
                                track = sub,
                                accent = accent,
                                onAccent = onAccent,
                                onSelectPrimary = { onSelectSubtitleTrack(sub.groupIndex, sub.trackIndex) },
                                onSelectSecondary = { onSelectSecondarySubtitleTrack(sub) }
                            )
                        }
                    }

                    if (subtitleTrackOptions.isEmpty()) {
                        Text(
                            text = "No embedded subtitle tracks — tap Search (🔍) above to find subtitles online.",
                            color = Color.White.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenOnlineSearch()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Search & Download Online Subtitles")
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Subtitle Timer Sync",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val delayLabel = when {
                                        subtitleDelayMs > 0 -> "+${subtitleDelayMs} ms"
                                        subtitleDelayMs < 0 -> "${subtitleDelayMs} ms"
                                        else -> "0 ms"
                                    }
                                    Text(
                                        text = delayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (subtitleDelayMs == 0) Color.White.copy(alpha = 0.72f) else accent
                                    )
                                    Text(
                                        text = "More",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { activeTab = 2 }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    "-1s" to -1000,
                                    "-250ms" to -250,
                                    "0" to 0,
                                    "+250ms" to 250,
                                    "+1s" to 1000
                                ).forEach { (chipLabel, deltaMs) ->
                                    Surface(
                                        onClick = {
                                            if (deltaMs == 0) onSubtitleDelayChange(0)
                                            else onSubtitleDelayChange(subtitleDelayMs + deltaMs)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White.copy(alpha = 0.1f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp)
                                        ) {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (deltaMs == 0) Color.White else Color.White.copy(alpha = 0.9f),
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

                1 -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Font Size", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text("${subtitleFontSize.toInt()} sp", color = accent, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = subtitleFontSize.coerceIn(12f, 44f),
                        onValueChange = { AppSettings.setSubtitleFontSize(it) },
                        valueRange = 12f..44f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Background Opacity", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text("${(subtitleBgOpacity * 100).roundToInt()}%", color = accent, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = subtitleBgOpacity.coerceIn(0f, 1f),
                        onValueChange = { AppSettings.setSubtitleBgOpacity(it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bottom Offset", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text("${subtitleBottomPaddingDp} dp", color = accent, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = subtitleBottomPaddingDp.toFloat().coerceIn(0f, 120f),
                        onValueChange = { AppSettings.setSubtitleBottomPaddingDp(it.roundToInt()) },
                        valueRange = 0f..120f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    Text("Edge Style", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("DROP_SHADOW" to "Shadow", "OUTLINE" to "Outline", "NONE" to "None", "RAISED" to "Raised").forEach { (key, label) ->
                            FilterChip(
                                selected = subtitleEdgeType == key,
                                onClick = { AppSettings.setSubtitleEdgeType(key) },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.8f)
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bold Text", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        MpvxSwitch(
                            checked = subtitleBold,
                            onCheckedChange = { AppSettings.setSubtitleBold(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Italic Text", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        MpvxSwitch(
                            checked = subtitleItalic,
                            onCheckedChange = { AppSettings.setSubtitleItalic(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Text Color", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(0xFFFFFFFFL, 0xFFFFEB3BL, 0xFF00E5FFL, 0xFF69F0AEL, 0xFFFFAB91L, 0xFFE8B5EFL).forEach { col ->
                            val selected = (subtitleColorLong and 0x00FFFFFFL) == (col and 0x00FFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.toInt()))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) accent else Color.White.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .clickable { AppSettings.setSubtitleColor(col) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Background Box Color", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(0xFF000000L, 0xFF1A1625L, 0xFF0D2137L, 0xFF2B1B17L, 0xFFFFFFFFL).forEach { col ->
                            val selected = (subtitleBgLong and 0x00FFFFFFL) == (col and 0x00FFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.toInt()))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) accent else Color.White.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        AppSettings.setSubtitleBackground(col)
                                        if (subtitleBgOpacity <= 0.01f) AppSettings.setSubtitleBgOpacity(0.55f)
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Alignment", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (key, label) ->
                            FilterChip(
                                selected = subtitleAlign.equals(key, ignoreCase = true),
                                onClick = { AppSettings.setSubtitleAlignment(key) },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.8f)
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("ASS/SSA Style Mode", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("SCALE" to "Scale", "NO" to "Original", "YES" to "Override", "FORCE" to "Force", "STRIP" to "Strip").forEach { (key, label) ->
                            FilterChip(
                                selected = overrideAssMode.equals(key, ignoreCase = true),
                                onClick = { AppSettings.setSubOverrideAssMode(key) },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.8f)
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scale by Window Size", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        MpvxSwitch(
                            checked = scaleByWindow,
                            onCheckedChange = { AppSettings.setSubScaleByWindow(it) },
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent,
                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                            uncheckedThumbColor = Color(0xFFE2E8F0),
                            uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            AppSettings.setSubtitleFontSize(22f)
                            AppSettings.setSubtitleBgOpacity(0.5f)
                            AppSettings.setSubtitleBottomPaddingDp(24)
                            AppSettings.setSubtitleEdgeType("DROP_SHADOW")
                            AppSettings.setSubtitleBold(false)
                            AppSettings.setSubtitleItalic(false)
                            AppSettings.setSubtitleColor(0xFFFFFFFFL)
                            AppSettings.setSubtitleBackground(0xFF000000L)
                            AppSettings.setSubtitleAlignment("CENTER")
                            AppSettings.setSubOverrideAssMode("SCALE")
                            AppSettings.setSubScaleByWindow(true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Subtitle Style", color = accent)
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Subtitle Sync Delay", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("${if (subtitleDelayMs >= 0) "+" else ""}${subtitleDelayMs} ms", style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DelayChip("-5s") { onSubtitleDelayChange((subtitleDelayMs - 5000).coerceIn(-60000, 60000)) }
                            DelayChip("-1s") { onSubtitleDelayChange((subtitleDelayMs - 1000).coerceIn(-60000, 60000)) }
                            DelayChip("-250ms") { onSubtitleDelayChange((subtitleDelayMs - 250).coerceIn(-60000, 60000)) }
                            DelayChip("-100ms") { onSubtitleDelayChange((subtitleDelayMs - 100).coerceIn(-60000, 60000)) }
                            DelayChip("Reset 0") { onSubtitleDelayChange(0) }
                            DelayChip("+100ms") { onSubtitleDelayChange((subtitleDelayMs + 100).coerceIn(-60000, 60000)) }
                            DelayChip("+250ms") { onSubtitleDelayChange((subtitleDelayMs + 250).coerceIn(-60000, 60000)) }
                            DelayChip("+1s") { onSubtitleDelayChange((subtitleDelayMs + 1000).coerceIn(-60000, 60000)) }
                            DelayChip("+5s") { onSubtitleDelayChange((subtitleDelayMs + 5000).coerceIn(-60000, 60000)) }
                        }
                    }

                    SubtitleAdvancedControlsSection(
                        accent = accent,
                        secondarySubtitleTitle = secondarySubtitleTitle,
                        onSubtitleDelayChange = onSubtitleDelayChange,
                        onSubtitleSpeedChange = onSubtitleSpeedChange,
                        onRequestSecondarySubtitleFile = onRequestSecondarySubtitleFile,
                        onClearSecondarySubtitle = onClearSecondarySubtitle,
                        onRequestCustomSubtitleFont = onRequestCustomSubtitleFont,
                        onClearCustomSubtitleFont = onClearCustomSubtitleFont
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SubtitleDualTrackRow(
    indexNum: Int,
    track: PlayerTrackOption,
    accent: Color,
    onAccent: Color,
    onSelectPrimary: () -> Unit,
    onSelectSecondary: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onSelectPrimary)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (track.selected) accent else Color.Transparent,
            border = BorderStroke(1.5.dp, if (track.selected) accent else Color.White.copy(alpha = 0.4f)),
            modifier = Modifier.size(20.dp)
        ) {
            if (track.selected) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = onAccent, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "#$indexNum: ${track.label}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (track.selected || track.secondarySelected) FontWeight.SemiBold else FontWeight.Normal,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        // Primary (P) & Secondary (S) dual-subtitle badges matching screenshot
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onSelectPrimary,
                shape = CircleShape,
                color = if (track.selected) Color.White else Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "P",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (track.selected) Color(0xFF0E141B) else Color.White.copy(alpha = 0.8f)
                    )
                }
            }
            Surface(
                onClick = onSelectSecondary,
                shape = CircleShape,
                color = if (track.secondarySelected) accent else Color.White.copy(alpha = 0.12f),
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "S",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (track.secondarySelected) onAccent else Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

/**
 * Dedicated Online Subtitle Search Sheet with movie/series poster identification carousel,
 * multi-language filters, live progress bar, ZIP extraction, and one-tap player attachment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSubtitleSearchSheet(
    sheetState: SheetState,
    sheetColor: Color,
    accent: Color,
    onAccent: Color,
    videoTitle: String,
    onAttachExternalSubtitleUri: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val parsedHint = remember(videoTitle) { IntroOutroManager.parseEpisodeInfo(videoTitle) }
    val onlineSubMode by AppSettings.onlineSubSearchMode.collectAsState()
    val onlineSubPreferredLang by AppSettings.onlineSubPreferredLang.collectAsState()

    var queryText by remember(videoTitle) { mutableStateOf(parsedHint.cleanTitle.ifBlank { videoTitle }) }
    var selectedLang by remember(onlineSubPreferredLang) { mutableStateOf(onlineSubPreferredLang) }
    var isSearching by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var searchSeq by remember { mutableIntStateOf(0) }
    var downloadingSubId by remember { mutableStateOf<String?>(null) }
    var outcome by remember { mutableStateOf<OnlineSubtitleSearchOutcome?>(null) }

    fun runSearch(customMedia: OnlineMediaMatch? = null) {
        if (queryText.isBlank()) return
        searchJob?.cancel()
        val mySeq = ++searchSeq
        val snapshotOutcome = outcome
        val safeMedia = if (customMedia != null && queryText.trim().equals(customMedia.title.trim(), ignoreCase = true)) {
            customMedia
        } else null
        isSearching = true
        val launched = scope.launch {
            try {
                val (subdlKey, wyzieKey) = withContext(Dispatchers.IO) {
                    AppSettings.getSubdlApiKey() to AppSettings.getWyzieApiKey()
                }
                val res = if (safeMedia != null && snapshotOutcome != null) {
                    OnlineSubtitleClient.searchForMedia(
                        media = safeMedia,
                        allMatches = snapshotOutcome.mediaMatches,
                        season = parsedHint.season,
                        episode = parsedHint.episode,
                        languageCode = selectedLang,
                        searchMode = onlineSubMode,
                        subdlApiKey = subdlKey,
                        wyzieApiKey = wyzieKey
                    )
                } else {
                    OnlineSubtitleClient.search(
                        query = queryText,
                        languageCode = selectedLang,
                        searchMode = onlineSubMode,
                        subdlApiKey = subdlKey,
                        wyzieApiKey = wyzieKey
                    )
                }
                if (searchSeq == mySeq) {
                    outcome = res
                }
            } finally {
                if (searchSeq == mySeq) {
                    isSearching = false
                }
            }
        }
        searchJob = launched
    }

    LaunchedEffect(videoTitle) {
        if (queryText.isNotBlank()) runSearch()
    }

    AdaptivePlayerSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        title = "Online Subtitle Search"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            val detectedBadge = buildString {
                append(parsedHint.cleanTitle.ifBlank { videoTitle })
                if (parsedHint.year != null) append(" (${parsedHint.year})")
                if (parsedHint.season != null && parsedHint.episode != null) {
                    append(" • S${parsedHint.season.toString().padStart(2, '0')}E${parsedHint.episode.toString().padStart(2, '0')}")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(
                    text = detectedBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = queryText,
                onValueChange = { queryText = it },
                singleLine = true,
                placeholder = { Text("Search movie or episode title...", color = Color.White.copy(alpha = 0.5f)) },
                leadingIcon = {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (queryText.isNotEmpty()) {
                            IconButton(onClick = { queryText = "" }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { runSearch() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { runSearch() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = accent, modifier = Modifier.size(20.dp))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (isSearching) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().height(2.5.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Language chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OnlineSubtitleClient.SUPPORTED_LANGUAGES.forEach { (code, label) ->
                    FilterChip(
                        selected = selectedLang.equals(code, ignoreCase = true),
                        onClick = {
                            selectedLang = code
                            AppSettings.setOnlineSubPreferredLang(code)
                            runSearch(outcome?.selectedMedia)
                        },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = onAccent,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.85f)
                        )
                    )
                }
            }

            // Poster Identification Carousel (matches Screenshot 4)
            val mediaList = outcome?.mediaMatches.orEmpty()
            if (mediaList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Found ${mediaList.size} title match(es)",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(mediaList, key = { it.id }) { media ->
                        val isChosen = outcome?.selectedMedia?.id == media.id
                        Surface(
                            onClick = { runSearch(media) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isChosen) 2.dp else 1.dp,
                                color = if (isChosen) accent else Color.White.copy(alpha = 0.14f)
                            ),
                            color = Color(0xFF151C24),
                            modifier = Modifier.width(102.dp)
                        ) {
                            Box(modifier = Modifier.aspectRatio(0.68f)) {
                                if (!media.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = media.posterUrl,
                                        contentDescription = media.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF1C2530))
                                    ) {
                                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = Color.White.copy(alpha = 0.4f))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6080B10))))
                                        .padding(6.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = media.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (media.year.isNotBlank()) {
                                            Text(
                                                text = media.year,
                                                fontSize = 10.sp,
                                                color = if (isChosen) accent else Color.White.copy(alpha = 0.75f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            val resultsList = outcome?.results.orEmpty()
            Text(
                text = if (outcome != null) "Online Results (${resultsList.size})" else "Searching providers...",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            outcome?.statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (outcome?.error != null && resultsList.isEmpty()) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.68f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                resultsList.take(30).forEach { item: OnlineSubtitleResult ->
                    Surface(
                        onClick = {
                            if (downloadingSubId == null) {
                                downloadingSubId = item.id
                                scope.launch {
                                    val dl = OnlineSubtitleClient.downloadSubtitleToCache(context, item)
                                    downloadingSubId = null
                                    dl.onSuccess { subUri ->
                                        onAttachExternalSubtitleUri(subUri)
                                        onDismiss()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            "Download failed: ${err.localizedMessage ?: "error"}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${item.languageName} • ${item.source}${if (item.isHearingImpaired) " • HI" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = item.format.uppercase(Locale.ROOT),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            if (downloadingSubId == item.id) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = "Download Subtitle", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * Clean frosted Audio Tracks sheet with external audio loader, channel/codec info,
 * volume/loudness boost slider, audio sync delay & equalizer shortcuts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrostedAudioTracksSheet(
    sheetState: SheetState,
    sheetColor: Color,
    accent: Color,
    onAccent: Color,
    audioTrackOptions: List<PlayerTrackOption>,
    channelLayoutText: String,
    loudnessBoost: Float,
    audioDelayMs: Int,
    selectedEqPreset: String,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onRequestExternalAudioFile: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onAudioDelayChange: (Int) -> Unit,
    onSelectEqPreset: (String) -> Unit,
    onOpenFullEqualizer: () -> Unit,
    onDismiss: () -> Unit
) {
    AdaptivePlayerSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        title = "Audio Tracks & Sync"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onRequestExternalAudioFile()
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add external audio track",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                if (channelLayoutText.isNotBlank()) {
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.2f)) {
                        Text(
                            text = channelLayoutText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Audio Tracks",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.72f)
                )
                if (audioTrackOptions.size > 1) {
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                        Text(
                            text = "${audioTrackOptions.size} tracks",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (audioTrackOptions.isEmpty()) {
                Text(
                    text = "No selectable audio tracks found",
                    color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
            audioTrackOptions.forEachIndexed { idx, track ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (track.selected) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (track.selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectAudioTrack(track.groupIndex, track.trackIndex) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (track.selected) accent else Color.Transparent,
                            border = BorderStroke(1.5.dp, if (track.selected) accent else Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier.size(20.dp)
                        ) {
                            if (track.selected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = onAccent, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Icon(
                            Icons.Rounded.Audiotrack,
                            contentDescription = null,
                            tint = if (track.selected) accent else if (!track.isSupported) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        val parts = track.label
                            .replace(Regex("\\s*•\\s*Needs\\s+MPV\\s*$", RegexOption.IGNORE_CASE), "")
                            .split("•")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        val primaryName = parts.firstOrNull() ?: "Track ${idx + 1}"
                        val detailLine = parts.drop(1).joinToString(" • ")
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "#${idx + 1} $primaryName",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (track.selected) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (detailLine.isNotEmpty()) {
                                Text(
                                    text = detailLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (track.selected) accent else Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (track.isExternal) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.22f)) {
                                Text(
                                    text = "EXT",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (!track.isSupported) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0x33FBBF24)) {
                                Text(
                                    text = "MPV",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFBBF24),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (loudnessBoost > 100f) "Loudness Boost" else "Master Volume",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = "${loudnessBoost.toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (loudnessBoost > 100f) Color(0xFFFF7A00) else accent
                )
            }
            val boostCapPct by AppSettings.volumeBoostCapPct.collectAsState()
            val maxVolF = boostCapPct.coerceIn(100, 200).toFloat()
            Slider(
                value = loudnessBoost.coerceIn(0f, maxVolF),
                onValueChange = onVolumeChange,
                valueRange = 0f..maxVolF,
                colors = SliderDefaults.colors(
                    thumbColor = if (loudnessBoost > 100f) Color(0xFFFF7A00) else accent,
                    activeTrackColor = if (loudnessBoost > 100f) Color(0xFFFF7A00) else accent
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Audio Sync Delay", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("${audioDelayMs} ms", style = MaterialTheme.typography.bodySmall, color = accent)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DelayChip("-100ms") { onAudioDelayChange((audioDelayMs - 100).coerceIn(-5000, 5000)) }
                    DelayChip("0") { onAudioDelayChange(0) }
                    DelayChip("+100ms") { onAudioDelayChange((audioDelayMs + 100).coerceIn(-5000, 5000)) }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Equalizer Presets", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Flat", "Cinema", "Bass Boost", "Vocal Clarifier", "Rock").forEach { preset ->
                    FilterChip(
                        selected = selectedEqPreset == preset,
                        onClick = { onSelectEqPreset(preset) },
                        label = { Text(preset, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = onAccent,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.85f)
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenFullEqualizer()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open 5-Band Equalizer & Channels")
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

/**
 * Frosted translucent Material You "More" sheet matching the clean light-frosted player aesthetic:
 * top quick actions, highlighted Engine card, "Default statistics page" chips (Off..Page 6 + Controls...),
 * and a collapsible Player Tools hub below.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FrostedMoreToolsSheet(
    sheetState: SheetState,
    sheetColor: Color,
    accent: Color,
    onAccent: Color,
    activeEngine: String,
    activeDecoderName: String,
    statsPage: Int,
    sleepTimerRemainingMs: Long,
    sleepTimerUntilEnd: Boolean,
    selectedEqPreset: String,
    chaptersCount: Int,
    currentChapterTitle: String?,
    videoTracksCount: Int,
    customSkipSec: Int,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    isShuffleEnabled: Boolean,
    ambientEnabled: Boolean,
    bgPlaybackEnabled: Boolean,
    abLoopActive: Boolean,
    zoomScale: Float,
    queueSize: Int,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenEngineSheet: () -> Unit,
    onOpenEdgeDrawer: () -> Unit,
    onOpenOnlineSubs: () -> Unit,
    onSelectStatsPage: (Int) -> Unit,
    onOpenChapters: () -> Unit,
    onOpenQuality: () -> Unit,
    onCustomSkip: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleAmbientMode: () -> Unit,
    onToggleBackgroundPlayback: () -> Unit,
    onOpenFrameNav: () -> Unit,
    onOpenAbLoop: () -> Unit,
    onOpenZoom: () -> Unit,
    onOpenCodecInspector: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenVideoFilters: () -> Unit = {},
    onOpenShaders: () -> Unit = onOpenEngineSheet,
    onOpenControlsSheet: () -> Unit = onOpenEdgeDrawer,
    onOpenSyncplay: () -> Unit = {},
    onOpenCast: () -> Unit = {},
    onDownloadStream: () -> Unit = {},
    showTorrentSettings: Boolean = false,
    onOpenTorrentSettings: () -> Unit = {},
    decoderBadgeLabel: String = "",
    onDismiss: () -> Unit
) {
    val isMpv = activeEngine.equals("MPV", ignoreCase = true)
    val modalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val frostedContainer = Color(0xBAE8E2EF)
    val frostedCardColor = Color(0xEFF5EFFA)
    val darkText = Color(0xFF1C1B1F)
    val mutedText = Color(0xFF2B2831)
    val primaryTint = Color(0xFF6750A4)
    val selectedChipBg = Color(0xFFF3EDF7)
    val selectedChipText = Color(0xFF1C1B1F)
    var showMoreTools by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalSheetState,
        containerColor = frostedContainer,
        contentColor = darkText,
        scrimColor = Color.Black.copy(alpha = 0.24f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Top header row: "More" on left + quick action pills on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "More",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = darkText
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val sleepLabel = when {
                        sleepTimerRemainingMs > 0L -> formatDuration(sleepTimerRemainingMs)
                        sleepTimerUntilEnd -> "End"
                        else -> "Sleep timer"
                    }
                    QuickHeaderAction(Icons.Rounded.Timer, sleepLabel, primaryTint, darkText) {
                        onDismiss(); onOpenSleepTimer()
                    }
                    QuickHeaderAction(Icons.Rounded.GraphicEq, "Equalizer", primaryTint, darkText) {
                        onDismiss(); onOpenEqualizer()
                    }
                    QuickHeaderAction(Icons.Rounded.Tune, "Filters", primaryTint, darkText) {
                        onDismiss(); onOpenVideoFilters()
                    }
                    QuickHeaderAction(Icons.Rounded.Code, "Shaders", primaryTint, darkText) {
                        onDismiss(); onOpenShaders()
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Highlighted Engine pill card (tappable -> Engine & Decoder sheet)
            Surface(
                onClick = { onDismiss(); onOpenEngineSheet() },
                shape = RoundedCornerShape(18.dp),
                color = frostedCardColor,
                border = BorderStroke(1.dp, primaryTint.copy(alpha = 0.28f)),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isMpv) "Engine: MPV" else "Engine: Native",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = darkText
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isMpv) {
                                "Output: MPV renderer${if (activeDecoderName.isNotBlank()) " • $activeDecoderName" else ""}"
                            } else {
                                "Output: Media3 ExoPlayer${if (activeDecoderName.isNotBlank()) " • $activeDecoderName" else ""}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = selectedChipBg,
                        border = BorderStroke(1.dp, primaryTint.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = decoderBadgeLabel.ifBlank { if (isMpv) "MPV" else "Native" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = selectedChipText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Statistics HUD Overlay",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = primaryTint
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statsOptions = listOf(
                    0 to "Off",
                    1 to "1 • Playback",
                    2 to "2 • Timing",
                    3 to "3 • Cache",
                    4 to "4 • Render",
                    5 to "5 • System"
                )
                statsOptions.forEach { (idx, label) ->
                    val selected = statsPage == idx
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectStatsPage(idx) },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedChipBg,
                            selectedLabelColor = selectedChipText,
                            containerColor = Color.White.copy(alpha = 0.22f),
                            labelColor = darkText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color.White.copy(alpha = 0.55f),
                            selectedBorderColor = selectedChipBg
                        )
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        onDismiss()
                        onOpenControlsSheet()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = primaryTint,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Controls...",
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTint
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.White.copy(alpha = 0.65f),
                        labelColor = primaryTint
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = primaryTint.copy(alpha = 0.35f)
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = primaryTint.copy(alpha = 0.16f))

            // Collapsible Player Tools section keeping queue, chapters, quality, A-B loop, mirror, etc. cleanly accessible
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showMoreTools = !showMoreTools }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Player Tools & Actions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = darkText
                    )
                    Text(
                        text = "Queue, Chapters, Quality, A-B Loop, Mirror, Ambient, SyncPlay",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (showMoreTools) androidx.compose.material.icons.Icons.Rounded.ExpandLess else androidx.compose.material.icons.Icons.Rounded.ExpandMore,
                    contentDescription = if (showMoreTools) "Collapse tools" else "Expand tools",
                    tint = primaryTint
                )
            }

            if (showMoreTools) {
                Spacer(modifier = Modifier.height(6.dp))
                val quickToolItems = buildList {
                    add(Triple(Icons.Rounded.Bookmarks, "Chapters ($chaptersCount)") { onDismiss(); onOpenChapters() })
                    add(Triple(Icons.Rounded.HighQuality, if (videoTracksCount > 1) "Quality ($videoTracksCount)" else "Quality") { onDismiss(); onOpenQuality() })
                    if (queueSize > 1) {
                        add(Triple(Icons.AutoMirrored.Rounded.QueueMusic, "Queue ($queueSize)") { onDismiss(); onOpenQueue() })
                    }
                    add(Triple(Icons.Rounded.Loop, if (abLoopActive) "A-B Loop • ON" else "A-B Loop") { onDismiss(); onOpenAbLoop() })
                    add(Triple(Icons.Rounded.FastForward, "Skip +${customSkipSec}s") { onDismiss(); onCustomSkip() })
                    add(Triple(Icons.Rounded.Flip, if (isMirrored) "Mirror • ON" else "Mirror") { onToggleMirror(); onDismiss() })
                    add(Triple(Icons.Rounded.FlipCameraAndroid, if (isFlippedVertical) "Flip V • ON" else "Flip Vertical") { onToggleVerticalFlip(); onDismiss() })
                    add(Triple(Icons.Rounded.Shuffle, if (isShuffleEnabled) "Shuffle • ON" else "Shuffle") { onToggleShuffle(); onDismiss() })
                    add(Triple(Icons.Rounded.AutoAwesome, if (ambientEnabled) "Ambient • ON" else "Ambient Glow") { onToggleAmbientMode(); onDismiss() })
                    add(Triple(Icons.Rounded.Headphones, if (bgPlaybackEnabled) "Bg Play • ON" else "Bg Audio") { onToggleBackgroundPlayback(); onDismiss() })
                    add(Triple(Icons.Rounded.SlowMotionVideo, "Frame Step") { onDismiss(); onOpenFrameNav() })
                    add(Triple(Icons.Rounded.ZoomIn, "Zoom (${(zoomScale * 100).roundToInt()}%)") { onDismiss(); onOpenZoom() })
                    add(Triple(Icons.Rounded.Download, "Online Subs") { onDismiss(); onOpenOnlineSubs() })
                    add(Triple(Icons.Rounded.Download, "Download") { onDismiss(); onDownloadStream() })
                    add(Triple(Icons.Rounded.DeveloperBoard, "Telemetry") { onDismiss(); onOpenCodecInspector() })
                    add(Triple(Icons.Rounded.Code, "SyncPlay") { onDismiss(); onOpenSyncplay() })
                    add(Triple(Icons.Rounded.Cast, "Cast / TV") { onDismiss(); onOpenCast() })
                    if (showTorrentSettings) {
                        add(Triple(Icons.Rounded.Tune, "Torrent Settings") { onDismiss(); onOpenTorrentSettings() })
                    }
                    add(Triple(Icons.Rounded.Tune, "Tools Grid") { onDismiss(); onOpenEdgeDrawer() })
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickToolItems.chunked(3).forEach { rowTools ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTools.forEach { (icon, title, onClick) ->
                                val active = title.contains("• ON")
                                Surface(
                                    onClick = onClick,
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) selectedChipBg else Color.White.copy(alpha = 0.42f),
                                    border = BorderStroke(
                                        width = if (active) 1.2.dp else 0.8.dp,
                                        color = if (active) primaryTint else Color.White.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(66.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = title,
                                            tint = if (active) primaryTint else darkText,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 11.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (active) primaryTint else darkText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowTools.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun QuickHeaderAction(
    icon: ImageVector,
    label: String,
    iconTint: Color = Color(0xFF6750A4),
    labelColor: Color = Color(0xFF1C1B1F),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun FrostedToolRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    iconBg: Color,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = iconBg,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = titleColor)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Live floating Statistics HUD Overlay controlled via "Default statistics page" (Off / Page 1..5),
 * displaying live Fresh/Redraw pass timing, VSync jitter, cache, and frame drops.
 */
@Composable
fun LiveStatsHudOverlayCard(
    page: Int,
    activeEngine: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    codecName: String,
    resolutionText: String,
    hdrFormatText: String,
    bitrateText: String,
    detectedFps: Float,
    droppedFrames: Int,
    channelLayoutText: String,
    currentSpeed: Float,
    audioDelayMs: Int,
    subtitleDelayMs: Int,
    currentPositionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    aspectRatioMode: String,
    orientationMode: String,
    audioTracksCount: Int,
    subtitleTracksCount: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    videoTracksCount: Int = 1,
    voLabel: String = "",
    aoLabel: String = "AudioTrack",
    debandingMode: String = "NONE",
    anime4kMode: String = "OFF",
    liveStats: com.cmstudio.player.engine.MpvLiveStatsSnapshot = com.cmstudio.player.engine.MpvLiveStatsSnapshot(),
    onSelectPage: (Int) -> Unit = {},
    onCloseStats: () -> Unit = {}
) {
    val context = LocalContext.current
    val resolvedVo = voLabel.ifBlank {
        if (activeEngine.equals("MPV", ignoreCase = true)) "gpu / libmpv" else "SurfaceView / Media3"
    }
    val effectivePage = page.coerceIn(1, 5)
    val pageTitle = when (effectivePage) {
        1 -> "Page 1 • Playback"
        2 -> "Page 2 • Frame Timing"
        3 -> "Page 3 • Cache & IO"
        4 -> "Page 4 • Shaders & Render"
        else -> "Page 5 • Streams & System"
    }

    fun formatUsMs(us: Long): String = String.format(Locale.US, "%.2f ms", us / 1000.0)
    fun formatBytesShort(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }

    val rows: List<Pair<String, String>> = when (effectivePage) {
        1 -> {
            val effFps = if (liveStats.estimatedVfFps > 1f) liveStats.estimatedVfFps else detectedFps
            val dispHz = if (liveStats.displayFps > 1f) "${String.format(Locale.US, "%.2f", liveStats.displayFps)} Hz" else "Auto Hz"
            val vidPix = buildString {
                append(resolutionText.ifBlank { "Auto" })
                append(" • ").append(codecName.ifBlank { "Video" })
                if (liveStats.bitDepth > 0) append(" ${liveStats.bitDepth}-bit")
                if (liveStats.pixelFormat.isNotBlank()) append(" (${liveStats.pixelFormat})")
            }
            val voDrops = maxOf(liveStats.voDroppedFrames, droppedFrames.toLong())
            listOf(
                "Engine" to "$activeEngine (${if (isHwDecoder) "HW" else "SW"}) • ${activeDecoderName.ifBlank { codecName }}",
                "Video Out" to resolvedVo,
                "Video" to vidPix,
                "Color / Rate" to "$hdrFormatText • ${bitrateText.ifBlank { "VBR" }}",
                "FPS / Display" to "${if (effFps > 1f) String.format(Locale.US, "%.2f fps", effFps) else "Auto"} @ $dispHz",
                "Dropped" to "VO: $voDrops • Dec: ${liveStats.decoderDroppedFrames}",
                "Audio" to "$channelLayoutText${if (liveStats.audioSampleRateHz > 0) " • ${liveStats.audioSampleRateHz / 1000} kHz" else ""} • AO: ${liveStats.aoName.ifBlank { aoLabel }}"
            )
        }
        2 -> {
            val effFps = if (liveStats.estimatedVfFps > 1f) liveStats.estimatedVfFps else detectedFps
            val freshStr = if (liveStats.freshPassAvgUs > 0L) {
                "${formatUsMs(liveStats.freshPassAvgUs)} (peak ${formatUsMs(liveStats.freshPassPeakUs)})"
            } else {
                if (activeEngine.equals("MPV", ignoreCase = true)) "Waiting frame…" else "Platform Surface"
            }
            val redrawStr = if (liveStats.redrawPassAvgUs > 0L) {
                "${formatUsMs(liveStats.redrawPassAvgUs)} (peak ${formatUsMs(liveStats.redrawPassPeakUs)})"
            } else "0.00 ms"
            val voDrops = maxOf(liveStats.voDroppedFrames, droppedFrames.toLong())
            val list = mutableListOf(
                "Fresh Pass" to freshStr,
                "Redraw Pass" to redrawStr,
                "Display / VF" to "${if (liveStats.displayFps > 1f) String.format(Locale.US, "%.2f Hz", liveStats.displayFps) else "--"} / ${if (effFps > 1f) String.format(Locale.US, "%.2f fps", effFps) else "--"}",
                "VSync Jitter" to String.format(Locale.US, "±%.3f ms", liveStats.vsyncJitter * 1000.0),
                "A/V Sync" to String.format(Locale.US, "%+.1f ms • Speed %.2fx", liveStats.avSyncMs, currentSpeed),
                "Timing" to "Mistimed: ${liveStats.mistimedFrames} • Delayed: ${liveStats.delayedFrames} • Drop: $voDrops"
            )
            if (liveStats.passNames.isNotEmpty()) {
                list += "Passes" to liveStats.passNames.take(2).joinToString(" | ")
            }
            list
        }
        3 -> {
            val cacheAheadSec = if (liveStats.cacheSeconds > 0f) liveStats.cacheSeconds else ((bufferedPositionMs - currentPositionMs).coerceAtLeast(0L) / 1000f)
            listOf(
                "Timeline" to "${formatDuration(currentPositionMs)} / ${formatDuration(durationMs)}",
                "Cache Ahead" to "${String.format(Locale.US, "%.1f", cacheAheadSec)} s",
                "Demuxer Cache" to if (liveStats.cacheBytes > 0L) formatBytesShort(liveStats.cacheBytes) else "Adaptive",
                "Speed" to String.format(Locale.US, "%.2fx", currentSpeed),
                "Sync Delay" to "Audio: ${audioDelayMs} ms • Sub: ${subtitleDelayMs} ms"
            )
        }
        4 -> listOf(
            "VO Pipeline" to resolvedVo,
            "Decoder" to "${activeDecoderName.ifBlank { if (isHwDecoder) "HW" else "SW" }} (${if (isHwDecoder) "HW" else "SW"})",
            "Anime4K" to anime4kMode,
            "Debanding" to debandingMode,
            "HDR / PixFmt" to "$hdrFormatText${if (liveStats.pixelFormat.isNotBlank()) " • ${liveStats.pixelFormat}" else ""}",
            "Geometry" to "Aspect: $aspectRatioMode • Orient: $orientationMode"
        )
        else -> {
            val deviceHealth by produceState(initialValue = Pair<Int?, String>(null, "Normal"), context) {
                while (true) {
                    val bm = context.getSystemService(android.content.Context.BATTERY_SERVICE) as? android.os.BatteryManager
                    val pct = runCatching {
                        bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100)
                    }.getOrNull()
                    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                    val th = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        when (pm?.currentThermalStatus ?: 0) {
                            0 -> "Normal"
                            1 -> "Light"
                            2 -> "Moderate"
                            3 -> "Severe"
                            4 -> "Critical"
                            else -> "Throttled"
                        }
                    } else "Normal"
                    value = pct to th
                    kotlinx.coroutines.delay(5_000L)
                }
            }
            val batteryPct = deviceHealth.first
            val thermalText = deviceHealth.second
            val rt = Runtime.getRuntime()
            val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
            val maxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(usedMb)
            listOf(
                "Tracks" to "Video: $videoTracksCount • Audio: $audioTracksCount • Sub: $subtitleTracksCount",
                "Codec" to "$codecName (${resolutionText.ifBlank { "Auto" }})",
                "Battery" to "${batteryPct?.let { "$it%" } ?: "--"} • Thermal: $thermalText",
                "Memory" to "$usedMb MB / $maxMb MB",
                "Arch ABI" to (android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64")
            )
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xC4090D14), RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
            .widthIn(min = 240.dp, max = 335.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pageTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (1..5).forEach { p ->
                        val active = p == effectivePage
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) accent else Color.White.copy(alpha = 0.12f))
                                .clickable { onSelectPage(p) }
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$p",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onCloseStats)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "×",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.64f),
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = value,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

enum class VideoFilterPreset(
    val title: String,
    val description: String,
    val brightness: Int,
    val saturation: Int,
    val contrast: Int,
    val gamma: Int,
    val hue: Int,
    val sharpness: Int
) {
    NONE("None", "Default neutral calibration", 0, 0, 0, 0, 0, 0),
    SMART_CLARITY("Smart Clarity", "Balanced crisp detail, contrast & natural vibrance (Exo & MPV)", 3, 12, 14, 2, 0, 2),
    LOW_LIGHT("Low-Light Boost", "Lifts shadows & midtones for dark night scenes", 12, 6, 6, 14, 0, 1),
    VIVID("Vivid", "Enhanced colors with punchy contrast", 5, 25, 15, 0, 0, 1),
    WARM_TONE("Warm Tone", "Golden warmth with soft highlights", 5, 10, 5, 5, 15, 0),
    COOL_TONE("Cool Tone", "Crisp cool color balance", 0, 5, 10, 0, -15, 0),
    SOFT_PASTEL("Soft Pastel", "Gentle muted highlights for bright rooms", 10, -15, -10, 5, 0, 0),
    CINEMATIC("Cinematic", "Film-like contrast & subtle warm grading", -5, -10, 20, -5, 5, 0),
    DRAMATIC("Dramatic", "High-contrast theatrical grading", -10, 15, 30, -10, 0, 1),
    NIGHT_MODE("Night", "Reduced brightness for dark environments", -20, -5, 5, -10, 0, 0),
    NOSTALGIC("Vintage", "Retro warm film curve", 5, -20, 10, 0, 20, 0),
    GHIBLI_STYLE("Anime Soft", "Dreamy saturated anime palette", 8, 15, -5, 5, 5, 0),
    NEON_POP("Neon Pop", "High-saturation cyberpunk vibrance", 5, 40, 20, 0, 0, 1),
    DEEP_BLACK("OLED Black", "Deep crushed blacks for OLED screens", -15, 5, 25, -15, 0, 0)
}

/**
 * Real-time Video Filters, Filter Presets & Deband calibration panel.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoFiltersBottomSheet(
    sheetColor: Color,
    accent: Color,
    contrast: Int,
    brightness: Int,
    saturation: Int,
    gamma: Int,
    hue: Int,
    sharpness: Int = 0,
    debandMode: String = "NONE",
    debandIterations: Int = 1,
    debandThreshold: Int = 48,
    debandRange: Int = 16,
    debandGrain: Int = 32,
    onFilterChange: (String, Int) -> Unit,
    onApplyPreset: (VideoFilterPreset) -> Unit = {},
    onDebandModeChange: (String) -> Unit = {},
    onDebandParamChange: (iterations: Int, threshold: Int, range: Int, grain: Int) -> Unit = { _, _, _, _ -> },
    onResetFilters: () -> Unit,
    selectedEqPreset: String = "Flat",
    nightModeCompressor: Boolean = false,
    volumeNormalization: Boolean = false,
    onApplyAudioEnhancement: (eqPreset: String, nightCompressor: Boolean, normalize: Boolean) -> Unit = { _, _, _ -> },
    onOpenFullEqualizer: () -> Unit = {},
    onOpenAdvancedShaders: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val matchingPreset = remember(contrast, brightness, saturation, gamma, hue, sharpness) {
        VideoFilterPreset.entries.firstOrNull { p ->
            p.brightness == brightness &&
                p.saturation == saturation &&
                p.contrast == contrast &&
                p.gamma == gamma &&
                p.hue == hue &&
                p.sharpness == sharpness
        }
    }

    AdaptivePlayerSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        title = "Video & Audio Enhancement"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Smart Video Enhancement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                androidx.compose.material3.TextButton(onClick = onResetFilters) {
                    Text("Reset All", color = accent)
                }
            }
            Text("Real-time on-device GPU color, sharpening & deband (ExoPlayer & MPV)", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))

            Spacer(modifier = Modifier.height(14.dp))
            Text("Quick Presets", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VideoFilterPreset.entries.forEach { preset ->
                    val selected = matchingPreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(preset.title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.24f),
                            selectedLabelColor = accent,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.85f)
                        )
                    )
                }
            }
            matchingPreset?.let { preset ->
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            FilterSliderRow(label = "Contrast", value = contrast, range = -100f..100f, accent = accent) {
                onFilterChange("contrast", it)
            }
            FilterSliderRow(label = "Brightness", value = brightness, range = -100f..100f, accent = accent) {
                onFilterChange("brightness", it)
            }
            FilterSliderRow(label = "Saturation", value = saturation, range = -100f..100f, accent = accent) {
                onFilterChange("saturation", it)
            }
            FilterSliderRow(label = "Gamma", value = gamma, range = -100f..100f, accent = accent) {
                onFilterChange("gamma", it)
            }
            FilterSliderRow(label = "Hue", value = hue, range = -100f..100f, accent = accent) {
                onFilterChange("hue", it)
            }
            FilterSliderRow(label = "Sharpness", value = sharpness, range = -5f..5f, accent = accent) {
                onFilterChange("sharpen", it)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Debanding", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Eliminates color banding in anime & compressed video", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("NONE" to "Off", "CPU" to "CPU", "GPU" to "GPU").forEach { (modeKey, modeLabel) ->
                    val selected = debandMode.equals(modeKey, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onDebandModeChange(modeKey) }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = modeLabel,
                                color = if (selected) accent else Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            if (debandMode.equals("GPU", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(10.dp))
                FilterSliderRow(label = "Iterations", value = debandIterations, range = 1f..4f, accent = accent) {
                    onDebandParamChange(it, debandThreshold, debandRange, debandGrain)
                }
                FilterSliderRow(label = "Threshold", value = debandThreshold, range = 0f..256f, accent = accent) {
                    onDebandParamChange(debandIterations, it, debandRange, debandGrain)
                }
                FilterSliderRow(label = "Range", value = debandRange, range = 1f..64f, accent = accent) {
                    onDebandParamChange(debandIterations, debandThreshold, it, debandGrain)
                }
                FilterSliderRow(label = "Grain", value = debandGrain, range = 0f..256f, accent = accent) {
                    onDebandParamChange(debandIterations, debandThreshold, debandRange, it)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Smart Audio Enhancement", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("One-tap DSP presets for dialogue, bass & night listening", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("Voice Clarity", "Voice Boost", false to true),
                    Triple("Cinema Bass", "Cinema", false to false),
                    Triple("Night Mode", "Vocal Clarifier", true to true),
                    Triple("Studio Crisp", "Treble Boost", false to false),
                    Triple("Flat", "Flat", false to false)
                ).forEach { (label, eqKey, flags) ->
                    val (wantNight, wantNorm) = flags
                    val selected = selectedEqPreset.equals(eqKey, ignoreCase = true) &&
                        nightModeCompressor == wantNight &&
                        volumeNormalization == wantNorm
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyAudioEnhancement(eqKey, wantNight, wantNorm) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.24f),
                            selectedLabelColor = accent,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.85f)
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenFullEqualizer()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Equalizer",
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenAdvancedShaders()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Anime4K Shaders",
                        color = accent,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FilterSliderRow(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
            Text(if (value > 0) "+$value" else "$value", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = accent)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(kotlin.math.round(it).toInt()) },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
