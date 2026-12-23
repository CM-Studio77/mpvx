package com.cmstudio.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.preference.PreferenceManager
import androidx.annotation.Keep
import com.cmstudio.player.ui.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Locale

@Keep
data class PlaybackHistoryEntry(
    val uri: Uri,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAtMs: Long,
    val played: Boolean,
    val pinned: Boolean,
    val isNetwork: Boolean,
    val mimeType: String = "video/*"
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val isAudio: Boolean
        get() = mimeType.startsWith("audio/", ignoreCase = true)
}

/**
 * Pure-JVM representation of a recorded local or network playback history item.
 */
data class PlaybackHistoryRecord(
    val uriString: String,
    val title: String,
    val mimeType: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAtMs: Long,
    val played: Boolean,
    val pinned: Boolean,
    val isNetwork: Boolean
)

/**
 * Unified playback history bridge supporting BOTH local device videos (`content://`, `file://`, SAF)
 * and network streams (`http://`, `https://`, `rtsp://`, etc.).
 *
 * Legacy `History.java` ignores non-network URIs (`if (!isNetworkUri(uri)) return`), so this bridge
 * persists a complete local + network JSON timeline while keeping `History` & `Prefs` synchronized.
 */
object PlaybackHistoryBridge {

    internal const val KEY_UNIFIED_HISTORY = "mpvx_unified_history_json"
    private const val MAX_HISTORY_ITEMS = 120

    private val _historyRevision = MutableStateFlow(0L)
    val historyRevision: StateFlow<Long> = _historyRevision.asStateFlow()

    private val cacheLock = Any()
    private val ioWriterScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Volatile
    private var cachedDefaultRecords: List<PlaybackHistoryRecord>? = null
    @Volatile
    private var cachedPrefsRef: SharedPreferences? = null

