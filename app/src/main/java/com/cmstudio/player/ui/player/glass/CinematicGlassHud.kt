package com.cmstudio.player.ui.player.glass

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOn
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmstudio.player.player.IntroOutroSegment
import com.cmstudio.player.player.IntroSegmentKind
import com.cmstudio.player.ui.player.PlayerControlCatalog
import com.cmstudio.player.ui.player.PlayerControlEdgeHandle
import com.cmstudio.player.ui.player.PlayerProgressState
import com.cmstudio.player.ui.player.SeekThumbnailPreviewBubble
import com.cmstudio.player.ui.player.VideoChapterItem
import com.cmstudio.player.ui.theme.CinematicGlassColors
import com.cmstudio.player.ui.theme.FrostedVerticalSliderOverlay
import com.cmstudio.player.ui.theme.GestureLevelKind
import com.cmstudio.player.ui.theme.GlassCapsule
import com.cmstudio.player.ui.theme.GlassCenterOrb
import com.cmstudio.player.ui.theme.GlassCircleButton
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Master Frosted Material You / Glass Player HUD Composable.
 *
 * Layout:
 * 1. Top Left: Frosted circular Back button + Frosted filename capsule.
 * 2. Top Right: Frosted Cast circle, Decoder badge pill (`HW+` / `HW` / `SW` / `Auto`),
 *    Audio Track circle, Subtitles circle, and More options circle.
 * 3. Center: Single clean frosted translucent circular Play/Pause orb with buffering sweep ring.
 * 4. Bottom Left cluster: BgAudio, Lock, Rotation, Speed, Repeat, A-B Loop.
 * 5. Bottom Right cluster: Screenshot, Trim, Zoom (+ pct), PiP, Aspect/Fit (+ slim `<` drawer handle).
 * 6. Bottom Seekbar Row: `[05:15]  ────────●──────────────  [2:39:14]` continuous thin seekbar.
 * 7. Always-active Gesture Feedback Layer: side-isolated Volume & Brightness vertical capsule sliders.
 */
