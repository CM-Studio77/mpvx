package com.cmstudio.player.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.PlayerProgressState
import com.cmstudio.player.ui.player.VideoChapterItem

/**
 * Visual design tokens for the Cinematic Glass & Frosted Material You HUD matching MPVX Player design.
 */
object CinematicGlassColors {
    val DeepNavy = Color(0x990A192F)
    val DeepNavyDark = Color(0xC006101E)
    val IceBlue = Color(0xFF80C8D4)
    val Cyan = Color(0xFF00E5FF)
    val TextWhite = Color(0xFFFFFFFF)
    val TextBlueGrey = Color(0xFFBAC7D5)
    val TranslucentBorder = Color(0x42FFFFFF)
    val TranslucentBorderActive = Color(0x8080C8D4)

    // Translucent Smoky Dark Frosted Glass tokens (video shines through cleanly with crisp white icons)
    val FrostedSurface = Color(0x6B121622)
    val FrostedSurfaceStrong = Color(0x88141926)
    val FrostedSurfaceActive = Color(0x786750A4)
    val FrostedSpecularBorder = Color(0x3DFFFFFF)
    val FrostedSubtleBorder = Color(0x26FFFFFF)
    val FrostedDarkInk = Color(0xFFFFFFFF)
    val FrostedSubtleInk = Color(0xFFD6DCE8)
    val FrostedAccentPurple = Color(0xFFC4B5FD)
    val FrostedSeekbarAccent = Color(0xFFFFFFFF)
    val FrostedSeekTrackUnplayed = Color(0x47FFFFFF)
    val FrostedSeekTrackBuffered = Color(0x75FFFFFF)

    val ButtonGradient = Brush.linearGradient(
        colors = listOf(
            Color(0x8C1E3A66),
            Color(0xB30A192F)
        )
    )

    val CapsuleGradient = Brush.linearGradient(
        colors = listOf(
            Color(0x99162D50),
            Color(0xCC0A192F)
        )
    )

    val CenterOrbGradient = Brush.radialGradient(
        colors = listOf(
            Color(0xCC2A5D9E),
            Color(0xE60F2B54),
            Color(0xF207162C)
        )
    )

    val FrostedButtonBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0x6E181E2E),
            Color(0x5A111520)
        )
    )

    val FrostedCapsuleBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0x72181E2E),
            Color(0x5E111520)
        )
    )

    val FrostedActiveBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0x8C7C5CBF),
            Color(0x785B3E9E)
        )
    )

    val FrostedCenterOrbBrush = Brush.radialGradient(
        colors = listOf(
            Color(0x751B2233),
            Color(0x62111622)
        )
    )

    fun accentColorForToken(token: String): Color {
        return when (token.trim().uppercase()) {
            "CYAN" -> Cyan
            "EMERALD" -> Color(0xFF00E676)
            "AMBER" -> Color(0xFFFFB74D)
            "VIOLET" -> Color(0xFFB388FF)
            else -> IceBlue
        }
    }
}

