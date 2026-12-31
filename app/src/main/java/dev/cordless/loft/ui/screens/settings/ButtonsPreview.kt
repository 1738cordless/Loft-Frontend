package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The set at its normal size, before it is enlarged to fill the stage. */
private val DiamondSize = Size.iconSm * 3 + Space.x1 * 2
private val WideSet = DiamondSize + 180.dp
private val TallSet = 248.dp
private val PadHeight = DiamondSize + Space.x8
private val TallSetHeight = PadHeight + Size.iconSm + Space.x2
private val CrossSize = Size.iconSm * 2.4f

/**
 * All ten buttons, placed as they sit on a handheld: shoulders outside, Select and Start inside, the
 * four face buttons in their diamond. On a low stage the shoulders move to the sides.
 */
@Composable
fun ButtonsPreview(style: GlyphStyle, width: Dp, height: Dp) {
    val isTall = height / width > TallSetHeight / TallSet * 0.5f
    val scale = if (isTall) minOf(width / TallSet, height / TallSetHeight) else minOf(width / WideSet, height / DiamondSize)
    val density = LocalDensity.current
    // Enlarging the density, not the picture, keeps every edge sharp.
    val enlarged = Density(density.density * scale.coerceAtMost(MAX_SCALE), fontScale = 1f)
    TakeTurns(style) { shown ->
        CompositionLocalProvider(LocalGlyphStyle provides shown, LocalDensity provides enlarged) {
            if (isTall) TallButtons() else WideButtons()
        }
    }
}

private const val MAX_SCALE = 2.25f

/** The controller itself: the shoulder buttons along its top edge, and the crosspad across from the letters. */
@Composable
private fun TallButtons() = Column(Modifier.size(TallSet, TallSetHeight), Arrangement.spacedBy(Space.x2), Alignment.CenterHorizontally) {
    Row(Modifier.fillMaxWidth().height(Size.iconSm).padding(horizontal = Space.x8), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
            Glyph(PadButton.L2)
            Glyph(PadButton.L1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
            Glyph(PadButton.R1)
            Glyph(PadButton.R2)
        }
    }
    Row(
        Modifier.size(TallSet, PadHeight).piece(PadHeight / 2, Lift.Float).padding(horizontal = Space.x6),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Crosspad(Modifier.size(CrossSize))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
            Glyph(PadButton.Select)
            Glyph(PadButton.Start)
        }
        FaceDiamond()
    }
}

@Composable
private fun Crosspad(modifier: Modifier) {
    val ink = Loft.colors.textPrimary
    val dent = Loft.colors.surface
    Canvas(modifier) {
        val arm = size.width / 3
        val round = CornerRadius(arm * 0.28f)
        drawRoundRect(ink, Offset(arm, 0f), DrawSize(arm, size.height), round)
        drawRoundRect(ink, Offset(0f, arm), DrawSize(size.width, arm), round)
        drawCircle(dent, arm * 0.2f, alpha = 0.5f)
    }
}

@Composable
private fun WideButtons() = Row(
    Modifier.size(WideSet, DiamondSize),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Column(Modifier.size(Size.iconSm * 2, DiamondSize), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(PadButton.L2)
        Glyph(PadButton.L1)
    }
    Glyph(PadButton.Select)
    FaceDiamond()
    Glyph(PadButton.Start)
    Column(Modifier.size(Size.iconSm * 2, DiamondSize), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(PadButton.R2)
        Glyph(PadButton.R1)
    }
}

/** Nintendo and Xbox put the same letters on opposite sides. */
@Composable
private fun FaceDiamond() = Box(Modifier.size(DiamondSize)) {
    Glyph(PadButton.Y, Modifier.align(Alignment.TopCenter))
    Glyph(PadButton.B, Modifier.align(Alignment.CenterEnd))
    Glyph(PadButton.A, Modifier.align(Alignment.BottomCenter))
    Glyph(PadButton.X, Modifier.align(Alignment.CenterStart))
}
