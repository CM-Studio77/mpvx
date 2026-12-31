package com.cmstudio.player

import com.cmstudio.player.diagnostics.MpvxTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MpvrxParityAndTelemetryTest {

    private fun readProjectFile(relativePath: String): String {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "settings.gradle").isFile }
            ?: error("Could not locate repo root from ${File(".").absolutePath}")
        val target = File(repoRoot, relativePath)
        check(target.isFile) { "Could not locate $relativePath under ${repoRoot.canonicalPath}" }
        return target.readText()
    }

    @Test
    fun persistentSubtitleOff_updatesGlobalFlagAndSkipsOverrideClobber() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        val mpvController = readProjectFile("app/src/main/java/com/cmstudio/player/engine/MpvEngineController.kt")

        assertTrue(
            "disableTrackType must persist global subtitlesEnabled = false",
            playerActivity.contains("AppSettings.setSubtitlesEnabled(false)")
        )
        assertTrue(
            "selectTrack must guard global setSubtitlesEnabled(true) behind persistOverride",
            playerActivity.contains("if (persistOverride) {\n                        AppSettings.setSubtitlesEnabled(true)") ||
                playerActivity.contains("if (persistOverride && trackType == C.TRACK_TYPE_TEXT)")
        )
        assertTrue(
            "ModernPlayerActivity must forward AppSettings.subtitlesEnabled.value into MPV loadMediaAsync",
            playerActivity.contains("subtitlesEnabled = AppSettings.subtitlesEnabled.value")
        )
        assertTrue(
            "MpvEngineController must disable sid and secondary-sid when subtitlesEnabled is false",
            mpvController.contains("MPVLib.setOptionString(\"sid\", \"no\")") &&
                mpvController.contains("MPVLib.setOptionString(\"secondary-sid\", \"no\")") &&
                mpvController.contains("pendingSubtitlesEnabled")
        )
    }

    @Test
    fun seekOnRelease_preferenceAndHudGuardsAreWired() {
        val appSettings = readProjectFile("app/src/main/java/com/cmstudio/player/ui/AppSettings.kt")
        val settingsUi = readProjectFile("app/src/main/java/com/cmstudio/player/ui/settings/SettingsScreen.kt")
        val classicHud = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/PlayerClassicHudOverlay.kt")
        val bottomRail = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/PlayerBottomControlsRail.kt")

        assertTrue(appSettings.contains("KEY_SEEK_ON_RELEASE = \"pref_seek_on_release\""))
        assertTrue(appSettings.contains("val seekOnRelease: StateFlow<Boolean>"))
        assertTrue(appSettings.contains("fun setSeekOnRelease(enabled: Boolean)"))
        assertTrue(settingsUi.contains("Seek on Release (Smooth Scrub)"))
        assertTrue(classicHud.contains("if (!latestSeekOnRelease)"))
        assertTrue(bottomRail.contains("if (!latestSeekOnRelease)"))
    }

    @Test
    fun inPlayerTorrentSettings_onlyShownDuringBuiltInTorrentPlayback() {
        val playerActivity = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        val videoScreen = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/VideoPlayerScreen.kt")
        val sheetsHost = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/PlayerTrackAndToolsSheetsHost.kt")
        val mediaSheets = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/PlayerMediaSheets.kt")

        assertTrue(playerActivity.contains("isBuiltInTorrentPlayback = isBuiltInTorrentPlayback"))
        assertTrue(playerActivity.contains("showTorrentSettingsSheet = true"))
        assertTrue(videoScreen.contains("onOpenTorrentSettings = onOpenTorrentSettings"))
        assertTrue(sheetsHost.contains("showTorrentSettings = isBuiltInTorrentPlayback"))
        assertTrue(
            mediaSheets.contains("if (showTorrentSettings)") &&
                mediaSheets.contains("\"Torrent Settings\"")
        )
    }

    @Test
    fun telemetryWrapper_sanitizesKeysAndNoOpsWithoutGoogleServices() {
        assertEquals("subtitle_global_off", MpvxTelemetry.sanitizeKey("Subtitle Global-OFF!!", 40))
        assertEquals("e_123_abc", MpvxTelemetry.sanitizeKey("123 abc", 40))
        assertEquals("", MpvxTelemetry.sanitizeKey("   ---   ", 40))
        assertEquals(10, MpvxTelemetry.sanitizeKey("abcdefghijklmno", 10).length)
        assertFalse(MpvxTelemetry.isEnabled)
        assertNull(MpvxTelemetry.startTrace("cold_start"))
        // Must safely no-op even when uninitialized
        MpvxTelemetry.logEvent("torrent_settings_open", mapOf("ok" to true))
        MpvxTelemetry.recordNonFatal("test", RuntimeException("boom"))
        MpvxTelemetry.recordCrashBreadcrumb("breadcrumb")
        MpvxTelemetry.stopTrace(null)
    }

    @Test
    fun buildConfig_hasConditionalFirebaseHooksAndProguardRules() {
        val appGradle = readProjectFile("app/build.gradle")
        val rootGradle = readProjectFile("build.gradle")
        val proguard = readProjectFile("app/proguard-rules.pro")

        assertTrue(rootGradle.contains("com.google.gms:google-services"))
        assertTrue(rootGradle.contains("firebase-crashlytics-gradle"))
        assertTrue(rootGradle.contains("perf-plugin"))
        assertTrue(appGradle.contains("FIREBASE_ENABLED"))
        assertTrue(appGradle.contains("firebase-analytics"))
        assertTrue(appGradle.contains("firebase-crashlytics"))
        assertTrue(appGradle.contains("firebase-perf"))
        assertTrue(proguard.contains("FirebaseAnalytics"))
        assertTrue(proguard.contains("FirebaseCrashlytics"))
        assertTrue(proguard.contains("FirebasePerformance"))
    }
}