@Composable
fun CinematicGlassHud(
    visible: Boolean,
    progressState: PlayerProgressState,
    videoTitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isLocked: Boolean = false,
    activeEngineLabel: String = "Native",
    currentChapterTitle: String = "",
    currentFps: Float = 0f,
    currentSpeed: Float = 1.0f,
    isRepeatActive: Boolean = false,
    isAbLoopActive: Boolean = false,
    isBackgroundAudioActive: Boolean = false,
    isShaderActive: Boolean = false,
    chapters: List<VideoChapterItem> = emptyList(),
    mediaUri: Uri? = null,
    // Customization & Appearance
    accentColor: Color = CinematicGlassColors.IceBlue,
    seekbarStyle: String = "NORMAL",
    segmentCount: Int = 16,
    segmentGap: Dp = 4.dp,
    segmentRadius: Dp = 5.dp,
    barHeight: Dp = 10.dp,
    controlSize: String = "NORMAL",
    showSeekbarOuterContainer: Boolean = false,
    topRightControlsCsv: String = "",
    bottomLeftControlsCsv: String = "",
    bottomRightControlsCsv: String = "",
    portraitBottomControlsCsv: String = "",
    hasPreviousTrack: Boolean = false,
    hasNextTrack: Boolean = false,
    isShuffleEnabled: Boolean = false,
    isMirrored: Boolean = false,
    isFlippedVertical: Boolean = false,
    customSkipSec: Int = 90,
    showFpsTelemetry: Boolean = true,
    showRotationBtn: Boolean = true,
    showAspectBtn: Boolean = true,
    showSpeedBtn: Boolean = true,
    showPipBtn: Boolean = true,
    showScreenshotBtn: Boolean = true,
    showShadersBtn: Boolean = false,
    showAbLoopBtn: Boolean = true,
    showRepeatBtn: Boolean = true,
    showShuffleBtn: Boolean = true,
    showLockBtn: Boolean = true,
    showBgAudioBtn: Boolean = true,
    showClock: Boolean = true,
    showRemainingByDefault: Boolean = true,
    clockFormat: String = "SYSTEM",
    dockMode: Boolean = false,
    // Gesture feedback overlays
    showVolumeHud: Boolean = false,
    isVolumeDragging: Boolean = false,
    volumeLevel: Float = 100f,
    volumeBoostCap: Int = 200,
    showBrightnessHud: Boolean = false,
    isBrightnessDragging: Boolean = false,
    brightnessLevel: Float = 0.7f,
    doubleTapRippleSide: String? = null,
    accumulatedDoubleTapSec: Int = 10,
    showSeekRipple: Boolean = true,
    actionFeedbackText: String? = null,
    // Actions
    onBackClick: () -> Unit,
    onCastClick: () -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onPreviousClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onSeekCommitted: (Long) -> Unit,
    onAudioTrackClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onEngineClick: () -> Unit,
    onMoreOptionsClick: () -> Unit,
    onQualityClick: () -> Unit = {},
    onEqualizerClick: () -> Unit = {},
    onSleepTimerClick: () -> Unit = {},
    onCustomSkipClick: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onToggleMirror: () -> Unit = {},
    onToggleVerticalFlip: () -> Unit = {},
    onToggleLock: () -> Unit,
    onToggleRotation: () -> Unit,
    onToggleSpeed: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onClipTrimClick: () -> Unit = {},
    onZoomClick: () -> Unit,
    onPipClick: () -> Unit,
    onFullscreenAspectClick: () -> Unit,
    onShaderClick: () -> Unit,
    onMediaInfoClick: () -> Unit = {},
    onOpenFullMediaInfo: () -> Unit = {},
    onScrubbingChange: (Boolean) -> Unit = {},
    onUserInteraction: () -> Unit = {},
    specBadges: List<com.cmstudio.player.mediainfo.MediaSpecBadge> = emptyList(),
    showSpecBadgeStrip: Boolean = false,
    // Extended Frosted HUD parameters (backward-compatible defaults)
    decoderBadgeLabel: String = activeEngineLabel,
    hwBadgeLabel: String? = null,
    zoomScale: Float = 1.0f,
    aspectRatioLabel: String = "Fit",
    repeatModeLabel: String = if (isRepeatActive) "ONE" else "OFF",
    statsPage: Int = 0,
    onStatsClick: () -> Unit = {},
    showSeekPreviewHud: Boolean = false,
    volumeOnRight: Boolean = true,
    showEdgeDrawerHandle: Boolean = false,
    onOpenEdgeDrawer: (() -> Unit)? = null,
    onPlaylistClick: (() -> Unit)? = null,
    onChapterClick: (() -> Unit)? = null,
    abLoopStartMs: Long = -1L,
    abLoopEndMs: Long = -1L,
    introOutroEnabled: Boolean = false,
    autoSkipIntro: Boolean = false,
    autoSkipOutro: Boolean = false,
    autoSkipSponsor: Boolean = false,
    introOutroSegments: List<IntroOutroSegment> = emptyList(),
    activeIntroOutroSegment: IntroOutroSegment? = null,
    onSkipSegment: (IntroOutroSegment) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val context = androidx.compose.ui.platform.LocalContext.current
    var showRemainingTime by remember(showRemainingByDefault) { mutableStateOf(showRemainingByDefault) }
    var liveScrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    var currentClockText by remember(clockFormat) {
        mutableStateOf(formatLivePlayerClock(context, clockFormat))
    }
    LaunchedEffect(visible, showClock, clockFormat) {
        if (!visible || !showClock) return@LaunchedEffect
        while (true) {
            currentClockText = formatLivePlayerClock(context, clockFormat)
            kotlinx.coroutines.delay(15_000L)
        }
    }
    val isGlassTokenEnabled: (String) -> Boolean = { raw ->
        when (PlayerControlCatalog.canonicalToken(raw)) {
            "BACKGROUND_PLAYBACK" -> showBgAudioBtn
            "SHUFFLE" -> showShuffleBtn
            "REPEAT_MODE" -> showRepeatBtn
            "AB_LOOP" -> showAbLoopBtn
            "SCREEN_ROTATION" -> showRotationBtn
            "ASPECT_RATIO" -> showAspectBtn
            "PLAYBACK_SPEED" -> showSpeedBtn
            "PICTURE_IN_PICTURE" -> showPipBtn
            "FRAME_NAVIGATION" -> showScreenshotBtn
            "LOCK_CONTROLS" -> showLockBtn
            else -> true
        }
    }

    val darkInk = Color.White
    val activeFrostedTint = CinematicGlassColors.FrostedAccentPurple
    val effectiveSeekAccent = if (accentColor == CinematicGlassColors.IceBlue) {
        Color.White
    } else {
        accentColor
    }
    val effectiveDecoderLabel = hwBadgeLabel?.takeIf { it.isNotBlank() } ?: decoderBadgeLabel
    val needsWavePhase = seekbarStyle.uppercase() in setOf("WAVY", "EXPRESSIVE", "PULSE_BAR")
    val wavePhase = if (needsWavePhase && visible) {
        val transition = rememberInfiniteTransition(label = "glassSeekWave")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glassSeekWavePhase"
        )
        anim
    } else {
        0f
    }
    val baseControlBtnSize = when (controlSize.uppercase(Locale.ROOT)) {
        "COMPACT" -> 36.dp
        "LARGE" -> 44.dp
        else -> 40.dp
    }
    val activeChapterItem = chapters.lastOrNull { progressState.positionMs >= it.startMs } ?: chapters.firstOrNull()
    val chapterPillText = when {
        activeChapterItem != null && activeChapterItem.title.isNotBlank() ->
            "${formatTimestamp(activeChapterItem.startMs)} • ${activeChapterItem.title}"
        currentChapterTitle.isNotBlank() -> currentChapterTitle
        chapters.isNotEmpty() -> "${chapters.size} Chapters"
        else -> ""
    }

    Box(modifier = modifier.fillMaxSize()) {
        // -------------------------------------------------------------
        // MAIN HUD CHROME (Controlled by `visible`)
        // -------------------------------------------------------------
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Subtle top & bottom gradient scrims for crisp readability over bright frames
                if (!isLocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isPortrait) 142.dp else 96.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent)
                                )
                            )
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isPortrait) 176.dp else 132.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f))
                                )
                            )
                    )
                }

                // -------------------------------------------------------------
                // LOCKED SCREEN STATE
                // -------------------------------------------------------------
                if (isLocked) {
                    GlassCapsule(
                        onClick = {
                            onUserInteraction()
                            onToggleLock()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 36.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Unlock",
                            tint = activeFrostedTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Screen Locked · Tap to Unlock",
                            color = darkInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    // -------------------------------------------------------------
                    // 1. TOP FROSTED NAVIGATION BAR
                    // -------------------------------------------------------------
                    // -------------------------------------------------------------
                    // 1. TOP SMOKY DARK-GLASS NAVIGATION BAR + LEFT-ALIGNED SPEC PILLS
                    // -------------------------------------------------------------
                    val topButtonSize = if (isPortrait) 38.dp else 40.dp
                    val topGap = if (isPortrait) 6.dp else 8.dp
                    val topRightExtraTokens = remember(
                        topRightControlsCsv,
                        showBgAudioBtn, showShuffleBtn, showRepeatBtn, showAbLoopBtn,
                        showRotationBtn, showAspectBtn, showSpeedBtn, showPipBtn, showScreenshotBtn, showLockBtn
                    ) {
                        PlayerControlCatalog.parseSlotCsv(topRightControlsCsv)
                            .filterNot { it in setOf("DECODER", "AUDIO_TRACK", "SUBTITLES", "MORE_OPTIONS", "NONE") }
                            .filter(isGlassTokenEnabled)
                    }
                    if (isPortrait) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .align(Alignment.TopCenter),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Portrait Row 1: [Back] [Title (expands cleanly)] [Cast] [More] — never clipped
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(topGap)
                            ) {
                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onBackClick()
                                    },
                                    size = topButtonSize,
                                    contentDescription = "Back"
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = darkInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                GlassCapsule(
                                    onClick = onPlaylistClick?.let { click ->
                                        {
                                            onUserInteraction()
                                            click()
                                        }
                                    },
                                    paddingValues = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(topButtonSize)
                                        .weight(1f)
                                ) {
                                    Text(
                                        text = videoTitle.ifBlank { "Video" },
                                        color = darkInk,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onCastClick()
                                    },
                                    size = topButtonSize,
                                    contentDescription = "Cast"
                                ) {
                                    Icon(
                                        Icons.Rounded.Cast,
                                        contentDescription = "Cast",
                                        tint = darkInk,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onMoreOptionsClick()
                                    },
                                    size = topButtonSize,
                                    contentDescription = "More Options"
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "More Options",
                                        tint = darkInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Portrait Row 2: [Engine] [Chapter] [Audio] [Subtitles] [Info] [...Custom]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(topGap)
                            ) {
                                GlassCapsule(
                                    onClick = {
                                        onUserInteraction()
                                        onEngineClick()
                                    },
                                    paddingValues = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = effectiveDecoderLabel,
                                        color = darkInk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                if (chapterPillText.isNotBlank()) {
                                    GlassCapsule(
                                        onClick = {
                                            onUserInteraction()
                                            onChapterClick?.invoke()
                                        },
                                        paddingValues = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .widthIn(max = 170.dp)
                                    ) {
                                        Text(
                                            text = chapterPillText,
                                            color = darkInk,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onAudioTrackClick()
                                    },
                                    size = 34.dp,
                                    contentDescription = "Audio Track"
                                ) {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = "Audio Track",
                                        tint = darkInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onSubtitleClick()
                                    },
                                    size = 34.dp,
                                    contentDescription = "Subtitles"
                                ) {
                                    Icon(
                                        Icons.Rounded.Subtitles,
                                        contentDescription = "Subtitles",
                                        tint = darkInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onMediaInfoClick()
                                    },
                                    isActive = showSpecBadgeStrip,
                                    size = 34.dp,
                                    contentDescription = "Media Info"
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = "Media Info",
                                        tint = if (showSpecBadgeStrip) activeFrostedTint else darkInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                topRightExtraTokens.forEach { token ->
                                    ExtraGlassTokenButton(
                                        token = token,
                                        size = 34.dp,
                                        darkInk = darkInk,
                                        activeInk = activeFrostedTint,
                                        isShuffleEnabled = isShuffleEnabled,
                                        isMirrored = isMirrored,
                                        isFlippedVertical = isFlippedVertical,
                                        customSkipSec = customSkipSec,
                                        onUserInteraction = onUserInteraction,
                                        onChapterClick = { onChapterClick?.invoke() },
                                        onQualityClick = onQualityClick,
                                        onEqualizerClick = onEqualizerClick,
                                        onSleepTimerClick = onSleepTimerClick,
                                        onCustomSkipClick = onCustomSkipClick,
                                        onToggleShuffle = onToggleShuffle,
                                        onToggleMirror = onToggleMirror,
                                        onToggleVerticalFlip = onToggleVerticalFlip
                                    )
                                }
                            }

                            if (showSpecBadgeStrip && specBadges.isNotEmpty()) {
                                com.cmstudio.player.ui.mediainfo.SpecBadgeStrip(
                                    badges = specBadges,
                                    onClick = {
                                        onUserInteraction()
                                        onOpenFullMediaInfo()
                                    }
                                )
                            }
                        }
                    } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        // Top Left Column: [Back] + [Title Capsule] and sleek Spec Pills right below
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(topGap)
                            ) {
                                GlassCircleButton(
                                    onClick = {
                                        onUserInteraction()
                                        onBackClick()
                                    },
                                    size = topButtonSize,
                                    contentDescription = "Back"
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = darkInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                GlassCapsule(
                                    onClick = onPlaylistClick?.let { click ->
                                        {
                                            onUserInteraction()
                                            click()
                                        }
                                    },
                                    paddingValues = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(topButtonSize)
                                        .weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = videoTitle.ifBlank { "Video" },
                                        color = darkInk,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // 1b. Spec Badge Pills neatly tucked below Title Capsule on left
                            if (showSpecBadgeStrip && specBadges.isNotEmpty()) {
                                com.cmstudio.player.ui.mediainfo.SpecBadgeStrip(
                                    badges = specBadges,
                                    onClick = {
                                        onUserInteraction()
                                        onOpenFullMediaInfo()
                                    },
                                    modifier = Modifier.padding(start = topButtonSize + topGap)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(topGap))

                        // Top Right: [Cast] [Chapter Pill] [Decoder/Engine] [Audio] [Subtitles] [Info] [...Custom] [More]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(topGap),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            // Cast
                            GlassCircleButton(
                                onClick = {
                                    onUserInteraction()
                                    onCastClick()
                                },
                                size = topButtonSize,
                                contentDescription = "Cast"
                            ) {
                                Icon(
                                    Icons.Rounded.Cast,
                                    contentDescription = "Cast",
                                    tint = darkInk,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // Current Chapter Pill (e.g. `11:40 • Part B`)
                            if (chapterPillText.isNotBlank()) {
                                GlassCapsule(
                                    onClick = {
                                        onUserInteraction()
                                        onChapterClick?.invoke()
                                    },
                                    paddingValues = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(topButtonSize)
                                ) {
                                    Text(
                                        text = chapterPillText,
                                        color = darkInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Decoder Pill (e.g. HW+ / Exo · Auto)
                            GlassCapsule(
                                onClick = {
                                    onUserInteraction()
                                    onEngineClick()
                                },
                                paddingValues = PaddingValues(horizontal = if (isPortrait) 10.dp else 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(topButtonSize)
                            ) {
                                Text(
                                    text = effectiveDecoderLabel,
                                    color = darkInk,
                                    fontSize = if (isPortrait) 11.sp else 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            // Audio Track
                            GlassCircleButton(
                                onClick = {
                                    onUserInteraction()
                                    onAudioTrackClick()
                                },
                                size = topButtonSize,
                                contentDescription = "Audio Track"
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = "Audio Track",
                                    tint = darkInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Subtitles
                            GlassCircleButton(
                                onClick = {
                                    onUserInteraction()
                                    onSubtitleClick()
                                },
                                size = topButtonSize,
                                contentDescription = "Subtitles"
                            ) {
                                Icon(
                                    Icons.Rounded.Subtitles,
                                    contentDescription = "Subtitles",
                                    tint = darkInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Media Info (i) toggle button
                            GlassCircleButton(
                                onClick = {
                                    onUserInteraction()
                                    onMediaInfoClick()
                                },
                                isActive = showSpecBadgeStrip,
                                size = topButtonSize,
                                contentDescription = "Media Info"
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = "Media Info",
                                    tint = if (showSpecBadgeStrip) activeFrostedTint else darkInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Optional user-assigned Top Right extra controls from Settings
                            topRightExtraTokens.forEach { token ->
                                ExtraGlassTokenButton(
                                    token = token,
                                    size = topButtonSize,
                                    darkInk = darkInk,
                                    activeInk = activeFrostedTint,
                                    isShuffleEnabled = isShuffleEnabled,
                                    isMirrored = isMirrored,
                                    isFlippedVertical = isFlippedVertical,
                                    customSkipSec = customSkipSec,
                                    onUserInteraction = onUserInteraction,
                                    onChapterClick = { onChapterClick?.invoke() },
                                    onQualityClick = onQualityClick,
                                    onEqualizerClick = onEqualizerClick,
                                    onSleepTimerClick = onSleepTimerClick,
                                    onCustomSkipClick = onCustomSkipClick,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleMirror = onToggleMirror,
                                    onToggleVerticalFlip = onToggleVerticalFlip
                                )
                            }

                            // More Options (3 dots)
                            GlassCircleButton(
                                onClick = {
                                    onUserInteraction()
                                    onMoreOptionsClick()
                                },
                                size = topButtonSize,
                                contentDescription = "More Options"
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "More Options",
                                    tint = darkInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    }

                    // -------------------------------------------------------------
                    // 2. CENTER TRANSPORT CLUSTER (|◄ · PAUSE / PLAY ORB · ►|)
                    // -------------------------------------------------------------
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isPortrait) 18.dp else 24.dp)
                    ) {
                        GlassCircleButton(
                            onClick = {
                                onUserInteraction()
                                if (hasPreviousTrack && onPreviousClick != null) {
                                    onPreviousClick()
                                } else {
                                    val targetPos = (progressState.positionMs - 10_000L).coerceAtLeast(0L)
                                    onSeekCommitted(targetPos)
                                }
                            },
                            size = 54.dp,
                            contentDescription = "Rewind 10s"
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = if (hasPreviousTrack) "Previous Track" else "Rewind 10s",
                                tint = darkInk,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        GlassCenterOrb(
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            size = 72.dp,
                            onClick = {
                                onUserInteraction()
                                onPlayPauseClick()
                            }
                        )

                        GlassCircleButton(
                            onClick = {
                                onUserInteraction()
                                if (hasNextTrack && onNextClick != null) {
                                    onNextClick()
                                } else {
                                    val maxDur = progressState.durationMs
                                    val rawTarget = progressState.positionMs + 10_000L
                                    val targetPos = if (maxDur > 0L) rawTarget.coerceAtMost(maxDur) else rawTarget
                                    onSeekCommitted(targetPos)
                                }
                            },
                            size = 54.dp,
                            contentDescription = "Forward 10s"
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = if (hasNextTrack) "Next Track" else "Forward 10s",
                                tint = darkInk,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Slim mid-right `<` edge drawer handle (when requested by host)
                    if (showEdgeDrawerHandle && onOpenEdgeDrawer != null) {
                        PlayerControlEdgeHandle(
                            visible = true,
                            glassFill = CinematicGlassColors.FrostedSurface,
                            glassBorder = CinematicGlassColors.FrostedSpecularBorder,
                            onOpenDrawer = {
                                onUserInteraction()
                                onOpenEdgeDrawer()
                            },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }

                    // -------------------------------------------------------------
                    // 3. BOTTOM CLUSTERS + CONTINUOUS NORMAL SEEKBAR
                    // -------------------------------------------------------------
                    val bottomContent: @Composable () -> Unit = {
                        // Live Scrubbing Thumbnail Preview Bubble
                        var lastScrubMs by remember { mutableLongStateOf(0L) }
                        LaunchedEffect(liveScrubPreviewMs) {
                            liveScrubPreviewMs?.let { lastScrubMs = it }
                        }
                        SeekThumbnailPreviewBubble(
                            mediaUri = mediaUri,
                            positionMs = lastScrubMs,
                            durationMs = progressState.durationMs,
                            visible = liveScrubPreviewMs != null && progressState.durationMs > 0L,
                            isPortrait = isPortrait,
                            chapterTitle = com.cmstudio.player.ui.player.SeekScrubberMath.chapterLabelFor(chapters, lastScrubMs),
                            accentColor = effectiveSeekAccent
                        )

                        val btnSize = if (isPortrait) minOf(baseControlBtnSize, 38.dp) else baseControlBtnSize
                        val activeBottomLeftCsvSet = remember(bottomLeftControlsCsv, portraitBottomControlsCsv, isPortrait) {
                            val srcCsv = if (isPortrait) portraitBottomControlsCsv else bottomLeftControlsCsv
                            PlayerControlCatalog.parseSlotCsv(srcCsv)
                                .map { PlayerControlCatalog.canonicalToken(it) }
                                .toSet()
                        }
                        val bottomLeftExtraTokens = remember(
                            bottomLeftControlsCsv, portraitBottomControlsCsv, isPortrait,
                            showBgAudioBtn, showShuffleBtn, showRepeatBtn, showAbLoopBtn,
                            showRotationBtn, showAspectBtn, showSpeedBtn, showPipBtn, showScreenshotBtn, showLockBtn
                        ) {
                            val srcCsv = if (isPortrait) portraitBottomControlsCsv else bottomLeftControlsCsv
                            PlayerControlCatalog.parseSlotCsv(srcCsv)
                                .filterNot {
                                    it in setOf(
                                        "BACKGROUND_PLAYBACK", "LOCK_CONTROLS", "SCREEN_ROTATION",
                                        "PLAYBACK_SPEED", "REPEAT_MODE", "AB_LOOP",
                                        "AUDIO_TRACK", "SUBTITLES", "DECODER", "MORE_OPTIONS", "NONE"
                                    )
                                }
                                .filter(isGlassTokenEnabled)
                        }
                        val bottomRightExtraTokens = remember(
                            bottomRightControlsCsv, isPortrait,
                            showBgAudioBtn, showShuffleBtn, showRepeatBtn, showAbLoopBtn,
                            showRotationBtn, showAspectBtn, showSpeedBtn, showPipBtn, showScreenshotBtn, showLockBtn
                        ) {
                            if (isPortrait) emptyList() else PlayerControlCatalog.parseSlotCsv(bottomRightControlsCsv)
                                .filterNot {
                                    it in setOf(
                                        "FRAME_NAVIGATION", "VIDEO_ZOOM", "PICTURE_IN_PICTURE",
                                        "ASPECT_RATIO", "AUDIO_TRACK", "SUBTITLES", "NONE"
                                    )
                                }
                                .filter(isGlassTokenEnabled)
                        }
                        val effShowBgAudio = showBgAudioBtn && ("BACKGROUND_PLAYBACK" in activeBottomLeftCsvSet)
                        val effShowLock = showLockBtn && ("LOCK_CONTROLS" in activeBottomLeftCsvSet)
                        val effShowRotation = showRotationBtn && ("SCREEN_ROTATION" in activeBottomLeftCsvSet)
                        val effShowSpeed = showSpeedBtn && ("PLAYBACK_SPEED" in activeBottomLeftCsvSet)
                        val effShowRepeat = showRepeatBtn && ("REPEAT_MODE" in activeBottomLeftCsvSet)
                        val effShowAbLoop = showAbLoopBtn && ("AB_LOOP" in activeBottomLeftCsvSet)

                        if (isPortrait) {
                            // Portrait Row 1: Bottom Left Cluster (centered cleanly)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BottomLeftClusterButtons(
                                    btnSize = btnSize,
                                    darkInk = darkInk,
                                    activeInk = activeFrostedTint,
                                    currentSpeed = currentSpeed,
                                    isRepeatActive = isRepeatActive,
                                    repeatModeLabel = repeatModeLabel,
                                    isAbLoopActive = isAbLoopActive,
                                    isBackgroundAudioActive = isBackgroundAudioActive,
                                    isLocked = isLocked,
                                    showBgAudioBtn = effShowBgAudio,
                                    showLockBtn = effShowLock,
                                    showRotationBtn = effShowRotation,
                                    showSpeedBtn = effShowSpeed,
                                    showRepeatBtn = effShowRepeat,
                                    showAbLoopBtn = effShowAbLoop,
                                    onUserInteraction = onUserInteraction,
                                    onToggleBackgroundAudio = onToggleBackgroundAudio,
                                    onToggleLock = onToggleLock,
                                    onToggleRotation = onToggleRotation,
                                    onToggleSpeed = onToggleSpeed,
                                    onToggleRepeat = onToggleRepeat,
                                    onToggleAbLoop = onToggleAbLoop
                                )
                                bottomLeftExtraTokens.forEach { token ->
                                    ExtraGlassTokenButton(
                                        token = token,
                                        size = btnSize,
                                        darkInk = darkInk,
                                        activeInk = activeFrostedTint,
                                        isShuffleEnabled = isShuffleEnabled,
                                        isMirrored = isMirrored,
                                        isFlippedVertical = isFlippedVertical,
                                        customSkipSec = customSkipSec,
                                        onUserInteraction = onUserInteraction,
                                        onChapterClick = { onChapterClick?.invoke() },
                                        onQualityClick = onQualityClick,
                                        onEqualizerClick = onEqualizerClick,
                                        onSleepTimerClick = onSleepTimerClick,
                                        onCustomSkipClick = onCustomSkipClick,
                                        onToggleShuffle = onToggleShuffle,
                                        onToggleMirror = onToggleMirror,
                                        onToggleVerticalFlip = onToggleVerticalFlip
                                    )
                                }
                            }

                            // Portrait Row 2: Bottom Right Cluster (centered cleanly)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BottomRightClusterButtons(
                                    btnSize = btnSize,
                                    darkInk = darkInk,
                                    activeInk = activeFrostedTint,
                                    zoomScale = zoomScale,
                                    aspectRatioLabel = aspectRatioLabel,
                                    currentFps = currentFps,
                                    isShaderActive = isShaderActive,
                                    showScreenshotBtn = showScreenshotBtn,
                                    showPipBtn = showPipBtn,
                                    showAspectBtn = showAspectBtn,
                                    showShadersBtn = showShadersBtn,
                                    showFpsTelemetry = showFpsTelemetry,
                                    statsPage = statsPage,
                                    onStatsClick = onStatsClick,
                                    onUserInteraction = onUserInteraction,
                                    onCaptureScreenshot = onCaptureScreenshot,
                                    onClipTrimClick = onClipTrimClick,
                                    onZoomClick = onZoomClick,
                                    onPipClick = onPipClick,
                                    onFullscreenAspectClick = onFullscreenAspectClick,
                                    onShaderClick = onShaderClick
                                )
                            }
                        } else {
                            // Landscape: SpaceBetween row with Left & Right clusters
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BottomLeftClusterButtons(
                                        btnSize = btnSize,
                                        darkInk = darkInk,
                                        activeInk = activeFrostedTint,
                                        currentSpeed = currentSpeed,
                                        isRepeatActive = isRepeatActive,
                                        repeatModeLabel = repeatModeLabel,
                                        isAbLoopActive = isAbLoopActive,
                                        isBackgroundAudioActive = isBackgroundAudioActive,
                                        isLocked = isLocked,
                                        showBgAudioBtn = effShowBgAudio,
                                        showLockBtn = effShowLock,
                                        showRotationBtn = effShowRotation,
                                        showSpeedBtn = effShowSpeed,
                                        showRepeatBtn = effShowRepeat,
                                        showAbLoopBtn = effShowAbLoop,
                                        onUserInteraction = onUserInteraction,
                                        onToggleBackgroundAudio = onToggleBackgroundAudio,
                                        onToggleLock = onToggleLock,
                                        onToggleRotation = onToggleRotation,
                                        onToggleSpeed = onToggleSpeed,
                                        onToggleRepeat = onToggleRepeat,
                                        onToggleAbLoop = onToggleAbLoop
                                    )
                                    bottomLeftExtraTokens.forEach { token ->
                                        ExtraGlassTokenButton(
                                            token = token,
                                            size = btnSize,
                                            darkInk = darkInk,
                                            activeInk = activeFrostedTint,
                                            isShuffleEnabled = isShuffleEnabled,
                                            isMirrored = isMirrored,
                                            isFlippedVertical = isFlippedVertical,
                                            customSkipSec = customSkipSec,
                                            onUserInteraction = onUserInteraction,
                                            onChapterClick = { onChapterClick?.invoke() },
                                            onQualityClick = onQualityClick,
                                            onEqualizerClick = onEqualizerClick,
                                            onSleepTimerClick = onSleepTimerClick,
                                            onCustomSkipClick = onCustomSkipClick,
                                            onToggleShuffle = onToggleShuffle,
                                            onToggleMirror = onToggleMirror,
                                            onToggleVerticalFlip = onToggleVerticalFlip
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    bottomRightExtraTokens.forEach { token ->
                                        ExtraGlassTokenButton(
                                            token = token,
                                            size = btnSize,
                                            darkInk = darkInk,
                                            activeInk = activeFrostedTint,
                                            isShuffleEnabled = isShuffleEnabled,
                                            isMirrored = isMirrored,
                                            isFlippedVertical = isFlippedVertical,
                                            customSkipSec = customSkipSec,
                                            onUserInteraction = onUserInteraction,
                                            onChapterClick = { onChapterClick?.invoke() },
                                            onQualityClick = onQualityClick,
                                            onEqualizerClick = onEqualizerClick,
                                            onSleepTimerClick = onSleepTimerClick,
                                            onCustomSkipClick = onCustomSkipClick,
                                            onToggleShuffle = onToggleShuffle,
                                            onToggleMirror = onToggleMirror,
                                            onToggleVerticalFlip = onToggleVerticalFlip
                                        )
                                    }
                                    BottomRightClusterButtons(
                                        btnSize = btnSize,
                                        darkInk = darkInk,
                                        activeInk = activeFrostedTint,
                                        zoomScale = zoomScale,
                                        aspectRatioLabel = aspectRatioLabel,
                                        currentFps = currentFps,
                                        isShaderActive = isShaderActive,
                                        showScreenshotBtn = showScreenshotBtn,
                                        showPipBtn = showPipBtn,
                                        showAspectBtn = showAspectBtn,
                                        showShadersBtn = showShadersBtn,
                                        showFpsTelemetry = showFpsTelemetry,
                                        statsPage = statsPage,
                                        onStatsClick = onStatsClick,
                                        onUserInteraction = onUserInteraction,
                                        onCaptureScreenshot = onCaptureScreenshot,
                                        onClipTrimClick = onClipTrimClick,
                                        onZoomClick = onZoomClick,
                                        onPipClick = onPipClick,
                                        onFullscreenAspectClick = onFullscreenAspectClick,
                                        onShaderClick = onShaderClick
                                    )
                                }
                            }
                        }

                        // -------------------------------------------------------------
                        // 4. VERY BOTTOM SEEKBAR ROW: [15:29] [Chapter-Split Glass Capsules] [23:49]
                        // -------------------------------------------------------------
                        val displayedPosMs = liveScrubPreviewMs ?: progressState.positionMs
                        val seekRowContent: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = formatTimestamp(displayedPosMs),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (showClock && currentClockText.isNotBlank()) {
                                    Text(
                                        text = currentClockText,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                SegmentedSeekBar(
                                    progressState = progressState,
                                    onSeekCommitted = {
                                        onUserInteraction()
                                        onSeekCommitted(it)
                                    },
                                    seekbarStyle = seekbarStyle,
                                    wavePhase = wavePhase,
                                    chapters = chapters,
                                    introOutroSegments = if (introOutroEnabled) introOutroSegments else emptyList(),
                                    segmentCount = segmentCount,
                                    segmentGap = segmentGap,
                                    barHeight = barHeight,
                                    cornerRadius = segmentRadius,
                                    playedColorTop = Color.White,
                                    playedColorBottom = Color(0xFFF1F5F9),
                                    cursorGlowColor = effectiveSeekAccent,
                                    abLoopStartMs = abLoopStartMs,
                                    abLoopEndMs = abLoopEndMs,
                                    onPreviewPositionChange = { liveScrubPreviewMs = it },
                                    onScrubbingChange = onScrubbingChange,
                                    modifier = Modifier.weight(1f)
                                )

                                Text(
                                    text = if (showRemainingTime && progressState.durationMs > 0L) {
                                        "-${formatTimestamp(progressState.remainingMs)}"
                                    } else {
                                        formatTimestamp(progressState.durationMs)
                                    },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.clickable {
                                        onUserInteraction()
                                        showRemainingTime = !showRemainingTime
                                    }
                                )
                            }
                        }
                        if (showSeekbarOuterContainer && !dockMode) {
                            GlassCapsule(
                                paddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                seekRowContent()
                            }
                        } else {
                            seekRowContent()
                        }
                    }
                    if (dockMode) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .align(Alignment.BottomCenter),
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0xD90E1117),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                bottomContent()
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .align(Alignment.BottomCenter),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            bottomContent()
                        }
                    }
                }
            }
        }

        // -------------------------------------------------------------
        // ALWAYS-ACTIVE OVERLAYS (Visible even when main HUD chrome is hidden)
        // -------------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Center buffering spinner ring when main HUD is auto-hidden
            if (!visible && isBuffering && !isLocked) {
                GlassCenterOrb(
                    isPlaying = isPlaying,
                    isBuffering = true,
                    size = 76.dp,
                    onClick = {
                        onUserInteraction()
                        onPlayPauseClick()
                    },
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Double Tap Seek Ripple feedback (or clean ripple-off skip badge: 10+, 20+, etc.)
            AnimatedVisibility(
                visible = doubleTapRippleSide != null,
                enter = if (showSeekRipple) fadeIn() + scaleIn(initialScale = 0.85f) else fadeIn(),
                exit = if (showSeekRipple) fadeOut() + scaleOut(targetScale = 0.85f) else fadeOut(),
                modifier = Modifier
                    .align(if (doubleTapRippleSide == "LEFT") Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = if (showSeekRipple) 36.dp else 28.dp)
            ) {
                if (showSeekRipple) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = CinematicGlassColors.FrostedSurfaceStrong
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (doubleTapRippleSide == "LEFT") Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = activeFrostedTint,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${if (doubleTapRippleSide == "LEFT") "-" else "+"}${accumulatedDoubleTapSec}s",
                                color = darkInk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.62f)
                    ) {
                        Text(
                            text = if (doubleTapRippleSide == "LEFT") "${accumulatedDoubleTapSec}-" else "${accumulatedDoubleTapSec}+",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Volume Gesture Indicator (shown on OPPOSITE side of drag zone so thumb never covers it)
            if (showVolumeHud && !showSeekPreviewHud) {
                Box(
                    modifier = Modifier
                        .align(if (volumeOnRight) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 24.dp)
                ) {
                    val safeVol = volumeLevel.coerceAtLeast(0f)
                    val normalFrac = (safeVol.coerceIn(0f, 100f) / 100f)
                    val maxBoost = (volumeBoostCap - 100).coerceAtLeast(1).toFloat()
                    val boostFrac = if (safeVol > 100f) ((safeVol - 100f) / maxBoost).coerceIn(0f, 1f) else 0f
                    val volIcon = when {
                        safeVol <= 0.5f -> Icons.AutoMirrored.Rounded.VolumeOff
                        safeVol > 100f -> Icons.Rounded.Bolt
                        safeVol <= 30f -> Icons.AutoMirrored.Rounded.VolumeMute
                        safeVol <= 60f -> Icons.AutoMirrored.Rounded.VolumeDown
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    }
                    FrostedVerticalSliderOverlay(
                        percentageText = "${safeVol.roundToInt()}%",
                        fillFraction = normalFrac,
                        overflowFraction = boostFrac,
                        overflowColor = Color(0xFFEF4444),
                        icon = volIcon,
                        accentColor = activeFrostedTint,
                        isDragging = isVolumeDragging,
                        kind = GestureLevelKind.VOLUME
                    )
                }
            }

            // Brightness Gesture Indicator (shown on OPPOSITE side of drag zone so thumb never covers it)
            if (showBrightnessHud && !showSeekPreviewHud) {
                Box(
                    modifier = Modifier
                        .align(if (volumeOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 24.dp)
                ) {
                    val safeBright = brightnessLevel.coerceIn(0f, 2f)
                    val normalBright = safeBright.coerceIn(0f, 1f)
                    val brightBoost = if (safeBright > 1f) (safeBright - 1f).coerceIn(0f, 1f) else 0f
                    val brightIcon = when {
                        safeBright <= 0.3f -> Icons.Rounded.BrightnessLow
                        safeBright <= 0.65f -> Icons.Rounded.BrightnessMedium
                        else -> Icons.Rounded.BrightnessHigh
                    }
                    FrostedVerticalSliderOverlay(
                        percentageText = "${(safeBright * 100f).roundToInt()}%",
                        fillFraction = normalBright,
                        overflowFraction = brightBoost,
                        overflowColor = Color(0xFFFF7A00),
                        icon = brightIcon,
                        accentColor = activeFrostedTint,
                        isDragging = isBrightnessDragging,
                        kind = GestureLevelKind.BRIGHTNESS
                    )
                }
            }

            // Auto-skip & manual skip pill for SponsorBlock / Intro / Outro segments
            val autoSkippedKeys = remember(introOutroSegments) { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(introOutroEnabled, activeIntroOutroSegment, autoSkipIntro, autoSkipOutro, autoSkipSponsor) {
                if (!introOutroEnabled) return@LaunchedEffect
                val seg = activeIntroOutroSegment ?: return@LaunchedEffect
                val shouldAuto = when (seg.kind) {
                    IntroSegmentKind.INTRO, IntroSegmentKind.RECAP -> autoSkipIntro
                    IntroSegmentKind.OUTRO, IntroSegmentKind.PREVIEW -> autoSkipOutro
                    IntroSegmentKind.SPONSOR, IntroSegmentKind.SELF_PROMO, IntroSegmentKind.INTERACTION -> autoSkipSponsor
                }
                val segKey = "${seg.kind.name}_${seg.startMs}"
                if (shouldAuto && segKey !in autoSkippedKeys.value) {
                    autoSkippedKeys.value = autoSkippedKeys.value + segKey
                    onSkipSegment(seg)
                }
            }

            AnimatedVisibility(
                visible = introOutroEnabled && !isLocked && activeIntroOutroSegment != null,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = 20.dp,
                        bottom = if (visible) 136.dp else 36.dp
                    )
            ) {
                val seg = activeIntroOutroSegment
                if (seg != null) {
                    Surface(
                        onClick = {
                            val segKey = "${seg.kind.name}_${seg.startMs}"
                            autoSkippedKeys.value = autoSkippedKeys.value + segKey
                            onSkipSegment(seg)
                        },
                        shape = CircleShape,
                        color = Color(0xD90E131D),
                        border = BorderStroke(1.dp, effectiveSeekAccent.copy(alpha = 0.72f)),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = seg.kind.buttonLabel,
                                tint = effectiveSeekAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = seg.kind.buttonLabel,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomLeftClusterButtons(
    btnSize: Dp,
    darkInk: Color,
    activeInk: Color,
    currentSpeed: Float,
    isRepeatActive: Boolean,
    repeatModeLabel: String,
    isAbLoopActive: Boolean,
    isBackgroundAudioActive: Boolean,
    isLocked: Boolean,
    showBgAudioBtn: Boolean,
    showLockBtn: Boolean,
    showRotationBtn: Boolean,
    showSpeedBtn: Boolean,
    showRepeatBtn: Boolean,
    showAbLoopBtn: Boolean,
    onUserInteraction: () -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleRotation: () -> Unit,
    onToggleSpeed: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAbLoop: () -> Unit
) {
    if (showBgAudioBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onToggleBackgroundAudio() },
            isActive = isBackgroundAudioActive,
            size = btnSize,
            contentDescription = "Background Audio"
        ) {
            Icon(
                Icons.Rounded.Headphones,
                contentDescription = "Background Audio",
                tint = if (isBackgroundAudioActive) activeInk else darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showLockBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onToggleLock() },
            isActive = isLocked,
            size = btnSize,
            contentDescription = "Lock Screen"
        ) {
            Icon(
                Icons.Rounded.LockOpen,
                contentDescription = "Lock Screen",
                tint = if (isLocked) activeInk else darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showRotationBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onToggleRotation() },
            size = btnSize,
            contentDescription = "Rotation"
        ) {
            Icon(
                Icons.Rounded.ScreenRotation,
                contentDescription = "Rotation",
                tint = darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showSpeedBtn) {
        val isCustomSpeed = abs(currentSpeed - 1.0f) > 0.01f
        if (isCustomSpeed) {
            GlassCapsule(
                onClick = { onUserInteraction(); onToggleSpeed() },
                isActive = true,
                paddingValues = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(btnSize)
            ) {
                Icon(
                    Icons.Rounded.Speed,
                    contentDescription = "Playback Speed",
                    tint = activeInk,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = String.format(Locale.US, "%.2gx", currentSpeed),
                    color = activeInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            GlassCircleButton(
                onClick = { onUserInteraction(); onToggleSpeed() },
                size = btnSize,
                contentDescription = "Playback Speed"
            ) {
                Icon(
                    Icons.Rounded.Speed,
                    contentDescription = "Playback Speed",
                    tint = darkInk,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
    if (showRepeatBtn) {
        val repeatIcon = when (repeatModeLabel.trim().uppercase()) {
            "ONE" -> Icons.Rounded.RepeatOne
            "ALL" -> Icons.Rounded.RepeatOn
            else -> Icons.Rounded.Repeat
        }
        GlassCircleButton(
            onClick = { onUserInteraction(); onToggleRepeat() },
            isActive = isRepeatActive,
            size = btnSize,
            contentDescription = "Repeat"
        ) {
            Icon(
                repeatIcon,
                contentDescription = "Repeat",
                tint = if (isRepeatActive) activeInk else darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showAbLoopBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onToggleAbLoop() },
            isActive = isAbLoopActive,
            size = btnSize,
            contentDescription = "A-B Repeat"
        ) {
            Text(
                text = "A↔B",
                color = if (isAbLoopActive) activeInk else darkInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun BottomRightClusterButtons(
    btnSize: Dp,
    darkInk: Color,
    activeInk: Color,
    zoomScale: Float,
    aspectRatioLabel: String,
    currentFps: Float,
    isShaderActive: Boolean,
    showScreenshotBtn: Boolean,
    showPipBtn: Boolean,
    showAspectBtn: Boolean,
    showShadersBtn: Boolean,
    showFpsTelemetry: Boolean,
    statsPage: Int,
    onStatsClick: () -> Unit,
    onUserInteraction: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onClipTrimClick: () -> Unit,
    onZoomClick: () -> Unit,
    onPipClick: () -> Unit,
    onFullscreenAspectClick: () -> Unit,
    onShaderClick: () -> Unit
) {
    if (showScreenshotBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onCaptureScreenshot() },
            size = btnSize,
            contentDescription = "Screenshot"
        ) {
            Icon(
                Icons.Rounded.CameraAlt,
                contentDescription = "Screenshot",
                tint = darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    GlassCircleButton(
        onClick = { onUserInteraction(); onClipTrimClick() },
        size = btnSize,
        contentDescription = "Trim Clip"
    ) {
        Icon(
            Icons.Rounded.ContentCut,
            contentDescription = "Trim Clip",
            tint = darkInk,
            modifier = Modifier.size(18.dp)
        )
    }
    val isZoomed = abs(zoomScale - 1.0f) >= 0.01f
    if (isZoomed) {
        GlassCapsule(
            onClick = { onUserInteraction(); onZoomClick() },
            isActive = true,
            paddingValues = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(btnSize)
        ) {
            Icon(
                Icons.Rounded.ZoomIn,
                contentDescription = "Zoom",
                tint = activeInk,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${(zoomScale * 100f).roundToInt()}%",
                color = activeInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    } else {
        GlassCircleButton(
            onClick = { onUserInteraction(); onZoomClick() },
            size = btnSize,
            contentDescription = "Zoom"
        ) {
            Icon(
                Icons.Rounded.ZoomIn,
                contentDescription = "Zoom",
                tint = darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showPipBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onPipClick() },
            size = btnSize,
            contentDescription = "PiP"
        ) {
            Icon(
                Icons.Rounded.PictureInPictureAlt,
                contentDescription = "PiP",
                tint = darkInk,
                modifier = Modifier.size(19.dp)
            )
        }
    }
    if (showAspectBtn) {
        val isCustomAspect = !aspectRatioLabel.equals("Fit", ignoreCase = true)
        val aspectIcon = when (aspectRatioLabel.trim().lowercase(Locale.ROOT)) {
            "stretch", "fill" -> Icons.Rounded.ZoomOutMap
            "crop", "zoom" -> Icons.Rounded.FitScreen
            else -> Icons.Rounded.AspectRatio
        }
        if (isCustomAspect) {
            GlassCapsule(
                onClick = { onUserInteraction(); onFullscreenAspectClick() },
                isActive = true,
                paddingValues = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(btnSize)
            ) {
                Icon(
                    aspectIcon,
                    contentDescription = "Aspect Ratio",
                    tint = activeInk,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = aspectRatioLabel,
                    color = activeInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        } else {
            GlassCircleButton(
                onClick = { onUserInteraction(); onFullscreenAspectClick() },
                size = btnSize,
                contentDescription = "Aspect Ratio"
            ) {
                Icon(
                    aspectIcon,
                    contentDescription = "Aspect Ratio",
                    tint = darkInk,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
    if (showShadersBtn) {
        GlassCircleButton(
            onClick = { onUserInteraction(); onShaderClick() },
            isActive = isShaderActive,
            size = btnSize,
            contentDescription = "Video Effects"
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = "Shaders",
                tint = if (isShaderActive) activeInk else darkInk,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    if ((showFpsTelemetry && currentFps > 1f) || statsPage > 0) {
        GlassCapsule(
            onClick = { onUserInteraction(); onStatsClick() },
            paddingValues = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(btnSize)
        ) {
            Text(
                text = if (currentFps > 1f) "${currentFps.roundToInt()} fps" else "Stats P$statsPage",
                color = activeInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun ExtraGlassTokenButton(
    token: String,
    size: Dp,
    darkInk: Color,
    activeInk: Color,
    isShuffleEnabled: Boolean,
    isMirrored: Boolean,
    isFlippedVertical: Boolean,
    customSkipSec: Int,
    onUserInteraction: () -> Unit,
    onChapterClick: () -> Unit,
    onQualityClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onCustomSkipClick: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleVerticalFlip: () -> Unit
) {
    when (token) {
        "SHUFFLE" -> GlassCircleButton(
            onClick = { onUserInteraction(); onToggleShuffle() },
            isActive = isShuffleEnabled,
            size = size,
            contentDescription = "Shuffle"
        ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (isShuffleEnabled) activeInk else darkInk, modifier = Modifier.size(18.dp))
        }
        "EQUALIZER" -> GlassCircleButton(
            onClick = { onUserInteraction(); onEqualizerClick() },
            size = size,
            contentDescription = "Equalizer"
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = "Equalizer", tint = darkInk, modifier = Modifier.size(18.dp))
        }
        "VIDEO_QUALITY" -> GlassCircleButton(
            onClick = { onUserInteraction(); onQualityClick() },
            size = size,
            contentDescription = "Video Quality"
        ) {
            Icon(Icons.Rounded.HighQuality, contentDescription = "Quality", tint = darkInk, modifier = Modifier.size(18.dp))
        }
        "BOOKMARKS_CHAPTERS" -> GlassCircleButton(
            onClick = { onUserInteraction(); onChapterClick() },
            size = size,
            contentDescription = "Chapters"
        ) {
            Icon(Icons.Rounded.Bookmarks, contentDescription = "Chapters", tint = darkInk, modifier = Modifier.size(18.dp))
        }
        "SLEEP_TIMER" -> GlassCircleButton(
            onClick = { onUserInteraction(); onSleepTimerClick() },
            size = size,
            contentDescription = "Sleep Timer"
        ) {
            Icon(Icons.Rounded.Bedtime, contentDescription = "Sleep Timer", tint = darkInk, modifier = Modifier.size(18.dp))
        }
        "CUSTOM_SKIP" -> GlassCapsule(
            onClick = { onUserInteraction(); onCustomSkipClick() },
            paddingValues = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
            modifier = Modifier.height(size)
        ) {
            Text("+${customSkipSec}s", color = darkInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        "MIRROR" -> GlassCircleButton(
            onClick = { onUserInteraction(); onToggleMirror() },
            isActive = isMirrored,
            size = size,
            contentDescription = "Mirror"
        ) {
            Icon(Icons.Rounded.Flip, contentDescription = "Mirror", tint = if (isMirrored) activeInk else darkInk, modifier = Modifier.size(18.dp))
        }
        "VERTICAL_FLIP" -> GlassCircleButton(
            onClick = { onUserInteraction(); onToggleVerticalFlip() },
            isActive = isFlippedVertical,
            size = size,
            contentDescription = "Flip Vertical"
        ) {
            Icon(Icons.Rounded.Flip, contentDescription = "Flip", tint = if (isFlippedVertical) activeInk else darkInk, modifier = Modifier.size(18.dp))
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", m, s)
    }
}

internal fun formatLivePlayerClock(context: android.content.Context, clockFormat: String): String {
    return runCatching {
        val now = java.util.Date()
        when (clockFormat.trim().uppercase(Locale.ROOT)) {
            "24H" -> java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            "12H" -> java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
            else -> android.text.format.DateFormat.getTimeFormat(context).format(now)
        }
    }.getOrDefault("")
}
