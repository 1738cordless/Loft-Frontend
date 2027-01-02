package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.ui.theme.Optics
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Which corner or side of the screen a bar belongs to. */
enum class ScreenEdge(internal val atTop: Boolean, internal val side: Int) {
    TopStart(true, -1), TopCenter(true, 0), TopEnd(true, 1),
    BottomStart(false, -1), BottomCenter(false, 0), BottomEnd(false, 1),
}

/**
 * A bar: one raised piece with round ends that keeps its distance from the edges of the screen. Put it on
 * something that touches [edge] of the screen itself; the margin is part of the bar.
 */
@Composable
fun Modifier.edgeBar(edge: ScreenEdge, corner: Dp = Radius.bar): Modifier {
    val away = Size.barMargin
    val spaced = padding(
        start = if (edge.side <= 0) away else Size.gap, end = if (edge.side >= 0) away else Size.gap,
        top = if (edge.atTop) away else Size.gap / 2, bottom = if (edge.atTop) Size.gap / 2 else away,
    )
    if (Loft.recipe.bars != BarKind.Panel) return spaced.bare()
    return spaced.barSurface(corner, dock = edge == ScreenEdge.BottomCenter)
}

@Composable
internal fun Modifier.barSurface(corner: Dp, dock: Boolean = false): Modifier {
    val colors = Loft.colors
    if (!colors.kind.transmitsLight) return piece(corner, Lift.Tile)
    val step = Loft.recipe.glassTint
    val tint = if (colors.kind == SurfaceKind.Transparent) Optics.clearBar(step, dock) else Optics.bar(step, dock)
    return softLift(corner, Lift.Low).frost(corner).drawBehind {
        drawPiece(corner.toPx().coerceAtMost(size.minDimension / 2), colors, glass = tint)
    }
}

/** No bar at all: only a soft breath of the ground behind the words, so they can be read on any picture. */
@Composable
private fun Modifier.bare(): Modifier {
    val ground = Loft.colors.skyNear
    return drawBehind {
        val soft = Space.x6.toPx()
        with(SoftShadow) { softShadow(Rect(Offset.Zero, size).deflate(Space.x2.toPx()), size.minDimension / 2, soft, ground, 0.9f) }
    }
}
