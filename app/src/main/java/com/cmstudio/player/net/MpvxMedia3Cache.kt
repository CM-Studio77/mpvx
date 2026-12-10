package com.cmstudio.player.net

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Shared LRU disk cache for progressive HTTP(S) streams played by Media3 ExoPlayer.
 * Keeping a bounded local chunk cache prevents rebuffering and dropped sockets on transient
 * CDN hiccups or seek/track-switch re-reads, while gracefully falling back to direct HTTP
 * reads if cache initialization ever fails.
 */
@OptIn(UnstableApi::class)
object MpvxMedia3Cache {
    private const val CACHE_DIR_NAME = "media3_stream_cache"
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    fun getOrCreate(context: Context): SimpleCache? {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: runCatching {
                val appCtx = context.applicationContext
                val cacheDir = File(appCtx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                SimpleCache(
                    cacheDir,
                    LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                    StandaloneDatabaseProvider(appCtx)
                )
            }.getOrNull()?.also { cache = it }
        }
    }

    fun buildCachedDataSourceFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory
    ): DataSource.Factory {
        val appCtx = context.applicationContext
        val diskCache = getOrCreate(appCtx)
            ?: return DefaultDataSource.Factory(appCtx, upstreamHttpFactory)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(diskCache)
            .setUpstreamDataSourceFactory(upstreamHttpFactory)
            .setCacheReadDataSourceFactory(FileDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE or CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultDataSource.Factory(appCtx, cacheFactory)
    }
}