/**
 * Shared opt-in Liquid Glass / Material 3 tonal surface container.
 * Renders backdrop blur and styling without blurring child content.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    tint: Color? = null,
    opacity: Float = 0.92f,
    borderAlpha: Float = 0.35f,
    blurRadius: Dp = 0.dp,
    elevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val isLiquidGlass by AppSettings.isLiquidGlassEnabled.collectAsState()
    val userFrostOpacity by AppSettings.glassFrostOpacity.collectAsState()
    val userBlurRadius by AppSettings.glassBlurRadius.collectAsState()
    val colorScheme = MaterialTheme.colorScheme

    val backgroundColor = when {
        tint != null -> {
            val a = if (isLiquidGlass) (opacity * (userFrostOpacity / 0.78f)).coerceIn(0.35f, 0.96f) else 0.94f
            tint.copy(alpha = a)
        }
        isLiquidGlass -> {
            val a = (opacity * (userFrostOpacity / 0.78f)).coerceIn(0.55f, 0.92f)
            colorScheme.surfaceContainerHigh.copy(alpha = a)
        }
        else -> colorScheme.surfaceContainerLow
    }

    val borderStroke = if (isLiquidGlass) {
        BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = borderAlpha.coerceIn(0.18f, 0.55f)))
    } else {
        null
    }

    val surfaceElevation = if (isLiquidGlass) elevation.coerceAtMost(8.dp) else 0.dp
    val resolvedBlurDp = if (blurRadius > 0.dp) blurRadius else userBlurRadius.dp
    val supportsRealBlur = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val effectiveBlur = if (isLiquidGlass && supportsRealBlur && resolvedBlurDp > 0.dp) {
        Modifier.blur(resolvedBlurDp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(
                if (surfaceElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = surfaceElevation,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.16f),
                        spotColor = Color.Black.copy(alpha = 0.24f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
    ) {
        // Backdrop layer: blur and background tint applied here without blurring child composables
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(effectiveBlur)
                .background(color = backgroundColor, shape = shape)
                .then(if (borderStroke != null) Modifier.border(borderStroke, shape = shape) else Modifier)
        )
        // Content layer: rendered razor-sharp on top of the backdrop
        Box(
            modifier = Modifier,
            content = content
        )
    }
}

/**
 * 1. Reusable Circular Floating Frosted Glass Button.
 * Used for floating controls across Top Bar, Bottom Left & Bottom Right clusters.
 */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    enabled: Boolean = true,
    isActive: Boolean = false,
    contentDescription: String? = null,
    activeBorderColor: Color = CinematicGlassColors.FrostedAccentPurple.copy(alpha = 0.72f),
    activeBackgroundBrush: Brush = CinematicGlassColors.FrostedActiveBrush,
    backgroundBrush: Brush = CinematicGlassColors.FrostedButtonBrush,
    inactiveBorderColor: Color = CinematicGlassColors.FrostedSpecularBorder,
    shadowElevation: Dp = 4.dp,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "glassCircleScale"
    )

    val borderColor = if (isActive) activeBorderColor else inactiveBorderColor
    val effectiveBrush = if (isActive) activeBackgroundBrush else backgroundBrush

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 2.dp else shadowElevation,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.16f)
            )
            .clip(CircleShape)
            .background(effectiveBrush)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor)
        ) {}

        content()
    }
}

/**
 * 2. Reusable Pill-shaped Floating Frosted Glass Capsule.
 * Used for Video Filename, Decoder badge, Zoom/Aspect pills, and toast pills.
 */
@Composable
fun GlassCapsule(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(22.dp),
    paddingValues: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    backgroundBrush: Brush = CinematicGlassColors.FrostedCapsuleBrush,
    borderStroke: BorderStroke = BorderStroke(1.dp, CinematicGlassColors.FrostedSpecularBorder),
    isActive: Boolean = false,
    activeBackgroundBrush: Brush = CinematicGlassColors.FrostedActiveBrush,
    activeBorderStroke: BorderStroke = BorderStroke(1.dp, CinematicGlassColors.FrostedAccentPurple.copy(alpha = 0.72f)),
    shadowElevation: Dp = 4.dp,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.96f else 1.0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "glassCapsuleScale"
    )

    val effectiveBrush = if (isActive) activeBackgroundBrush else backgroundBrush
    val effectiveBorder = if (isActive) activeBorderStroke else borderStroke

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.16f)
            )
            .clip(shape)
            .background(effectiveBrush)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = shape,
            color = Color.Transparent,
            border = effectiveBorder
        ) {}

        Row(
            modifier = Modifier.padding(paddingValues),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * 3. Reusable Floating Horizontal Frosted Glass Toolbar.
 */
@Composable
fun GlassToolbar(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .shadow(8.dp, shape, ambientColor = Color.Black.copy(alpha = 0.24f))
            .clip(shape),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CinematicGlassColors.FrostedSpecularBorder)
    ) {
        Box(
            modifier = Modifier
                .background(CinematicGlassColors.FrostedCapsuleBrush)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

/**
 * 4. Reusable Floating Frosted Glass Control Group container.
 */
@Composable
fun GlassControlGroup(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f))
            .clip(shape),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CinematicGlassColors.FrostedSpecularBorder)
    ) {
        Box(
            modifier = Modifier
                .background(CinematicGlassColors.FrostedCapsuleBrush)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = horizontalArrangement,
                content = content
            )
        }
    }
}

/**
 * 5. Reusable Canvas-based Continuous Normal Glass Progress Bar.
 * Isolated from parent recomposition via [PlayerProgressState].
 */
