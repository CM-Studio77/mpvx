package com.cmstudio.player.net

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.cmstudio.player.engine.PlaybackEngineResolver
import com.cmstudio.player.ui.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Persists real thumbnails for online & remote video streams:
 * 1) Real video frames captured locally while streaming (ExoPlayer or libmpv) so streams with
 *    expiring tokens, HLS/DASH manifests, or LAN/SMB loopback URLs keep real visual previews.
 * 2) Verified artwork/poster URLs from yt-dlp, Jellyfin/Emby, M3U `tvg-logo`, ICY, or catalogs.
 */
object StreamThumbnailStore {

    private const val PREFS_NAME = "mpvx_stream_thumbs_v1"
    private const val KEY_MAP_JSON = "thumb_index_json"
    private const val DIR_NAME = "stream_thumbs"
    private const val MAX_CAPTURED_FILES = 120
    private const val MAX_ARTWORK_ENTRIES = 240

    private val lock = Any()
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    @Volatile
    private var cachedMap: MutableMap<String, ThumbRecord>? = null

    private data class ThumbRecord(
        val capturedPath: String = "",
        val artworkUrl: String = "",
        val updatedAtMs: Long = 0L
    )

    private fun canonicalKey(uriString: String?): String {
        val clean = uriString?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        return clean.substringBefore('#')
    }

