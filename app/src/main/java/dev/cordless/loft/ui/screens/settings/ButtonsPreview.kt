package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The set at its normal size, before it is enlarged to fill the stage. */
private val DiamondSize = Size.iconSm * 3 + Space.x1 * 2
private val WideSet = DiamondSize + 180.dp
private val TallSet = 184.dp
private val TallSetHeight = DiamondSize + Size.iconSm + Space.x4

/**
 * All ten buttons, placed as they sit on a handheld: shoulders outside, Select and Start inside, the
 * four face buttons in their diamond. On a low stage the shoulders move to the sides.
 */
@Composable
fun ButtonsPreview(style: GlyphStyle, width: Dp, height: Dp) {
    val isTall = height / width > TallSetHeight / TallSet * 0.8f
    val scale = if (isTall) minOf(width / TallSet, height / TallSetHeight) else minOf(width / WideSet, height / DiamondSize)
    val density = LocalDensity.current
    // Enlarging the density, not the picture, keeps every edge sharp.
    val enlarged = Density(density.density * scale.coerceAtMost(MAX_SCALE), fontScale = 1f)
    Crossfade(style, animationSpec = Motion.base(), label = "button style") { shown ->
        CompositionLocalProvider(LocalGlyphStyle provides shown, LocalDensity provides enlarged) {
            if (isTall) TallButtons(shown) else WideButtons(shown)
        }
    }
}

private const val MAX_SCALE = 2.25f

@Composable
private fun TallButtons(style: GlyphStyle) = Column(
    Modifier.size(TallSet, TallSetHeight),
    Arrangement.spacedBy(Space.x4),
    Alignment.CenterHorizontally,
) {
    Row(Modifier.size(TallSet, Size.iconSm), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
            Glyph(PadButton.L2)
            Glyph(PadButton.L1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
            Glyph(PadButton.R1)
            Glyph(PadButton.R2)
        }
    }
    Row(Modifier.size(TallSet, DiamondSize), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Glyph(PadButton.Select)
        FaceDiamond(style)
        Glyph(PadButton.Start)
    }
}

@Composable
private fun WideButtons(style: GlyphStyle) = Row(
    Modifier.size(WideSet, DiamondSize),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Column(Modifier.size(Size.iconSm * 2, DiamondSize), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(PadButton.L2)
        Glyph(PadButton.L1)
    }
    Glyph(PadButton.Select)
    FaceDiamond(style)
    Glyph(PadButton.Start)
    Column(Modifier.size(Size.iconSm * 2, DiamondSize), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(PadButton.R2)
        Glyph(PadButton.R1)
    }
}

/** Nintendo and Xbox put the same letters on opposite sides. */
@Composable
private fun FaceDiamond(style: GlyphStyle) = Box(Modifier.size(DiamondSize)) {
    val nintendo = style == GlyphStyle.Nintendo
    Glyph(if (nintendo) PadButton.X else PadButton.Y, Modifier.align(Alignment.TopCenter))
    Glyph(if (nintendo) PadButton.A else PadButton.B, Modifier.align(Alignment.CenterEnd))
    Glyph(if (nintendo) PadButton.B else PadButton.A, Modifier.align(Alignment.BottomCenter))
    Glyph(if (nintendo) PadButton.Y else PadButton.X, Modifier.align(Alignment.CenterStart))
}
