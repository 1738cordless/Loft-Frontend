package dev.cordless.loft.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size

/** Where on the screen a bar grows out of the edge. */
enum class ScreenEdge(internal val atTop: Boolean, internal val side: Int) {
    TopStart(true, -1), TopCenter(true, 0), TopEnd(true, 1),
    BottomStart(false, -1), BottomCenter(false, 0), BottomEnd(false, 1),
}

/**
 * Loft's bars are not pills that float: they grow out of the edge of the screen. Where a bar meets the
 * edge the corner curves outwards, and the corner that points into the screen is round.
 *
 * Put it on something that touches [edge] of the screen itself, without any margin. The outward curves
 * are drawn [flare] outside its bounds.
 */
@Composable
fun Modifier.edgeBar(edge: ScreenEdge, corner: Dp = Radius.lg, flare: Dp = Radius.md): Modifier {
    val colors = Loft.colors
    return drawWithCache {
        val shape = barPath(size, edge.side, corner.toPx().coerceAtMost(size.height), flare.toPx().coerceAtMost(size.height / 2))
        val line = Stroke(Size.edge.toPx())
        val drop = Size.lip.toPx() * 2
        onDrawBehind {
            // Every bar is worked out as if it hung from the top, then turned over when it does not.
            scale(1f, if (edge.atTop) 1f else -1f) {
                if (edge.atTop) translate(0f, drop) { drawPath(shape, colors.shade, alpha = if (colors.isLight) 0.14f else 0.5f) }
                drawPath(shape, colors.bgRaised)
                drawPath(shape, colors.edge, style = line)
            }
        }
    }
}

/** A bar hanging from the top. [side] is -1 in the left corner, 1 in the right corner and 0 between them. */
private fun barPath(size: DrawSize, side: Int, corner: Float, flare: Float) = Path().apply {
    // The straight edges lie a little outside the screen, so their line is never seen.
    val out = -HIDDEN
    val right = size.width
    val low = size.height
    fun curveTo(control: Offset, to: Offset) = quadraticTo(control.x, control.y, to.x, to.y)
    if (side < 0) {
        moveTo(out, out)
        lineTo(out, low)
    } else {
        moveTo(-flare, out)
        lineTo(-flare, 0f)
        curveTo(Offset(0f, 0f), Offset(0f, flare))
        lineTo(0f, low - corner)
        curveTo(Offset(0f, low), Offset(corner, low))
    }
    if (side > 0) {
        lineTo(right + HIDDEN, low)
        lineTo(right + HIDDEN, out)
    } else {
        lineTo(right - corner, low)
        curveTo(Offset(right, low), Offset(right, low - corner))
        lineTo(right, flare)
        curveTo(Offset(right, 0f), Offset(right + flare, 0f))
        lineTo(right + flare, out)
    }
    close()
}

private const val HIDDEN = 12f
