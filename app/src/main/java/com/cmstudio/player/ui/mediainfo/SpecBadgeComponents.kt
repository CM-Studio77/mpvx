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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

    val pillShape = RoundedCornerShape(999.dp)
    if (onLightSurface) {
        val bgBrush = Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f)
            )
        )
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        Box(
            modifier = modifier
                .clip(pillShape)
                .background(brush = bgBrush, shape = pillShape)
                .border(width = 0.75.dp, color = borderColor, shape = pillShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
        val pillBg = Brush.verticalGradient(listOf(Color(0xA6131826), Color(0x940D111B)))
        Row(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            badges.forEach { badge ->
                val pillBorder = when (badge.badgeType) {
                    BadgeType.RESOLUTION -> Color(0x66FACC15)
                    BadgeType.VIDEO_CODEC -> Color(0x66EAB308)
                    BadgeType.HDR -> Color(0x6660A5FA)
                    BadgeType.CHANNELS -> Color(0x6622D3EE)
                    BadgeType.SUBTITLE -> Color(0x66A5B4FC)
                    else -> Color(0x36FFFFFF)
                }
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(brush = pillBg, shape = pillShape)
                        .border(width = 0.75.dp, color = pillBorder, shape = pillShape)
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    GraphicalSpecBadge(badge = badge, darkContent = false)
                }
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open Full Media Info",
                    tint = Color(0xB3FFFFFF),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Flowing wrapped card of spec badges rendered on MediaInfoScreen below the hero card.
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
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDarkTheme) 0.72f else 0.78f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    val primaryText = if (darkContent) Color(0xFF1F2937) else Color(0xFFF8FAFC)
    val mutedText = if (darkContent) Color(0xFF475569) else Color(0xFFCBD5E1)

    when (badge.badgeType) {
        BadgeType.SOURCE -> {
            val icon = when (badge.label) {
                "BluRay", "REMUX" -> Icons.Rounded.Album
                "HDTV" -> Icons.Rounded.Tv
                else -> Icons.Rounded.Language
            }
            val blueAccent = if (darkContent) Color(0xFF1E70B8) else Color(0xFF60A5FA)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = blueAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = badge.label,
                    color = blueAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        BadgeType.RESOLUTION -> {
            when {
                badge.label.equals("4K", ignoreCase = true) -> {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color(0xFF1D4ED8),
                        border = BorderStroke(1.dp, Color(0xFF60A5FA))
                    ) {
                        Text(
                            text = "4K UHD",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                badge.label.equals("1080p", ignoreCase = true) || badge.label.contains("1080") -> {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.2.dp, if (darkContent) Color(0xFFB48900) else Color(0xFFFACC15))
                    ) {
                        Text(
                            text = "1080p",
                            color = if (darkContent) Color(0xFFA17800) else Color(0xFFFACC15),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                else -> {
                    Text(
                        text = badge.label,
                        color = if (darkContent) Color(0xFF334155) else Color(0xFFF1F5F9),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.VIDEO_CODEC -> {
            val isAvc = badge.label.contains("264") || badge.label.contains("AVC", ignoreCase = true)
            val isHevc = badge.label.contains("265") || badge.label.contains("HEVC", ignoreCase = true)
            if (isAvc || isHevc) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isAvc) "H.264" else "H.265",
                        color = if (darkContent) Color(0xFF64748B) else Color(0xFFCBD5E1),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(2.dp),
                        color = if (isAvc) Color(0xFFEAB308) else Color(0xFF64748B)
                    ) {
                        Text(
                            text = if (isAvc) "AVC" else "HEVC",
                            color = if (isAvc) Color(0xFF111827) else Color.White,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF334155)
                ) {
                    Text(
                        text = badge.label,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        BadgeType.BIT_DEPTH -> {
            val num = badge.label.substringBefore(" ").trim().ifBlank { "8" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = num,
                    color = primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 14.dp)
                        .background(mutedText.copy(alpha = 0.6f))
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "BIT",
                    color = mutedText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        BadgeType.HDR -> {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = when (badge.label) {
                    "Dolby Vision" -> Color(0xFF1E1B4B)
                    "HDR10", "HDR10+" -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
                border = BorderStroke(
                    1.dp,
                    when (badge.label) {
                        "Dolby Vision" -> Color(0xFF818CF8)
                        "HDR10", "HDR10+" -> Color(0xFFD97706)
                        else -> if (darkContent) Color(0xFF64748B) else Color(0xFF94A3B8)
                    }
                )
            ) {
                Text(
                    text = badge.label,
                    color = when (badge.label) {
                        "Dolby Vision" -> Color(0xFFE0E7FF)
                        "HDR10", "HDR10+" -> if (darkContent) Color(0xFFB45309) else Color(0xFFFBBF24)
                        else -> if (darkContent) Color(0xFF475569) else Color(0xFFE2E8F0)
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        BadgeType.AUDIO_CODEC -> {
            val audioInk = if (darkContent) Color(0xFF334155) else Color(0xFFE2E8F0)
            val audioMuted = if (darkContent) Color(0xFF475569) else Color(0xFFCBD5E1)
            when (badge.label) {
                "Dolby Atmos" -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DoubleDEmblem(color = audioInk)
                        Column {
                            Text(
                                text = "Dolby",
                                color = audioInk,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 10.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "ATMOS",
                                color = audioMuted,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                lineHeight = 8.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                "Digital+" -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DoubleDEmblem(color = audioInk)
                        Text(
                            text = "Digital+",
                            color = audioInk,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (badge.label in setOf("TrueHD", "DD")) {
                            DoubleDEmblem(color = audioInk)
                        }
                        Text(
                            text = badge.label,
                            color = primaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        BadgeType.CHANNELS -> {
            val teal = if (darkContent) Color(0xFF0E7490) else Color(0xFF22D3EE)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = teal,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = badge.label,
                    color = teal,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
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
                val subPurple = if (darkContent) Color(0xFF4338CA) else Color(0xFFA5B4FC)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = subPurple,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = badge.label,
                        color = subPurple,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        BadgeType.CONTAINER -> {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = badge.label,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun DoubleDEmblem(color: Color) {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 12.dp)) {
        val w = size.width
        val h = size.height
        val half = w / 2f - 1.dp.toPx()
        // Left D pointing right
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(0f, 0f),
            size = Size(half * 2f, h)
        )
        // Right D pointing left
        drawArc(
            color = color,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(w - half * 2f, 0f),
            size = Size(half * 2f, h)
        )
    }
}
