package com.cmstudio.player.ui

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.cmstudio.player.ui.model.MediaVideoItem
import com.cmstudio.player.ui.network.NetworkPlaybackHeaders
import com.cmstudio.player.ui.player.ModernPlayerActivity
import com.cmstudio.player.ui.theme.MpvxTheme

class ModernHomeActivity : ComponentActivity() {

    private val viewModel: MediaViewModel by viewModels()
    private var requestedNavTab by mutableStateOf<String?>(null)
    private var openDownloadsRequested by mutableStateOf(false)
    private var incomingTorrentLink by mutableStateOf<String?>(null)
    private var lastResumeRefreshMs: Long = 0L

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val mediaGranted = permissions.entries.any { (perm, granted) ->
            granted && perm != Manifest.permission.POST_NOTIFICATIONS
        }
        if (mediaGranted) {
            viewModel.loadMedia()
        }
    }

    private val deleteMediaLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(this, "Video deleted", Toast.LENGTH_SHORT).show()
            viewModel.loadMedia()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastResumeRefreshMs = android.os.SystemClock.elapsedRealtime()
        AppSettings.init(this)
        val initialDark = when (AppSettings.darkMode.value.uppercase()) {
            "DARK" -> true
            "LIGHT" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        applyEdgeToEdgeMode(initialDark)
        com.cmstudio.player.ui.music.AudioPlayerManager.init(this)
        checkAndRequestPermissions()
        handleIncomingIntent(intent)

        setContent {
            val darkMode by AppSettings.darkMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (darkMode.uppercase()) {
                "DARK" -> true
                "LIGHT" -> false
                else -> systemDark
            }

            LaunchedEffect(effectiveDark) {
                applyEdgeToEdgeMode(effectiveDark)
            }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.cmstudio.player.engine.MpvEngineController.warmAssets(this@ModernHomeActivity)
                }
            }
            val themePreset by AppSettings.themePreset.collectAsState()
            val isAmoled by AppSettings.isAmoled.collectAsState()
            val customPrimary by AppSettings.customPrimaryColor.collectAsState()
            val customAccent by AppSettings.customAccentColor.collectAsState()
            val customBg by AppSettings.customBackgroundColor.collectAsState()
            val customSurface by AppSettings.customSurfaceColor.collectAsState()

            MpvxTheme(
                darkTheme = effectiveDark,
                themePreset = themePreset,
                isAmoled = isAmoled,
                customPrimaryArgb = customPrimary,
                customAccentArgb = customAccent,
                customBackgroundArgb = customBg,
                customSurfaceArgb = customSurface
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val continueWatching by viewModel.continueWatching.collectAsState()
                    val recentlyAdded by viewModel.recentlyAdded.collectAsState()
                    val allVideos by viewModel.allVideos.collectAsState()
                    val allScannedVideos by viewModel.allScannedVideos.collectAsState()
                    val folders by viewModel.folders.collectAsState()
                    val historyEntries by viewModel.historyEntries.collectAsState()
                    val watchStreakGoal by viewModel.watchStreakGoal.collectAsState()

                    MainScreen(
                        continueWatchingVideos = continueWatching,
                        recentlyAddedVideos = recentlyAdded,
                        allVideos = allVideos,
                        allScannedVideos = allScannedVideos,
                        folders = folders,
                        historyEntries = historyEntries,
                        watchStreakGoal = watchStreakGoal,
                        requestedDestinationId = requestedNavTab,
                        onConsumeRequestedDestination = { requestedNavTab = null },
                        onVideoClick = { video ->
                            playVideo(video.uri, video.title, queue = allVideos)
                        },
                        onVideoQueuePlay = { video, queue ->
                            playVideo(video.uri, video.title, queue = queue)
                        },
                        onPlayUriWithTitle = { uri, title, startPos ->
                            playVideo(uri, title, startPositionMs = startPos)
                        },
                        onPlayNetworkStreamClick = { streamUrl ->
                            try {
                                val resolvedTitle = com.cmstudio.player.net.StreamTitleResolver.resolveBestTitle(
                                    explicitTitle = null,
                                    uriString = streamUrl,
                                    contentDisposition = null,
                                    fallback = ""
                                ).takeIf { it.isNotBlank() }
                                playVideo(Uri.parse(streamUrl), resolvedTitle)
                            } catch (_: Exception) {
                                Toast.makeText(this, "Invalid Stream URL", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPlayResolvedStream = { streamUrl, streamTitle, extraAudioUrl, headers ->
                            try {
                                val resolvedTitle = com.cmstudio.player.net.StreamTitleResolver.resolveBestTitle(
                                    explicitTitle = streamTitle,
                                    uriString = streamUrl,
                                    contentDisposition = null,
                                    fallback = ""
                                ).takeIf { it.isNotBlank() }
                                playVideo(
                                    uri = Uri.parse(streamUrl),
                                    title = resolvedTitle,
                                    extraAudioUri = extraAudioUrl,
                                    httpHeaders = headers
                                )
                            } catch (_: Exception) {
                                Toast.makeText(this, "Invalid Stream URL", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPlayResolvedQueue = { urls, titles, startIndex ->
                            val targetStr = urls.getOrNull(startIndex) ?: urls.firstOrNull()
                            val targetUri = targetStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            if (targetUri != null) {
                                playVideo(
                                    uri = targetUri,
                                    title = titles.getOrNull(startIndex),
                                    explicitQueueUrls = urls,
                                    explicitQueueTitles = titles,
                                    explicitQueueIndex = startIndex
                                )
                            } else {
                                Toast.makeText(this, "Invalid playlist stream URL", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRefreshLibrary = {
                            viewModel.loadMedia()
                        },
                        onRemoveHistoryEntry = { uri ->
                            viewModel.removeHistoryEntry(uri)
                        },
                        onClearHistory = {
                            viewModel.clearPlaybackHistory()
                        },
                        onDeleteHistoryFiles = { entries ->
                            deleteUris(entries.filter { !it.isNetwork }.map { it.uri }, "file(s)")
                        },
                        onDeleteVideoClick = { video ->
                            deleteVideoItems(listOf(video))
                        },
                        onDeleteVideosBatch = { videos ->
                            deleteVideoItems(videos)
                        },
                        onToggleVideoWatched = { video ->
                            viewModel.toggleVideoWatched(video)
                        },
                        onToggleFolderWatched = { folderId ->
                            viewModel.toggleFolderWatched(folderId)
                        },
                        onOpenSystemPickerFile = { uri ->
                            playVideo(uri, uri.lastPathSegment, queue = emptyList())
                        }
                    )
                    if (openDownloadsRequested) {
                        com.cmstudio.player.ui.streams.DownloadsSheet(
                            onDismiss = { openDownloadsRequested = false },
                            onPlayDownloadedUri = { uri, title ->
                                openDownloadsRequested = false
                                playVideo(uri, title)
                            }
                        )
                    }
                    com.cmstudio.player.ui.streams.TorrentFilesSheet(
                        targetLink = incomingTorrentLink,
                        onDismiss = { incomingTorrentLink = null },
                        onPlayFile = { streamUrl, fileTitle, artUrl, headers ->
                            incomingTorrentLink = null
                            playVideo(
                                uri = Uri.parse(streamUrl),
                                title = fileTitle,
                                httpHeaders = headers,
                                artworkUrl = artUrl
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastResumeRefreshMs >= 2_500L) {
            lastResumeRefreshMs = now
            viewModel.loadMedia()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == "com.cmstudio.player.action.SHORTCUT_VIDEOS") {
            requestedNavTab = "HOME"
        }
        if (intent?.getBooleanExtra(com.cmstudio.player.download.StreamDownloadService.EXTRA_OPEN_DOWNLOADS, false) == true) {
            openDownloadsRequested = true
        }
        val openTab = intent?.getStringExtra("open_tab")
        if (!openTab.isNullOrBlank()) {
            requestedNavTab = openTab
        } else if (intent?.getBooleanExtra("open_music", false) == true) {
            requestedNavTab = "MUSIC"
        }

        val sharedText = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotBlank() }
        } else null
        val streamExtraUri = if (intent?.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else null
        val incomingUri = intent?.data
            ?: streamExtraUri
            ?: intent?.getStringExtra("video_uri")?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: extractSharedDeepLinkToken(sharedText)?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (incomingUri != null && isPrivateAppFilePath(incomingUri.toString(), applicationInfo.dataDir)) {
            Toast.makeText(this, "Blocked access to private app file URI", Toast.LENGTH_SHORT).show()
            return
        }
        if (incomingUri != null && incomingUri.scheme.equals("mpvx", ignoreCase = true) &&
            incomingUri.host.equals("syncplay", ignoreCase = true)
        ) {
            val invite = com.cmstudio.player.syncplay.SyncplayProtocol.parseInviteUri(incomingUri.toString())
            if (invite != null) {
                com.cmstudio.player.syncplay.SyncplayManager.saveCredentialsFromInvite(this, invite)
                requestedNavTab = "NETWORK"
                Toast.makeText(
                    this,
                    "Watch Party room #${invite.room} loaded — enter username & tap Join!",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }
        val uriString = incomingUri?.toString()
        val mimeType = intent?.type
        if (!uriString.isNullOrBlank() && com.cmstudio.player.ui.servers.TorrentMagnetParser.isTorrentOrMagnet(uriString, mimeType)) {
            incomingTorrentLink = com.cmstudio.player.ui.servers.TorrentMagnetParser.normalizeSource(uriString) ?: uriString
            return
        }
        if (incomingUri != null && (intent?.action == Intent.ACTION_VIEW || intent?.action == Intent.ACTION_SEND || intent?.hasExtra("video_uri") == true)) {
            val resolvedTitle = intent.getStringExtra("video_title")?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra("title")?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra("name")?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra("filename")?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra(Intent.EXTRA_TITLE)?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
            playVideo(incomingUri, resolvedTitle)
        }
    }

    private fun playVideo(
        uri: Uri,
        title: String? = null,
        queue: List<MediaVideoItem> = emptyList(),
        startPositionMs: Long = -1L,
        extraAudioUri: String? = null,
        httpHeaders: Map<String, String> = emptyMap(),
        explicitQueueUrls: List<String> = emptyList(),
        explicitQueueTitles: List<String> = emptyList(),
        explicitQueueIndex: Int = 0,
        artworkUrl: String? = null
    ) {
        if (httpHeaders.isNotEmpty()) {
            NetworkPlaybackHeaders.registerForUrl(uri.toString(), httpHeaders)
            extraAudioUri?.takeIf { it.isNotBlank() }?.let { audioStr ->
                NetworkPlaybackHeaders.registerForUrl(audioStr, httpHeaders)
            }
        }
        val cleanArt = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanArt != null) {
            com.cmstudio.player.net.StreamThumbnailStore.registerArtwork(applicationContext, uri.toString(), cleanArt)
        }
        val intent = Intent(this, ModernPlayerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(uri, "video/*")
            putExtra("video_uri", uri.toString())
            if (!title.isNullOrBlank()) putExtra("video_title", title)
            if (cleanArt != null) putExtra("stream_artwork_url", cleanArt)
            if (startPositionMs >= 0L) putExtra("start_position_ms", startPositionMs)
            if (!extraAudioUri.isNullOrBlank()) putExtra("extra_audio_uri", extraAudioUri)
            if (httpHeaders.isNotEmpty()) {
                putExtra("http_headers_json", org.json.JSONObject(httpHeaders).toString())
            }
            httpHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value?.let { ua ->
                putExtra("http_user_agent", ua)
            }
            httpHeaders.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value?.let { ref ->
                putExtra("http_referer", ref)
            }
            if (explicitQueueUrls.isNotEmpty()) {
                val safeTitles = if (explicitQueueTitles.size == explicitQueueUrls.size) {
                    explicitQueueTitles
                } else {
                    explicitQueueUrls.mapIndexed { i, _ -> explicitQueueTitles.getOrNull(i) ?: "Track ${i + 1}" }
                }
                val token = QueueTransferStore.putQueue(explicitQueueUrls, safeTitles)
                putExtra("queue_token", token)
                putExtra("queue_index", explicitQueueIndex.coerceIn(0, explicitQueueUrls.lastIndex))
            } else if (queue.isNotEmpty()) {
                val uris = queue.map { it.uri.toString() }
                val titles = queue.map { it.title }
                val idx = queue.indexOfFirst { it.uri == uri }.coerceAtLeast(0)
                val token = QueueTransferStore.putQueue(uris, titles)
                putExtra("queue_token", token)
                putExtra("queue_index", idx)
            }
            val matchingFolder = queue.firstOrNull { it.uri == uri }
            matchingFolder?.let { item ->
                if (item.folderId.isNotBlank()) putExtra("folder_id", item.folderId)
                if (item.folderName.isNotBlank()) putExtra("folder_name", item.folderName)
                if (item.relativePath.isNotBlank()) putExtra("folder_path", item.relativePath)
            }
            putExtra("from_home", true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
            .onFailure { Toast.makeText(this, "Unable to start player activity", Toast.LENGTH_SHORT).show() }
    }

    private fun deleteVideoItems(videos: List<MediaVideoItem>) {
        deleteUris(videos.map { it.uri }, "video(s)")
    }

    private fun deleteUris(uris: List<Uri>, noun: String) {
        if (uris.isEmpty()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val mediaStoreUris = uris.filter { it.scheme == "content" && it.authority == MediaStore.AUTHORITY }
                val safUris = uris.filter { it.scheme == "content" && it.authority != MediaStore.AUTHORITY }
                val fileUris = uris.filter { it.scheme == "file" && !it.path.isNullOrBlank() }
                if (mediaStoreUris.isNotEmpty()) {
                    val pendingIntent = MediaStore.createDeleteRequest(contentResolver, mediaStoreUris)
                    deleteMediaLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                }
                var nonMsDeleted = 0
                safUris.forEach { u ->
                    val ok = runCatching {
                        android.provider.DocumentsContract.deleteDocument(contentResolver, u)
                    }.getOrDefault(false)
                    if (ok) nonMsDeleted++
                }
                if (fileUris.isNotEmpty()) {
                    fileUris.forEach { u ->
                        val f = java.io.File(u.path!!)
                        if (runCatching { f.delete() }.getOrDefault(false)) nonMsDeleted++
                    }
                }
                if (nonMsDeleted > 0) {
                    Toast.makeText(this, "Deleted $nonMsDeleted $noun", Toast.LENGTH_SHORT).show()
                    viewModel.loadMedia()
                } else if (mediaStoreUris.isEmpty() && fileUris.isNotEmpty()) {
                    Toast.makeText(this, "Delete restricted for direct file paths on Android 11+", Toast.LENGTH_SHORT).show()
                } else if (mediaStoreUris.isEmpty() && safUris.isNotEmpty()) {
                    Toast.makeText(this, "Could not delete selected document(s)", Toast.LENGTH_SHORT).show()
                }
                return
            }
            var deletedCount = 0
            uris.forEach { uri ->
                if (uri.scheme == "content") {
                    deletedCount += contentResolver.delete(uri, null, null)
                } else if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    if (java.io.File(uri.path!!).delete()) deletedCount++
                }
            }
            if (deletedCount > 0) {
                Toast.makeText(this, "Deleted $deletedCount $noun", Toast.LENGTH_SHORT).show()
                viewModel.loadMedia()
            } else {
                Toast.makeText(this, "Could not delete selected files", Toast.LENGTH_SHORT).show()
            }
        } catch (securityException: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && securityException is RecoverableSecurityException) {
                val intentSender = securityException.userAction.actionIntent.intentSender
                deleteMediaLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } else {
                Toast.makeText(this, "Permission required to delete files", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Delete failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED
            ) {
                permissions.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (permissions.isNotEmpty()) {
            requestPermissionLauncher.launch(permissions.toTypedArray())
        }
    }

    private fun applyEdgeToEdgeMode(isDarkMode: Boolean? = null) {
        val dark = isDarkMode ?: when (AppSettings.darkMode.value.uppercase()) {
            "DARK" -> true
            "LIGHT" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val statusBarStyle = if (dark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = statusBarStyle,
            navigationBarStyle = statusBarStyle,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val windowBgColor = if (dark) {
            if (AppSettings.isAmoled.value) 0xFF000000.toInt() else 0xFF121318.toInt()
        } else {
            0xFFF8F9FE.toInt()
        }
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBgColor))
    }
}

private val SHARED_DEEP_LINK_REGEX = Regex(
    """(magnet:\?[^\s"'<>]+|\b(?:https?|rtsp|rtmp|torrent|mpvx)://[^\s"'<>]+)""",
    RegexOption.IGNORE_CASE
)

internal fun extractSharedDeepLinkToken(rawText: String?): String? {
    val clean = rawText?.trim().orEmpty()
    if (clean.isEmpty()) return null
    val matched = SHARED_DEEP_LINK_REGEX.find(clean)?.value ?: return null
    return matched.trimEnd('.', ',', ';', ')', ']')
}

internal fun isPrivateAppFilePath(rawUri: String?, runtimeDataDir: String?): Boolean {
    val trimmed = rawUri?.trim().orEmpty()
    if (!trimmed.startsWith("file://", ignoreCase = true) && !trimmed.startsWith("/")) return false
    val rawPath = trimmed.removePrefix("file://").removePrefix("FILE://")
        .substringBefore('?').substringBefore('#')
    val decoded = runCatching {
        java.net.URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(rawPath)
    val canonical = runCatching { java.io.File(decoded).canonicalPath }.getOrDefault(decoded)
    val lower = canonical.replace('\\', '/').lowercase(java.util.Locale.ROOT)
        .replace(Regex("""^[a-z]:"""), "")
    val lowerRuntime = runtimeDataDir?.replace('\\', '/')?.trimEnd('/')?.lowercase(java.util.Locale.ROOT)
        ?.replace(Regex("""^[a-z]:"""), "").orEmpty()
    return (lowerRuntime.isNotEmpty() && (lower == lowerRuntime || lower.startsWith("$lowerRuntime/"))) ||
        Regex("""^/data/data/com\.cmstudio\.player(?:\.debug)?(?:/|$)""").containsMatchIn(lower) ||
        Regex("""^/data/user/\d+/com\.cmstudio\.player(?:\.debug)?(?:/|$)""").containsMatchIn(lower)
}
