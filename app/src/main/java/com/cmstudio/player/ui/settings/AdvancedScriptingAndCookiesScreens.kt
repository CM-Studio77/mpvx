package com.cmstudio.player.ui.settings

import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.cmstudio.player.engine.MpvLuaScriptManager
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.CustomPlayerButton
import com.cmstudio.player.ui.player.CustomPlayerButtonCatalog
import com.cmstudio.player.ui.theme.extendedColors
import java.io.File
import java.net.URI
import java.util.UUID
import com.cmstudio.player.ui.theme.MpvxSwitch

object NetscapeCookiesFormatter {
    private fun sanitizeToken(raw: String): String =
        raw.replace("\r", "").replace("\n", "").replace("\t", "").trim()

    fun buildCookiesTxt(websiteUrl: String, rawCookieHeader: String): String {
        val parsedUri = runCatching { URI(websiteUrl.trim()) }.getOrNull()
        val host = parsedUri?.host?.lowercase(java.util.Locale.ROOT)?.removePrefix("www.")
            ?.let(::sanitizeToken)
            ?.takeIf { it.isNotBlank() } ?: "example.com"
        val isHttps = parsedUri?.scheme?.equals("https", ignoreCase = true) ?: true
        val secureFlag = if (isHttps) "TRUE" else "FALSE"
        val domain = ".$host"
        val sb = StringBuilder()
        sb.appendLine("# Netscape HTTP Cookie File")
        rawCookieHeader.split(';').forEach { pair ->
            val trimmed = pair.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val name = sanitizeToken(trimmed.substring(0, eqIdx))
                val value = sanitizeToken(trimmed.substring(eqIdx + 1))
                if (name.isNotEmpty()) {
                    sb.appendLine("$domain\tTRUE\t/\t$secureFlag\t2147483647\t$name\t$value")
                }
            }
        }
        return sb.toString()
    }
}

