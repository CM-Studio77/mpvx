package com.cmstudio.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayConsoleFixesTest {

    private fun readProjectFile(relativePath: String): String {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "settings.gradle").isFile }
            ?: error("Could not locate repo root from ${File(".").absolutePath}")
        val target = File(repoRoot, relativePath)
        check(target.isFile) { "Could not locate $relativePath under ${repoRoot.canonicalPath}" }
        return target.readText()
    }

    @Test
    fun pinchZoom_persistsImmediatelyAndIsNotWipedByAspectChange() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        assertFalse(
            "Aspect ratio switch must not wipe savedPinchZoomScale",
            playerActivity.contains("zoomScaleState = 1.0f\n                            if (AppSettings.rememberPinchZoom.value) AppSettings.setSavedPinchZoomScale(1.0f)")
        )
        assertTrue(
            "onZoomPanChange must save clampedZoom immediately when rememberPinchZoom is enabled",
            playerActivity.contains("AppSettings.setSavedPinchZoomScale(clampedZoom)")
        )
    }

    @Test
    fun playlistsAndFolders_supportReorderShuffleAddFolderAndAsyncBatch() {
        val appSettings = readProjectFile("app/src/main/java/com/cmstudio/player/ui/AppSettings.kt")
        val mainScreen = readProjectFile("app/src/main/java/com/cmstudio/player/ui/MainScreen.kt")
        val libraryScreen = readProjectFile("app/src/main/java/com/cmstudio/player/ui/library/LibraryScreen.kt")

        val movePlaylistCount = Regex("\\bfun movePlaylist\\(").findAll(appSettings).count()
        assertEquals("AppSettings must define movePlaylist exactly once", 1, movePlaylistCount)
        assertTrue(mainScreen.contains("AppSettings.movePlaylist(playlist.id, -1)"))
        assertTrue(mainScreen.contains("AppSettings.movePlaylist(playlist.id, +1)"))
        assertTrue(mainScreen.contains("addVideosToPlaylistAsync(selectedPlaylist.id, ids)"))
        assertTrue(mainScreen.contains("selectedPlaylist.itemUris.toHashSet()"))
        assertTrue(libraryScreen.contains("onShuffleFolder"))
        assertTrue(libraryScreen.contains("onAddFolderToPlaylist"))
        assertTrue(libraryScreen.contains("addVideosToPlaylistAsync(pl.id, ids)"))
    }

    @Test
    fun hudLayoutEditor_providesTapArrowsAndLargerDragTarget() {
        val psdc = readProjectFile("app/src/main/java/com/cmstudio/player/ui/settings/PlayerSettingsDetailComponents.kt")
        assertTrue(psdc.contains("contentDescription = \"Move Left\""))
        assertTrue(psdc.contains("contentDescription = \"Move Right\""))
        assertTrue(psdc.contains(".size(30.dp)"))
    }

    @Test
    fun playStoreMetadata_obeysLimitsAndHasNoZeroTrackingClaim() {
        val title = readProjectFile("fastlane/metadata/android/en-US/title.txt").trimEnd('\r', '\n')
        val shortDesc = readProjectFile("fastlane/metadata/android/en-US/short_description.txt").trimEnd('\r', '\n')
        val fullDesc = readProjectFile("fastlane/metadata/android/en-US/full_description.txt").trimEnd('\r', '\n')

        assertTrue("title too long: ${title.length}", title.length <= 30)
        assertTrue("short description too long: ${shortDesc.length}", shortDesc.length <= 80)
        assertTrue("full description too long: ${fullDesc.length}", fullDesc.length <= 4000)
        assertFalse(fullDesc.contains("zero tracking", ignoreCase = true))
        assertTrue(fullDesc.contains("19 in-app languages"))
        assertTrue(fullDesc.contains("Chromecast"))
        assertTrue(fullDesc.contains("Google TV"))
    }
}
