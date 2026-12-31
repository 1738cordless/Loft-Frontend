package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size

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
fun Modifier.edgeBar(edge: ScreenEdge, corner: Dp = Radius.full): Modifier {
    val away = Size.barMargin
    return padding(
        start = if (edge.side <= 0) away else Size.gap, end = if (edge.side >= 0) away else Size.gap,
        top = if (edge.atTop) away else Size.gap / 2, bottom = if (edge.atTop) Size.gap / 2 else away,
    ).piece(corner, Lift.Tile)
}
