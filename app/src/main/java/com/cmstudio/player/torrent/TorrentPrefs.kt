package com.cmstudio.player.torrent

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistent preferences for the built-in BitTorrent streaming engine.
 * Safe to read and update before [init] is called (e.g. in pure-JVM unit tests).
 */
object TorrentPrefs {

    private const val PREFS_NAME = "mpvx_torrent_prefs"

    private const val KEY_KEEP_CACHE_ENABLED = "keep_cache_enabled"
    private const val KEY_CACHE_LIMIT_GB = "cache_limit_gb"
    private const val KEY_CACHE_RETENTION_HOURS = "cache_retention_hours"
    private const val KEY_UPLOAD_CAP_BPS = "upload_cap_bytes_per_sec"
    private const val KEY_BATTERY_FRIENDLY_PEERS = "battery_friendly_peers"
    private const val KEY_WIFI_ONLY_WARNING = "wifi_only_warning"
    private const val KEY_AUTO_PREFETCH_NEXT = "auto_prefetch_next_episode"

    const val DEFAULT_CACHE_LIMIT_GB = 5
    const val DEFAULT_CACHE_RETENTION_HOURS = 24
    const val DEFAULT_UPLOAD_CAP_BYTES_PER_SEC = 0L

    val ALLOWED_CACHE_LIMIT_GB = listOf(2, 5, 10)
    val ALLOWED_RETENTION_HOURS = listOf(24, 168)
    val UPLOAD_CAP_OPTIONS_BYTES_PER_SEC = listOf(0L, 131_072L, 524_288L, 1_048_576L)

    @Volatile private var prefs: SharedPreferences? = null

    private val _keepCacheEnabled = MutableStateFlow(false)
    val keepCacheEnabled: StateFlow<Boolean> = _keepCacheEnabled.asStateFlow()

    private val _cacheLimitGb = MutableStateFlow(DEFAULT_CACHE_LIMIT_GB)
    val cacheLimitGb: StateFlow<Int> = _cacheLimitGb.asStateFlow()

    private val _cacheRetentionHours = MutableStateFlow(DEFAULT_CACHE_RETENTION_HOURS)
    val cacheRetentionHours: StateFlow<Int> = _cacheRetentionHours.asStateFlow()

    private val _uploadCapBytesPerSec = MutableStateFlow(DEFAULT_UPLOAD_CAP_BYTES_PER_SEC)
    val uploadCapBytesPerSec: StateFlow<Long> = _uploadCapBytesPerSec.asStateFlow()

    private val _batteryFriendlyPeers = MutableStateFlow(false)
    val batteryFriendlyPeers: StateFlow<Boolean> = _batteryFriendlyPeers.asStateFlow()

    private val _wifiOnlyWarning = MutableStateFlow(true)
    val wifiOnlyWarning: StateFlow<Boolean> = _wifiOnlyWarning.asStateFlow()

    private val _autoPrefetchNextEpisode = MutableStateFlow(true)
    val autoPrefetchNextEpisode: StateFlow<Boolean> = _autoPrefetchNextEpisode.asStateFlow()

    fun init(ctx: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = runCatching {
                val appCtx = ctx.applicationContext ?: ctx
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }.getOrNull() ?: return
            prefs = sp
            runCatching {
                _keepCacheEnabled.value = sp.getBoolean(KEY_KEEP_CACHE_ENABLED, false)
                val storedLimit = sp.getInt(KEY_CACHE_LIMIT_GB, DEFAULT_CACHE_LIMIT_GB)
                _cacheLimitGb.value = if (storedLimit in ALLOWED_CACHE_LIMIT_GB) storedLimit else DEFAULT_CACHE_LIMIT_GB
                val storedRetention = sp.getInt(KEY_CACHE_RETENTION_HOURS, DEFAULT_CACHE_RETENTION_HOURS)
                _cacheRetentionHours.value = if (storedRetention in ALLOWED_RETENTION_HOURS) storedRetention else DEFAULT_CACHE_RETENTION_HOURS
                _uploadCapBytesPerSec.value = sp.getLong(KEY_UPLOAD_CAP_BPS, DEFAULT_UPLOAD_CAP_BYTES_PER_SEC).coerceAtLeast(0L)
                _batteryFriendlyPeers.value = sp.getBoolean(KEY_BATTERY_FRIENDLY_PEERS, false)
                _wifiOnlyWarning.value = sp.getBoolean(KEY_WIFI_ONLY_WARNING, true)
                _autoPrefetchNextEpisode.value = sp.getBoolean(KEY_AUTO_PREFETCH_NEXT, true)
            }
        }
    }

    fun setKeepCacheEnabled(enabled: Boolean) {
        _keepCacheEnabled.value = enabled
        runCatching { prefs?.edit()?.putBoolean(KEY_KEEP_CACHE_ENABLED, enabled)?.apply() }
    }

    fun setCacheLimitGb(gb: Int) {
        val normalized = if (gb in ALLOWED_CACHE_LIMIT_GB) gb else DEFAULT_CACHE_LIMIT_GB
        _cacheLimitGb.value = normalized
        runCatching { prefs?.edit()?.putInt(KEY_CACHE_LIMIT_GB, normalized)?.apply() }
    }

    fun setCacheRetentionHours(hours: Int) {
        val normalized = if (hours in ALLOWED_RETENTION_HOURS) hours else DEFAULT_CACHE_RETENTION_HOURS
        _cacheRetentionHours.value = normalized
        runCatching { prefs?.edit()?.putInt(KEY_CACHE_RETENTION_HOURS, normalized)?.apply() }
    }

    fun setUploadCapBytesPerSec(bytesPerSec: Long) {
        val normalized = bytesPerSec.coerceAtLeast(0L)
        _uploadCapBytesPerSec.value = normalized
        runCatching { prefs?.edit()?.putLong(KEY_UPLOAD_CAP_BPS, normalized)?.apply() }
    }

    fun setBatteryFriendlyPeers(enabled: Boolean) {
        _batteryFriendlyPeers.value = enabled
        runCatching { prefs?.edit()?.putBoolean(KEY_BATTERY_FRIENDLY_PEERS, enabled)?.apply() }
    }

    fun setWifiOnlyWarning(enabled: Boolean) {
        _wifiOnlyWarning.value = enabled
        runCatching { prefs?.edit()?.putBoolean(KEY_WIFI_ONLY_WARNING, enabled)?.apply() }
    }

    fun setAutoPrefetchNextEpisode(enabled: Boolean) {
        _autoPrefetchNextEpisode.value = enabled
        runCatching { prefs?.edit()?.putBoolean(KEY_AUTO_PREFETCH_NEXT, enabled)?.apply() }
    }

    fun isMeteredNetwork(context: Context): Boolean = runCatching {
        val appCtx = context.applicationContext ?: context
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        cm.isActiveNetworkMetered
    }.getOrDefault(false)
}
