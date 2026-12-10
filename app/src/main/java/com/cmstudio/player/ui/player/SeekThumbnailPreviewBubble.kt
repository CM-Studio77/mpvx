package com.cmstudio.player.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.ytdlp.YtdlpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

private object SeekFramePreviewCache {
    private val cache = object : LruCache<String, Bitmap>(16) {}
    private val extractMutex = Mutex()

    fun key(uriString: String, bucketSec: Long): String = "$uriString#$bucketSec"

    fun get(uriString: String, bucketSec: Long): Bitmap? = cache.get(key(uriString, bucketSec))

    fun put(uriString: String, bucketSec: Long, bitmap: Bitmap) {
        cache.put(key(uriString, bucketSec), bitmap)
    }

    fun isLocalRetrievable(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        return scheme.isEmpty() || scheme == "file" || scheme == "content"
    }

    fun isThumbnailable(uri: Uri?): Boolean {
        if (uri == null) return false
        return SeekScrubberMath.isThumbnailableUri(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
            fullUri = uri.toString()
        )
    }

    suspend fun extractFrameSerialized(ctx: Context, uri: Uri, positionMs: Long): Bitmap? =
        extractMutex.withLock {
            val localBmp = if (isLocalRetrievable(uri)) {
                withContext(Dispatchers.IO) { extractFrame(ctx, uri, positionMs) }
            } else {
                null
            }
            if (localBmp != null) return@withLock localBmp

            // Fallback to native libmpv fast frame demuxer (handles MKV/10-bit HEVC/AV1/LAN proxy/direct HTTP streams)
            val sourceSpec = MpvEngineController.resolveThumbnailSourceSpec(
                uriString = uri.toString(),
                scheme = uri.scheme,
                path = uri.path
            ) ?: return@withLock null
            val rawMpv = MpvEngineController.grabSeekThumbnailAsync(
                context = ctx.applicationContext,
                sourcePathOrUrl = sourceSpec,
                positionMs = positionMs,
                maxDimension = 320
            ) ?: return@withLock null
            scaleBitmapTo320(rawMpv)
        }

    fun extractFrame(ctx: Context, uri: Uri, positionMs: Long): Bitmap? {
        if (!isLocalRetrievable(uri)) return null
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme.isNullOrEmpty() || uri.scheme == "file") {
                val p = uri.path ?: return null
                retriever.setDataSource(p)
            } else {
                retriever.setDataSource(ctx, uri)
            }
            val raw = retriever.getFrameAtTime(
                (positionMs * 1000L).coerceAtLeast(0L),
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: return null
            scaleBitmapTo320(raw)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleBitmapTo320(raw: Bitmap): Bitmap {
        return if (raw.width > 320 && raw.height > 0) {
            val targetW = 320
            val targetH = ((raw.height.toFloat() / raw.width.toFloat()) * targetW).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
            if (scaled !== raw) runCatching { raw.recycle() }
            scaled
        } else {
            raw
        }
    }
}

internal object SeekScrubberMath {
    fun isThumbnailableUri(scheme: String?, host: String?, path: String?, fullUri: String? = null): Boolean {
        val raw = fullUri?.trim().orEmpty()
        val s = scheme?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (s.isEmpty() || s == "file" || s == "content") return true
        if (s != "http" && s != "https") return false
        if (raw.isNotEmpty() && YtdlpManager.isYtdlCandidateUrl(raw)) return false
        val h = host?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (h == "127.0.0.1" || h == "localhost") return true
        val cleanPath = path?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return cleanPath.endsWith(".mkv") ||
            cleanPath.endsWith(".mp4") ||
            cleanPath.endsWith(".m4v") ||
            cleanPath.endsWith(".webm") ||
            cleanPath.endsWith(".mov") ||
            cleanPath.endsWith(".avi") ||
            cleanPath.endsWith(".ts")
    }
    fun quantizeBucketMs(positionMs: Long, stepMs: Long = 1500L): Long {
        if (stepMs <= 0L) return positionMs.coerceAtLeast(0L)
        return (positionMs.coerceAtLeast(0L) / stepMs) * stepMs
    }

    fun clampedOffsetDp(barWidthDp: Float, previewWidthDp: Float, positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        val progress = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val maxOffset = (barWidthDp - previewWidthDp).coerceAtLeast(0f)
        return maxOffset * progress
    }

