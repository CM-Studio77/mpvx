package com.cmstudio.player.player

import android.graphics.Bitmap
import android.graphics.Color
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Edge black-bar fractions detected from sampled video frames.
 */
data class AutoCropEdges(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val hasCrop: Boolean
        get() = left > 0f || top > 0f || right > 0f || bottom > 0f

    fun toDisplaySummary(): String = String.format(
        Locale.US,
        "L %.0f%% • T %.0f%% • R %.0f%% • B %.0f%%",
        left * 100f,
        top * 100f,
        right * 100f,
        bottom * 100f
    )
}

/**
 * Pure Android-SDK black-bar detector that conservatively avoids cropping dark scenes or IMAX ratios.
 */
object AutoCropAnalyzer {
    private const val DARK_LUMA = 28
    private const val CONTENT_LUMA = 42
    private const val DARK_PIXEL_RATIO = 0.965f
    private const val MIN_CONTENT_PIXEL_RATIO = 0.035f
    private const val MAX_EDGE_FRACTION = 0.32f
    private const val MIN_EDGE_FRACTION = 0.008f
    private const val BOUNDARY_OVERLAP_PIXELS = 1

    fun analyzeFrame(bitmap: Bitmap): AutoCropEdges? {
        val width = bitmap.width
        val height = bitmap.height
        if (width < 32 || height < 32) return null

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        if (!hasVisibleContent(pixels, width, height)) return null

        val hInset = max(1, (width * 0.05f).toInt())
        val vInset = max(1, (height * 0.05f).toInt())
        val top = scanHorizontalEdge(pixels, width, height, hInset, fromStart = true)
        val bottom = scanHorizontalEdge(pixels, width, height, hInset, fromStart = false)
        val left = scanVerticalEdge(pixels, width, height, vInset, fromStart = true)
        val right = scanVerticalEdge(pixels, width, height, vInset, fromStart = false)

        return AutoCropEdges(
            left = normalizeEdge(left, width),
            top = normalizeEdge(top, height),
            right = normalizeEdge(right, width),
            bottom = normalizeEdge(bottom, height)
        )
    }

    fun combine(samples: List<AutoCropEdges>): AutoCropEdges? {
        if (samples.isEmpty()) return null
        val required = if (samples.size >= 3) 3 else samples.size
        val window = samples.take(required)

        fun minEdge(values: List<Float>): Float {
            val candidate = values.minOrNull() ?: 0f
            return candidate.takeIf { it >= MIN_EDGE_FRACTION } ?: 0f
        }

        val result = AutoCropEdges(
            left = minEdge(window.map { it.left }),
            top = minEdge(window.map { it.top }),
            right = minEdge(window.map { it.right }),
            bottom = minEdge(window.map { it.bottom })
        )
        if (result.left > MAX_EDGE_FRACTION || result.right > MAX_EDGE_FRACTION) return null
        if (result.top > MAX_EDGE_FRACTION || result.bottom > MAX_EDGE_FRACTION) return null
        if (result.left + result.right > MAX_EDGE_FRACTION * 2f) return null
        if (result.top + result.bottom > MAX_EDGE_FRACTION * 2f) return null
        return result.takeIf { it.hasCrop }
    }

    fun computeNormalizedZoom(edges: AutoCropEdges): Float {
        val activeW = (1f - edges.left - edges.right).coerceIn(0.45f, 1f)
        val activeH = (1f - edges.top - edges.bottom).coerceIn(0.45f, 1f)
        return max(1f / activeW, 1f / activeH).coerceIn(1.0f, 2.25f)
    }

    fun formatMpvVideoCrop(edges: AutoCropEdges, videoWidth: Int, videoHeight: Int): String {
        if (videoWidth <= 0 || videoHeight <= 0 || !edges.hasCrop) return ""
        val x = (edges.left * videoWidth).roundToInt().coerceIn(0, videoWidth / 3)
        val y = (edges.top * videoHeight).roundToInt().coerceIn(0, videoHeight / 3)
        val rightPx = (edges.right * videoWidth).roundToInt().coerceIn(0, videoWidth / 3)
        val bottomPx = (edges.bottom * videoHeight).roundToInt().coerceIn(0, videoHeight / 3)
        val w = (videoWidth - x - rightPx).coerceAtLeast(32)
        val h = (videoHeight - y - bottomPx).coerceAtLeast(32)
        return "${w}x${h}+${x}+${y}"
    }

    private fun hasVisibleContent(pixels: IntArray, width: Int, height: Int): Boolean {
        val left = width / 4
        val right = width - left
        val top = height / 4
        val bottom = height - top
        var sampled = 0
        var visible = 0
        for (y in top until bottom step 2) {
            val row = y * width
            for (x in left until right step 2) {
                sampled++
                if (luma(pixels[row + x]) > CONTENT_LUMA) visible++
            }
        }
        return sampled > 0 && visible.toFloat() / sampled >= MIN_CONTENT_PIXEL_RATIO
    }

    private fun scanHorizontalEdge(
        pixels: IntArray,
        width: Int,
        height: Int,
        inset: Int,
        fromStart: Boolean
    ): Int {
        val limit = (height * MAX_EDGE_FRACTION).toInt().coerceAtLeast(1)
        var accepted = 0
        for (offset in 0 until limit) {
            val y = if (fromStart) offset else height - 1 - offset
            val row = y * width
            var darkCount = 0
            var total = 0
            for (x in inset until (width - inset) step 2) {
                total++
                if (luma(pixels[row + x]) <= DARK_LUMA) darkCount++
            }
            if (total > 0 && darkCount.toFloat() / total >= DARK_PIXEL_RATIO) {
                accepted++
            } else {
                break
            }
        }
        return if (accepted > BOUNDARY_OVERLAP_PIXELS) accepted - BOUNDARY_OVERLAP_PIXELS else 0
    }

    private fun scanVerticalEdge(
        pixels: IntArray,
        width: Int,
        height: Int,
        inset: Int,
        fromStart: Boolean
    ): Int {
        val limit = (width * MAX_EDGE_FRACTION).toInt().coerceAtLeast(1)
        var accepted = 0
        for (offset in 0 until limit) {
            val x = if (fromStart) offset else width - 1 - offset
            var darkCount = 0
            var total = 0
            for (y in inset until (height - inset) step 2) {
                total++
                if (luma(pixels[y * width + x]) <= DARK_LUMA) darkCount++
            }
            if (total > 0 && darkCount.toFloat() / total >= DARK_PIXEL_RATIO) {
                accepted++
            } else {
                break
            }
        }
        return if (accepted > BOUNDARY_OVERLAP_PIXELS) accepted - BOUNDARY_OVERLAP_PIXELS else 0
    }

    private fun normalizeEdge(edgePixels: Int, dimension: Int): Float {
        if (edgePixels <= 0 || dimension <= 0) return 0f
        val fraction = edgePixels.toFloat() / dimension.toFloat()
        return if (fraction >= MIN_EDGE_FRACTION) fraction else 0f
    }

    private fun luma(pixel: Int): Int {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return ((299 * r + 587 * g + 114 * b) / 1000)
    }
}