@Composable
internal fun LuaScriptsManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scriptsEnabled by AppSettings.enableLuaScripts.collectAsState()
    val enabledSet by AppSettings.enabledLuaScripts.collectAsState()
    var reloadNonce by remember { mutableIntStateOf(0) }
    val scripts by produceState(emptyList<com.cmstudio.player.engine.MpvUserScript>(), context, enabledSet, reloadNonce) {
        value = withContext(Dispatchers.IO) { MpvLuaScriptManager.listScripts(context.applicationContext, enabledSet) }
    }

    var editingFileName by remember { mutableStateOf<String?>(null) }
    var draftName by remember { mutableStateOf("custom_script.lua") }
    var draftBody by remember { mutableStateOf(MpvLuaScriptManager.STARTER_LUA_TEMPLATE) }
    var showEditorDialog by remember { mutableStateOf(false) }

    SettingsSubScreen(
        title = "Lua & JS Scripts",
        subtitle = "Create, toggle & edit scripts inside mpv/scripts",
        onBack = onBack
    ) {
        item {
            SettingsCard {
                SwitchPreferenceRow(
                    title = "Enable User MPV Scripts",
                    subtitle = "Load checked .lua / .js scripts when libmpv initializes",
                    checked = scriptsEnabled
                ) { AppSettings.setEnableLuaScripts(it) }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Text(
                    "Directory: ${MpvLuaScriptManager.scriptsDir(context).absolutePath}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        editingFileName = null
                        draftName = "script_${scripts.size + 1}.lua"
                        draftBody = MpvLuaScriptManager.STARTER_LUA_TEMPLATE
                        showEditorDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create New Lua / JS Script")
                }
            }
        }

        if (scripts.isEmpty()) {
            item {
                SettingsCard {
                    Text("No scripts stored yet", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Tap \"Create New Lua / JS Script\" above to author a custom script cleanly inside MPVX.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(scripts.size, key = { idx -> scripts[idx].name }) { idx ->
                val item = scripts[idx]
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${if (item.isJavascript) "JavaScript" else "Lua"} • ${item.sizeBytes} bytes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        MpvxSwitch(
                            checked = item.enabled && scriptsEnabled,
                            enabled = scriptsEnabled,
                            onCheckedChange = { AppSettings.toggleEnabledLuaScript(item.name) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            editingFileName = item.name
                            draftName = item.name
                            scope.launch {
                                draftBody = withContext(Dispatchers.IO) {
                                    MpvLuaScriptManager.readScript(context.applicationContext, item.name)
                                }
                                showEditorDialog = true
                            }
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                        OutlinedButton(onClick = {
                            val shareUri = runCatching {
                                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", item.file)
                            }.getOrNull()
                            if (shareUri != null) {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Share ${item.name}")) }
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    MpvLuaScriptManager.deleteScript(context.applicationContext, item.name)
                                }
                                if (item.name in enabledSet) {
                                    AppSettings.setEnabledLuaScripts(enabledSet - item.name)
                                }
                                reloadNonce++
                            }
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete script", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        AlertDialog(
            onDismissRequest = { showEditorDialog = false },
            title = { Text(if (editingFileName == null) "New MPV Script" else "Edit ${editingFileName!!}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Filename (.lua or .js)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftBody,
                        onValueChange = { draftBody = it },
                        label = { Text("Script Source") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val nameSnapshot = draftName
                    val bodySnapshot = draftBody
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            MpvLuaScriptManager.saveScript(context.applicationContext, nameSnapshot, bodySnapshot)
                        }
                        AppSettings.setEnabledLuaScripts(enabledSet + saved.name)
                        reloadNonce++
                        showEditorDialog = false
                        Toast.makeText(context, "Saved ${saved.name}", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditorDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomPlayerButtonsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val buttonsJson by AppSettings.customPlayerButtonsJson.collectAsState()
    val buttons = remember(buttonsJson) { CustomPlayerButtonCatalog.deserialize(buttonsJson) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftCmd by remember { mutableStateOf("") }

    fun saveButtons(next: List<CustomPlayerButton>) {
        AppSettings.setCustomPlayerButtonsJson(CustomPlayerButtonCatalog.serialize(next))
    }

    SettingsSubScreen(
        title = "Custom Player Buttons",
        subtitle = "Quick MPV command shortcuts shown inside the player drawer",
        onBack = onBack
    ) {
        item {
            SettingsCard {
                Text("Add Starter Command Preset", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomPlayerButtonCatalog.starterPresets.forEach { preset ->
                        val exists = buttons.any { it.title == preset.title }
                        FilterChip(
                            selected = exists,
                            onClick = {
                                if (!exists) {
                                    saveButtons(buttons + preset.copy(id = UUID.randomUUID().toString()))
                                    Toast.makeText(context, "Added ${preset.title}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            label = { Text("+ ${preset.title}") }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.extendedColors.cardBorder)
                Button(
                    onClick = {
                        draftTitle = ""
                        draftCmd = ""
                        showCreateDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Custom Command Button")
                }
            }
        }

        items(buttons.size, key = { idx -> buttons[idx].id }) { idx ->
            val btn = buttons[idx]
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(btn.title, fontWeight = FontWeight.Bold)
                        Text(
                            btn.commandText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MpvxSwitch(
                        checked = btn.enabled,
                        onCheckedChange = { checked ->
                            saveButtons(buttons.map { if (it.id == btn.id) it.copy(enabled = checked) else it })
                        }
                    )
                    IconButton(onClick = {
                        saveButtons(buttons.filterNot { it.id == btn.id })
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Custom Button", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Button Label") },
                        placeholder = { Text("Toggle Subtitles") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftCmd,
                        onValueChange = { draftCmd = it },
                        label = { Text("MPV Input Command(s)") },
                        placeholder = { Text("cycle sub") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = draftTitle.trim().isNotEmpty() && draftCmd.trim().isNotEmpty(),
                    onClick = {
                        saveButtons(buttons + CustomPlayerButton(title = draftTitle.trim(), commandText = draftCmd.trim()))
                        showCreateDialog = false
                    }
                ) { Text("Save Button") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
internal fun WebsiteCookieLoginDialog(
    customUserAgent: String,
    onDismiss: () -> Unit,
    onCookiesSaved: (File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var websiteUrl by rememberSaveable { mutableStateOf("") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                (parent as? android.view.ViewGroup)?.removeView(this)
                destroy()
            }
            webView = null
        }
    }

    fun normalizedHttpsUrl(): String? {
        val v = websiteUrl.trim()
        if (v.isEmpty()) return null
        val candidate = if (v.startsWith("https://", ignoreCase = true)) v
        else if (v.startsWith("http://", ignoreCase = true)) return null
        else if ("://" in v) return null
        else "https://$v"
        val parsed = runCatching { URI(candidate) }.getOrNull() ?: return null
        return if (parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()) candidate else null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    Text("Website Cookie Sign-In", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(onClick = {
                            val cm = CookieManager.getInstance()
                            cm.removeAllCookies {
                                runCatching { cm.flush() }
                            }
                            Toast.makeText(context, "WebView session cleared", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Clear")
                        }
                        TextButton(onClick = {
                            val url = normalizedHttpsUrl()
                            if (url == null) {
                                Toast.makeText(context, "Enter a valid https:// website URL first", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            scope.launch {
                                val rawCookies = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val cm = CookieManager.getInstance()
                                        cm.flush()
                                        cm.getCookie(url).orEmpty()
                                    }.getOrDefault("")
                                }
                                if (rawCookies.isBlank()) {
                                    Toast.makeText(context, "Sign in first so session cookies are captured", Toast.LENGTH_SHORT).show()
                                } else {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val f = File(context.applicationContext.filesDir, "ytdl/cookies.txt")
                                            f.parentFile?.mkdirs()
                                            f.writeText(NetscapeCookiesFormatter.buildCookiesTxt(url, rawCookies))
                                            f
                                        }.getOrNull()
                                    }
                                    if (saved != null) {
                                        onCookiesSaved(saved)
                                        onDismiss()
                                    } else {
                                        Toast.makeText(context, "Failed to save cookies file", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }) {
                            Text("Use Session", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = websiteUrl,
                        onValueChange = { websiteUrl = it },
                        label = { Text("HTTPS Website URL") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val target = normalizedHttpsUrl()
                        if (target == null) {
                            loadError = "Only valid https:// URLs are allowed"
                        } else {
                            loadError = null
                            websiteUrl = target
                            webView?.loadUrl(target)
                        }
                    }) { Text("Go") }
                }
                if (!loadError.isNullOrBlank()) {
                    Text(
                        text = loadError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            val safeUa = customUserAgent.replace(Regex("[\\r\\n]+"), " ").trim()
                            if (safeUa.isNotBlank()) {
                                settings.userAgentString = safeUa
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase(java.util.Locale.ROOT)
                                    return scheme != "https"
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?
                                ) {
                                    loadError = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) websiteUrl = url
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        loadError = error?.description?.toString() ?: "Failed to load page"
                                    }
                                }
                            }
                            webView = this
                            normalizedHttpsUrl()?.let { loadUrl(it) }
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}
