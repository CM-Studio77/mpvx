package com.cmstudio.player.ui.mediainfo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Tracks
import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.mediainfo.AudioTrackInfo
import com.cmstudio.player.mediainfo.ChapterInfoItem
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.mediainfo.MediaInfoReport
import com.cmstudio.player.mediainfo.SubtitleTrackInfo
import com.cmstudio.player.mediainfo.VideoTrackInfo
import com.cmstudio.player.ui.player.PlayerTrackOption
import com.cmstudio.player.ui.player.VideoChapterItem
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MediaInfoStaticKey(
    val sizeBytes: Long,
    val durationSec: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val codecName: String,
    val hdrLabel: String,
    val channelLayout: String,
    val fpsHundredths: Int,
    val videoTrackCount: Int,
    val audioTrackCount: Int,
    val audioDetailCount: Int,
    val subtitleTrackCount: Int,
    val chapterCount: Int,
    val exoGroupCount: Int,
    val playerChapterCount: Int,
    val playerAudioCount: Int,
    val playerSubtitleCount: Int
)

/**
 * Full-screen 6-tab Media Info screen (Overview, Video, Audio, Subtitles, Chapters, Raw)
 * with container hero card, flowing premium Dolby/codec spec badges, 2x2 summary cards,
 * Media Tracks Summary, 2-column technical metadata tiles, and one-tap Copy & Share.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoScreen(
    uri: Uri,
    displayName: String,
    sizeBytes: Long = 0L,
    durationMs: Long = 0L,
    liveSnapshot: MpvRuntimeSnapshot? = null,
    liveExoTracks: Tracks? = null,
    playerChapters: List<VideoChapterItem> = emptyList(),
    playerAudioTracks: List<PlayerTrackOption> = emptyList(),
    playerSubtitleTracks: List<PlayerTrackOption> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var report by remember(uri, displayName) { mutableStateOf<MediaInfoReport?>(null) }
    var isLoading by remember(uri, displayName) { mutableStateOf(true) }

    BackHandler(onBack = onDismiss)

    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestLiveSnapshot by rememberUpdatedState(liveSnapshot)
    val latestLiveExoTracks by rememberUpdatedState(liveExoTracks)
    val latestChapters by rememberUpdatedState(playerChapters)
    val latestAudioTracks by rememberUpdatedState(playerAudioTracks)
    val latestSubtitleTracks by rememberUpdatedState(playerSubtitleTracks)

    // Key only on non-temporal metadata fields so positionMs/bufferedMs/stats ticks never blink or restart analysis.
    val staticMetadataKey = remember(
        sizeBytes,
        durationMs / 1000L,
        liveSnapshot?.videoWidth ?: 0,
        liveSnapshot?.videoHeight ?: 0,
        liveSnapshot?.codecName.orEmpty(),
        liveSnapshot?.hdrLabel.orEmpty(),
        liveSnapshot?.channelLayout.orEmpty(),
        ((liveSnapshot?.detectedFps ?: 0f) * 100f).toInt(),
        liveSnapshot?.videoTracks?.size ?: 0,
        liveSnapshot?.audioTracks?.size ?: 0,
        liveSnapshot?.audioTrackDetails?.size ?: 0,
        liveSnapshot?.subtitleTracks?.size ?: 0,
        liveSnapshot?.chapters?.size ?: 0,
        liveExoTracks?.groups?.size ?: 0,
        playerChapters.size,
        playerAudioTracks.size,
        playerSubtitleTracks.size
    ) {
        MediaInfoStaticKey(
            sizeBytes = sizeBytes,
            durationSec = durationMs / 1000L,
            videoWidth = liveSnapshot?.videoWidth ?: 0,
            videoHeight = liveSnapshot?.videoHeight ?: 0,
            codecName = liveSnapshot?.codecName.orEmpty(),
            hdrLabel = liveSnapshot?.hdrLabel.orEmpty(),
            channelLayout = liveSnapshot?.channelLayout.orEmpty(),
            fpsHundredths = ((liveSnapshot?.detectedFps ?: 0f) * 100f).toInt(),
            videoTrackCount = liveSnapshot?.videoTracks?.size ?: 0,
            audioTrackCount = liveSnapshot?.audioTracks?.size ?: 0,
            audioDetailCount = liveSnapshot?.audioTrackDetails?.size ?: 0,
            subtitleTrackCount = liveSnapshot?.subtitleTracks?.size ?: 0,
            chapterCount = liveSnapshot?.chapters?.size ?: 0,
            exoGroupCount = liveExoTracks?.groups?.size ?: 0,
            playerChapterCount = playerChapters.size,
            playerAudioCount = playerAudioTracks.size,
            playerSubtitleCount = playerSubtitleTracks.size
        )
    }

    LaunchedEffect(uri, displayName, sizeBytes, staticMetadataKey) {
        if (report == null) {
            isLoading = true
        }
        val analyzed = try {
            MediaInfoAnalyzer.analyze(
                context = context,
                uri = uri,
                displayName = displayName,
                sizeBytes = sizeBytes,
                durationMs = latestDurationMs,
                liveSnapshot = latestLiveSnapshot,
                liveExoTracks = latestLiveExoTracks,
                playerChapters = latestChapters,
                playerAudioTracks = latestAudioTracks,
                playerSubtitleTracks = latestSubtitleTracks
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
        if (analyzed != null) {
            report = analyzed
        }
        isLoading = false
    }

    val copyTextToClipboard: (String, String) -> Unit = { label, text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            Toast.makeText(context, "Copied media info", Toast.LENGTH_SHORT).show()
        }
    }

    val onCopyAll: () -> Unit = {
        report?.let { r ->
            val text = r.rawMediaInfoText.ifBlank { buildSummaryText(r) }
            copyTextToClipboard("Media Info", text)
        }
    }

    val onShareSummary: () -> Unit = {
        report?.let { r ->
            val text = r.rawMediaInfoText.ifBlank { buildSummaryText(r) }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Share Media Info")) }
                .onFailure { Toast.makeText(context, "No share app available", Toast.LENGTH_SHORT).show() }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text("Media Info", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = displayName,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        IconButton(onClick = onCopyAll) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(36.dp)
                    ) {
                        IconButton(onClick = onShareSummary) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(44.dp))
                        Text(
                            text = "Analyzing media file...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val r = report ?: MediaInfoReport.EMPTY
                MediaInfoContent(
                    report = r,
                    onCopySection = { secTitle, secText -> copyTextToClipboard(secTitle, secText) }
                )
            }
        }
    }
}

@Composable
private fun MediaInfoContent(
    report: MediaInfoReport,
    onCopySection: (String, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Overview" to Icons.Rounded.Info,
        "Video" to Icons.Rounded.Videocam,
        "Audio" to Icons.AutoMirrored.Rounded.VolumeUp,
        "Subtitles" to Icons.Rounded.Subtitles,
        "Chapters" to Icons.AutoMirrored.Rounded.FormatListBulleted,
        "Raw" to Icons.Rounded.Code
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedTab) {
                0 -> OverviewScrollableBody(report)
                1 -> VideoTab(report.videoTracks, onCopySection)
                2 -> AudioTab(report.audioTracks, onCopySection)
                3 -> SubtitleTab(report.subtitleTracks, onCopySection)
                4 -> ChaptersTab(report.chapters)
                5 -> RawTab(report, onCopySection)
            }
        }

        // Scrollable Bottom Pill Tab Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, (label, icon) ->
                    val isSelected = selectedTab == index
                    val bg = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    }
                    val fg = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = bg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedTab = index }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
                            Text(
                                text = label,
                                color = fg,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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

@Composable
private fun OverviewScrollableBody(report: MediaInfoReport) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        ContainerHeaderCard(report)

        if (report.specBadges.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowingSpecBadgeCard(
                badges = report.specBadges,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }

        Spacer(Modifier.height(14.dp))
        SummaryGrid(report)
        Spacer(Modifier.height(14.dp))
        TracksSummaryCard(report)
        Spacer(Modifier.height(14.dp))

        // Container Metadata Card with 2-Column Tiles (Overview)
        val generalFields = buildList {
            if (report.dateTakenMs > 0L) add("Date taken" to formatDateTime(report.dateTakenMs))
            if (report.lastModifiedMs > 0L) add("Last modified" to formatDateTime(report.lastModifiedMs))
            if (report.uniqueId.isNotBlank()) add("Unique ID" to report.uniqueId)
            add("Complete name" to report.completeName.ifBlank { report.fileName })
            add("Format" to formatContainerNiceName(report.containerFormat))
            if (report.formatVersion.isNotBlank()) add("Format version" to report.formatVersion)
            add("File size" to formatFileSize(report.fileSizeBytes))
            add("Duration" to formatHumanDuration(report.durationMs))
            add("Overall bit rate" to formatBitrateKbps(report.overallBitrateBps))
            if (report.frameRate > 0f) add("Frame rate" to "${String.format(Locale.US, "%.3f", report.frameRate)} FPS")
            if (report.writingApplication.isNotBlank()) add("Writing application" to report.writingApplication)
            if (report.writingLibrary.isNotBlank()) add("Writing library" to report.writingLibrary)
            if (report.mimeType.isNotBlank()) add("MIME Type" to report.mimeType)
        }

        MetadataSectionCard(
            title = "Container Metadata",
            badgeText = report.containerFormat,
            pairs = generalFields
        )
    }
}

@Composable
private fun ContainerHeaderCard(report: MediaInfoReport) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val metaLine = listOfNotNull(
                    report.resolutionLabel.takeIf { it.isNotBlank() && it != "—" },
                    if (report.frameRate > 0f) "${String.format(Locale.US, "%.2f", report.frameRate)} FPS" else null,
                    "${report.audioTracks.size} Audio",
                    "${report.subtitleTracks.size} Subs"
                ).joinToString(" • ")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = report.containerFormat,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = report.fileName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SummaryGrid(report: MediaInfoReport) {
    val fileSize = formatFileSize(report.fileSizeBytes)
    val duration = formatDuration(report.durationMs)
    val bitrate = formatBitrateKbps(report.overallBitrateBps)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SummaryCard(
            icon = Icons.Rounded.Videocam,
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.primary,
            label = "Resolution",
            value = report.resolutionLabel,
            modifier = Modifier.weight(1f)
        )
        SummaryCard(
            icon = Icons.Rounded.SdStorage,
            iconBg = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            label = "File Size",
            value = fileSize,
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SummaryCard(
            icon = Icons.Rounded.Timer,
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            label = "Duration",
            value = duration,
            modifier = Modifier.weight(1f)
        )
        SummaryCard(
            icon = Icons.Rounded.Speed,
            iconBg = Color(0xFFFEF3C7),
            iconTint = Color(0xFFD97706),
            label = "Bitrate",
            value = bitrate,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(iconBg, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = iconTint)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TracksSummaryCard(report: MediaInfoReport) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Media Tracks Summary",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrackPill(
                    icon = Icons.Rounded.Videocam,
                    label = "${report.videoTracks.size} Video",
                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.primary
                )
                TrackPill(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "${report.audioTracks.size} Audio",
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                TrackPill(
                    icon = Icons.Rounded.Subtitles,
                    label = "${report.subtitleTracks.size} Subtitle",
                    iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (report.chapters.isNotEmpty()) {
                    TrackPill(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        label = "${report.chapters.size} Chapters",
                        iconBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        iconTint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackPill(icon: ImageVector, label: String, iconBg: Color, iconTint: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(iconBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(14.dp))
            }
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun VideoTab(tracks: List<VideoTrackInfo>, onCopySection: (String, String) -> Unit) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No video tracks", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        tracks.forEachIndexed { idx, t ->
            val fields = buildList {
                add("ID" to t.id.ifBlank { "${t.index + 1}" })
                add("Format" to t.format.ifBlank { t.codec })
                if (t.formatInfo.isNotBlank()) add("Format/Info" to t.formatInfo)
                if (t.formatProfile.isNotBlank()) add("Format profile" to t.formatProfile)
                if (t.cabac.isNotBlank()) add("Format settings, CABAC" to t.cabac)
                if (t.refFrames.isNotBlank()) add("Reference frames" to t.refFrames)
                if (t.codecId.isNotBlank()) add("Codec ID" to t.codecId)
                if (t.durationMs > 0L) add("Duration" to formatHumanDuration(t.durationMs))
                if (t.bitrateBps > 0L) add("Bit rate" to formatBitrateKbps(t.bitrateBps))
                if (t.nominalBitrateBps > 0L) add("Nominal bit rate" to formatBitrateKbps(t.nominalBitrateBps))
                add("Width" to "${t.width} pixels")
                add("Height" to "${t.height} pixels")
                if (t.displayAspectRatio.isNotBlank()) add("Display aspect ratio" to t.displayAspectRatio)
                if (t.frameRateMode.isNotBlank()) add("Frame rate mode" to t.frameRateMode)
                if (t.frameRate > 0f) add("Frame rate" to "${String.format(Locale.US, "%.3f", t.frameRate)} FPS")
                add("Color space" to t.colorSpace.ifBlank { "YUV" })
                if (t.chromaSubsampling.isNotBlank()) add("Chroma subsampling" to t.chromaSubsampling)
                add("Bit depth" to "${t.bitDepth} bits")
                if (t.scanType.isNotBlank()) add("Scan type" to t.scanType)
                if (t.bitsPerPixelFrame.isNotBlank()) add("Bits/(Pixel*Frame)" to t.bitsPerPixelFrame)
                if (t.streamSizeBytes > 0L) add("Stream size" to formatFileSize(t.streamSizeBytes))
                if (t.writingLibrary.isNotBlank()) add("Writing library" to t.writingLibrary)
                add("HDR Format" to t.hdrType)
                add("Default" to if (t.isDefault) "Yes" else "No")
                add("Forced" to if (t.isForced) "Yes" else "No")
                if (t.colorRange.isNotBlank()) add("Color range" to t.colorRange)
                if (t.colorPrimaries.isNotBlank()) add("Color primaries" to t.colorPrimaries)
                if (t.transferCharacteristics.isNotBlank()) add("Transfer characteristics" to t.transferCharacteristics)
                if (t.matrixCoefficients.isNotBlank()) add("Matrix coefficients" to t.matrixCoefficients)
            }
            val copyBody = fields.joinToString("\n") { "${it.first}: ${it.second}" }
            MetadataSectionCard(
                title = "Video Stream #${idx + 1}",
                badgeText = "${t.format.ifBlank { t.codec }} • ${t.height}p",
                pairs = fields,
                monospaceBlockTitle = if (t.encodingSettings.isNotBlank()) "Encoding settings" else null,
                monospaceBlockText = t.encodingSettings,
                onCopy = { onCopySection("Video #${idx + 1}", copyBody) }
            )
        }
    }
}

@Composable
private fun AudioTab(tracks: List<AudioTrackInfo>, onCopySection: (String, String) -> Unit) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No audio tracks", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        tracks.forEachIndexed { i, t ->
            val fields = buildList {
                add("ID" to t.id.ifBlank { "${i + 2}" })
                add("Format" to t.format.ifBlank { t.codec })
                if (t.formatInfo.isNotBlank()) add("Format/Info" to t.formatInfo)
                if (t.commercialName.isNotBlank()) add("Commercial name" to t.commercialName)
                if (t.codecId.isNotBlank()) add("Codec ID" to t.codecId)
                if (t.durationMs > 0L) add("Duration" to formatHumanDuration(t.durationMs))
                if (t.bitrateMode.isNotBlank()) add("Bit rate mode" to t.bitrateMode)
                if (t.bitrateBps > 0L) add("Bit rate" to formatBitrateKbps(t.bitrateBps))
                if (t.channelCount > 0) add("Channel(s)" to "${t.channelCount} channels")
                if (t.channelLayout.isNotBlank()) add("Channel layout" to t.channelLayout)
                if (t.sampleRateHz > 0) add("Sampling rate" to "${String.format(Locale.US, "%.1f", t.sampleRateHz / 1000.0)} kHz")
                if (t.frameRateFps > 0f) add("Frame rate" to "${String.format(Locale.US, "%.3f", t.frameRateFps)} FPS")
                if (t.compressionMode.isNotBlank()) add("Compression mode" to t.compressionMode)
                if (t.streamSizeBytes > 0L) add("Stream size" to formatFileSize(t.streamSizeBytes))
                if (t.title.isNotBlank()) add("Title" to t.title)
                add("Language" to t.language.ifBlank { "—" })
                if (t.serviceKind.isNotBlank()) add("Service kind" to t.serviceKind)
                add("Default" to if (t.isDefault) "Yes" else "No")
                add("Forced" to if (t.isForced) "Yes" else "No")
                t.extraProperties.forEach { (k, v) -> add(k to v) }
            }
            val langSuffix = if (t.language.isNotBlank()) " • ${t.language}" else ""
            val chChip = when (t.channelCount) {
                8 -> "7.1 ch"
                6 -> "5.1 ch"
                2 -> "Stereo"
                1 -> "Mono"
                else -> if (t.channelCount > 0) "${t.channelCount}ch" else ""
            }
            val srChip = if (t.sampleRateHz > 0) "${String.format(Locale.US, "%.1f", t.sampleRateHz / 1000.0)} kHz" else ""
            val brChip = if (t.bitrateBps > 0L) formatBitrateKbps(t.bitrateBps) else ""
            val quickHighlight = listOfNotNull(
                chChip.takeIf { it.isNotBlank() },
                srChip.takeIf { it.isNotBlank() },
                brChip.takeIf { it.isNotBlank() },
                if (t.isDefault) "Default" else null
            ).joinToString(" • ")
            val copyBody = fields.joinToString("\n") { "${it.first}: ${it.second}" }
            MetadataSectionCard(
                title = "Audio Stream #${i + 1}${if (t.title.isNotBlank()) " — ${t.title}" else ""}",
                badgeText = listOfNotNull(
                    "${t.format.ifBlank { t.codec }}$langSuffix",
                    quickHighlight.takeIf { it.isNotBlank() }
                ).joinToString("  |  "),
                pairs = fields,
                onCopy = { onCopySection("Audio #${i + 1}", copyBody) }
            )
        }
    }
}

@Composable
private fun SubtitleTab(tracks: List<SubtitleTrackInfo>, onCopySection: (String, String) -> Unit) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No subtitle tracks", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        tracks.forEachIndexed { i, t ->
            val fields = buildList {
                add("ID" to t.id.ifBlank { "${i + 4}" })
                add("Format" to t.format)
                if (t.codecId.isNotBlank()) add("Codec ID" to t.codecId)
                if (t.codecIdInfo.isNotBlank()) add("Codec ID/Info" to t.codecIdInfo)
                if (t.durationMs > 0L) add("Duration" to formatHumanDuration(t.durationMs))
                if (t.bitrateBps > 0L) add("Bit rate" to "${t.bitrateBps} b/s")
                if (t.frameRateFps > 0f) add("Frame rate" to "${String.format(Locale.US, "%.3f", t.frameRateFps)} FPS")
                if (t.elementCount > 0) add("Count of elements" to t.elementCount.toString())
                if (t.streamSizeBytes > 0L) add("Stream size" to formatFileSize(t.streamSizeBytes))
                if (t.title.isNotBlank()) add("Title" to t.title)
                add("Language" to t.language.ifBlank { "—" })
                add("Default" to if (t.isDefault) "Yes" else "No")
                add("Forced" to if (t.isForced) "Yes" else "No")
                if (t.isHearingImpaired) add("Hearing Impaired" to "Yes (SDH)")
            }
            val langSuffix = if (t.language.isNotBlank()) " (${t.language})" else ""
            val copyBody = fields.joinToString("\n") { "${it.first}: ${it.second}" }
            MetadataSectionCard(
                title = "Text Track #${i + 1}",
                badgeText = "${t.format}$langSuffix",
                pairs = fields,
                onCopy = { onCopySection("Subtitle #${i + 1}", copyBody) }
            )
        }
    }
}

@Composable
private fun ChaptersTab(chapters: List<ChapterInfoItem>) {
    if (chapters.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No chapters found in this media file", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Video Chapters & Timeline",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                chapters.forEachIndexed { idx, ch ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                )
                                if (idx < chapters.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(18.dp)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatChapterMillis(ch.startMs),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RawTab(report: MediaInfoReport, onCopySection: (String, String) -> Unit) {
    val rawText = report.rawMediaInfoText.ifBlank { MediaInfoAnalyzer.buildRawReportText(report) }
    val linesCount = rawText.lines().size
    val sectionCount = rawText.split("\n\n").count { it.isNotBlank() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("Raw", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "$linesCount lines • $sectionCount sections",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onCopySection("Raw Media Info", rawText) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("Copy all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = rawText,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            )
        }
    }
}

@Composable
private fun MetadataSectionCard(
    title: String,
    badgeText: String,
    pairs: List<Pair<String, String>>,
    monospaceBlockTitle: String? = null,
    monospaceBlockText: String = "",
    onCopy: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (badgeText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = badgeText,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (onCopy != null) {
                    IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy section",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 2-Column Rounded Tile Grid matching structured metadata cards
            val rows = pairs.chunked(2)
            rows.forEach { rowPairs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPairs.forEach { (k, v) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = k,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = v,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (rowPairs.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            if (!monospaceBlockTitle.isNullOrBlank() && monospaceBlockText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = monospaceBlockTitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = monospaceBlockText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

private fun formatContainerNiceName(code: String): String = when (code.uppercase(Locale.ROOT)) {
    "MATROSKA" -> "Matroska"
    "WEBM" -> "WebM"
    "MP4" -> "MPEG-4"
    else -> code
}

private fun formatDateTime(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("d MMMM yyyy, h:mm a", Locale.ENGLISH).format(Date(ms))
}

private fun formatHumanDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val totalMin = ms / 60_000L
    val h = totalMin / 60L
    val m = totalMin % 60L
    val s = (ms % 60_000L) / 1000L
    return when {
        h > 0L -> "$h h $m min"
        m > 0L -> "$m min $s s"
        else -> "$s s"
    }
}

private fun formatChapterMillis(ms: Long): String {
    val h = ms / 3600_000L
    val m = (ms % 3600_000L) / 60_000L
    val s = (ms % 60_000L) / 1000L
    val remMs = ms % 1000L
    return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, remMs)
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GiB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MiB", mb)
        bytes >= 1024L -> "${bytes / 1024L} KiB"
        else -> "$bytes B"
    }
}

internal fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val tenths = (ms % 1000L) / 100L
    return if (h > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d.%d", h, m, s, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", m, s, tenths)
    }
}

internal fun formatBitrateKbps(bps: Long): String {
    if (bps <= 0L) return "—"
    val kbps = bps / 1000L
    val syms = DecimalFormatSymbols(Locale.US).apply { groupingSeparator = ' ' }
    val df = DecimalFormat("#,###", syms)
    return "${df.format(kbps)} kb/s"
}

internal fun buildSummaryText(r: MediaInfoReport): String = buildString {
    appendLine(r.fileName)
    appendLine("Container: ${r.containerFormat}")
    appendLine("Resolution: ${if (r.width > 0 && r.height > 0) "${r.width}x${r.height}" else r.resolutionLabel} (${r.resolutionLabel})")
    appendLine("Duration: ${formatDuration(r.durationMs)}")
    appendLine("File Size: ${formatFileSize(r.fileSizeBytes)}")
    appendLine("Bitrate: ${formatBitrateKbps(r.overallBitrateBps)}")
    if (r.videoTracks.isNotEmpty()) {
        val v = r.videoTracks.first()
        appendLine("Video: ${v.codec} ${v.width}x${v.height} ${v.frameRate}fps ${v.bitDepth}bit ${v.hdrType}")
    }
    if (r.audioTracks.isNotEmpty()) {
        val a = r.audioTracks.first()
        val chStr = if (a.channelCount > 0) " ${a.channelCount}ch" else ""
        val srStr = if (a.sampleRateHz > 0) " ${a.sampleRateHz}Hz" else ""
        appendLine("Audio: ${a.codec}$chStr$srStr ${a.language}".trimEnd())
    }
    appendLine("Badges: ${r.specBadges.joinToString(" | ") { it.label }}")
}