@Composable
fun GlassProgressBar(
    progressState: PlayerProgressState,
    onSeekCommitted: (Long) -> Unit,
    modifier: Modifier = Modifier,
    segmentCount: Int = 16,
    segmentGap: Dp = 5.dp,
    barHeight: Dp = 4.5.dp,
    cornerRadius: Dp = 4.dp,
    playedColorTop: Color = Color.White,
    playedColorBottom: Color = CinematicGlassColors.FrostedSeekbarAccent,
    bufferedColor: Color = CinematicGlassColors.FrostedSeekTrackBuffered,
    unplayedColor: Color = CinematicGlassColors.FrostedSeekTrackUnplayed,
    unplayedBorderColor: Color = Color(0x33FFFFFF),
    cursorGlowColor: Color = CinematicGlassColors.FrostedSeekbarAccent,
    chapters: List<VideoChapterItem> = emptyList(),
    onPreviewPositionChange: ((Long?) -> Unit)? = null,
    onScrubbingChange: ((Boolean) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val baseTrackPx = with(density) { barHeight.coerceIn(3.5.dp, 6.dp).toPx() }

    var isDragging by remember { mutableStateOf(false) }
    var dragProgressFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction = if (isDragging) dragProgressFraction else progressState.progressFraction
    val bufferedFraction = progressState.bufferedFraction

    val animatedHeight by animateFloatAsState(
        targetValue = if (isDragging) baseTrackPx * 1.35f else baseTrackPx,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "glassProgressHeight"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val fraction = (offset.x / w).coerceIn(0f, 1f)
                        val targetMs = (fraction * progressState.durationMs.coerceAtLeast(0L)).toLong()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekCommitted(targetMs)
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        onScrubbingChange?.invoke(true)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragProgressFraction = (offset.x / w).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val previewMs = (dragProgressFraction * progressState.durationMs.coerceAtLeast(0L)).toLong()
                        onPreviewPositionChange?.invoke(previewMs)
                    },
                    onDragEnd = {
                        isDragging = false
                        onScrubbingChange?.invoke(false)
                        val targetMs = (dragProgressFraction * progressState.durationMs.coerceAtLeast(0L)).toLong()
                        onPreviewPositionChange?.invoke(null)
                        onSeekCommitted(targetMs)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubbingChange?.invoke(false)
                        onPreviewPositionChange?.invoke(null)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragProgressFraction = (change.position.x / w).coerceIn(0f, 1f)
                        val previewMs = (dragProgressFraction * progressState.durationMs.coerceAtLeast(0L)).toLong()
                        onPreviewPositionChange?.invoke(previewMs)
                    }
                )
            }
    ) {
        val totalWidth = size.width
        val canvasHeight = size.height
        if (totalWidth <= 1f) return@Canvas
        val centerY = canvasHeight / 2f
        val strokeW = animatedHeight

        // 1. Continuous Background Track
        drawLine(
            color = unplayedColor,
            start = Offset(0f, centerY),
            end = Offset(totalWidth, centerY),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )

        // 2. Continuous Buffered Track
        if (bufferedFraction > 0f) {
            val bufEnd = (totalWidth * bufferedFraction.coerceIn(0f, 1f)).coerceAtMost(totalWidth)
            drawLine(
                color = bufferedColor,
                start = Offset(0f, centerY),
                end = Offset(bufEnd, centerY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        // 3. Continuous Active Played Track
        val activeEnd = (totalWidth * activeFraction.coerceIn(0f, 1f)).coerceIn(0f, totalWidth)
        if (activeEnd > 0f) {
            val gradientBrush = Brush.linearGradient(
                colors = listOf(playedColorTop, playedColorBottom),
                start = Offset(0f, centerY),
                end = Offset(activeEnd, centerY)
            )
            drawLine(
                brush = gradientBrush,
                start = Offset(0f, centerY),
                end = Offset(activeEnd, centerY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        // 4. Chapter tick notches
        val dur = progressState.durationMs
        if (chapters.isNotEmpty() && dur > 0L) {
            for (ch in chapters) {
                if (ch.startMs in 1 until dur) {
                    val cx = (ch.startMs.toFloat() / dur.toFloat()) * totalWidth
                    drawLine(
                        color = Color.Black.copy(alpha = 0.55f),
                        start = Offset(cx, centerY - strokeW * 0.8f),
                        end = Offset(cx, centerY + strokeW * 0.8f),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
        }

        // 5. Scrubber Thumb knob
        val thumbR = (if (isDragging) 8.dp else 6.dp).toPx()
        drawCircle(
            color = cursorGlowColor.copy(alpha = 0.30f),
            radius = thumbR * 1.45f,
            center = Offset(activeEnd, centerY)
        )
        drawCircle(
            color = Color.White,
            radius = thumbR,
            center = Offset(activeEnd, centerY)
        )
        drawCircle(
            color = playedColorBottom,
            radius = thumbR * 0.45f,
            center = Offset(activeEnd, centerY)
        )
    }
}

/**
 * 6. Reusable Floating Frosted Indicator pill (Toast feedback, Volume/Brightness fallback).
 */
@Composable
fun GlassIndicator(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = CinematicGlassColors.FrostedAccentPurple,
    progressFraction: Float? = null,
    textColor: Color = CinematicGlassColors.FrostedDarkInk
) {
    Surface(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.24f))
            .clip(RoundedCornerShape(22.dp)),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CinematicGlassColors.FrostedSpecularBorder)
    ) {
        Box(
            modifier = Modifier
                .background(CinematicGlassColors.FrostedCapsuleBrush)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = text,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(textColor.copy(alpha = 0.16f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(6.dp)
                                .background(iconTint)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Gesture HUD kind & pure level-by-level colorful gradient resolver matching MPVX's tall
 * translucent capsule slider design.
 */
enum class GestureLevelKind { BRIGHTNESS, VOLUME }

data class GestureLevelPalette(
    val topArgb: Long,
    val bottomArgb: Long,
    val accentArgb: Long,
    val isLightFill: Boolean
)

fun resolveGestureLevelPalette(
    kind: GestureLevelKind,
    fillFraction: Float,
    overflowFraction: Float = 0f
): GestureLevelPalette {
    val fill = fillFraction.coerceIn(0f, 1f)
    val overflow = overflowFraction.coerceIn(0f, 1f)
    return when (kind) {
        GestureLevelKind.BRIGHTNESS -> when {
            overflow > 0f -> GestureLevelPalette(
                topArgb = 0xFFFFD166L,
                bottomArgb = 0xFFFF6B00L,
                accentArgb = 0xFFFF9100L,
                isLightFill = true
            )
            fill < 0.25f -> GestureLevelPalette(
                topArgb = 0xFF818CF8L,
                bottomArgb = 0xFF4338CAL,
                accentArgb = 0xFF818CF8L,
                isLightFill = false
            )
            fill < 0.55f -> GestureLevelPalette(
                topArgb = 0xFF7DD3FCL,
                bottomArgb = 0xFF0284C7L,
                accentArgb = 0xFF38BDF8L,
                isLightFill = true
            )
            fill < 0.85f -> GestureLevelPalette(
                topArgb = 0xFFFDE047L,
                bottomArgb = 0xFFF59E0BL,
                accentArgb = 0xFFFBBF24L,
                isLightFill = true
            )
            else -> GestureLevelPalette(
                topArgb = 0xFFFEF08AL,
                bottomArgb = 0xFFF97316L,
                accentArgb = 0xFFFACC15L,
                isLightFill = true
            )
        }
        GestureLevelKind.VOLUME -> when {
            overflow > 0f -> GestureLevelPalette(
                topArgb = 0xFFFB7185L,
                bottomArgb = 0xFFEA580CL,
                accentArgb = 0xFFEF4444L,
                isLightFill = false
            )
            fill <= 0.005f -> GestureLevelPalette(
                topArgb = 0xFF64748BL,
                bottomArgb = 0xFF334155L,
                accentArgb = 0xFF94A3B8L,
                isLightFill = false
            )
            fill < 0.35f -> GestureLevelPalette(
                topArgb = 0xFF6EE7B7L,
                bottomArgb = 0xFF059669L,
                accentArgb = 0xFF34D399L,
                isLightFill = true
            )
            fill < 0.70f -> GestureLevelPalette(
                topArgb = 0xFF38BDF8L,
                bottomArgb = 0xFF2563EBL,
                accentArgb = 0xFF38BDF8L,
                isLightFill = false
            )
            else -> GestureLevelPalette(
                topArgb = 0xFFFCD34DL,
                bottomArgb = 0xFFD97706L,
                accentArgb = 0xFFFBBF24L,
                isLightFill = true
            )
        }
    }
}

/**
 * Tall frosted stadium-capsule gesture HUD for Volume & Brightness.
 * Starts slim & compact, glows brightly, lifts upward, and pops slightly larger while actively
 * dragged/touched, then smoothly shrinks back to its resting pill shape on release.
 */
@Composable
fun FrostedVerticalSliderOverlay(
    percentageText: String,
    fillFraction: Float,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    overflowFraction: Float = 0f,
    accentColor: Color = CinematicGlassColors.FrostedAccentPurple,
    overflowColor: Color = Color(0xFFFF6D00),
    iconTint: Color = if (overflowFraction > 0f) overflowColor else accentColor,
    isDragging: Boolean = false,
    kind: GestureLevelKind? = null
) {
    val safeFill = fillFraction.coerceIn(0f, 1f)
    val safeOverflow = overflowFraction.coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = safeFill,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 540f),
        label = "frostedVerticalFill"
    )
    val animatedOverflow by animateFloatAsState(
        targetValue = safeOverflow,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 540f),
        label = "frostedVerticalOverflow"
    )
    val popSpringDp = spring<Dp>(dampingRatio = 0.78f, stiffness = 480f)
    val popSpringFloat = spring<Float>(dampingRatio = 0.78f, stiffness = 480f)
    val animWidth by animateDpAsState(
        targetValue = if (isDragging) 58.dp else 52.dp,
        animationSpec = popSpringDp,
        label = "gestureCapsuleWidth"
    )
    val animHeight by animateDpAsState(
        targetValue = if (isDragging) 184.dp else 170.dp,
        animationSpec = popSpringDp,
        label = "gestureCapsuleHeight"
    )
    val animLiftY by animateDpAsState(
        targetValue = if (isDragging) (-6).dp else 0.dp,
        animationSpec = popSpringDp,
        label = "gestureCapsuleLift"
    )
    val animScale by animateFloatAsState(
        targetValue = if (isDragging) 1.04f else 0.98f,
        animationSpec = popSpringFloat,
        label = "gestureCapsuleScale"
    )
    val animGlowAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.26f else 0.0f,
        animationSpec = tween(durationMillis = if (isDragging) 140 else 240),
        label = "gestureCapsuleGlow"
    )
    val palette = kind?.let { resolveGestureLevelPalette(it, safeFill, safeOverflow) }
    val targetTopColor = if (palette != null) Color(palette.topArgb) else if (safeOverflow > 0f) Color(0xFFFF9100) else accentColor.copy(alpha = 0.85f)
    val targetBottomColor = if (palette != null) Color(palette.bottomArgb) else if (safeOverflow > 0f) overflowColor else accentColor
    val targetGlowColor = if (palette != null) Color(palette.accentArgb) else if (safeOverflow > 0f) overflowColor else accentColor
    val animTopColor by animateColorAsState(targetValue = targetTopColor, animationSpec = tween(180), label = "gestureTopColor")
    val animBottomColor by animateColorAsState(targetValue = targetBottomColor, animationSpec = tween(180), label = "gestureBottomColor")
    val animGlowColor by animateColorAsState(targetValue = targetGlowColor, animationSpec = tween(180), label = "gestureGlowColor")
    val targetBorderTint = animGlowColor.copy(alpha = if (isDragging) 0.78f else 0.40f)
    val animBorderColor by animateColorAsState(targetValue = targetBorderTint, animationSpec = tween(160), label = "gestureBorderColor")

    val fillVisibleAtBottom = animatedFill > 0.14f || animatedOverflow > 0.08f
    val fillVisibleAtTop = animatedFill > 0.84f
    val labelShadow = Shadow(color = Color.Black.copy(alpha = 0.65f), offset = Offset(0f, 1f), blurRadius = 4f)
    val effectivePercentColor = when {
        safeOverflow > 0f -> if (palette?.isLightFill == true && fillVisibleAtTop) Color(0xFF1A1206) else Color(0xFFFFD166)
        fillVisibleAtTop && animTopColor.luminance() > 0.56f -> Color(0xFF111318)
        else -> Color.White
    }
    val effectiveIconTint = when {
        palette == null -> iconTint
        fillVisibleAtBottom && animBottomColor.luminance() > 0.56f -> Color(0xFF111318)
        else -> Color.White
    }
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset(y = animLiftY)
            .scale(animScale)
    ) {
        // Subtle outer glow visible while actively pressed/dragged
        if (animGlowAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .width(animWidth + 12.dp)
                    .height(animHeight + 12.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                animGlowColor.copy(alpha = animGlowAlpha),
                                animGlowColor.copy(alpha = animGlowAlpha * 0.22f),
                                Color.Transparent
                            )
                        ),
                        shape = capsuleShape
                    )
            )
        }
        Box(
            modifier = Modifier
                .width(animWidth)
                .height(animHeight)
                .shadow(
                    elevation = if (isDragging) 10.dp else 3.dp,
                    shape = capsuleShape,
                    ambientColor = animGlowColor.copy(alpha = if (isDragging) 0.45f else 0.20f),
                    spotColor = animGlowColor.copy(alpha = if (isDragging) 0.55f else 0.20f)
                )
                .clip(capsuleShape)
                .background(Color(0xA60E1016), capsuleShape)
                .border(if (isDragging) 1.4.dp else 1.0.dp, animBorderColor, capsuleShape)
        ) {
            // Full-width colorful rising level fill clipped to the capsule
            if (animatedFill > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(animatedFill.coerceIn(0f, 1f))
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    animTopColor.copy(alpha = 0.92f),
                                    animBottomColor.copy(alpha = 0.96f)
                                )
                            )
                        )
                ) {
                    // Crisp subtle meniscus sheen at the top edge of the level fill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .align(Alignment.TopCenter)
                            .background(Color.White.copy(alpha = 0.45f))
                    )
                }
            }
            // Subtle inner overflow boost band rising cleanly from bottom when >100%
            if (animatedOverflow > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(animatedOverflow.coerceIn(0f, 1f))
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFFD166).copy(alpha = 0.45f),
                                    overflowColor.copy(alpha = 0.65f)
                                )
                            )
                        )
                )
            }

            // Percentage pinned at top
            Text(
                text = percentageText,
                style = TextStyle(
                    fontSize = if (isDragging) 13.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = effectivePercentColor,
                    shadow = if (effectivePercentColor == Color.White) labelShadow else null
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isDragging) 16.dp else 14.dp, start = 4.dp, end = 4.dp)
            )

            // Level-reactive icon pinned at bottom
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = effectiveIconTint,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isDragging) 18.dp else 16.dp)
                    .size(if (isDragging) 24.dp else 20.dp)
            )
        }
    }
}

