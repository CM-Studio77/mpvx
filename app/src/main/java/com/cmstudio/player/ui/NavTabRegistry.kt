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
        TabSpec("MUSIC", defaultEnabled = true),
        TabSpec("RECENTS", defaultEnabled = true),
        TabSpec("PLAYLISTS", defaultEnabled = true),
        TabSpec("STREAMS", defaultEnabled = true),
        TabSpec("NETWORK", defaultEnabled = true),
        TabSpec("VAULT", defaultEnabled = false)
    )

    /** All core tab ids in canonical order. */
    val allIds: List<String> = coreTabs.map { it.id }

    /** Ids of the tabs that are enabled on a fresh install. */
    val defaultEnabledIds: List<String> = coreTabs.filter { it.defaultEnabled }.map { it.id }

    /** Settings description per tab id. */
    val descriptions: Map<String, String> = mapOf(
        "HOME" to "Clean video folders browser",
        "MUSIC" to "Local music player, queue & notification controls",
        "RECENTS" to "Recently played videos & audio with resume positions",
        "PLAYLISTS" to "Custom persistent video queues",
        "STREAMS" to "Built-in BitTorrent hub, magnet links & custom catalogs",
        "NETWORK" to "Local Network, Stream URL, Torrent & Media Servers",
        "VAULT" to "PIN-protected private video list"
    )
}
