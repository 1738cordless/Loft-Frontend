package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The two ways Home can look, drawn small: one grid of tiles, or shelves one above the other. */
@Composable
internal fun HomePreview(isGrid: Boolean, wide: Dp, high: Dp) {
    val colors = Loft.colors
    val turn by animateFloatAsState(if (isGrid) 0f else 1f, Motion.settle(Loft.reduceMotion), label = "home preview")
    val tall = minOf(high, wide / SHAPE)
    Box(Modifier.size(tall * SHAPE, tall).piece(Radius.lg, Lift.Float).padding(Space.x4).drawBehind {
        val gap = size.width * 0.035f
        val cell = (size.width - gap * (ACROSS - 1)) / ACROSS
        val row = (size.height - gap * 2) / 3f
        Tiles.forEachIndexed { index, (grid, shelf) ->
            // Every tile glides from its place in the one to its place in the other.
            fun at(from: Float, to: Float) = from + (to - from) * turn
            val x = at(grid.left * (cell + gap), shelf.left * (cell + gap))
            val y = at(grid.top * (row + gap), shelf.top * (row + gap))
            val w = at(grid.width * (cell + gap) - gap, shelf.width * (cell + gap) - gap)
            val h = at(grid.height * (row + gap) - gap, shelf.height * (row + gap) - gap)
            val round = CornerRadius(minOf(w, h) * 0.16f)
            val lit = index == 0
            drawRoundRect(
                if (lit) Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), Offset(x, y), Offset(x + w, y + h)) else Brush.verticalGradient(listOf(colors.chipTop, colors.chipLow), y, y + h),
                Offset(x, y), androidx.compose.ui.geometry.Size(w, h), round, alpha = if (lit) 1f else 0.16f + 0.1f * (index % 3),
            )
        }
    })
}

private const val SHAPE = 1.35f
private const val ACROSS = 4

/** Where each tile lies in the grid and on the shelves, in cells. */
private val Tiles = listOf(
    tile(0f, 0f, 2f, 1f) to tile(0f, 0.3f, 1.4f, 1f),
    tile(2f, 0f, 1f, 1f) to tile(1.4f, 0.3f, 1.3f, 1f),
    tile(3f, 0f, 1f, 1f) to tile(2.7f, 0.3f, 1.3f, 1f),
    tile(0f, 1f, 1f, 1f) to tile(0f, 1.8f, 1f, 1f),
    tile(1f, 1f, 1f, 1f) to tile(1f, 1.8f, 1f, 1f),
    tile(2f, 1f, 2f, 2f) to tile(2f, 1.8f, 1f, 1f),
    tile(0f, 2f, 1f, 1f) to tile(3f, 1.8f, 1f, 1f),
    tile(1f, 2f, 1f, 1f) to tile(0f, 0f, 1f, 0.22f),
)

private fun tile(left: Float, top: Float, wide: Float, high: Float) = Rect(Offset(left, top), androidx.compose.ui.geometry.Size(wide, high))

/** The theme in use on its own box: over the name where the box is square, beside it where it is wide. */
@Composable
internal fun ThemeInBox(recipe: ThemeRecipe) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val isWide = maxWidth > maxHeight * 1.4f
    ThemePicture(
        recipe,
        if (isWide) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(maxWidth * 0.46f).padding(Space.x1)
        else Modifier.fillMaxSize().padding(start = Space.x2, end = Space.x2, top = Space.x2, bottom = Space.x12),
    )
}
