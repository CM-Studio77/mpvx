package com.cmstudio.player.ui

/**
 * Single source of truth for the bottom-navigation tabs:
 *  - canonical left-to-right display order,
 *  - which tabs are enabled on a fresh install,
 *  - the one-line description shown in the Navigation settings screen.
 *
 * Keeping this in one place stops [AppSettings], the [MainNavDestination] enum
 * and the settings screen from drifting apart when tabs are added or reordered.
 * Media-server destinations (Jellyfin, Navidrome, Audiobooks) are intentionally
 * not part of this list; they are enabled separately through the server tabs.
 */
object NavTabRegistry {

    data class TabSpec(
        val id: String,
        val defaultEnabled: Boolean
    )

    /** Core (non media-server) tabs, in canonical display order. */
    val coreTabs: List<TabSpec> = listOf(
        TabSpec("HOME", defaultEnabled = true),
        TabSpec("LIBRARY", defaultEnabled = true),
        TabSpec("RECENTS", defaultEnabled = true),
        TabSpec("PLAYLISTS", defaultEnabled = true),
        TabSpec("MUSIC", defaultEnabled = true),
        TabSpec("STREAMS", defaultEnabled = false),
        TabSpec("NETWORK", defaultEnabled = true),
        TabSpec("VAULT", defaultEnabled = false)
    )

    /** All core tab ids in canonical order. */
    val allIds: List<String> = coreTabs.map { it.id }

    /** Ids of the tabs that are enabled on a fresh install. */
    val defaultEnabledIds: List<String> = coreTabs.filter { it.defaultEnabled }.map { it.id }

    /** Settings description per tab id. */
    val descriptions: Map<String, String> = mapOf(
        "HOME" to "Resume watching and recently played",
        "LIBRARY" to "All videos, folders, favorites, playlists & storage",
        "RECENTS" to "Playback history with resume positions",
        "PLAYLISTS" to "Custom persistent video queues",
        "MUSIC" to "Local music player, queue & notification controls",
        "STREAMS" to "Direct HLS, DASH, HTTP & RTSP streams",
        "NETWORK" to "Local Network, Stream URL, Media Servers & Syncplay",
        "VAULT" to "PIN-protected private video list"
    )
}
