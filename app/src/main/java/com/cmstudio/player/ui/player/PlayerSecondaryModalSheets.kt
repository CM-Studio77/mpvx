package com.cmstudio.player.ui.player

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.cmstudio.player.player.LocalClipTrimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cmstudio.player.codec.CodecInspector
import com.cmstudio.player.engine.HdrToysProfile
import com.cmstudio.player.ui.AppSettings
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Frosted translucent 3-tab ("Auto | MPV | Native") Decoder, Shader, Debanding & Engine Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FrostedEngineDecoderSheet(
    visible: Boolean,
    activeEngine: String,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    decoderPriority: String,
    smoothMotionEnabled: Boolean,
    targetFps: Int,
    showActionFeedbackPills: Boolean,
    onActionFeedback: (String) -> Unit,
    onEngineSwitch: (String) -> Unit,
    onDecoderPriorityChange: (String) -> Unit,
    onToggleSmoothMotion: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val defaultEnginePref by AppSettings.defaultEngine.collectAsState()
    var selectedEngineTab by remember(visible, defaultEnginePref, activeEngine) {
        mutableStateOf(
            when {
                defaultEnginePref.equals("MPV", ignoreCase = true) -> "MPV"
                defaultEnginePref.equals("NATIVE", ignoreCase = true) -> "NATIVE"
                defaultEnginePref.equals("AUTO", ignoreCase = true) -> "AUTO"
                activeEngine.equals("MPV", ignoreCase = true) -> "MPV"
                activeEngine.equals("Native", ignoreCase = true) -> "NATIVE"
                else -> "AUTO"
            }
        )
    }
    val frostedContainer = Color(0xBAE8E2EF)
    val frostedHeaderBg = Color(0xF5F6F2FA)
    val frostedDarkText = Color(0xFF1C1B1F)
    val frostedMutedText = Color(0xFF3A3540)
    val frostedPrimary = Color(0xFF6750A4)
    val frostedSelectedBg = Color(0xFFF3EDF7)
    val engineModalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = engineModalSheetState,
        containerColor = frostedContainer,
        contentColor = frostedDarkText,
        scrimColor = Color.Black.copy(alpha = 0.24f),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        val isMpvActive = activeEngine.equals("MPV", ignoreCase = true)
        val badgeLabel = when (decoderPriority.uppercase(Locale.ROOT)) {
            "HW_ONLY" -> "HW+"
            "HW_COPY" -> "HW"
            "SW_PREFER" -> "SW"
            else -> if (activeDecoderName.isNotBlank()) (if (isHwDecoder) "HW+" else "SW") else "Auto"
        }
        val engineTabs = listOf(
            "AUTO" to "Auto",
            "MPV" to "MPV",
            "NATIVE" to "Native"
        )

        Surface(
            color = frostedHeaderBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Playback Engine & Decoders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = frostedDarkText
                        )
                        val cleanDecoder = if (activeDecoderName.isBlank() || activeDecoderName.equals("no", ignoreCase = true)) {
                            if (isMpvActive) "Software (FFmpeg)" else "Media3"
                        } else activeDecoderName
                        Text(
                            text = "${if (isMpvActive) "MPV" else "Native"} • $cleanDecoder",
                            style = MaterialTheme.typography.bodySmall,
                            color = frostedMutedText
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEADDFF),
                        border = BorderStroke(1.dp, frostedPrimary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "${if (isMpvActive) "MPV" else "EXO"} • $badgeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = frostedPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = frostedMutedText)
                    }
                }

                // Clean 3-tab bar: Auto | MPV | Native with active bottom accent underline indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    engineTabs.forEach { (tabKey, tabLabel) ->
                        val isSelectedTab = selectedEngineTab == tabKey
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                .clickable {
                                    selectedEngineTab = tabKey
                                    onEngineSwitch(tabKey)
                                    if (showActionFeedbackPills) {
                                        onActionFeedback("Engine: $tabLabel")
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tabLabel,
                                color = if (isSelectedTab) frostedPrimary else frostedMutedText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelectedTab) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(if (isSelectedTab) frostedPrimary else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = frostedPrimary.copy(alpha = 0.16f))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = when (selectedEngineTab) {
                    "MPV" -> "MPV renderer with full libmpv hardware decoding, Anime4K shaders & debanding."
                    "NATIVE" -> "Native Media3 ExoPlayer with hardware MediaCodec & low-power passthrough."
                    else -> "Smart Auto routing uses Native ExoPlayer for HDR/streams and MPV for local/anime."
                },
                style = MaterialTheme.typography.bodySmall,
                color = frostedMutedText
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Quick Render Presets",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = frostedPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            val curMpvProfile by AppSettings.mpvProfile.collectAsState()
            val curAnimeMode by AppSettings.anime4kMode.collectAsState()
            val curHdrProfile by AppSettings.hdrToysProfile.collectAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.cmstudio.player.engine.PlayerRenderPreset.entries.forEach { preset ->
                    val presetActive = curMpvProfile == preset.mpvProfile &&
                        curAnimeMode == preset.anime4kMode &&
                        curHdrProfile == preset.hdrToysProfile
                    Surface(
                        onClick = {
                            AppSettings.applyRenderPreset(preset)
                            if (showActionFeedbackPills) {
                                onActionFeedback("Preset: ${preset.label}")
                            }
                        },
                        shape = CircleShape,
                        color = if (presetActive) frostedPrimary else frostedSelectedBg,
                        border = BorderStroke(
                            1.dp,
                            if (presetActive) frostedPrimary else frostedPrimary.copy(alpha = 0.25f)
                        )
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (presetActive) Color.White else frostedDarkText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Decoder",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = frostedPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Clean radio decoder priority list
            val decoderOptions = listOf(
                "AUTO" to "Auto (auto-copy)",
                "SW_PREFER" to "SW (no)",
                "HW_COPY" to "HW (mediacodec-copy)",
                "HW_ONLY" to "HW+ (mediacodec)"
            )
            decoderOptions.forEach { (key, title) ->
                val selected = decoderPriority.equals(key, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) frostedSelectedBg.copy(alpha = 0.65f) else Color.Transparent)
                        .clickable { onDecoderPriorityChange(key) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onDecoderPriorityChange(key) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = frostedPrimary,
                            unselectedColor = frostedMutedText
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFF21005D) else frostedDarkText
                    )
                }
            }

            if (selectedEngineTab == "MPV" || (selectedEngineTab == "AUTO" && isMpvActive)) {
                val animeMode by AppSettings.anime4kMode.collectAsState()
                val animeQuality by AppSettings.anime4kQuality.collectAsState()
                val animeDarken by AppSettings.anime4kDarken.collectAsState()
                val animeThin by AppSettings.anime4kThin.collectAsState()
                val animeDeblur by AppSettings.anime4kDeblur.collectAsState()
                val hdrToysProfileId by AppSettings.hdrToysProfile.collectAsState()
                val debandMode by AppSettings.mpvDebanding.collectAsState()
                val vulkanEnabled by AppSettings.useVulkan.collectAsState()

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = frostedPrimary.copy(alpha = 0.16f))
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Anime4K Shader (MPV)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = frostedPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("OFF", "Off", "None"),
                        Triple("MODE_A", "Mode A", "Restore"),
                        Triple("MODE_B", "Mode B", "Deblur"),
                        Triple("MODE_C", "Mode C", "Denoise"),
                        Triple("MODE_AA", "Mode A+", "Restore+"),
                        Triple("MODE_BB", "Mode B+", "Deblur+"),
                        Triple("MODE_CA", "Mode C+", "Denoise+")
                    ).forEach { (k, lbl, sub) ->
                        val sel = animeMode == k
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) frostedSelectedBg else Color.White.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, if (sel) frostedPrimary else frostedPrimary.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { AppSettings.setAnime4kMode(k) }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 10.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) Color(0xFF21005D) else frostedDarkText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = sub,
                                    color = if (sel) Color(0xFF6750A4) else frostedDarkText.copy(alpha = 0.6f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                if (animeMode != "OFF") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("FAST" to "Fast", "BALANCED" to "Balanced", "HQ" to "HQ").forEach { (qKey, qLabel) ->
                            val sel = animeQuality == qKey
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) frostedSelectedBg else Color.White.copy(alpha = 0.52f),
                                border = BorderStroke(1.dp, if (sel) frostedPrimary else frostedPrimary.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { AppSettings.setAnime4kQuality(qKey) }
                            ) {
                                Text(
                                    text = qLabel,
                                    color = if (sel) Color(0xFF21005D) else frostedDarkText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple("Darken", animeDarken) { v: Boolean -> AppSettings.setAnime4kDarken(v) },
                            Triple("Thin", animeThin) { v: Boolean -> AppSettings.setAnime4kThin(v) },
                            Triple("Deblur", animeDeblur) { v: Boolean -> AppSettings.setAnime4kDeblur(v) }
                        ).forEach { (lbl, enabled, onToggle) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (enabled) frostedSelectedBg else Color.White.copy(alpha = 0.52f),
                                border = BorderStroke(1.dp, if (enabled) frostedPrimary else frostedPrimary.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggle(!enabled) }
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (enabled) Color(0xFF21005D) else frostedDarkText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "HDR-Toys Pipeline (MPV)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = frostedPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HdrToysProfile.entries.forEach { profile ->
                        val sel = hdrToysProfileId == profile.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) frostedSelectedBg else Color.White.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, if (sel) frostedPrimary else frostedPrimary.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { AppSettings.setHdrToysProfile(profile.id) }
                        ) {
                            Text(
                                text = profile.label,
                                color = if (sel) Color(0xFF21005D) else frostedDarkText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Debanding",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = frostedPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("NONE" to "Off", "GPU" to "GPU", "CPU" to "CPU").forEach { (k, lbl) ->
                        val sel = debandMode == k
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) frostedSelectedBg else Color.White.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, if (sel) frostedPrimary else frostedPrimary.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { AppSettings.setMpvDebanding(k) }
                        ) {
                            Text(
                                text = lbl,
                                color = if (sel) Color(0xFF21005D) else frostedDarkText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vulkan GPU Backend", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = frostedDarkText)
                        Text("Auto-falls back to OpenGL if unsupported", style = MaterialTheme.typography.bodySmall, color = frostedMutedText)
                    }
                    MpvxSwitch(
                        checked = vulkanEnabled,
                        onCheckedChange = { AppSettings.setUseVulkan(it) },
                        checkedThumbColor = Color.White,
                        checkedTrackColor = frostedPrimary,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                        uncheckedThumbColor = Color(0xFFE2E8F0),
                        uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = frostedPrimary.copy(alpha = 0.16f))
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Match Display Frame Rate", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = frostedDarkText)
                    Text(
                        text = if (smoothMotionEnabled) "Active ($targetFps Hz display cap)" else "System default refresh rate",
                        style = MaterialTheme.typography.bodySmall,
                        color = frostedMutedText
                    )
                }
                MpvxSwitch(
                    checked = smoothMotionEnabled,
                    onCheckedChange = { onToggleSmoothMotion() },
                    checkedThumbColor = Color.White,
                    checkedTrackColor = frostedPrimary,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

/**
 * Built-in utility sheets for Aspect Ratio, Zoom & Pan, Playback Speed,
 * Frame Stepping, A-B Scene Loop, Codec Telemetry, and Cast Dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoPlayerUtilitySheets(
    isLandscape: Boolean,
    sheetState: SheetState,
    activeSheetColor: Color,
    sheetAccent: Color,
    onSheetAccent: Color,
    showActionFeedbackPills: Boolean,
    onActionFeedback: (String) -> Unit,
    // Aspect Ratio
    showAspectRatioSheet: Boolean,
    aspectRatioMode: String,
    onAspectRatioChange: (String) -> Unit,
    onDismissAspectRatio: () -> Unit,
    // Zoom & Pan
    showZoomSheet: Boolean,
    zoomScale: Float,
    panOffsetX: Float,
    panOffsetY: Float,
    onZoomPanChange: (Float, Float, Float) -> Unit,
    onDismissZoom: () -> Unit,
    // Speed
    showSpeedSheet: Boolean,
    currentSpeed: Float,
    audioPitchCorrection: Boolean,
    onSpeedChange: (Float) -> Unit,
    onDismissSpeed: () -> Unit,
    // Frame Nav
    showFrameNavSheet: Boolean,
    detectedFps: Float,
    currentPositionMs: Long,
    durationMs: Long,
    mediaUri: Uri? = null,
    videoTitle: String = "",
    onSeek: (Long) -> Unit,
    onFrameStep: (Int) -> Unit,
    onCaptureScreenshot: () -> Unit,
    onDismissFrameNav: () -> Unit,
    // A-B Loop
    showAbLoopSheet: Boolean,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    abLoopActive: Boolean,
    onSetAbStart: (Long) -> Unit,
    onSetAbEnd: (Long) -> Unit,
    onToggleAbLoop: (Boolean) -> Unit,
    onClearAbLoop: () -> Unit,
    onDismissAbLoop: () -> Unit,
    // Codec Inspector
    showCodecInspectorSheet: Boolean,
    isHwDecoder: Boolean,
    activeDecoderName: String,
    codecName: String,
    resolutionText: String,
    hdrFormatText: String,
    bitrateText: String,
    channelLayoutText: String,
    droppedFrames: Int,
    onDismissCodecInspector: () -> Unit,
    // Cast Dialog
    showCastDialog: Boolean,
    castMediaTitle: String = "",
    castMediaUrl: String = "",
    onDismissCast: () -> Unit
) {
    val context = LocalContext.current

    // 2. Aspect Ratio Sheet
    AdaptivePlayerSheet(
        visible = showAspectRatioSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissAspectRatio,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Aspect Ratio & Framing"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("Aspect Ratio & Framing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Transform video container aspect ratio immediately", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(14.dp))

            val ratios = listOf(
                "Fit" to "Best fit preserving natural ratio",
                "Fill" to "Fill screen (crop excess edges)",
                "Zoom" to "Zoom to fill viewport",
                "Stretch" to "Stretch frame to fill screen bounds",
                "Original" to "1:1 native video pixel dimensions",
                "16:9" to "Standard Widescreen (16:9)",
                "4:3" to "Classic Broadcast (4:3)",
                "21:9" to "Ultrawide Cinema (21:9)",
                "16:10" to "Display 16:10",
                "2.35:1" to "Cinemascope Anamorphic"
            )

            LazyColumn(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                items(ratios) { (mode, desc) ->
                    val isSelected = aspectRatioMode.equals(mode, ignoreCase = true) ||
                        (mode == "Fit" && aspectRatioMode == "Default") ||
                        (mode == "Fill" && aspectRatioMode == "Crop")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onAspectRatioChange(mode)
                                onDismissAspectRatio()
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) sheetAccent else Color.White
                            )
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                        }
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = sheetAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // 2B. Dedicated Zoom & Pan Control Sheet
    AdaptivePlayerSheet(
        visible = showZoomSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissZoom,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Video Zoom & Pan"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Video Zoom & Pan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("${(zoomScale * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sheetAccent)
            }
            Text("Subtitles stay anchored in place while video zooms.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))

            Slider(
                value = zoomScale.coerceIn(0.5f, 4.0f),
                onValueChange = { onZoomPanChange(it, if (it <= 1.0f) 0f else panOffsetX, if (it <= 1.0f) 0f else panOffsetY) },
                valueRange = 0.5f..4.0f,
                colors = SliderDefaults.colors(thumbColor = sheetAccent, activeTrackColor = sheetAccent)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { level ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (abs(zoomScale - level) < 0.05f) sheetAccent else Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.clickable { onZoomPanChange(level, 0f, 0f) }
                    ) {
                        Text(
                            text = "${(level * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (abs(zoomScale - level) < 0.05f) onSheetAccent else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            val rememberZoom by AppSettings.rememberPinchZoom.collectAsState()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Remember Zoom Across Videos", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text("Keep this zoom level on next video", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
                }
                MpvxSwitch(
                    checked = rememberZoom,
                    onCheckedChange = {
                        AppSettings.setRememberPinchZoom(it)
                        if (it) AppSettings.setSavedPinchZoomScale(zoomScale)
                    },
                    checkedThumbColor = Color.White,
                    checkedTrackColor = sheetAccent,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }

            Button(
                onClick = {
                    onZoomPanChange(1.0f, 0f, 0f)
                    onDismissZoom()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Reset to 100% Fit")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // 3. Playback Speed Sheet (0.25x - 4.0x)
    AdaptivePlayerSheet(
        visible = showSpeedSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissSpeed,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Playback Speed"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playback Speed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text(String.format(Locale.US, "%.2fx", currentSpeed), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sheetAccent)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { onSpeedChange((currentSpeed - 0.1f).coerceIn(0.25f, 4.0f)) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Slower", tint = Color.White)
                }
                Slider(
                    value = currentSpeed.coerceIn(0.25f, 4.0f),
                    onValueChange = {
                        val snapped = ((it * 20f).roundToInt() / 20f).coerceIn(0.25f, 4.0f)
                        onSpeedChange(snapped)
                    },
                    valueRange = 0.25f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = sheetAccent, activeTrackColor = sheetAccent),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onSpeedChange((currentSpeed + 0.1f).coerceIn(0.25f, 4.0f)) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Faster", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                presets.take(5).forEach { sp ->
                    SpeedPresetPillItem(speed = sp, isSelected = abs(currentSpeed - sp) < 0.02f) { onSpeedChange(sp) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                presets.drop(5).forEach { sp ->
                    SpeedPresetPillItem(speed = sp, isSelected = abs(currentSpeed - sp) < 0.02f) { onSpeedChange(sp) }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio Pitch Correction", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Keep natural vocal pitch at fast/slow speeds", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                }
                MpvxSwitch(
                    checked = audioPitchCorrection,
                    onCheckedChange = {
                        AppSettings.setAudioPitchCorrection(it)
                        onSpeedChange(currentSpeed)
                    },
                    checkedThumbColor = onSheetAccent,
                    checkedTrackColor = sheetAccent,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                    uncheckedThumbColor = Color(0xFFE2E8F0),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.28f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AppSettings.setDefaultSpeed(currentSpeed)
                        if (showActionFeedbackPills) {
                            onActionFeedback("Default speed: ${String.format(Locale.US, "%.2fx", currentSpeed)}")
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Make Default", color = Color.White)
                }
                Button(
                    onClick = {
                        onSpeedChange(1.0f)
                        AppSettings.setDefaultSpeed(1.0f)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Reset (1.0x)")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // 4. FPS-Accurate Frame Stepper Sheet
    val effectiveFps = if (detectedFps > 1f) detectedFps else 24f
    val frameDurationMs = (1000f / effectiveFps)
    AdaptivePlayerSheet(
        visible = showFrameNavSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissFrameNav,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Frame-by-Frame Navigation"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("Frame-by-Frame Navigation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Detected rate: ${String.format(Locale.US, "%.2f", effectiveFps)} fps (~${frameDurationMs.roundToInt()} ms/frame)", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(formatDuration(currentPositionMs), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Frame #${(currentPositionMs / frameDurationMs).toLong()}", style = MaterialTheme.typography.labelMedium, color = sheetAccent)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                FrameStepNavButton("-5s") { onSeek((currentPositionMs - 5000L).coerceAtLeast(0L)) }
                FrameStepNavButton("-1s") { onSeek((currentPositionMs - 1000L).coerceAtLeast(0L)) }
                FrameStepNavButton("◀ 1F") { onFrameStep(-1) }
                FrameStepNavButton("1F ▶") { onFrameStep(1) }
                FrameStepNavButton("+1s") {
                    val raw = currentPositionMs + 1000L
                    onSeek(if (durationMs > 0L) raw.coerceAtMost(durationMs) else raw)
                }
                FrameStepNavButton("+5s") {
                    val raw = currentPositionMs + 5000L
                    onSeek(if (durationMs > 0L) raw.coerceAtMost(durationMs) else raw)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = sheetAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCaptureScreenshot() }
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = onSheetAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Capture Current Frame (PNG)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = onSheetAccent)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // 5. Real A-B Segment Loop Sheet
    AdaptivePlayerSheet(
        visible = showAbLoopSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissAbLoop,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "A-B Segment Loop"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("A-B Segment Loop", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Continuously repeat a selected scene between points A and B", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSetAbStart(currentPositionMs) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Point A (Start)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (abLoopStartMs >= 0L) formatDuration(abLoopStartMs) else "Not Set",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = sheetAccent
                        )
                        Text("Tap to set current", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f))
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSetAbEnd(currentPositionMs) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Point B (End)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (abLoopEndMs >= 0L) formatDuration(abLoopEndMs) else "Not Set",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = sheetAccent
                        )
                        Text("Tap to set current", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            val isValidRange = abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs + 200L
            Text(
                text = if (isValidRange) "Loop Segment: ${formatDuration(abLoopEndMs - abLoopStartMs)}" else "Set Point A before Point B to enable A-B Loop",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f)
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onClearAbLoop,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Clear", color = Color.White)
                }
                Button(
                    onClick = { onToggleAbLoop(!abLoopActive) },
                    enabled = isValidRange,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (abLoopActive) "Disable Loop" else "Enable Loop")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            var isExportingClip by remember { mutableStateOf(false) }
            var clipStatusMsg by remember { mutableStateOf<String?>(null) }
            val clipScope = rememberCoroutineScope()
            OutlinedButton(
                onClick = {
                    if (!isExportingClip) {
                        isExportingClip = true
                        clipStatusMsg = null
                        clipScope.launch {
                            val res = LocalClipTrimmer.exportAbClip(
                                context = context,
                                sourceUri = mediaUri,
                                videoTitle = videoTitle,
                                startMs = abLoopStartMs,
                                endMs = abLoopEndMs
                            )
                            isExportingClip = false
                            clipStatusMsg = res.message
                            Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                enabled = isValidRange && !isExportingClip,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isExportingClip) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = sheetAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving A-B Clip...", color = Color.White)
                } else {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp), tint = sheetAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save A-B Clip (MP4 to Downloads)", color = Color.White)
                }
            }
            if (!clipStatusMsg.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = clipStatusMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = sheetAccent
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // 6. Runtime Telemetry & Hardware Codec Capabilities Inspector Sheet
    var inspectionResult by remember { mutableStateOf<CodecInspector.InspectionResult?>(null) }
    var inspectionFailed by remember { mutableStateOf(false) }
    LaunchedEffect(showCodecInspectorSheet) {
        if (showCodecInspectorSheet && inspectionResult == null) {
            inspectionFailed = false
            val res = withContext(Dispatchers.IO) {
                runCatching { CodecInspector.inspect(context.applicationContext) }.getOrNull()
            }
            inspectionResult = res
            inspectionFailed = (res == null)
        }
    }
    AdaptivePlayerSheet(
        visible = showCodecInspectorSheet,
        isLandscape = isLandscape,
        onDismissRequest = onDismissCodecInspector,
        sheetState = sheetState,
        containerColor = activeSheetColor,
        title = "Stream Telemetry & Codecs"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!isLandscape) {
                        Text("Stream Telemetry & Codecs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Text(
                        text = inspectionResult?.let {
                            "${it.hardwareCount} HW Codecs • ${it.videoCount} Video Decoders"
                        } ?: if (inspectionFailed) "Codec scan unavailable on this device" else "Scanning device codecs...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = sheetAccent.copy(alpha = 0.2f)) {
                    Text(
                        text = if (isHwDecoder) "HW" else "SW",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = sheetAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Active Decoder: ${activeDecoderName.ifBlank { "Initializing" }}", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = listOfNotNull(
                            codecName.takeIf { it.isNotBlank() },
                            resolutionText.takeIf { it.isNotBlank() },
                            hdrFormatText.takeIf { it.isNotBlank() },
                            bitrateText.takeIf { it.isNotBlank() },
                            "Audio: $channelLayoutText"
                        ).joinToString(" • "),
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("FPS: ${String.format(Locale.US, "%.2f", detectedFps)} • Dropped Frames: $droppedFrames", color = sheetAccent, style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                items(inspectionResult?.keySummaries.orEmpty()) { summary ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(summary.formatName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                Surface(shape = RoundedCornerShape(6.dp), color = if (summary.hasHardware) Color(0xFF059669) else Color(0xFFE11D48)) {
                                    Text(
                                        text = if (summary.hasHardware) "HARDWARE" else "SOFTWARE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Max: ${summary.maxResolution ?: "4K UHD"} • 10-Bit: ${if (summary.is10BitSupported) "Yes" else "No"} • HDR: ${if (summary.isHdrSupported) "Yes" else "No"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    var showDlnaSheet by remember { mutableStateOf(false) }

    if (showCastDialog) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismissCast) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xF0121622),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = playerSheetAccent().copy(alpha = 0.18f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Cast,
                                    contentDescription = "Cast to",
                                    tint = playerSheetAccent(),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cast & Smart TV",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Stream to Google TV / DLNA TVs or open System Cast",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }

                    Text(
                        text = "Keep your phone and TV (Google TV, Chromecast, Android TV, Samsung, LG, Sony, Roku, Kodi) on the same Wi-Fi network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                onDismissCast()
                                showDlnaSheet = true
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = playerSheetAccent(),
                                contentColor = playerOnAccentColor(playerSheetAccent())
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Google TV / Smart TV", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                onDismissCast()
                                try {
                                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS))
                                } catch (_: Throwable) {
                                    try {
                                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS))
                                    } catch (_: Throwable) {
                                        Toast.makeText(context, "Cast settings unavailable", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("System", color = Color.White, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismissCast) {
                            Text("Close", color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                }
            }
        }
    }

    if (showDlnaSheet) {
        DlnaCastSheet(
            title = castMediaTitle,
            streamUrl = castMediaUrl,
            onDismiss = { showDlnaSheet = false }
        )
    }
}

@Composable
private fun SpeedPresetPillItem(
    speed: Float,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val pillAccent = playerSheetAccent()
    val onPillAccent = playerOnAccentColor(pillAccent)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) pillAccent else Color.White.copy(alpha = 0.12f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = "${speed}x",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isSelected) onPillAccent else Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FrameStepNavButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.12f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
