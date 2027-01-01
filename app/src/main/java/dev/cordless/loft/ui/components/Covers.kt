package dev.cordless.loft.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The shape of the second colour on a cover. */
enum class CoverCut { Corner, Split, Band, Disc }

/**
 * How the box of a game without art is printed. A shelf full of them looks like a collection, not like one
 * card many times, and a game keeps its own because only its title decides. [isBright] turns the colours around.
 */
enum class CoverDesign(val cut: CoverCut, val isBright: Boolean) {
    // In this order, because games of a series follow each other.
    Corner(CoverCut.Corner, false),
    BrightSplit(CoverCut.Split, true),
    Disc(CoverCut.Disc, false),
    Band(CoverCut.Band, false),
    BrightDisc(CoverCut.Disc, true),
    Split(CoverCut.Split, false),
    BrightBand(CoverCut.Band, true),
    ;

    companion object {
        fun of(title: String): CoverDesign = entries[title.trim().lowercase().fold(0) { sum, letter -> (sum * 31 + letter.code) and 0xFFFFFF } % entries.size]
    }
}

/** The two colours of a cover, each from its upper to its lower end. White words read on both. */
internal fun LoftColors.coverInks(hue: Color, isBright: Boolean): Pair<List<Color>, List<Color>> {
    val plate = plateOf(hue, words = true).toList()
    val second = when {
        icons != IconKind.Mono -> plate.map { lerp(it, Color.Black, 0.34f) }
        isGrey -> plate.map { lerp(it, Color.White, 0.15f) }
        else -> listOf(solidNear, solidFar)
    }
    return if (isBright) second to plate else plate to second
}

/** The printed front of a box. The title stands in the upper left corner, the console in the lower right one. */
internal fun Modifier.covered(design: CoverDesign, hue: Color, colors: LoftColors): Modifier = drawBehind {
    val (ground, shape) = colors.coverInks(hue, design.isBright)
    val end = Offset(size.width * 0.7f, size.height)
    drawRect(Brush.linearGradient(ground, Offset.Zero, end))
    val isPrinted = size.minDimension >= PrintedFrom.toPx()
    if (isPrinted) with(Print) { printOf(GroundPattern.Stripes, Color.White.copy(alpha = 0.07f)) }?.let { drawRect(it) }
    clipRect { cut(design.cut, Brush.linearGradient(shape, Offset.Zero, Offset(size.width, size.height)), hasLine = isPrinted) }
}

private fun DrawScope.cut(cut: CoverCut, ink: Brush, hasLine: Boolean) {
    val w = size.width
    val h = size.height
    val gap = Space.x1.toPx()
    val line = Size.rim.toPx()
    fun shape(vararg points: Pair<Float, Float>) = drawPath(
        Path().apply {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
            close()
        },
        ink,
    )
    fun beside(from: Offset, to: Offset) = if (hasLine) drawLine(ink, from, to, line) else Unit
    when (cut) {
        CoverCut.Corner -> {
            val reach = size.minDimension * 0.3f
            shape(w to h - reach, w to h, w - reach to h)
            val far = reach + gap * 1.6f
            beside(Offset(w - far - line, h + line), Offset(w + line, h - far - line))
        }
        // The same lean as the scene on the stage.
        CoverCut.Split -> {
            val top = w * 0.68f
            val low = top - h * LEAN
            shape(top to 0f, w to 0f, w to h, low to h)
            beside(Offset(top - gap - line, 0f), Offset(low - gap - line, h))
        }
        CoverCut.Band -> {
            val left = h * 0.92f
            val right = left - w * LEAN * 1.6f
            val high = size.minDimension * 0.34f
            shape(0f to left - high, w to right - high, w to right, 0f to left)
            beside(Offset(0f, left + gap + line), Offset(w, right + gap + line))
        }
        CoverCut.Disc -> {
            val middle = Offset(w - size.minDimension * 0.34f, h - size.minDimension * 0.32f)
            val radius = size.minDimension * 0.42f
            drawCircle(ink, radius, middle)
            if (hasLine) drawCircle(ink, radius + gap + line, middle, style = Stroke(line))
        }
    }
}

private const val LEAN = 0.25f

/** Anything smaller is plain, or the stripes would only be noise. */
private val PrintedFrom = 64.dp
