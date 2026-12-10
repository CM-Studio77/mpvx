package com.cmstudio.player.ui

import java.util.LinkedHashMap
import java.util.UUID

/**
 * Fixed: replaces the pattern of packing full queue URI/title lists into Intent extras,
 * which causes TransactionTooLargeException when the list exceeds ~500 KB of Binder buffer.
 *
 * Usage:
 *   val token = QueueTransferStore.putQueue(uris, titles)   // in source Activity
 *   intent.putExtra("queue_token", token)
 *
 *   val (uris, titles) = QueueTransferStore.takeQueue(intent.getStringExtra("queue_token"))
 *       ?: Pair(emptyList(), emptyList())                   // in destination Activity
 *
 * Entries are automatically evicted once stale (> MAX_ENTRIES) using an LRU-ordered map.
 * takeQueue() removes the entry; getQueue() preserves it for config-change replay.
 */
object QueueTransferStore {

    private const val MAX_ENTRIES = 16

    private val lock = Any()

    // LinkedHashMap with access-order = false → insertion-order LRU eviction
    private val store: LinkedHashMap<String, Pair<List<String>, List<String>>> =
        object : LinkedHashMap<String, Pair<List<String>, List<String>>>(MAX_ENTRIES + 1, 0.75f, false) {
            override fun removeEldestEntry(
                eldest: Map.Entry<String, Pair<List<String>, List<String>>>?
            ): Boolean = size > MAX_ENTRIES
        }

    /**
     * Stores [uris] and [titles] and returns a short opaque token to pass in an Intent extra.
     * Both lists are defensively copied.
     */
    fun putQueue(uris: List<String>, titles: List<String>): String {
        val token = UUID.randomUUID().toString()
        synchronized(lock) {
            store[token] = uris.toList() to titles.toList()
        }
        return token
    }

    /**
     * Returns the queue for [token] without removing it (safe across config changes / multiple reads).
     * Returns null if the token is unknown or null.
     */
    fun getQueue(token: String?): Pair<List<String>, List<String>>? {
        if (token.isNullOrBlank()) return null
        return synchronized(lock) { store[token] }
    }

    /**
     * Returns the queue for [token] and removes it from the store.
     * Returns null if the token is unknown or null.
     */
    fun takeQueue(token: String?): Pair<List<String>, List<String>>? {
        if (token.isNullOrBlank()) return null
        return synchronized(lock) { store.remove(token) }
    }

    /** Clears all stored queues (call on app low-memory if desired). */
    fun clear() {
        synchronized(lock) { store.clear() }
    }
}
