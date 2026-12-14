package com.cmstudio.player

import android.os.SystemClock
import android.view.SurfaceView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cmstudio.player.codec.CodecCapabilitiesActivity
import com.cmstudio.player.engine.EngineRenderConfig
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.ModernHomeActivity
import com.cmstudio.player.ui.settings.ModernSettingsActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MpvxDeviceVerificationTest {

    @Test
    fun mainThreadMpvDetachAndReleaseNeverBlockUiDispatcher() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext.applicationContext
        AppSettings.init(ctx)

        val initOk = MpvEngineController.ensureInitialized(ctx, EngineRenderConfig())
        assertTrue("libmpv must initialize cleanly on arm64/device ABI", initOk)

        val surfaceReady = CountDownLatch(1)
        var createdView: SurfaceView? = null
        var detachDurationMs = -1L
        var releaseDurationMs = -1L

        ActivityScenario.launch(ModernHomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val sv = MpvEngineController.createSurfaceView(activity) {
                    surfaceReady.countDown()
                }
                createdView = sv
                activity.addContentView(
                    sv,
                    android.view.ViewGroup.LayoutParams(320, 180)
                )
            }
            surfaceReady.await(3, TimeUnit.SECONDS)

            instr.runOnMainSync {
                val startDetach = SystemClock.elapsedRealtime()
                MpvEngineController.detachSurface(createdView?.holder?.surface)
                detachDurationMs = SystemClock.elapsedRealtime() - startDetach

                val startRelease = SystemClock.elapsedRealtime()
                MpvEngineController.releaseEngine()
                releaseDurationMs = SystemClock.elapsedRealtime() - startRelease
            }
        }

        assertTrue("detachSurface on Main Thread must complete in < 50ms (was ${detachDurationMs}ms)", detachDurationMs in 0..49)
        assertTrue("releaseEngine on Main Thread must complete in < 50ms (was ${releaseDurationMs}ms)", releaseDurationMs in 0..49)
    }

    @Test
    fun allPrimaryActivitiesLaunchAndRecreateCleanly() {
        ActivityScenario.launch(ModernHomeActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { act ->
                assertFalse(act.isFinishing)
            }
        }
        ActivityScenario.launch(ModernSettingsActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { act ->
                assertFalse(act.isFinishing)
            }
        }
        ActivityScenario.launch(CodecCapabilitiesActivity::class.java).use { scenario ->
            scenario.onActivity { act ->
                assertFalse(act.isFinishing)
            }
        }
    }

    @Test
    fun boundedTextReaderRejectsOversizedStreamOnDeviceArt() {
        val sample = ByteArray(4096) { 'x'.code.toByte() }
        var rejected = false
        try {
            Utils.readTextBounded(ByteArrayInputStream(sample), 1024)
        } catch (_: IOException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun dumpLogsExportAndProcessLogcatCompleteFastWithoutSecrets() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        AppSettings.init(ctx)
        com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog.info(
            "TEST",
            "VERIFY",
            "Checking https://user:secretpass@host.test/video.mp4?token=my_secret_tok"
        )
        val startMs = SystemClock.elapsedRealtime()
        val dumpFile = com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog.exportDumpFile(ctx)
        val elapsedMs = SystemClock.elapsedRealtime() - startMs

        assertTrue("Dump export must exist", dumpFile.isFile && dumpFile.length() > 100L)
        assertTrue("Dump collection must stay fast on device (< 4000ms, was ${elapsedMs}ms)", elapsedMs < 4000L)
        val text = dumpFile.readText()
        assertFalse(text.contains("secretpass"))
        assertFalse(text.contains("my_secret_tok"))
        assertTrue(text.contains("MPVX Player Diagnostic Log Dump"))
    }
}
