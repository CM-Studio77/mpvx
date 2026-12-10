package com.cmstudio.player.ui.player.glass

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cmstudio.player.ui.theme.CinematicGlassColors

/**
 * Visual design tokens for the Cinematic Glass & Frosted Material You HUD matching the MPVX Player reference.
 * Mapped directly to the master [CinematicGlassColors] in the design system.
 */
object CinematicGlassTokens {
    val DeepNavyGlass = CinematicGlassColors.DeepNavy
    val DeepNavyGlassDark = CinematicGlassColors.DeepNavyDark
    val SpecularBorder = CinematicGlassColors.TranslucentBorder
    val SpecularBorderPressed = CinematicGlassColors.TranslucentBorderActive
    val IceBlueAccent = CinematicGlassColors.IceBlue
    val CyanBright = CinematicGlassColors.Cyan
    val TextWhite = CinematicGlassColors.TextWhite
    val TextBlueGrey = CinematicGlassColors.TextBlueGrey

    val FrostedSurface = CinematicGlassColors.FrostedSurface
    val FrostedSurfaceStrong = CinematicGlassColors.FrostedSurfaceStrong
    val FrostedSurfaceActive = CinematicGlassColors.FrostedSurfaceActive
    val FrostedSpecularBorder = CinematicGlassColors.FrostedSpecularBorder
    val FrostedDarkInk = CinematicGlassColors.FrostedDarkInk
    val FrostedSubtleInk = CinematicGlassColors.FrostedSubtleInk
    val FrostedAccentPurple = CinematicGlassColors.FrostedAccentPurple

    val GlassButtonGradient = CinematicGlassColors.ButtonGradient
    val GlassCapsuleGradient = CinematicGlassColors.CapsuleGradient
    val CenterOrbGradient = CinematicGlassColors.CenterOrbGradient

    val FrostedButtonBrush = CinematicGlassColors.FrostedButtonBrush
    val FrostedCapsuleBrush = CinematicGlassColors.FrostedCapsuleBrush
    val FrostedCenterOrbBrush = CinematicGlassColors.FrostedCenterOrbBrush
}

/**
 * Reusable Circular Floating Frosted Glass Button.
 */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    enabled: Boolean = true,
    isActive: Boolean = false,
    contentDescription: String? = null,
    content: @Composable () -> Unit
) {
    com.cmstudio.player.ui.theme.GlassCircleButton(
        onClick = onClick,
        modifier = modifier,
        size = size,
        enabled = enabled,
        isActive = isActive,
        contentDescription = contentDescription,
        content = content
    )
}

/**
 * Reusable Pill-shaped Floating Frosted Glass Capsule.
 */
@Composable
fun GlassCapsule(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(22.dp),
    paddingValues: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    isActive: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    com.cmstudio.player.ui.theme.GlassCapsule(
        modifier = modifier,
        onClick = onClick,
        shape = shape,
        paddingValues = paddingValues,
        isActive = isActive,
        content = content
    )
}

/**
 * Large Floating Center Frosted Glass Orb for Play / Pause.
 */
@Composable
fun GlassCenterOrb(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    size: Dp = 76.dp
) {
    com.cmstudio.player.ui.theme.GlassCenterOrb(
        isPlaying = isPlaying,
        onClick = onClick,
        modifier = modifier,
        isBuffering = isBuffering,
        size = size
    )
}
