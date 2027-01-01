package com.cmstudio.player

import com.cmstudio.player.engine.MpvBackendOptions
import com.cmstudio.player.engine.PlaybackEngineResolver
import com.cmstudio.player.net.GoogleCastClient
import com.cmstudio.player.player.LocalClipTrimmer
import com.cmstudio.player.ui.network.NetworkBrowserClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V112PlaybackAndSwitchFixesTest {

    private fun readProjectFile(relativePath: String): String {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val root = generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile }
            ?: cwd
        return File(root, relativePath).readText()
    }

    @Test
    fun safeHwdecCodecsExcludesBrokenLegacyMpeg4() {
        val codecs = MpvBackendOptions.safeHwdecCodecs().split(",").toSet()
        assertTrue(codecs.contains("h264"))
        assertTrue(codecs.contains("hevc"))
        assertTrue(codecs.contains("vp9"))
        assertTrue(codecs.contains("av1"))
        assertFalse(codecs.contains("mpeg4"))
        assertFalse(codecs.contains("mpeg2video"))
        assertFalse(codecs.contains("wmv3"))
        assertFalse(codecs.contains("vc1"))
    }

    @Test
    fun inferMimeHandlesMpeg4AndLegacyContainers() {
        assertEquals("video/mpeg", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/sample.mpg"))
        assertEquals("video/mpeg", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/sample.vob"))
        assertEquals("video/avi", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/old.divx"))
        assertEquals("video/avi", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/old.xvid"))
        assertEquals("video/x-ms-wmv", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/clip.wmv"))
        assertEquals("application/vnd.rn-realmedia-vbr", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/clip.rmvb"))
        assertEquals("application/vnd.rn-realmedia-vbr", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///movies/clip.rm"))
        assertEquals("audio/mp4", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///music/track.alac"))
        assertEquals("audio/ape", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///music/track.ape"))
        assertEquals("audio/wavpack", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///music/track.wv"))
        assertEquals("audio/dsd", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///music/track.dsf"))
        assertEquals("audio/midi", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///music/song.mid"))
        assertEquals("video/x-ms-wmv", PlaybackEngineResolver.sanitizeDeclaredMimeType(null, "file:///tv/show.wtv"))
    }

    @Test
    fun networkBrowserAcceptsPreviouslyMissingMediaFormats() {
        listOf(
            "movie.mpg", "movie.mpeg", "clip.wmv", "clip.asf", "clip.flv",
            "phone.3gp", "phone.3g2", "dvd.vob", "old.divx", "old.xvid",
            "real.rm", "real.rmvb", "bluray.m2ts", "cam.mts", "pro.mxf",
            "ogg.ogv", "ogg.ogm", "audio.alac", "audio.ape", "audio.wv",
            "audio.aiff", "audio.dsf", "audio.dff", "audio.mid", "audio.wma"
        ).forEach { name ->
            assertTrue("Expected NetworkBrowserClient to support $name", NetworkBrowserClient.isMediaOrDirectory(name))
        }
    }

    @Test
    fun castClientMapsExtendedVideoAndAudioMimes() {
        assertEquals("video/mpeg", GoogleCastClient.inferCastMimeType("http://192.168.1.5/film.mpg"))
        assertEquals("video/mp2t", GoogleCastClient.inferCastMimeType("http://192.168.1.5/film.m2ts"))
        assertEquals("video/3gpp", GoogleCastClient.inferCastMimeType("http://192.168.1.5/film.3gp"))
        assertEquals("audio/aiff", GoogleCastClient.inferCastMimeType("http://192.168.1.5/song.aiff"))
        assertEquals("audio/mp4", GoogleCastClient.inferCastMimeType("http://192.168.1.5/song.alac"))
    }

    @Test
    fun clipTrimmerSelectsWebmForVp8Vp9OpusAndMp4ForAvc() {
        val mp4Plan = LocalClipTrimmer.selectMuxPlan(listOf("video/avc", "audio/mp4a-latm"), includeAudio = true, sdkInt = 30)
        assertNotNull(mp4Plan)
        assertFalse(mp4Plan!!.first)
        assertEquals(listOf(0, 1), mp4Plan.second)

        val webmPlan = LocalClipTrimmer.selectMuxPlan(listOf("video/x-vnd.on2.vp9", "audio/opus"), includeAudio = true, sdkInt = 30)
        assertNotNull(webmPlan)
        assertTrue(webmPlan!!.first)
        assertEquals(listOf(0, 1), webmPlan.second)
    }

    @Test
    fun manifestDeclaresAddedExtensions() {
        val manifest = readProjectFile("app/src/main/AndroidManifest.xml")
        listOf("rm", "alac", "ape", "wv", "aiff", "dsf", "dff", "mid", "midi", "m4b", "ogm", "dat", "wtv", "dvr-ms", "nsv", "nut")
            .forEach { ext ->
                assertTrue("Missing manifest pathPattern for .$ext", manifest.contains(".*\\.$ext\""))
            }
        assertTrue(manifest.contains("com.google.android.gms.permission.AD_ID\" tools:node=\"remove\""))
        assertTrue(manifest.contains("android.permission.ACCESS_ADSERVICES_AD_ID\" tools:node=\"remove\""))
        assertTrue(manifest.contains("android.permission.ACCESS_ADSERVICES_ATTRIBUTION\" tools:node=\"remove\""))
        assertTrue(manifest.contains("google_analytics_adid_collection_enabled"))
        assertTrue(manifest.contains("google_analytics_default_allow_ad_personalization_signals"))
    }

    @Test
    fun mpvControllerHardensResumeSurfaceAndSoftwareRetry() {
        val src = readProjectFile("app/src/main/java/com/cmstudio/player/engine/MpvEngineController.kt")
        assertTrue(src.contains("hwdec-codecs"))
        assertTrue(src.contains("fun isSameSurfaceAttached("))
        assertTrue(src.contains("drainPendingMediaLoadOrRedrawLocked("))
        assertTrue(src.contains("SurfaceHolder.Callback2"))
        assertTrue(src.contains("override fun surfaceRedrawNeeded("))
        assertTrue(src.contains("HWDEC_RETRY"))
        assertTrue(src.contains("MPVLib.setPropertyString(\"hwdec\", \"no\")"))
    }

    @Test
    fun playerActivityProtectsNativeAndMpvOnResume() {
        val src = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        assertTrue(src.contains("nativeWasStopped"))
        assertTrue(src.contains("MpvEngineController.isSameSurfaceAttached("))
    }

    @Test
    fun mediaInfoSeparatesMp4vEsFromH264() {
        val src = readProjectFile("app/src/main/java/com/cmstudio/player/mediainfo/MediaInfoAnalyzer.kt")
        assertTrue(src.contains("mime.contains(\"mp4v-es\") || mime.contains(\"mpeg4\")                  -> \"MPEG-4\""))
    }

    @Test
    fun versionIsBumpedTo112Code6() {
        val gradle = readProjectFile("app/build.gradle")
        assertTrue(gradle.contains("versionCode 6"))
        assertTrue(gradle.contains("versionName \"1.1.2\""))
    }

    @Test
    fun customMpvxSwitchExists() {
        val sw = readProjectFile("app/src/main/java/com/cmstudio/player/ui/theme/MpvxSwitch.kt")
        assertTrue(sw.contains("fun MpvxSwitch("))
        assertTrue(sw.contains("Role.Switch"))
        assertTrue(sw.contains("Icons.Rounded.Check"))
    }

    @Test
    fun v111VitalsCrashAndAnrFixesPresent() {
        val mpv = readProjectFile("app/src/main/java/com/cmstudio/player/engine/MpvEngineController.kt")
        assertTrue("Expected vd-lavc-dr=no to guard avcodec_send_packet SIGSEGV", mpv.contains("\"vd-lavc-dr\", \"no\""))
        assertTrue("Expected surfaceDetachInProgress guard for Android 10 EGL SIGSEGV", mpv.contains("surfaceDetachInProgress"))
        assertTrue("Expected extended 500ms detach wait on Android <= 10", mpv.contains("500L else 250L"))

        val theme = readProjectFile("app/src/main/java/com/cmstudio/player/ui/theme/Theme.kt")
        val blurGuardCount = Regex("""Build\.VERSION_CODES\.S\)\s*\{\s*Modifier\.blur""").findAll(theme).count()
        assertEquals("Expected both wallpaper blur modifiers guarded to API 31+", 2, blurGuardCount)

        val seekBar = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/glass/SegmentedSeekBar.kt")
        assertTrue("Expected h <= 1f guard in SegmentedSeekBar", seekBar.contains("if (w <= 1f || h <= 1f) return@Canvas"))

        val player = readProjectFile("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        assertTrue("Expected Android 11+ guard on automatic ambient SurfaceView PixelCopy", player.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sv.holder.surface.isValid"))
    }
}