/**
 * 7. Reusable Floating Glass Bottom Panel container.
 */
@Composable
fun GlassBottomPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .shadow(24.dp, shape, ambientColor = Color.Black.copy(alpha = 0.7f))
            .clip(shape),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CinematicGlassColors.TranslucentBorder.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(Color(0xE60A192F), Color(0xF506101E))))
                .padding(16.dp)
        ) {
            Column(content = content)
        }
    }
}

/**
 * 8. Reusable Floating Glass Popup Menu surface.
 */
@Composable
fun GlassPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (expanded) {
        Popup(
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true)
        ) {
            Surface(
                modifier = modifier
                    .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(alpha = 0.6f))
                    .clip(RoundedCornerShape(18.dp)),
                color = Color.Transparent,
                border = BorderStroke(1.dp, CinematicGlassColors.TranslucentBorder)
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.verticalGradient(listOf(Color(0xF00A192F), Color(0xF806101E))))
                        .padding(8.dp)
                ) {
                    Column(content = content)
                }
            }
        }
    }
}

/**
 * Large Floating Center Frosted Glass Orb for Play / Pause with Glowing Buffering Ring.
 */
@Composable
fun GlassCenterOrb(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    size: Dp = 88.dp,
    backgroundBrush: Brush = CinematicGlassColors.FrostedCenterOrbBrush,
    borderColor: Color = CinematicGlassColors.FrostedSpecularBorder,
    iconTint: Color = CinematicGlassColors.FrostedDarkInk,
    ringAccentColor: Color = CinematicGlassColors.FrostedAccentPurple
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 350f),
        label = "orbScale"
    )

    val bufferTransition = rememberInfiniteTransition(label = "centerOrbBuffer")
    val rotationAngle by bufferTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "centerOrbBufferRotation"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (isPressed) 4.dp else 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.24f),
                spotColor = if (isBuffering) ringAccentColor.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.18f)
            )
            .clip(CircleShape)
            .background(backgroundBrush)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.2.dp, borderColor)
        ) {}

        if (isBuffering) {
            Canvas(
                modifier = Modifier
                    .size(size * 0.84f)
                    .rotate(rotationAngle)
            ) {
                val strokeW = 2.4.dp.toPx()
                val sweep = Brush.sweepGradient(
                    listOf(
                        Color.White.copy(alpha = 0.88f),
                        ringAccentColor.copy(alpha = 0.55f),
                        Color.Transparent
                    )
                )
                drawArc(
                    brush = sweep,
                    startAngle = 0f,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (scaleIn(initialScale = 0.75f, animationSpec = tween(220)) + fadeIn(tween(220)))
                    .togetherWith(scaleOut(targetScale = 0.75f, animationSpec = tween(180)) + fadeOut(tween(180)))
            },
            label = "orbPlayPauseMorph"
        ) { playing ->
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = iconTint.copy(alpha = if (isBuffering) 0.75f else 1f),
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}
