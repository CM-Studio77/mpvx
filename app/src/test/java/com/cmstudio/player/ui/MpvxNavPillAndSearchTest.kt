package com.cmstudio.player.ui

import com.cmstudio.player.net.StreamThumbnailStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MpvxNavPillAndSearchTest {

    @Test
    fun dragSlopClassifiesUndecidedHorizontalVerticalSafely() {
        assertEquals(
            MpvxNavPillMath.DragSlopDecision.UNDECIDED,
            MpvxNavPillMath.classifyDragSlop(absDx = 4f, absDy = 6f, touchSlopPx = 12f)
        )
        assertEquals(
            MpvxNavPillMath.DragSlopDecision.HORIZONTAL,
            MpvxNavPillMath.classifyDragSlop(absDx = 14f, absDy = 8f, touchSlopPx = 12f)
        )
        assertEquals(
            MpvxNavPillMath.DragSlopDecision.VERTICAL,
            MpvxNavPillMath.classifyDragSlop(absDx = 12f, absDy = 14f, touchSlopPx = 12f)
        )
        assertEquals(
            MpvxNavPillMath.DragSlopDecision.VERTICAL,
            MpvxNavPillMath.classifyDragSlop(absDx = Float.NaN, absDy = 5f, touchSlopPx = 12f)
        )
    }

    @Test
    fun contentXAndFractionalIndexHandleUnequalTabsAndRtl() {
        val centers = listOf(40f, 120f, 240f, 320f)
        assertEquals(0f, MpvxNavPillMath.fractionalTabIndexAtX(10f, centers), 0.001f)
        assertEquals(1.5f, MpvxNavPillMath.fractionalTabIndexAtX(180f, centers), 0.001f)
        assertEquals(3f, MpvxNavPillMath.fractionalTabIndexAtX(500f, centers), 0.001f)
        assertEquals(0f, MpvxNavPillMath.fractionalTabIndexAtX(50f, listOf(50f)), 0.001f)

        // RTL: right side of viewport corresponds to tab 0, dragging left increases index
        val viewport = 360f
        val startRtlContentX = MpvxNavPillMath.contentXFromViewport(
            viewportX = 320f,
            scrollOffsetPx = 0f,
            viewportSizePx = viewport,
            isRtl = true
        )
        assertEquals(40f, startRtlContentX, 0.001f)
        assertEquals(0f, MpvxNavPillMath.fractionalTabIndexAtX(startRtlContentX, centers, isRtl = false), 0.001f)
        assertEquals(2.0f, MpvxNavPillMath.fractionalTabIndexAtX(startRtlContentX + 200f, centers, isRtl = false), 0.001f)
    }

    @Test
    fun flingTargetRespectsVelocityDirectionRtlAndBounds() {
        assertEquals(1, MpvxNavPillMath.flingTargetIndex(position = 1.2f, velocityPxPerSec = 100f, tabCount = 4))
        assertEquals(2, MpvxNavPillMath.flingTargetIndex(position = 1.1f, velocityPxPerSec = 500f, tabCount = 4))
        assertEquals(0, MpvxNavPillMath.flingTargetIndex(position = 1.1f, velocityPxPerSec = -500f, tabCount = 4))
        assertEquals(3, MpvxNavPillMath.flingTargetIndex(position = 3.0f, velocityPxPerSec = 900f, tabCount = 4))
        assertEquals(2, MpvxNavPillMath.flingTargetIndex(position = 1.1f, velocityPxPerSec = -500f, tabCount = 4, isRtl = true))
        assertEquals(1, MpvxNavPillMath.flingTargetIndex(position = 1.2f, velocityPxPerSec = Float.NaN, tabCount = 4))
    }

    @Test
    fun autoScrollDeltaKeepsLensInsideViewportSafeMargin() {
        assertEquals(0f, MpvxNavPillMath.autoScrollDelta(150f, scrollPx = 0f, viewportPx = 300f, marginPx = 48f), 0.001f)
        assertEquals(28f, MpvxNavPillMath.autoScrollDelta(280f, scrollPx = 0f, viewportPx = 300f, marginPx = 48f), 0.001f)
        assertEquals(-38f, MpvxNavPillMath.autoScrollDelta(110f, scrollPx = 100f, viewportPx = 300f, marginPx = 48f), 0.001f)
        assertEquals(0f, MpvxNavPillMath.autoScrollDelta(Float.POSITIVE_INFINITY, scrollPx = 0f, viewportPx = 300f, marginPx = 48f), 0.001f)
    }

    @Test
    fun extractYoutubeThumbnailUrlHandlesSupportedFormatsAndRejectsOthers() {
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            StreamThumbnailStore.extractYoutubeThumbnailUrl("https://youtu.be/dQw4w9WgXcQ?t=42")
        )
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            StreamThumbnailStore.extractYoutubeThumbnailUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ")
        )
        assertEquals(
            "https://i.ytimg.com/vi/abcDEF123_-/hqdefault.jpg",
            StreamThumbnailStore.extractYoutubeThumbnailUrl("https://m.youtube.com/shorts/abcDEF123_-")
        )
        assertEquals(
            "https://i.ytimg.com/vi/xyz12345678/hqdefault.jpg",
            StreamThumbnailStore.extractYoutubeThumbnailUrl("https://www.youtube-nocookie.com/embed/xyz12345678")
        )
        assertEquals(
            "https://i.ytimg.com/vi/liveStream9/hqdefault.jpg",
            StreamThumbnailStore.extractYoutubeThumbnailUrl("https://youtube.com/live/liveStream9")
        )
        assertNull(StreamThumbnailStore.extractYoutubeThumbnailUrl("https://example.com/videos/sample.mp4"))
        assertNull(StreamThumbnailStore.extractYoutubeThumbnailUrl("https://youtube.com/watch?v=short"))
        assertNull(StreamThumbnailStore.extractYoutubeThumbnailUrl("file:///sdcard/Movies/clip.mkv"))
        assertNull(StreamThumbnailStore.extractYoutubeThumbnailUrl(""))
    }
}
