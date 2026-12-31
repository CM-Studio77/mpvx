package com.cmstudio.player.ui.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.cmstudio.player.ui.AppSettings
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.R
import com.cmstudio.player.player.IntroOutroSegment
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Modern Minimal Cinema HUD Bottom Controls Rail.
 *
 * Encapsulates the bottom quick-action pills, full-width customizable seekbar
 * (recomposition-isolated via [PlayerProgressState]), and the floating frosted transport capsule.
 */
@Composable
fun PlayerBottomControlsRail(
    modifier: Modifier = Modifier,
    progressState: PlayerProgressState,
    isPlaying: Boolean,
    isLocked: Boolean,
    isCompactWidth: Boolean = false,
    safeAreaWindow: Boolean = false,
    orientationMode: String = "Auto-Rotate",
    currentSpeed: Float = 1.0f,
    repeatMode: String = "OFF",
    isShuffleEnabled: Boolean = false,
    abLoopActive: Boolean = false,
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L,
    aspectRatioMode: String = "Fit",
    hasPreviousTrack: Boolean = false,
    hasNextTrack: Boolean = false,
    queueTitles: List<String> = emptyList(),
    seekIntervalSec: Int = 10,
    chapters: List<VideoChapterItem> = emptyList(),
    currentChapterTitle: String = "",
    introOutroSegments: List<IntroOutroSegment> = emptyList(),
    seekbarStyle: String = "NORMAL",
    showBufferedRangeOnSeekbar: Boolean = true,
    showChaptersOnSeekbar: Boolean = true,
    showSeekbarOuter: Boolean = false,
    showSeekTimeInHud: Boolean = true,
    subtitlesDisabled: Boolean = false,
    hudGlassFill: Color = Color(0x8C13141F),
    hudGlassBorder: Color = Color(0x6628293D),
    accentColor: Color = Color(0xFF8B5CF6),
    onAccentColor: Color = Color.White,
    showCenterTransport: Boolean = false,
    onSeek: (Long) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousTrack: () -> Unit = {},
    onNextTrack: () -> Unit = {},
    onToggleLock: () -> Unit = {},
    onToggleOrientation: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onOpenSpeed: () -> Unit = {},
    onOpenAudioSheet: () -> Unit = {},
    onOpenSubtitleSheet: () -> Unit = {},
    onOpenChapters: () -> Unit = {},
    onOpenAspectRatio: () -> Unit = {},
    onOpenAbLoop: () -> Unit = {},
    onRewindSeek: () -> Unit = {},
    onForwardSeek: () -> Unit = {}
) {
    if (isLocked) {
        // Slide to unlock pill when locked (aligned properly to bottom center with safe insets)
        SlideToUnlockPill(
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            onUnlock = onToggleLock,
            modifier = modifier
                .navigationBarsPadding()
                .padding(bottom = 36.dp)
        )
        return
    }

    val isOrientationLocked = orientationMode != "Auto-Rotate" && orientationMode != "Auto"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .padding(
                horizontal = if (safeAreaWindow) 22.dp else 16.dp,
                vertical = if (isCompactWidth) 10.dp else 12.dp
            )
    ) {
        // 1. Quick Action Pills Row (Audio, Subtitles, Speed, Rotation)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Audio Track Pill
            HudPillButton(
                icon = Icons.Rounded.Audiotrack,
                label = "Audio",
                isActive = false,
                accentColor = accentColor,
                glassFill = hudGlassFill,
                glassBorder = hudGlassBorder,
                onClick = onOpenAudioSheet
            )

            // Subtitle Track Pill
            HudPillButton(
                icon = Icons.Rounded.Subtitles,
                label = if (subtitlesDisabled) "Subs Off" else "Subtitles",
                isActive = !subtitlesDisabled,
                accentColor = accentColor,
                glassFill = hudGlassFill,
                glassBorder = hudGlassBorder,
                onClick = onOpenSubtitleSheet
            )

            // Speed Pill
            val isCustomSpeed = kotlin.math.abs(currentSpeed - 1.0f) > 0.05f
            HudPillButton(
                icon = Icons.Rounded.Speed,
                label = formatSpeedLabel(currentSpeed),
                isActive = isCustomSpeed,
                accentColor = accentColor,
                glassFill = hudGlassFill,
                glassBorder = hudGlassBorder,
                onClick = onOpenSpeed
            )

            // Rotation Pill
            val isOrientationLocked = orientationMode != "Auto-Rotate" && orientationMode != "Auto"
            HudPillButton(
                icon = Icons.Rounded.ScreenRotation,
                label = orientationMode,
                isActive = isOrientationLocked,
                accentColor = accentColor,
                glassFill = hudGlassFill,
                glassBorder = hudGlassBorder,
                onClick = onToggleOrientation
            )
        }

        // Current Chapter indicator pill (MPVX frosted style)
        if (currentChapterTitle.isNotBlank()) {
            Surface(
                shape = CircleShape,
                color = hudGlassFill.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenChapters)
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = "Chapters",
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = currentChapterTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // 2. High-Performance Seekbar & Time Labels
        val seekOnRelease by AppSettings.seekOnRelease.collectAsState()
        IsolatedSeekbarSection(
            progressState = progressState,
            durationMs = progressState.durationMs,
            bufferedMs = progressState.bufferedMs,
            seekbarStyle = seekbarStyle,
            showBufferedRange = showBufferedRangeOnSeekbar,
            showChapters = showChaptersOnSeekbar,
            showSeekbarOuter = showSeekbarOuter,
            showSeekTimeInHud = showSeekTimeInHud,
            seekOnRelease = seekOnRelease,
            accentColor = accentColor,
            hudGlassFill = hudGlassFill,
            chapters = chapters,
            introOutroSegments = introOutroSegments,
            abLoopStartMs = abLoopStartMs,
            abLoopEndMs = abLoopEndMs,
            abLoopActive = abLoopActive,
            onSeek = onSeek
        )

        // 3. Centered Floating Frosted Transport Capsule
        Spacer(modifier = Modifier.height(if (isCompactWidth) 6.dp else 4.dp))
        val capsuleFill = hudGlassFill.copy(alpha = 0.88f)
        val capsuleBorderColor = Color.White.copy(alpha = 0.22f)
        val capBtnSize = if (isCompactWidth) 36.dp else 44.dp
        val capIconSize = if (isCompactWidth) 20.dp else 22.dp

        var rewindScaleTarget by remember { mutableFloatStateOf(1f) }
        val rewindScale by animateFloatAsState(targetValue = rewindScaleTarget, label = "rewindScale")
        var forwardScaleTarget by remember { mutableFloatStateOf(1f) }
        val forwardScale by animateFloatAsState(targetValue = forwardScaleTarget, label = "forwardScale")
        var playScaleTarget by remember { mutableFloatStateOf(1f) }
        val playScale by animateFloatAsState(targetValue = playScaleTarget, label = "playScale")

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = capsuleFill,
            border = BorderStroke(1.dp, capsuleBorderColor),
            shadowElevation = 8.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (isCompactWidth) 10.dp else 16.dp,
                    vertical = 4.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Lock Button
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier.size(capBtnSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Lock Controls",
                        tint = Color.White,
                        modifier = Modifier.size(capIconSize)
                    )
                }

                // Orientation Button
                IconButton(
                    onClick = onToggleOrientation,
                    modifier = Modifier.size(capBtnSize)
                ) {
                    Icon(
                        painter = painterResource(
                            when {
                                orientationMode.contains("Landscape") -> R.drawable.ic_screen_lock_landscape_24dp
                                orientationMode.contains("Portrait") -> R.drawable.ic_screen_lock_portrait_24dp
                                else -> R.drawable.ic_auto_rotate_24dp
                            }
                        ),
                        contentDescription = "Orientation: $orientationMode",
                        tint = if (isOrientationLocked) accentColor else Color.White,
                        modifier = Modifier.size(capIconSize)
                    )
                }

                // If not compact center transport mode, show transport buttons inside capsule
                if (!showCenterTransport) {
                    // Rewind / Previous Video
                    IconButton(
                        onClick = {
                            if (hasPreviousTrack) {
                                onPreviousTrack()
                            } else {
                                rewindScaleTarget = 0.85f
                                onRewindSeek()
                            }
                        },
                        modifier = Modifier
                            .size(capBtnSize)
                            .scale(rewindScale)
                    ) {
                        Icon(
                            imageVector = if (hasPreviousTrack) Icons.Rounded.SkipPrevious else Icons.Rounded.Replay10,
                            contentDescription = if (hasPreviousTrack) "Previous Video" else "Rewind ${seekIntervalSec}s",
                            tint = Color.White,
                            modifier = Modifier.size(capIconSize + 2.dp)
                        )
                    }
                    LaunchedEffect(rewindScaleTarget) {
                        if (rewindScaleTarget != 1f) {
                            delay(120L)
                            rewindScaleTarget = 1f
                        }
                    }

                    // Play / Pause Button
                    IconButton(
                        onClick = {
                            playScaleTarget = 0.88f
                            onPlayPauseClick()
                        },
                        modifier = Modifier
                            .size(if (isCompactWidth) 44.dp else 50.dp)
                            .scale(playScale)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(if (isCompactWidth) 28.dp else 32.dp)
                        )
                    }
                    LaunchedEffect(playScaleTarget) {
                        if (playScaleTarget != 1f) {
                            delay(120L)
                            playScaleTarget = 1f
                        }
                    }

                    // Forward / Next Video
                    IconButton(
                        onClick = {
                            if (hasNextTrack) {
                                onNextTrack()
                            } else {
                                forwardScaleTarget = 0.85f
                                onForwardSeek()
                            }
                        },
                        modifier = Modifier
                            .size(capBtnSize)
                            .scale(forwardScale)
                    ) {
                        Icon(
                            imageVector = if (hasNextTrack) Icons.Rounded.SkipNext else Icons.Rounded.Forward10,
                            contentDescription = if (hasNextTrack) "Next Video" else "Forward ${seekIntervalSec}s",
                            tint = Color.White,
                            modifier = Modifier.size(capIconSize + 2.dp)
                        )
                    }
                    LaunchedEffect(forwardScaleTarget) {
                        if (forwardScaleTarget != 1f) {
                            delay(120L)
                            forwardScaleTarget = 1f
                        }
                    }
                }

                // Shuffle / A-B Loop Button
                IconButton(
                    onClick = {
                        if (queueTitles.size > 1) onToggleShuffle() else onOpenAbLoop()
                    },
                    modifier = Modifier.size(capBtnSize)
                ) {
                    Icon(
                        imageVector = if (queueTitles.size > 1) Icons.Rounded.Shuffle else Icons.Rounded.Loop,
                        contentDescription = if (queueTitles.size > 1) "Shuffle Queue" else "A-B Loop",
                        tint = if ((queueTitles.size > 1 && isShuffleEnabled) || (queueTitles.size <= 1 && abLoopActive)) accentColor else Color.White,
                        modifier = Modifier.size(capIconSize)
                    )
                }

                // Aspect Ratio Button
                IconButton(
                    onClick = onOpenAspectRatio,
                    modifier = Modifier.size(capBtnSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = "Aspect Ratio ($aspectRatioMode)",
                        tint = if (aspectRatioMode != "Fit") accentColor else Color.White,
                        modifier = Modifier.size(capIconSize)
                    )
                }
            }
        }
    }
}