    fun chapterLabelFor(chapters: List<VideoChapterItem>, positionMs: Long): String? {
        if (chapters.isEmpty()) return null
        val idx = chapters.indexOfLast { positionMs.coerceAtLeast(0L) >= it.startMs }
        if (idx < 0) return null
        val ch = chapters[idx]
        val clean = ch.title.trim().ifBlank { "Chapter ${idx + 1}" }
        return "Ch ${idx + 1}/${chapters.size} • $clean"
    }
}

/**
 * Floating seekbar thumbnail + chapter + timestamp preview bubble.
 */
@Composable
fun SeekThumbnailPreviewBubble(
    mediaUri: Uri?,
    positionMs: Long,
    durationMs: Long,
    visible: Boolean,
    isPortrait: Boolean,
    chapterTitle: String? = null,
    accentColor: Color = Color(0xFF38BDF8),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bucketMs = SeekScrubberMath.quantizeBucketMs(positionMs, 1500L)
    val bucketKeySec = bucketMs / 100L
    val uriStr = mediaUri?.toString().orEmpty()
    val canExtractFrame = remember(mediaUri) { SeekFramePreviewCache.isThumbnailable(mediaUri) }
    var previewBitmap by remember(uriStr) { mutableStateOf<Bitmap?>(null) }
    var isLoadingFrame by remember(uriStr) { mutableStateOf(false) }

    // Background storyboard sheet warm-up (10 coarse keyframes) for instant first scrub response
    LaunchedEffect(uriStr, durationMs, canExtractFrame) {
        if (mediaUri == null || !canExtractFrame || durationMs < 15_000L) return@LaunchedEffect
        delay(650L)
        val slices = 10
        for (idx in 1 until slices) {
            if (!isActive) break
            val targetMs = SeekScrubberMath.quantizeBucketMs((durationMs * idx) / slices, 1500L)
            val keySec = targetMs / 100L
            val existing = SeekFramePreviewCache.get(uriStr, keySec)
            if (existing == null || existing.isRecycled) {
                val bmp = SeekFramePreviewCache.extractFrameSerialized(context, mediaUri, targetMs)
                if (bmp != null) {
                    SeekFramePreviewCache.put(uriStr, keySec, bmp)
                }
                delay(120L)
            }
        }
    }

    LaunchedEffect(visible, uriStr, bucketKeySec) {
        if (!visible || mediaUri == null || !canExtractFrame) {
            isLoadingFrame = false
            return@LaunchedEffect
        }
        val cached = SeekFramePreviewCache.get(uriStr, bucketKeySec)
        if (cached != null && !cached.isRecycled) {
            previewBitmap = cached
            isLoadingFrame = false
            return@LaunchedEffect
        }
        isLoadingFrame = true
        delay(45L)
        val decoded = SeekFramePreviewCache.extractFrameSerialized(context, mediaUri, bucketMs)
        if (decoded != null) {
            SeekFramePreviewCache.put(uriStr, bucketKeySec, decoded)
            previewBitmap = decoded
        }
        isLoadingFrame = false
    }

    AnimatedVisibility(
        visible = visible && durationMs > 0L,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val previewWidth = if (isPortrait) 156.dp else 144.dp
            val xOffset = SeekScrubberMath.clampedOffsetDp(
                barWidthDp = maxWidth.value,
                previewWidthDp = previewWidth.value,
                positionMs = positionMs,
                durationMs = durationMs
            ).dp
            val previewShape = RoundedCornerShape(12.dp)

            Column(
                modifier = Modifier
                    .offset { IntOffset(xOffset.roundToPx(), 0) }
                    .width(previewWidth),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                chapterTitle?.takeIf { it.isNotBlank() }?.let { title ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 5.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xEB0F1726),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmarks,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (canExtractFrame) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(previewShape),
                        shape = previewShape,
                        color = Color(0xD90C121D),
                        contentColor = Color.White,
                        border = BorderStroke(
                            1.dp,
                            Brush.verticalGradient(
                                listOf(Color(0x66FFFFFF), accentColor.copy(alpha = 0.5f))
                            )
                        ),
                        shadowElevation = 14.dp
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val bmp = previewBitmap
                            if (bmp != null && !bmp.isRecycled) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Movie,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.4f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            if (isLoadingFrame) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xBD060A11),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            ) {
                                Text(
                                    text = formatDurationPreview(positionMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xEB0F1726),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                        shadowElevation = 8.dp
                    ) {
                        Text(
                            text = formatDurationPreview(positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun formatDurationPreview(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

/**
 * Glowing sweep-ring circular buffering indicator.
 */
@Composable
fun GlowingCircularBufferIndicator(
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF38BDF8),
    text: String = "BUFFERING..."
) {
    val infiniteTransition = rememberInfiniteTransition(label = "buffer_infinite")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "buffer_rotation"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buffer_pulse"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xD60D111A),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
        modifier = modifier
            .shadow(16.dp, shape = RoundedCornerShape(22.dp), ambientColor = accentColor)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(58.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .size(54.dp)
                        .rotate(rotationAngle)
                ) {
                    val strokeWidth = 4.dp.toPx()
                    val sweepGradient = Brush.sweepGradient(
                        listOf(
                            accentColor,
                            Color(0xFF8B5CF6),
                            Color(0xFFEC4899),
                            accentColor.copy(alpha = 0.05f)
                        )
                    )
                    drawArc(
                        brush = sweepGradient,
                        startAngle = 0f,
                        sweepAngle = 285f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = pulseAlpha * 0.25f))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}
