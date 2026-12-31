package com.cmstudio.player.torrent

import android.content.Context
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

/**
 * Pure-JVM LRU eviction math and safe disk helpers for built-in torrent streaming and resume caches.
 */
object TorrentCacheManager {

    const val RESUME_ROOT_NAME = "mpvx_torrent_resume"
    const val STREAMING_ROOT_NAME = "mpvx_torrent_streaming"

    data class CacheEntry(
        val dir: File,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val key: String
    )

    /**
     * Selects cache entries to evict while strictly preserving [protectedKey].
     * Entries older than [maxAgeMs] are evicted first, followed by oldest `lastModifiedMs`
     * until remaining total size is <= [maxTotalBytes]. Handles [maxTotalBytes] <= 0 safely.
     */
    fun selectDirsToEvict(
        entries: List<CacheEntry>,
        maxTotalBytes: Long,
        maxAgeMs: Long,
        nowMs: Long,
        protectedKey: String?
    ): List<CacheEntry> {
        if (entries.isEmpty()) return emptyList()
        val normProtected = protectedKey?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val toEvict = ArrayList<CacheEntry>()
        val remaining = ArrayList<CacheEntry>(entries.size)
        var protectedBytes = 0L

        val ageExpired = ArrayList<CacheEntry>()
        for (entry in entries) {
            val isProtected = normProtected != null && entry.key.lowercase(Locale.ROOT) == normProtected
            if (isProtected) {
                protectedBytes += entry.sizeBytes.coerceAtLeast(0L)
                continue
            }
            val expired = maxAgeMs >= 0L &&
                entry.lastModifiedMs < nowMs &&
                (nowMs - entry.lastModifiedMs) > maxAgeMs
            if (expired) {
                ageExpired.add(entry)
            } else {
                remaining.add(entry)
            }
        }

        // Evict age-expired entries first (oldest first for deterministic ordering).
        ageExpired.sortWith(compareBy<CacheEntry>({ it.lastModifiedMs }, { it.key }))
        toEvict.addAll(ageExpired)

        val safeMaxTotal = maxTotalBytes.coerceAtLeast(0L)
        var totalRemaining = protectedBytes + remaining.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        remaining.sortWith(compareBy<CacheEntry>({ it.lastModifiedMs }, { it.key }))

        for (entry in remaining) {
            if (maxTotalBytes > 0L && totalRemaining <= safeMaxTotal) break
            toEvict.add(entry)
            totalRemaining -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return toEvict
    }

    /**
     * Safely computes total byte size under [dir], skipping symlinks via canonical path checks.
     */
    fun dirSizeBytes(dir: File): Long = runCatching {
        if (!dir.exists()) return@runCatching 0L
        val rootCanonical = dir.canonicalFile
        if (!dir.isDirectory) {
            if (!dir.isFile) return@runCatching 0L
            val expectedParent = dir.absoluteFile.parentFile?.let { runCatching { it.canonicalFile }.getOrNull() }
            if (expectedParent != null && rootCanonical != File(expectedParent, dir.name)) return@runCatching 0L
            return@runCatching dir.length().coerceAtLeast(0L)
        }
        val rootPrefix = rootCanonical.path + File.separator
        val visited = HashSet<String>()
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val curCanonical = runCatching { current.canonicalFile }.getOrNull() ?: continue
            val curPath = curCanonical.path
            if (curPath != rootCanonical.path && !curPath.startsWith(rootPrefix)) continue
            if (!visited.add(curPath)) continue
            val children = current.listFiles() ?: continue
            for (child in children) {
                val childCanonical = runCatching { child.canonicalFile }.getOrNull() ?: continue
                val childPath = childCanonical.path
                if (!childPath.startsWith(rootPrefix)) continue
                val expectedParent = child.absoluteFile.parentFile?.let { runCatching { it.canonicalFile }.getOrNull() }
                if (expectedParent != null && childCanonical != File(expectedParent, child.name)) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    total += child.length().coerceAtLeast(0L)
                }
            }
        }
        total
    }.getOrDefault(0L)

    fun computeCacheUsageBytes(context: Context): Long {
        return allCacheRoots(context).sumOf { root -> dirSizeBytes(root) }
    }

    fun pruneCache(
        context: Context,
        maxBytes: Long,
        maxAgeMs: Long,
        protectedHash: String?
    ) {
        val safeProtected = protectedHash?.let(::sanitizeInfoHash)?.takeIf { it.isNotEmpty() }
        val roots = resumeRoots(context)
        val entries = ArrayList<CacheEntry>()
        for (root in roots) {
            if (!root.isDirectory) continue
            val children = root.listFiles() ?: continue
            for (child in children) {
                entries.add(
                    CacheEntry(
                        dir = child,
                        sizeBytes = dirSizeBytes(child),
                        lastModifiedMs = runCatching { child.lastModified() }.getOrDefault(0L),
                        key = child.name.lowercase(Locale.ROOT)
                    )
                )
            }
        }
        val evictList = selectDirsToEvict(
            entries = entries,
            maxTotalBytes = maxBytes,
            maxAgeMs = maxAgeMs,
            nowMs = System.currentTimeMillis(),
            protectedKey = safeProtected
        )
        for (entry in evictList) {
            runCatching { entry.dir.deleteRecursively() }
        }
        for (root in roots) {
            runCatching {
                if (root.isDirectory && root.list().isNullOrEmpty()) root.delete()
            }
        }
    }

    fun clearAllTorrentCache(context: Context, protectedHash: String? = null) {
        val safeProtected = protectedHash?.let(::sanitizeInfoHash)?.takeIf { it.isNotEmpty() }
        for (root in allCacheRoots(context)) {
            runCatching {
                if (!root.isDirectory) return@runCatching
                root.listFiles()?.forEach { child ->
                    if (safeProtected != null && child.name.equals(safeProtected, ignoreCase = true)) {
                        return@forEach
                    }
                    runCatching { child.deleteRecursively() }
                }
                if (root.list().isNullOrEmpty()) {
                    runCatching { root.delete() }
                }
            }
        }
    }

    fun resumeRootFor(context: Context, preferExternal: Boolean): File {
        val appCtx = context.applicationContext ?: context
        val externalCache = if (preferExternal) runCatching { appCtx.externalCacheDir }.getOrNull() else null
        return if (externalCache != null) {
            File(externalCache, RESUME_ROOT_NAME)
        } else {
            File(appCtx.cacheDir, RESUME_ROOT_NAME)
        }
    }

    fun resolveResumeDir(context: Context, infoHash: String, preferExternal: Boolean): File {
        val safeHash = sanitizeInfoHash(infoHash)
        require(safeHash.isNotEmpty()) { "Invalid torrent info hash." }
        val root = resumeRootFor(context, preferExternal)
        val candidate = File(root, safeHash)
        val rootCanonical = root.canonicalFile
        val candidateCanonical = candidate.canonicalFile
        require(candidateCanonical.path.startsWith(rootCanonical.path + File.separator)) {
            "Resolved resume directory escaped cache root."
        }
        return candidate
    }

    fun sanitizeInfoHash(infoHash: String): String =
        infoHash.lowercase(Locale.ROOT).filter { it in 'a'..'f' || it in '0'..'9' }

    private fun resumeRoots(context: Context): List<File> {
        val appCtx = context.applicationContext ?: context
        val extCache = runCatching { appCtx.externalCacheDir }.getOrNull()
        return listOfNotNull(
            File(appCtx.cacheDir, RESUME_ROOT_NAME),
            extCache?.let { File(it, RESUME_ROOT_NAME) }
        ).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    }

    private fun allCacheRoots(context: Context): List<File> {
        val appCtx = context.applicationContext ?: context
        val extCache = runCatching { appCtx.externalCacheDir }.getOrNull()
        return listOfNotNull(
            File(appCtx.cacheDir, RESUME_ROOT_NAME),
            File(appCtx.cacheDir, STREAMING_ROOT_NAME),
            extCache?.let { File(it, RESUME_ROOT_NAME) },
            extCache?.let { File(it, STREAMING_ROOT_NAME) }
        ).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    }
}