/**
 * Isolated seekbar and time display container.
 * Only this sub-tree reads [PlayerProgressState.positionMs], preventing root recompositions.
 */
@Composable
private fun IsolatedSeekbarSection(
    progressState: PlayerProgressState,
    durationMs: Long,
    bufferedMs: Long,
    seekbarStyle: String,
    showBufferedRange: Boolean,
    showChapters: Boolean,
    showSeekbarOuter: Boolean,
    showSeekTimeInHud: Boolean,
    seekOnRelease: Boolean = false,
    accentColor: Color,
    hudGlassFill: Color,
    chapters: List<VideoChapterItem>,
    introOutroSegments: List<IntroOutroSegment>,
    abLoopStartMs: Long,
    abLoopEndMs: Long,
    abLoopActive: Boolean,
    onSeek: (Long) -> Unit
) {
    val currentPosMs = progressState.positionMs
    val progressFraction = if (durationMs > 0L) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    var seekBarWidthPx by remember { mutableFloatStateOf(1f) }
    var isScrubbingSeekbar by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var lastScrubDispatchMs by remember { mutableLongStateOf(0L) }
    val latestSeekOnRelease by rememberUpdatedState(seekOnRelease)
    var showRemainingTime by remember { mutableStateOf(false) }

    val activeFraction = scrubFraction ?: progressFraction
    val activeDisplayMs = if (scrubFraction != null && durationMs > 0L) {
        (scrubFraction!! * durationMs).toLong().coerceIn(0L, durationMs)
    } else {
        currentPosMs
    }

    val wavePhase by rememberInfiniteTransition(label = "wavySeekbar").animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    // Scrub floating time bubble
    AnimatedVisibility(
        visible = isScrubbingSeekbar && durationMs > 0L,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.92f),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.92f)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = Color(0xE60B0E14),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
                shadowElevation = 8.dp,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text = "${formatDuration(activeDisplayMs)} / ${formatDuration(durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }
    }

    val timeShadow = Shadow(
        color = Color.Black.copy(alpha = 0.85f),
        offset = Offset(0f, 1.5f),
        blurRadius = 5f
    )
    val remainingMs = (durationMs - activeDisplayMs).coerceAtLeast(0L)

    val leftTimeLabel: @Composable () -> Unit = {
        if (showSeekTimeInHud) {
            Text(
                text = formatDuration(activeDisplayMs),
                style = MaterialTheme.typography.labelMedium.copy(shadow = timeShadow),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    val rightTimeLabel: @Composable () -> Unit = {
        if (showSeekTimeInHud) {
            Text(
                text = if (showRemainingTime && durationMs > 0L) "-${formatDuration(remainingMs)}" else formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(shadow = timeShadow),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }
            )
        }
    }

    val seekbarInteractiveBox: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .height(26.dp)
                .onGloballyPositioned { seekBarWidthPx = it.size.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val frac = (offset.x / seekBarWidthPx).coerceIn(0f, 1f)
                            onSeek((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isScrubbingSeekbar = true
                            scrubFraction = (startOffset.x / seekBarWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val finalFrac = scrubFraction
                            isScrubbingSeekbar = false
                            scrubFraction = null
                            if (finalFrac != null && durationMs > 0L) {
                                onSeek((finalFrac * durationMs).toLong())
                            }
                        },
                        onDragCancel = {
                            isScrubbingSeekbar = false
                            scrubFraction = null
                        }
                    ) { change, _ ->
                        change.consume()
                        if (durationMs > 0L) {
                            val frac = (change.position.x / seekBarWidthPx).coerceIn(0f, 1f)
                            scrubFraction = frac
                            if (!latestSeekOnRelease) {
                                val now = SystemClock.uptimeMillis()
                                if (now - lastScrubDispatchMs >= 180L) {
                                    lastScrubDispatchMs = now
                                    onSeek((frac * durationMs).toLong())
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            MpvxSeekbarCanvas(
                isScrubbing = isScrubbingSeekbar,
                seekbarStyle = seekbarStyle,
                progressFraction = activeFraction,
                bufferedFraction = if (showBufferedRange) bufferedFraction else 0f,
                durationMs = durationMs,
                accentColor = accentColor,
                wavePhase = wavePhase,
                chapters = if (showChapters) chapters else emptyList(),
                introOutroSegments = introOutroSegments,
                abLoopStartMs = abLoopStartMs,
                abLoopEndMs = abLoopEndMs,
                abLoopActive = abLoopActive,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showSeekbarOuter) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = if (hudGlassFill == Color.Transparent) Color(0x8A0B0E14) else hudGlassFill,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                leftTimeLabel()
                seekbarInteractiveBox(Modifier.weight(1f).padding(horizontal = 12.dp))
                rightTimeLabel()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            seekbarInteractiveBox(Modifier.fillMaxWidth())
            if (showSeekTimeInHud) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    leftTimeLabel()
                    rightTimeLabel()
                }
            }
        }
    }
}

@Composable
private fun HudPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    accentColor: Color,
    glassFill: Color,
    glassBorder: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (isActive) accentColor.copy(alpha = 0.22f) else glassFill,
        border = BorderStroke(1.dp, if (isActive) accentColor else glassBorder),
        modifier = Modifier
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) accentColor else Color.White,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) accentColor else Color.White
            )
        }
    }
}