    private fun sha256Hex(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun thumbDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun loadMap(context: Context): MutableMap<String, ThumbRecord> {
        cachedMap?.let { return it }
        synchronized(lock) {
            cachedMap?.let { return it }
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_MAP_JSON, "").orEmpty()
            val out = linkedMapOf<String, ThumbRecord>()
            if (raw.isNotBlank()) {
                runCatching {
                    val obj = JSONObject(raw)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val item = obj.optJSONObject(k) ?: continue
                        out[k] = ThumbRecord(
                            capturedPath = item.optString("capturedPath"),
                            artworkUrl = item.optString("artworkUrl"),
                            updatedAtMs = item.optLong("updatedAtMs", 0L)
                        )
                    }
                }
            }
            cachedMap = out
            return out
        }
    }

    private fun persistMapLocked(context: Context, map: MutableMap<String, ThumbRecord>) {
        // Bound map size cleanly so old thumbnails never grow unbounded.
        if (map.size > MAX_ARTWORK_ENTRIES) {
            val ordered = map.entries.sortedByDescending { it.value.updatedAtMs }.take(MAX_ARTWORK_ENTRIES)
            val keepKeys = ordered.map { it.key }.toSet()
            val iter = map.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.key !in keepKeys) {
                    if (entry.value.capturedPath.isNotBlank()) {
                        runCatching { File(entry.value.capturedPath).delete() }
                    }
                    iter.remove()
                }
            }
        }
        val root = JSONObject()
        map.forEach { (k, rec) ->
            root.put(
                k,
                JSONObject()
                    .put("capturedPath", rec.capturedPath)
                    .put("artworkUrl", rec.artworkUrl)
                    .put("updatedAtMs", rec.updatedAtMs)
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MAP_JSON, root.toString())
            .apply()
        _revision.value = _revision.value + 1L
    }

    fun registerArtwork(context: Context, streamUri: String?, artworkUrl: String?) {
        val key = canonicalKey(streamUri)
        val art = artworkUrl?.trim().orEmpty()
        if (key.isEmpty() || art.isEmpty()) return
        synchronized(lock) {
            val map = loadMap(context)
            val prev = map[key]
            if (prev?.artworkUrl == art) return
            map[key] = ThumbRecord(
                capturedPath = prev?.capturedPath.orEmpty(),
                artworkUrl = art,
                updatedAtMs = System.currentTimeMillis()
            )
            persistMapLocked(context, map)
        }
    }

    fun hasCapturedFrame(context: Context, streamUri: String?): Boolean {
        val key = canonicalKey(streamUri)
        if (key.isEmpty()) return false
        synchronized(lock) {
            val path = loadMap(context)[key]?.capturedPath.orEmpty()
            return path.isNotBlank() && File(path).let { it.isFile && it.length() > 512L }
        }
    }

    fun saveCapturedFrame(context: Context, streamUri: String?, sourceBitmap: Bitmap): Boolean {
        val key = canonicalKey(streamUri)
        if (key.isEmpty() || sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) {
            return false
        }
        val appCtx = context.applicationContext
        return runCatching {
            val maxW = 480
            val scaled = if (sourceBitmap.width > maxW) {
                val targetH = ((sourceBitmap.height.toFloat() / sourceBitmap.width.toFloat()) * maxW).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(sourceBitmap, maxW, targetH, true)
            } else {
                sourceBitmap
            }
            val dir = thumbDir(appCtx)
            val targetFile = File(dir, "${sha256Hex(key)}.jpg")
            val tmpFile = File(dir, "${targetFile.name}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                fos.flush()
            }
            if (scaled !== sourceBitmap) {
                scaled.recycle()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }

            synchronized(lock) {
                val map = loadMap(appCtx)
                val prev = map[key]
                map[key] = ThumbRecord(
                    capturedPath = targetFile.absolutePath,
                    artworkUrl = prev?.artworkUrl.orEmpty(),
                    updatedAtMs = System.currentTimeMillis()
                )
                // Cap disk JPEG files
                val capturedEntries = map.entries
                    .filter { it.value.capturedPath.isNotBlank() }
                    .sortedByDescending { it.value.updatedAtMs }
                if (capturedEntries.size > MAX_CAPTURED_FILES) {
                    capturedEntries.drop(MAX_CAPTURED_FILES).forEach { victim ->
                        runCatching { File(victim.value.capturedPath).delete() }
                        map[victim.key] = victim.value.copy(capturedPath = "")
                    }
                }
                persistMapLocked(appCtx, map)
            }
            true
        }.getOrDefault(false)
    }

    fun resolveThumbnailUri(context: Context, uri: Uri?): Uri? {
        uri ?: return null
        val key = canonicalKey(uri.toString())
        if (key.isNotEmpty()) {
            val rec = synchronized(lock) { loadMap(context)[key] }
            if (rec != null) {
                val localFile = rec.capturedPath.takeIf { it.isNotBlank() }?.let(::File)
                if (localFile != null && localFile.isFile && localFile.length() > 512L) {
                    return Uri.fromFile(localFile)
                }
                if (rec.artworkUrl.isNotBlank()) {
                    return runCatching { Uri.parse(rec.artworkUrl) }.getOrNull()
                }
            }
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme == "file" || scheme == "content" || scheme.isEmpty()) return uri
        if ((scheme == "http" || scheme == "https") && AppSettings.networkThumbnailsEnabled.value) {
            extractYoutubeThumbnailUrl(uri.toString())?.let { ytThumb ->
                return runCatching { Uri.parse(ytThumb) }.getOrNull()
            }
            val raw = uri.toString()
            val isLoopback = raw.contains("://127.0.0.1") || raw.contains("://localhost")
            val isManifest = PlaybackEngineResolver.inferStreamingMimeType(raw) != null
            if (!isLoopback && !isManifest) {
                return uri
            }
        }
        return null
    }

    private val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val YT_PATH_REGEX = Regex("^/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11})")
    private val YT_QUERY_V_REGEX = Regex("(?:^|[?&])v=([A-Za-z0-9_-]{11})(?:[&#]|$)")

    internal fun extractYoutubeThumbnailUrl(rawUrl: String): String? {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return null
        val parsed = runCatching { java.net.URI(clean) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") return null
        val host = parsed.host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val path = parsed.path.orEmpty()
        val videoId = when {
            host == "youtu.be" -> {
                path.trimStart('/').substringBefore('/').takeIf { YT_ID_REGEX.matches(it) }
            }
            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtube-nocookie.com" -> {
                val queryV = parsed.rawQuery?.let { q -> YT_QUERY_V_REGEX.find(q)?.groupValues?.getOrNull(1) }
                queryV ?: YT_PATH_REGEX.find(path)?.groupValues?.getOrNull(1)
            }
            else -> null
        } ?: return null
        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    fun resolveThumbnailModel(context: Context, uri: Uri?): Any? {
        val resolved = resolveThumbnailUri(context, uri) ?: return null
        return if (resolved.scheme.equals("file", ignoreCase = true) && !resolved.path.isNullOrBlank()) {
            File(resolved.path!!)
        } else {
            resolved
        }
    }
}
