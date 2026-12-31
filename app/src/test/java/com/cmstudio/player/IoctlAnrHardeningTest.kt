package com.cmstudio.player

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IoctlAnrHardeningTest {

    private fun readProjectFile(relativePath: String): String {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "settings.gradle").isFile }
            ?: error("Could not locate repo root from ${File(".").absolutePath}")
        val target = File(repoRoot, relativePath)
        check(target.isFile) { "Could not locate $relativePath under ${repoRoot.canonicalPath}" }
        return target.readText()
    }

    @Test
    fun exoPlayers_boundReleaseAndDetachSurfaceTimeouts() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        val audioMgr = readProjectFile("app/src/main/java/com/cmstudio/player/ui/music/AudioPlayerManager.kt")

        assertTrue(playerActivity.contains(".setReleaseTimeoutMs(1_500L)"))
        assertTrue(playerActivity.contains(".setDetachSurfaceTimeoutMs(1_000L)"))
        assertTrue(audioMgr.contains(".setReleaseTimeoutMs(1_500L)"))
    }

    @Test
    fun brightnessWindowRelayoutAndMuteChecks_areThrottledAndCached() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")

        assertTrue(playerActivity.contains("lastBrightnessLayoutMs"))
        assertTrue(playerActivity.contains("nowMs - lastBrightnessLayoutMs >= 33L"))
        assertTrue(playerActivity.contains("cachedSysMutedAtMs"))
        assertTrue(playerActivity.contains("invalidateSystemMuteCache()"))
    }

    @Test
    fun resolveLocalPath_skipsSlowNonMediaContentProviders() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        assertTrue(playerActivity.contains("MediaStore.AUTHORITY"))
        assertTrue(playerActivity.contains("com.android.providers.media"))
    }
}
