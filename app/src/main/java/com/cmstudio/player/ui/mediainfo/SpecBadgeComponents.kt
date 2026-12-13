package com.cmstudio.player.ui.mediainfo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.mediainfo.BadgeType
import com.cmstudio.player.mediainfo.MediaSpecBadge

/**
 * In-player frosted horizontal badge strip shown below the player header when `(i)` is toggled.
 * Supports an optional tap action (e.g., to open full-screen Media Info).
 */
@Composable
fun SpecBadgeStrip(
    badges: List<MediaSpecBadge>,
    modifier: Modifier = Modifier,
    onLightSurface: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    if (badges.isEmpty()) return

    val stripShape = RoundedCornerShape(14.dp)
    if (onLightSurface) {
        val bgBrush = Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f)
            )
        )
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
        Box(
            modifier = modifier
                .clip(stripShape)
                .background(brush = bgBrush, shape = stripShape)
                .border(width = 0.75.dp, color = borderColor, shape = stripShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                badges.forEach { badge ->
                    GraphicalSpecBadge(badge = badge, darkContent = true)
                }
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Full Media Info",
                        tint = Color(0xFF334155),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    } else {
        val stripBg = Brush.horizontalGradient(
            listOf(Color(0xA6131826), Color(0x880B101A))
        )
        Box(
            modifier = modifier
                .clip(stripShape)
                .background(brush = stripBg, shape = stripShape)
                .border(width = 0.6.dp, color = Color.White.copy(alpha = 0.14f), shape = stripShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                badges.forEach { badge ->
                    GraphicalSpecBadge(badge = badge, darkContent = false)
                }
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Full Media Info",
                        tint = Color(0xCCFFFFFF),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Flowing wrapped card of graphical media emblems rendered on MediaInfoScreen below the hero card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowingSpecBadgeCard(
    badges: List<MediaSpecBadge>,
    modifier: Modifier = Modifier
) {
    if (badges.isEmpty()) return
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDarkTheme) 0.78f else 0.84f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            badges.forEach { badge ->
                GraphicalSpecBadge(badge = badge, darkContent = !isDarkTheme)
            }
        }
    }
}

@Composable
fun GraphicalSpecBadge(
    badge: MediaSpecBadge,
    darkContent: Boolean = true
) {
    val primaryText = if (darkContent) Color(0xFF1E293B) else Color(0xFFF8FAFC)
    val mutedText = if (darkContent) Color(0xFF475569) else Color(0xFFCBD5E1)
    val softShadow = if (darkContent) null else Shadow(
        color = Color.Black.copy(alpha = 0.72f),
        offset = Offset(0f, 1.5f),
        blurRadius = 4f
    )

    when (badge.badgeType) {
        BadgeType.SOURCE -> {
            val isBluRay = badge.label.equals("BluRay", true) || badge.label.equals("REMUX", true)
            val blueAccent = if (darkContent) Color(0xFF0284C7) else Color(0xFF38BDF8)
            val deepBlue = if (darkContent) Color(0xFF1D4ED8) else Color(0xFF60A5FA)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isBluRay) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = blueAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (badge.label.equals("BluRay", true)) "Blu-ray" else badge.label,
                        style = TextStyle(
                            brush = Brush.horizontalGradient(listOf(blueAccent, deepBlue)),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontStyle = FontStyle.Italic,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    Icon(
                        imageVector = if (badge.label.equals("HDTV", true)) Icons.Rounded.Tv else Icons.Rounded.Language,
                        contentDescription = null,
                        tint = blueAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = badge.label,
                        style = TextStyle(
                            color = blueAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.2.sp,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.RESOLUTION -> {
            val is4K = badge.label.equals("4K", ignoreCase = true) || badge.label.contains("2160")
            val is1080 = badge.label.equals("1080p", ignoreCase = true) || badge.label.contains("1080")
            val is720 = badge.label.equals("720p", ignoreCase = true) || badge.label.contains("720")
            val topColors = when {
                is4K -> listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
                is1080 -> listOf(Color(0xFFFDE047), Color(0xFFF59E0B))
                else -> listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))
            }
            val topTextColor = if (is4K) Color.White else Color(0xFF0F172A)
            val subTag = when {
                is4K -> "ULTRA HD"
                is1080 -> "FULL HD"
                is720 -> "HD"
                else -> "HD+"
            }
            val subAccent = when {
                is4K -> Color(0xFF60A5FA)
                is1080 -> Color(0xFFFACC15)
                else -> Color(0xFFCBD5E1)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0B0F17))
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(topColors))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (is4K) "4K" else badge.label,
                        color = topTextColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = subTag,
                    color = subAccent,
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    lineHeight = 8.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        BadgeType.VIDEO_CODEC -> {
            val isAvc = badge.label.contains("264") || badge.label.contains("AVC", ignoreCase = true)
            val isHevc = badge.label.contains("265") || badge.label.contains("HEVC", ignoreCase = true)
            val isAv1 = badge.label.contains("AV1", ignoreCase = true)
            val gradColors = when {
                isAvc -> listOf(Color(0xFFA78BFA), Color(0xFF818CF8), Color(0xFF38BDF8))
                isHevc -> listOf(Color(0xFF60A5FA), Color(0xFF818CF8), Color(0xFFC084FC))
                isAv1 -> listOf(Color(0xFF34D399), Color(0xFF22D3EE))
                else -> listOf(primaryText, mutedText)
            }
            val displayLabel = when {
                isAvc -> "AVC"
                isHevc -> "HEVC"
                else -> badge.label
            }
            Text(
                text = displayLabel,
                style = TextStyle(
                    brush = Brush.horizontalGradient(gradColors),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 0.4.sp,
                    shadow = softShadow
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        BadgeType.BIT_DEPTH -> {
            val num = badge.label.substringBefore(" ").trim().ifBlank { "8" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = num,
                    style = TextStyle(
                        color = if (num == "10" || num == "12") Color(0xFFFACC15) else primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        shadow = softShadow
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = "BIT",
                    style = TextStyle(
                        color = mutedText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                        shadow = softShadow
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        BadgeType.HDR -> {
            when (badge.label) {
                "Dolby Vision" -> {
                    val fg = if (darkContent) Color(0xFF0F172A) else Color.White
                    val plateBg = if (darkContent) Color(0xFFE2E8F0) else Color(0xFFF8FAFC)
                    val plateFg = Color(0xFF0F172A)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DolbyPlateEmblem(plateColor = plateBg, dColor = plateFg)
                        Text(
                            text = "VISION",
                            style = TextStyle(
                                color = fg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp,
                                shadow = softShadow
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                "HDR10", "HDR10+" -> {
                    Text(
                        text = badge.label,
                        style = TextStyle(
                            brush = Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                else -> {
                    Text(
                        text = badge.label,
                        style = TextStyle(
                            color = mutedText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.AUDIO_CODEC -> {
            val fg = if (darkContent) Color(0xFF1E293B) else Color.White
            val subFg = if (darkContent) Color(0xFF475569) else Color(0xFFE2E8F0)
            val plateBg = if (darkContent) Color(0xFF1E293B) else Color.White
            val plateCut = if (darkContent) Color.White else Color(0xFF0F172A)

            when (badge.label) {
                "Dolby Atmos", "Digital+", "TrueHD", "DD" -> {
                    val subTitle = when (badge.label) {
                        "Dolby Atmos" -> "ATMOS"
                        "Digital+" -> "DIGITAL PLUS"
                        "TrueHD" -> "TRUEHD"
                        else -> "DIGITAL"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DolbyPlateEmblem(plateColor = plateBg, dColor = plateCut)
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = "DOLBY",
                                style = TextStyle(
                                    color = fg,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp,
                                    lineHeight = 10.sp,
                                    shadow = softShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = subTitle,
                                style = TextStyle(
                                    color = subFg,
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                    lineHeight = 8.sp,
                                    shadow = softShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                else -> {
                    val isDts = badge.label.contains("DTS", ignoreCase = true)
                    Text(
                        text = badge.label,
                        style = TextStyle(
                            brush = if (isDts) {
                                Brush.horizontalGradient(listOf(Color(0xFFFB923C), Color(0xFFF59E0B)))
                            } else {
                                Brush.horizontalGradient(listOf(primaryText, subFg))
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontStyle = if (isDts) FontStyle.Italic else FontStyle.Normal,
                            letterSpacing = 0.3.sp,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.CHANNELS -> {
            val spkBlue = if (darkContent) Color(0xFF0284C7) else Color(0xFF38BDF8)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = spkBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = badge.label,
                    style = TextStyle(
                        color = if (darkContent) Color(0xFF0F172A) else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        shadow = softShadow
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        BadgeType.SUBTITLE -> {
            if (badge.label.equals("SDH", ignoreCase = true)) {
                Icon(
                    imageVector = Icons.Rounded.Hearing,
                    contentDescription = "SDH Subtitles",
                    tint = if (darkContent) Color(0xFF334155) else Color(0xFFE2E8F0),
                    modifier = Modifier.size(16.dp)
                )
            } else {
                val subTint = if (darkContent) Color(0xFF4F46E5) else Color(0xFFA5B4FC)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = subTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = badge.label,
                        style = TextStyle(
                            color = subTint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = softShadow
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.CONTAINER -> {
            Text(
                text = badge.label,
                style = TextStyle(
                    color = if (darkContent) MaterialTheme.colorScheme.primary else Color(0xFF93C5FD),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    shadow = softShadow
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Geometric Double-D plate emblem matching Image 1's iconic cinema audio badges.
 */
@Composable
private fun DolbyPlateEmblem(
    plateColor: Color,
    dColor: Color
) {
    Canvas(modifier = Modifier.size(width = 22.dp, height = 16.dp)) {
        val w = size.width
        val h = size.height
        val pad = 1.5.dp.toPx()
        val innerH = h - pad * 2f
        val dRadiusW = (w - pad * 3f)
        drawRoundRect(
            color = plateColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
        )
        // Left D (curved side facing right)
        drawArc(
            color = dColor,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(pad - dRadiusW * 0.45f, pad),
            size = Size(dRadiusW * 0.9f, innerH)
        )
        // Right inverted D (curved side facing left)
        drawArc(
            color = dColor,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(w - pad - dRadiusW * 0.45f, pad),
            size = Size(dRadiusW * 0.9f, innerH)
        )
    }
}
