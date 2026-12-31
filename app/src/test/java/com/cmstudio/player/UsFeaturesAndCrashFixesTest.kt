package com.cmstudio.player

import com.cmstudio.player.net.DlnaCastBridge
import com.cmstudio.player.review.ReviewPromptManager
import com.cmstudio.player.ui.player.AccessibilityPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class UsFeaturesAndCrashFixesTest {

    @Test
    fun `review prompt respects install age, playback count, crash guard, cooldowns, and opt-out`() {
        val now = TimeUnit.DAYS.toMillis(200)
        val eligible = ReviewPromptManager.Snapshot(
            firstLaunchMs = now - TimeUnit.DAYS.toMillis(5),
            successfulPlaybacks = 6,
            lastPromptMs = 0L,
            lastPromptAction = ReviewPromptManager.ACTION_NONE,
            promptCount = 0,
            neverAskAgain = false,
            lastPromptedVersionCode = 0
        )
        assertTrue(ReviewPromptManager.shouldShowPrompt(eligible, now, 5, hadErrorOrCrashThisSession = false))
        assertFalse(ReviewPromptManager.shouldShowPrompt(eligible, now, 5, hadErrorOrCrashThisSession = true))
        assertFalse(ReviewPromptManager.shouldShowPrompt(eligible.copy(neverAskAgain = true), now, 5, false))
        assertFalse(ReviewPromptManager.shouldShowPrompt(eligible.copy(successfulPlaybacks = 5), now, 5, false))
        assertFalse(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(firstLaunchMs = now - TimeUnit.DAYS.toMillis(1)),
                now,
                5,
                false
            )
        )
        assertFalse(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(promptCount = ReviewPromptManager.MAX_TOTAL_PROMPTS),
                now,
                5,
                false
            )
        )
        assertFalse(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(
                    lastPromptMs = now - TimeUnit.DAYS.toMillis(10),
                    lastPromptAction = ReviewPromptManager.ACTION_LATER,
                    promptCount = 1
                ),
                now,
                5,
                false
            )
        )
        assertTrue(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(
                    lastPromptMs = now - TimeUnit.DAYS.toMillis(15),
                    lastPromptAction = ReviewPromptManager.ACTION_LATER,
                    promptCount = 1
                ),
                now,
                5,
                false
            )
        )
        assertFalse(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(
                    lastPromptMs = now - TimeUnit.DAYS.toMillis(30),
                    lastPromptAction = ReviewPromptManager.ACTION_RATED_FLOW,
                    promptCount = 1,
                    lastPromptedVersionCode = 5
                ),
                now,
                5,
                false
            )
        )
        assertTrue(
            ReviewPromptManager.shouldShowPrompt(
                eligible.copy(
                    lastPromptMs = now - TimeUnit.DAYS.toMillis(91),
                    lastPromptAction = ReviewPromptManager.ACTION_RATED_FLOW,
                    promptCount = 1,
                    lastPromptedVersionCode = 5
                ),
                now,
                5,
                false
            )
        )
    }

    @Test
    fun `dlna ssdp parser and device xml extract AVTransport control URL safely`() {
        val ssdp = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.42:8008/ssdp/device-desc.xml
            ST: urn:schemas-upnp-org:service:AVTransport:1
            USN: uuid:tv-1234::urn:schemas-upnp-org:service:AVTransport:1
        """.trimIndent()
        val parsedSsdp = DlnaCastBridge.parseSsdpLocation(ssdp)
        assertNotNull(parsedSsdp)
        assertEquals("http://192.168.1.42:8008/ssdp/device-desc.xml", parsedSsdp?.second)

        val xml = """
            <root><device>
              <friendlyName>Living Room TV</friendlyName>
              <modelName>Roku Ultra</modelName>
              <serviceList>
                <service>
                  <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                  <controlURL>/upnp/control/AVTransport1</controlURL>
                </service>
              </serviceList>
            </device></root>
        """.trimIndent()
        val device = DlnaCastBridge.parseDeviceDescriptionXml(xml, parsedSsdp!!.second, parsedSsdp.first)
        assertNotNull(device)
        assertEquals("Living Room TV", device?.friendlyName)
        assertEquals("http://192.168.1.42:8008/upnp/control/AVTransport1", device?.avTransportControlUrl)

        val escaped = DlnaCastBridge.escapeXml("a&b<c>\"d'")
        assertEquals("a&amp;b&lt;c&gt;&quot;d&apos;", escaped)
    }

    @Test
    fun `accessibility presets and segmented seekbar crash guard are present`() {
        assertEquals(4, AccessibilityPresets.ALL.size)
        val usCc = AccessibilityPresets.byId("US_CC_BOX")
        assertTrue(usCc.opaqueBackgroundAlpha >= 0.8f)
        assertTrue(usCc.boldText)

        val clarity = AccessibilityPresets.byId("DIALOGUE_CLARITY")
        assertTrue(clarity.preferDialogueBoost)
        assertTrue(clarity.preferMonoAudio)

        val seekBarFile = listOf(
            File("src/main/java/com/cmstudio/player/ui/player/glass/SegmentedSeekBar.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/player/glass/SegmentedSeekBar.kt")
        ).firstOrNull { it.isFile } ?: error("SegmentedSeekBar.kt not found")
        val content = seekBarFile.readText(Charsets.UTF_8)
        assertFalse(content.contains(".coerceIn(4f, h * 0.85f)"))
        assertTrue(content.contains("minBarH, maxBarH"))
    }

    @Test
    fun `android 10 backend helpers avoid gpu-next and zero-copy mediacodec`() {
        assertEquals(
            "mediacodec-copy,no",
            com.cmstudio.player.engine.MpvBackendOptions.preferredHwdecMode("AUTO", avoidZeroCopy = true)
        )
        assertEquals(
            "mediacodec-copy,mediacodec,no",
            com.cmstudio.player.engine.MpvBackendOptions.preferredHwdecMode("AUTO", avoidZeroCopy = false)
        )
        val cfg = com.cmstudio.player.engine.EngineRenderConfig(useGpuNext = true, useVulkan = false)
        val (voLegacy, _, _) = com.cmstudio.player.engine.MpvBackendOptions.resolveVideoBackend(cfg, avoidGpuNext = true)
        assertEquals("gpu", voLegacy)
    }
}