    private fun defaultPrefs(context: Context): SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    private fun getOrLoadDefaultRecords(app: Context): List<PlaybackHistoryRecord> {
        val prefs = defaultPrefs(app)
        val cached = cachedDefaultRecords
        if (cached != null && cachedPrefsRef === prefs) {
            return cached
        }
        return synchronized(cacheLock) {
            val current = cachedDefaultRecords
            if (current != null && cachedPrefsRef === prefs) {
                return current
            }
            loadLocalRecordsFromPrefs(prefs).also {
                cachedDefaultRecords = it
                cachedPrefsRef = prefs
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun clearInMemoryCacheForTest() {
        synchronized(cacheLock) {
            cachedDefaultRecords = null
            cachedPrefsRef = null
        }
    }

    fun isNetworkScheme(uriString: String): Boolean {
        val lower = uriString.trim().lowercase(Locale.ROOT)
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("udp://") ||
            lower.startsWith("rtp://")
    }

    /**
     * Normalizes `/sdcard/...` and `/storage/emulated/0/...` paths so `file://` launches and
     * MediaStore `content://` scans correlate accurately.
     */
    fun normalizeStoragePath(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val decoded = try {
            // Preserve literal '+' characters in file names / storage paths.
            URLDecoder.decode(trimmed.replace("+", "%2B"), "UTF-8")
        } catch (_: Throwable) {
            trimmed
        }
        return decoded
            .removePrefix("file://")
            .replace("/sdcard/", "/storage/emulated/0/")
            .trimEnd('/')
            .lowercase(Locale.ROOT)
    }

    fun extractFileName(uriOrPath: String?): String {
        val clean = uriOrPath?.trim()?.substringBefore('?')?.substringBefore('#').orEmpty()
        if (clean.isEmpty()) return ""
        val decoded = try {
            URLDecoder.decode(clean.replace("+", "%2B"), "UTF-8")
        } catch (_: Throwable) {
            clean
        }
        val segment = decoded.substringAfterLast('/')
        return if (segment.contains('.')) segment.lowercase(Locale.ROOT) else ""
    }

    fun isWatchedByThreshold(positionMs: Long, durationMs: Long, thresholdPct: Int): Boolean {
        if (thresholdPct <= 0 || durationMs <= 0L) return false
        val clamped = thresholdPct.coerceIn(50, 100)
        return positionMs >= (durationMs * clamped) / 100L
    }

    internal fun loadLocalRecordsFromPrefs(prefs: SharedPreferences): List<PlaybackHistoryRecord> {
        val raw = prefs.getString(KEY_UNIFIED_HISTORY, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uriStr = obj.optString("uri", "")
                    if (uriStr.isBlank()) continue
                    add(
                        PlaybackHistoryRecord(
                            uriString = uriStr,
                            title = obj.optString("title", "").ifBlank {
                                extractFileName(uriStr).ifBlank { uriStr }
                            },
                            mimeType = obj.optString("mimeType", "video/*"),
                            positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                            lastPlayedAtMs = obj.optLong("lastPlayedAtMs", 0L).coerceAtLeast(0L),
                            played = obj.optBoolean("played", false),
                            pinned = obj.optBoolean("pinned", false),
                            isNetwork = obj.optBoolean("isNetwork", isNetworkScheme(uriStr))
                        )
                    )
                }
            }.sortedByDescending { it.lastPlayedAtMs }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun saveRecordsToPrefs(prefs: SharedPreferences, records: List<PlaybackHistoryRecord>) {
        val arr = JSONArray()
        records.sortedByDescending { it.lastPlayedAtMs }
            .take(MAX_HISTORY_ITEMS)
            .forEach { rec ->
                arr.put(JSONObject().apply {
                    put("uri", rec.uriString)
                    put("title", rec.title)
                    put("mimeType", rec.mimeType)
                    put("positionMs", rec.positionMs)
                    put("durationMs", rec.durationMs)
                    put("lastPlayedAtMs", rec.lastPlayedAtMs)
                    put("played", rec.played)
                    put("pinned", rec.pinned)
                    put("isNetwork", rec.isNetwork)
                })
            }
        prefs.edit().putString(KEY_UNIFIED_HISTORY, arr.toString()).apply()
    }

    internal fun recordEntryToPrefs(
        prefs: SharedPreferences,
        uriString: String,
        title: String?,
        mimeType: String?,
        positionMs: Long,
        durationMs: Long,
        rememberPosition: Boolean = true,
        watchedThresholdPct: Int = 95,
        playedOverride: Boolean? = null,
        timestampMs: Long = System.currentTimeMillis()
    ): List<PlaybackHistoryRecord> {
        val cleanUri = uriString.trim()
        if (cleanUri.isEmpty()) return loadLocalRecordsFromPrefs(prefs)
        val existing = loadLocalRecordsFromPrefs(prefs)
        val updatedList = mergeUpdatedRecord(
            existing = existing,
            uriString = cleanUri,
            title = title,
            mimeType = mimeType,
            positionMs = positionMs,
            durationMs = durationMs,
            rememberPosition = rememberPosition,
            watchedThresholdPct = watchedThresholdPct,
            playedOverride = playedOverride,
            timestampMs = timestampMs
        )
        saveRecordsToPrefs(prefs, updatedList)
        return updatedList
    }

    internal fun mergeUpdatedRecord(
        existing: List<PlaybackHistoryRecord>,
        uriString: String,
        title: String?,
        mimeType: String?,
        positionMs: Long,
        durationMs: Long,
        rememberPosition: Boolean = true,
        watchedThresholdPct: Int = 95,
        playedOverride: Boolean? = null,
        timestampMs: Long = System.currentTimeMillis()
    ): List<PlaybackHistoryRecord> {
        val cleanUri = uriString.trim()
        if (cleanUri.isEmpty()) return existing
        val mutable = existing.toMutableList()
        val normPath = normalizeStoragePath(cleanUri)
        val fileName = extractFileName(cleanUri)
        val cleanTitleKey = title?.trim()?.lowercase(Locale.ROOT).orEmpty()

        val matchIdx = mutable.indexOfFirst { item ->
            item.uriString == cleanUri ||
                (normPath.isNotEmpty() && normalizeStoragePath(item.uriString) == normPath) ||
                (!isNetworkScheme(cleanUri) && !item.isNetwork && (
                    (fileName.isNotEmpty() && !fileName.all(Char::isDigit) && extractFileName(item.uriString) == fileName) ||
                        (cleanTitleKey.isNotEmpty() && item.title.trim().lowercase(Locale.ROOT) == cleanTitleKey &&
                            (durationMs <= 0L || item.durationMs <= 0L || kotlin.math.abs(durationMs - item.durationMs) < 2000L))
                    ))
        }
        val prev = if (matchIdx >= 0) mutable.removeAt(matchIdx) else null

        val safeDuration = durationMs.coerceAtLeast(prev?.durationMs ?: 0L).coerceAtLeast(0L)
        val safePosition = if (rememberPosition) positionMs.coerceAtLeast(0L) else (prev?.positionMs ?: 0L)
        val cleanCandidate = title?.trim()?.takeIf {
            it.isNotEmpty() && !com.cmstudio.player.net.StreamTitleResolver.isOpaqueStreamToken(it)
        }
        val prevValidTitle = prev?.title?.trim()?.takeIf {
            it.isNotBlank() && !com.cmstudio.player.net.StreamTitleResolver.isOpaqueStreamToken(it)
        }
        val resolvedTitle = cleanCandidate
            ?: prevValidTitle
            ?: com.cmstudio.player.net.StreamTitleResolver.resolveBestTitle(
                explicitTitle = null,
                uriString = cleanUri,
                contentDisposition = null,
                fallback = extractFileName(cleanUri).ifBlank {
                    com.cmstudio.player.net.StreamTitleResolver.safeSourceLabel(cleanUri, null)
                }
            )
        val resolvedPlayed = playedOverride ?: isWatchedByThreshold(safePosition, safeDuration, watchedThresholdPct)

        val updated = PlaybackHistoryRecord(
            uriString = cleanUri,
            title = resolvedTitle,
            mimeType = mimeType?.takeIf { it.isNotBlank() } ?: prev?.mimeType ?: "video/*",
            positionMs = safePosition,
            durationMs = safeDuration,
            lastPlayedAtMs = timestampMs,
            played = resolvedPlayed,
            pinned = prev?.pinned ?: false,
            isNetwork = isNetworkScheme(cleanUri)
        )
        mutable.add(0, updated)
        return mutable
    }

    internal fun setWatchedStateInPrefs(
        prefs: SharedPreferences,
        uriString: String,
        title: String?,
        durationMs: Long,
        watched: Boolean,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val existing = loadLocalRecordsFromPrefs(prefs)
        val existingRec = findMatchingRecord(existing, uriString, title)
        val dur = durationMs.coerceAtLeast(existingRec?.durationMs ?: 0L)
        val targetPos = if (watched) dur else 0L
        recordEntryToPrefs(
            prefs = prefs,
            uriString = existingRec?.uriString ?: uriString,
            title = title ?: existingRec?.title,
            mimeType = existingRec?.mimeType ?: "video/*",
            positionMs = targetPos,
            durationMs = dur,
            rememberPosition = true,
            watchedThresholdPct = 95,
            playedOverride = watched,
            timestampMs = timestampMs
        )
    }

    internal fun findMatchingRecord(
        records: List<PlaybackHistoryRecord>,
        uriString: String,
        fallbackTitle: String? = null
    ): PlaybackHistoryRecord? {
        records.firstOrNull { it.uriString == uriString }?.let { return it }
        val normPath = normalizeStoragePath(uriString)
        if (normPath.isNotEmpty()) {
            records.firstOrNull { normalizeStoragePath(it.uriString) == normPath }?.let { return it }
        }
        val candidateName = extractFileName(uriString).ifBlank {
            extractFileName(fallbackTitle)
        }
        if (candidateName.isNotEmpty() && !isNetworkScheme(uriString)) {
            records.firstOrNull { !it.isNetwork && extractFileName(it.uriString) == candidateName }?.let { return it }
        }
        return null
    }

    internal fun findBestSavedPosition(
        prefs: SharedPreferences,
        uriString: String,
        fallbackTitle: String? = null
    ): Long {
        val records = loadLocalRecordsFromPrefs(prefs)
        val rec = findMatchingRecord(records, uriString, fallbackTitle) ?: return 0L
        return if (rec.played) 0L else rec.positionMs
    }

    internal fun removeEntryFromPrefs(prefs: SharedPreferences, uriString: String) {
        val normPath = normalizeStoragePath(uriString)
        val filtered = loadLocalRecordsFromPrefs(prefs).filterNot { item ->
            item.uriString == uriString ||
                (normPath.isNotEmpty() && normalizeStoragePath(item.uriString) == normPath)
        }
        saveRecordsToPrefs(prefs, filtered)
    }

    internal fun clearAllHistoryPrefs(prefs: SharedPreferences) {
        prefs.edit().remove(KEY_UNIFIED_HISTORY).apply()
    }

    fun savedPositionFor(context: Context, uri: Uri, fallbackTitle: String? = null): Long {
        val app = context.applicationContext
        val rec = findMatchingRecord(getOrLoadDefaultRecords(app), uri.toString(), fallbackTitle)
        return if (rec != null && !rec.played) rec.positionMs else 0L
    }

    fun savedDurationFor(context: Context, uri: Uri, fallbackTitle: String? = null): Long {
        val app = context.applicationContext
        return findMatchingRecord(getOrLoadDefaultRecords(app), uri.toString(), fallbackTitle)
            ?.durationMs ?: 0L
    }

    fun loadHistory(context: Context): List<PlaybackHistoryEntry> {
        val app = context.applicationContext
        return getOrLoadDefaultRecords(app).mapNotNull { rec ->
            val parsedUri = runCatching { Uri.parse(rec.uriString) }.getOrNull() ?: return@mapNotNull null
            PlaybackHistoryEntry(
                uri = parsedUri,
                title = rec.title,
                positionMs = rec.positionMs,
                durationMs = rec.durationMs,
                lastPlayedAtMs = rec.lastPlayedAtMs,
                played = rec.played,
                pinned = rec.pinned,
                isNetwork = rec.isNetwork,
                mimeType = rec.mimeType
            )
        }
    }

    fun recordPlayback(
        context: Context,
        uri: Uri,
        title: String?,
        mimeType: String?,
        positionMs: Long,
        durationMs: Long,
        rememberPosition: Boolean = true
    ) {
        val app = context.applicationContext
        val sharedPrefs = defaultPrefs(app)
        val threshold = AppSettings.watchedThresholdPct.value
        val safeDuration = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceAtLeast(0L)
        val updatedSnapshot: List<PlaybackHistoryRecord> = synchronized(cacheLock) {
            val existing = getOrLoadDefaultRecords(app)
            mergeUpdatedRecord(
                existing = existing,
                uriString = uri.toString(),
                title = title,
                mimeType = mimeType,
                positionMs = safePos,
                durationMs = safeDuration,
                rememberPosition = rememberPosition,
                watchedThresholdPct = threshold
            ).also {
                cachedDefaultRecords = it
                cachedPrefsRef = sharedPrefs
            }
        }
        _historyRevision.update { it + 1L }
        ioWriterScope.launch {
            saveRecordsToPrefs(sharedPrefs, updatedSnapshot)
        }
    }

    fun setWatchedState(
        context: Context,
        uri: Uri,
        title: String?,
        durationMs: Long,
        watched: Boolean
    ) {
        val app = context.applicationContext
        val sharedPrefs = defaultPrefs(app)
        val updatedSnapshot: List<PlaybackHistoryRecord> = synchronized(cacheLock) {
            val existing = getOrLoadDefaultRecords(app)
            val existingRec = findMatchingRecord(existing, uri.toString(), title)
            val dur = durationMs.coerceAtLeast(existingRec?.durationMs ?: 0L)
            val targetPos = if (watched) dur else 0L
            mergeUpdatedRecord(
                existing = existing,
                uriString = existingRec?.uriString ?: uri.toString(),
                title = title ?: existingRec?.title,
                mimeType = existingRec?.mimeType ?: "video/*",
                positionMs = targetPos,
                durationMs = dur,
                rememberPosition = true,
                watchedThresholdPct = 95,
                playedOverride = watched
            ).also {
                cachedDefaultRecords = it
                cachedPrefsRef = sharedPrefs
            }
        }
        _historyRevision.update { it + 1L }
        ioWriterScope.launch {
            saveRecordsToPrefs(sharedPrefs, updatedSnapshot)
        }
    }

    fun removeHistoryEntry(context: Context, uri: Uri) {
        val app = context.applicationContext
        val sharedPrefs = defaultPrefs(app)
        val target = uri.toString()
        val normPath = normalizeStoragePath(target)
        val updatedSnapshot: List<PlaybackHistoryRecord> = synchronized(cacheLock) {
            getOrLoadDefaultRecords(app).filterNot { item ->
                item.uriString == target ||
                    (normPath.isNotEmpty() && normalizeStoragePath(item.uriString) == normPath)
            }.also {
                cachedDefaultRecords = it
                cachedPrefsRef = sharedPrefs
            }
        }
        _historyRevision.update { it + 1L }
        ioWriterScope.launch {
            saveRecordsToPrefs(sharedPrefs, updatedSnapshot)
        }
    }

    suspend fun removeHistoryEntriesAsync(context: Context, uris: List<Uri>) = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext
        val app = context.applicationContext
        val sharedPrefs = defaultPrefs(app)
        val targets = uris.map { it.toString() }.toSet()
        val normTargets = targets.mapNotNull { normalizeStoragePath(it).takeIf(String::isNotEmpty) }.toSet()
        val updatedSnapshot = synchronized(cacheLock) {
            getOrLoadDefaultRecords(app).filterNot { item ->
                item.uriString in targets || normalizeStoragePath(item.uriString) in normTargets
            }.also {
                cachedDefaultRecords = it
                cachedPrefsRef = sharedPrefs
            }
        }
        _historyRevision.update { it + 1L }
        ioWriterScope.launch {
            saveRecordsToPrefs(sharedPrefs, updatedSnapshot)
        }
    }

    fun clearHistory(context: Context) {
        val app = context.applicationContext
        val sharedPrefs = defaultPrefs(app)
        synchronized(cacheLock) {
            cachedDefaultRecords = emptyList()
            cachedPrefsRef = sharedPrefs
        }
        _historyRevision.update { it + 1L }
        ioWriterScope.launch {
            clearAllHistoryPrefs(sharedPrefs)
            runCatching { app.deleteFile("positions") }
            runCatching { app.deleteFile("durations") }
        }
    }

    // ── Async helpers (IO-safe, never block Main thread) ──────────────────────

    /** Loads history on [Dispatchers.IO]; safe to call from any coroutine or LaunchedEffect. */
    suspend fun loadHistoryAsync(context: Context): List<PlaybackHistoryEntry> =
        withContext(Dispatchers.IO) { loadHistory(context) }

    /** Returns the saved resume position on [Dispatchers.IO]. */
    suspend fun savedPositionForAsync(context: Context, uri: Uri, fallbackTitle: String? = null): Long =
        withContext(Dispatchers.IO) { savedPositionFor(context, uri, fallbackTitle) }

    /** Records playback on [Dispatchers.IO]; safe to call from onPause / onDestroy. */
    suspend fun recordPlaybackAsync(
        context: Context,
        uri: Uri,
        title: String?,
        mimeType: String?,
        positionMs: Long,
        durationMs: Long,
        rememberPosition: Boolean = true
    ) = withContext(Dispatchers.IO) {
        recordPlayback(context, uri, title, mimeType, positionMs, durationMs, rememberPosition)
    }

    /** Removes a single history entry on [Dispatchers.IO]. */
    suspend fun removeHistoryEntryAsync(context: Context, uri: Uri) =
        withContext(Dispatchers.IO) { removeHistoryEntry(context, uri) }

    /** Clears all history on [Dispatchers.IO]. */
    suspend fun clearHistoryAsync(context: Context) =
        withContext(Dispatchers.IO) { clearHistory(context) }
}
