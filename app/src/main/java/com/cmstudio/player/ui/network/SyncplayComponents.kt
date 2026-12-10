package com.cmstudio.player.ui.network

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cmstudio.player.QrCode
import com.cmstudio.player.syncplay.SyncplayManager
import com.cmstudio.player.syncplay.SyncplayProtocol

/**
 * Full-screen/tab Watch Together (Syncplay) panel for Network hub and in-player modal sheet.
 */
@Composable
fun SyncplayPanel(
    modifier: Modifier = Modifier,
    darkOverlayStyle: Boolean = false
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SyncplayManager.init(context) }

    val state by SyncplayManager.state.collectAsState()
    val chatMessages by SyncplayManager.chatMessages.collectAsState()
    val saved = remember(state.room, state.isConnected) { SyncplayManager.loadSavedCredentials(context) }

    var host by remember(saved.host) { mutableStateOf(saved.host) }
    var port by remember(saved.port) { mutableStateOf(saved.port.toString()) }
    var username by remember(saved.username) { mutableStateOf(saved.username) }
    var room by remember(saved.room) { mutableStateOf(saved.room) }
    var password by remember { mutableStateOf(saved.password) }
    var chatDraft by remember { mutableStateOf("") }
    var showInviteQrDialog by remember { mutableStateOf(false) }

    val cardColor = if (darkOverlayStyle) Color(0xFF141822) else MaterialTheme.colorScheme.surfaceContainer
    val textColor = if (darkOverlayStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (darkOverlayStyle) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
    ) {
        item(key = "syncplay_header_card") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cardColor, contentColor = textColor),
                border = BorderStroke(
                    1.dp,
                    if (state.isConnected) Color(0xFF10B981).copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (state.isConnected) Color(0xFF10B981).copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = if (state.isConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Watch Together (Syncplay)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = textColor
                            )
                            Text(
                                text = if (state.isConnected) {
                                    "Connected as ${state.username.orEmpty()} in #${state.room.orEmpty()}" +
                                        (state.lastRttMs?.let { " • ${it}ms" } ?: "")
                                } else {
                                    "Synchronize play, pause & seeks with friends over TCP"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.isConnected) Color(0xFF10B981) else mutedColor
                            )
                        }
                    }

                    if (state.isConnected) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Participants (${state.users.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        )
                        if (state.users.isEmpty()) {
                            Text("Waiting for room roster...", style = MaterialTheme.typography.bodySmall, color = mutedColor)
                        } else {
                            state.users.forEach { user ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (user == state.username) Color(0xFF38BDF8) else mutedColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (user == state.username) "$user (You)" else user,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (user == state.username) FontWeight.Bold else FontWeight.Normal,
                                        color = textColor
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        val inviteLink = remember(host, port, state.room) {
                            SyncplayProtocol.buildInviteUri(
                                host = host.ifBlank { "syncplay.pl" },
                                port = port.toIntOrNull() ?: 8999,
                                room = state.room.orEmpty().ifBlank { room }
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val shareTxt = "Join my MPVX Watch Party!\nRoom: #${state.room.orEmpty()}\nHost: $host:${port.toIntOrNull() ?: 8999}\nInvite: $inviteLink"
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareTxt)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(send, "Share Watch Party Invite")) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Invite")
                            }
                            OutlinedButton(
                                onClick = { showInviteQrDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("QR Invite")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = mutedColor.copy(alpha = 0.25f))
                        Text("Quick Party Reactions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = textColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("🔥", "😂", "😱", "👏", "❤️", "🍿").forEach { reaction ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    modifier = Modifier.clickable { SyncplayManager.sendChatMessage(reaction) }
                                ) {
                                    Text(reaction, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                }
                            }
                        }

                        Text("Party Chat", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = textColor)
                        if (chatMessages.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                chatMessages.takeLast(6).forEach { msg ->
                                    Text(
                                        text = "${msg.sender}: ${msg.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = textColor
                                    )
                                }
                            }
                        } else {
                            Text("Send an emoji or message to everyone in #${state.room.orEmpty()}.", style = MaterialTheme.typography.bodySmall, color = mutedColor)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatDraft,
                                onValueChange = { chatDraft = it },
                                placeholder = { Text("Say hi to room...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = chatDraft.isNotBlank(),
                                onClick = {
                                    SyncplayManager.sendChatMessage(chatDraft)
                                    chatDraft = ""
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send Chat")
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { SyncplayManager.disconnect() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Leave Room & Disconnect")
                        }

                        if (showInviteQrDialog) {
                            val qrBmp = remember(inviteLink) { QrCode.of(inviteLink, 520) }
                            AlertDialog(
                                onDismissRequest = { showInviteQrDialog = false },
                                title = { Text("Scan to Join #${state.room.orEmpty()}", fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (qrBmp != null) {
                                            Image(
                                                bitmap = qrBmp.asImageBitmap(),
                                                contentDescription = "Watch Party QR Code",
                                                modifier = Modifier
                                                    .size(210.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color.White)
                                                    .padding(8.dp)
                                            )
                                        }
                                        Text(
                                            text = inviteLink,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showInviteQrDialog = false }) { Text("Done") }
                                }
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = host,
                                onValueChange = { host = it },
                                label = { Text("Server Host") },
                                singleLine = true,
                                modifier = Modifier.weight(2.2f)
                            )
                            OutlinedTextField(
                                value = port,
                                onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            placeholder = { Text("e.g. Alex") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = room,
                            onValueChange = { room = it },
                            label = { Text("Room Name") },
                            placeholder = { Text("e.g. MovieNight") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Room Password (Optional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (state.connectionFailed || !state.error.isNullOrBlank()) {
                            Text(
                                text = state.error ?: "Failed to connect to Syncplay server",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Button(
                            onClick = {
                                val parsedPort = port.toIntOrNull() ?: 8999
                                SyncplayManager.connect(
                                    context = context,
                                    host = host,
                                    port = parsedPort,
                                    username = username,
                                    room = room,
                                    password = password
                                )
                            },
                            enabled = !state.isConnecting &&
                                host.isNotBlank() &&
                                username.isNotBlank() &&
                                room.isNotBlank() &&
                                (port.toIntOrNull() ?: 0) in 1..65535,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (state.isConnecting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Connecting...")
                            } else {
                                Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Join Syncplay Room")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncplayPlayerSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E121B),
        contentColor = Color.White
    ) {
        SyncplayPanel(
            darkOverlayStyle = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
