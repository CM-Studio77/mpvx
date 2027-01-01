package com.cmstudio.player.ui.dashboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.cmstudio.player.ui.AppSettings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.BuildConfig
import com.cmstudio.player.R
import com.cmstudio.player.ui.theme.MpvxSwitch

/**
 * Modern Dashboard Menu Sheet for MPVX Player.
 * Displays MPVX Player Details, Quick Action Shortcuts (URL stream, Resume video, Privacy Vault, Media Servers),
 * Settings, Themes, and Share.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardMenuSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onOpenUrlStream: () -> Unit,
    onResumeLastVideo: () -> Unit,
    onOpenSecureFolder: () -> Unit,
    onOpenMediaServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenTorrentSetup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val enabledServerTabs by AppSettings.enabledServerTabs.collectAsState()
    val enabledNavTabs by AppSettings.enabledNavTabs.collectAsState()
    val cleanHomeLayout by AppSettings.cleanHomeLayout.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // 1. App Header & Branding Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mpvx_splash_logo),
                        contentDescription = "MPVX Player Logo",
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "MPVX Player",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = "Dual-Engine Ultra HD Video Player",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Section Title: Quick Actions
            Text(
                text = "QUICK ACTIONS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                ),
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )

            // Shortcut 1: Network / URL Online Streaming
            DashboardMenuItemRow(
                icon = Icons.Rounded.Link,
                title = "Online Stream / URL",
                subtitle = "Play direct network or M3U/HLS stream",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = {
                    onDismiss()
                    onOpenUrlStream()
                }
            )

            // Shortcut 2: Resume Last Played Video
            DashboardMenuItemRow(
                icon = Icons.Rounded.History,
                title = "Resume Last Video",
                subtitle = "Jump back to previous playback session",
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = {
                    onDismiss()
                    onResumeLastVideo()
                }
            )

            // Shortcut 3: Secure Privacy Vault
            DashboardMenuItemRow(
                icon = Icons.Rounded.Lock,
                title = "Privacy Vault",
                subtitle = "PIN protected salted media safe",
                accentColor = MaterialTheme.colorScheme.tertiary,
                onClick = {
                    onDismiss()
                    onOpenSecureFolder()
                }
            )

            // Shortcut 4: Media Servers
            DashboardMenuItemRow(
                icon = Icons.Rounded.Dns,
                title = "Media Servers",
                subtitle = "Jellyfin, Navidrome & Audiobookshelf",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = {
                    onDismiss()
                    onOpenMediaServers()
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(14.dp))

            // Section Title: Bottom Bar & Hub Toggles (1-tap ON/OFF)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NAVIGATION BAR & HUBS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenTorrentSetup()
                    },
                    shape = CircleShape,
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Torrent Setup", fontSize = 11.sp)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            MenuBarSwitchRow(
                title = "Torrent Hub Tab",
                subtitle = "Hero showcase, categories & direct magnet streaming",
                checked = "TORRENT" in enabledServerTabs,
                onCheckedChange = { AppSettings.setServerTabEnabled("TORRENT", it) }
            )
            MenuBarSwitchRow(
                title = "Jellyfin Tab",
                subtitle = "Movies, shows, libraries & demo showcase",
                checked = "JELLYFIN" in enabledServerTabs,
                onCheckedChange = { AppSettings.setServerTabEnabled("JELLYFIN", it) }
            )
            MenuBarSwitchRow(
                title = "Streams Tab",
                subtitle = "Direct HLS, DASH & online streams in nav bar",
                checked = "STREAMS" in enabledNavTabs,
                onCheckedChange = { AppSettings.setNavTabEnabled("STREAMS", it) }
            )
            MenuBarSwitchRow(
                title = "Clean Folders-Only Home",
                subtitle = "Hide extra top quick tiles so Home shows pure folders",
                checked = cleanHomeLayout,
                onCheckedChange = { AppSettings.setCleanHomeLayout(it) }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(14.dp))

            // Section Title: Preferences & About
            Text(
                text = "PREFERENCES & SUPPORT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                ),
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )

            // Settings
            DashboardMenuItemRow(
                icon = Icons.Rounded.Settings,
                title = "Settings & Player Controls",
                subtitle = "Dual engines, gestures, decoder, subtitles",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = {
                    onDismiss()
                    onOpenSettings()
                }
            )

            // Share App
            DashboardMenuItemRow(
                icon = Icons.Rounded.Share,
                title = "Share MPVX Player",
                subtitle = "Share the player with friends and family",
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = {
                    onDismiss()
                    shareApp(context)
                }
            )

            // About
            DashboardMenuItemRow(
                icon = Icons.Rounded.Info,
                title = "About MPVX Player",
                subtitle = "Version, licenses, libmpv & ExoPlayer engine info",
                accentColor = MaterialTheme.colorScheme.tertiary,
                onClick = {
                    onDismiss()
                    onOpenAbout()
                }
            )
        }
    }
}

@Composable
private fun DashboardMenuItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(11.dp),
            color = accentColor.copy(alpha = 0.12f),
            border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(13.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.5.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun MenuBarSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        MpvxSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun shareApp(context: Context) {
    try {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(
                Intent.EXTRA_TEXT,
                "Check out MPVX Player — Dual-Engine HD & Ultra Video Player"
            )
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share MPVX Player"))
    } catch (_: Exception) {
    }
}
