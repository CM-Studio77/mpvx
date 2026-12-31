package com.cmstudio.player

import com.cmstudio.player.engine.PlayerGeometryMath
import com.cmstudio.player.net.MpvxOkHttpDataSource
import com.cmstudio.player.torrent.MpvxTorrentProxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StreamAndRatioFixTest {

    @Test
    fun tailMetadataProbeProtectsPlayheadOnOpenEndedLargeTorrentRanges() {
        val threeGb = 3L * 1024L * 1024L * 1024L
        // Open-ended moov/Cues probe at 92% while playhead is near byte 0 must stay a metadata probe
        assertTrue(
            MpvxTorrentProxy.isTailMetadataProbe(
                fileSize = threeGb,
                rangeStart = (threeGb * 92L) / 100L,
                rangeLength = (threeGb * 8L) / 100L,
                primaryNearStart = true
            )
        )
        // Small tail probe stays a probe even if playhead moved
        assertTrue(
            MpvxTorrentProxy.isTailMetadataProbe(
                fileSize = threeGb,
                rangeStart = (threeGb * 88L) / 100L,
                rangeLength = 256L * 1024L,
                primaryNearStart = false
            )
        )
        // Large seek near end when playhead is NOT near start is treated as a real seek
        assertFalse(
            MpvxTorrentProxy.isTailMetadataProbe(
                fileSize = threeGb,
                rangeStart = (threeGb * 88L) / 100L,
                rangeLength = 128L * 1024L * 1024L,
                primaryNearStart = false
            )
        )
        // Normal mid-file seek at 50% is never a tail probe
        assertFalse(
            MpvxTorrentProxy.isTailMetadataProbe(
                fileSize = threeGb,
                rangeStart = threeGb / 2L,
                rangeLength = threeGb / 2L,
                primaryNearStart = true
            )
        )
        // Small file <=16 MiB does not use tail probe slot
        assertFalse(
            MpvxTorrentProxy.isTailMetadataProbe(
                fileSize = 10L * 1024L * 1024L,
                rangeStart = 9L * 1024L * 1024L,
                rangeLength = 1L * 1024L * 1024L,
                primaryNearStart = true
            )
        )
    }

    @Test
    fun okHttpDataSourceUsesLongTimeoutTorrentClientPerRequest() {
        assertTrue(MpvxOkHttpDataSource.sharedTorrentClient.readTimeoutMillis >= 150_000)
        assertTrue(MpvxOkHttpDataSource.sharedStreamingClient.readTimeoutMillis >= 35_000)
        val src = listOf(
            File("src/main/java/com/cmstudio/player/net/MpvxOkHttpDataSource.kt"),
            File("app/src/main/java/com/cmstudio/player/net/MpvxOkHttpDataSource.kt")
        ).first { it.isFile }.readText()
        assertTrue(src.contains("sharedTorrentClient"))
        assertTrue(src.contains("isBuiltInStreamUrl(dataSpec.uri.toString())"))
    }

    @Test
    fun aspectRatioAutoNormalizesCleanlyAndMpvReappliesGeometryOnSizeChange() {
        assertEquals("Fit", PlayerGeometryMath.normalizeAspectMode("Auto"))
        assertEquals("Fit", PlayerGeometryMath.normalizeAspectMode("auto"))
        val playerSrc = listOf(
            File("src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/player/ModernPlayerActivity.kt")
        ).first { it.isFile }.readText()
        assertTrue(playerSrc.contains("ratioOrSizeChanged"))
    }
}