@Composable
private fun SlideToUnlockPill(
    accentColor: Color,
    onAccentColor: Color,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var trackInnerWidthPx by remember { mutableFloatStateOf(0f) }
    var thumbWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val maxDragPx = (trackInnerWidthPx - thumbWidthPx).coerceAtLeast(1f)
    val animatedOffsetPx by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "slideUnlockOffset"
    )
    val progress = (animatedOffsetPx / maxDragPx).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xD910141D),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        shadowElevation = 16.dp,
        modifier = modifier
            .width(248.dp)
            .height(54.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .onSizeChanged { trackInnerWidthPx = it.width.toFloat() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(
                        fraction = ((thumbWidthPx + animatedOffsetPx) / trackInnerWidthPx.coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                    )
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(accentColor.copy(alpha = 0.28f))
            )

            Text(
                text = if (progress > 0.7f) "Release to unlock" else "Slide to unlock  >>>",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = (0.92f - progress * 0.6f).coerceIn(0.3f, 0.92f)),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(start = 32.dp)
            )

            Surface(
                shape = CircleShape,
                color = accentColor,
                modifier = Modifier
                    .size(46.dp)
                    .onSizeChanged { thumbWidthPx = it.width.toFloat() }
                    .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffsetPx > maxDragPx * 0.75f) {
                                    onUnlock()
                                }
                                dragOffsetPx = 0f
                            },
                            onDragCancel = { dragOffsetPx = 0f }
                        ) { change, dragAmount ->
                            change.consume()
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxDragPx)
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Unlock",
                        tint = onAccentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

internal fun formatSpeedLabel(speed: Float): String {
    return if (speed % 1.0f == 0f) {
        "${speed.toInt()}x"
    } else {
        String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.') + "x"
    }
}
