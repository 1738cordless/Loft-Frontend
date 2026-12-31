package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.SystemHues

/** Draws the small picture of a choice. [tone] is the colour of everything that has none of its own. */
@Composable
internal fun Mark(mark: OptionMark, tone: Color, size: Dp, modifier: Modifier = Modifier) {
    val line = Loft.colors.line
    val edge = Loft.colors.edge
    when (mark) {
        is OptionMark.Icon -> LoftIcon(mark.icon, modifier, size, tone)
        is OptionMark.Dot -> Box(
            modifier.size(size).padding(size * 0.04f)
                .puffy(mark.color, Loft.colors, size * 0.28f, Size.edge),
        )
        is OptionMark.Paper -> Box(modifier.size(size).drawBehind { paper(mark.colors, edge) })
        is OptionMark.Drawn -> Box(modifier.size(size).drawBehind { mark.draw(this, tone, tone.copy(alpha = QUIET)) })
        is OptionMark.Spacing -> Box(modifier.size(size).drawBehind { covers(mark.room, tone) })
        is OptionMark.Shape -> Box(modifier.size(size).drawBehind { shape(mark, tone, line) })
    }
}

/** A theme in miniature: its ground with four boxes on it. */
private fun DrawScope.paper(theme: LoftColors, edge: Color) {
    val side = size.minDimension
    val round = CornerRadius(side * 0.24f)
    val stroke = Size.edge.toPx()
    drawRoundRect(theme.skyNear, cornerRadius = round)
    val inset = side * 0.18f
    val gap = side * 0.08f
    val box = (side - inset * 2 - gap) / 2
    for (row in 0..1) for (col in 0..1) {
        val at = Offset(inset + col * (box + gap), inset + row * (box + gap))
        val face = if (row == 0 && col == 0) SystemHues[0] else theme.bgRaised
        drawRoundRect(face, at, DrawSize(box, box), CornerRadius(box * 0.28f))
        drawRoundRect(theme.edge, at, DrawSize(box, box), CornerRadius(box * 0.28f), Stroke(Size.hairline.toPx()))
    }
    drawRoundRect(
        edge, Offset(stroke / 2, stroke / 2), DrawSize(size.width - stroke, size.height - stroke), round, Stroke(stroke),
    )
}

/** Three covers in a row; the ones at the side move away as the room grows and are cut by the edge. */
private fun DrawScope.covers(room: Float, tone: Color) {
    val high = size.height * 0.62f
    val wide = size.width * 0.26f
    val gap = size.width * (0.05f + 0.16f * room)
    val top = (size.height - high) / 2
    val round = CornerRadius(wide * 0.24f)
    val middle = (size.width - wide) / 2
    drawRoundRect(tone, Offset(middle, top), DrawSize(wide, high), round)
    for (side in listOf(-1, 1)) {
        drawRoundRect(tone, Offset(middle + side * (wide + gap), top + high * 0.1f), DrawSize(wide, high * 0.8f), round, alpha = QUIET)
    }
}

private fun DrawScope.shape(mark: OptionMark.Shape, tone: Color, line: Color) {
    val gap = size.width * 0.1f
    val cell = (size.width - gap) / 2
    val round = CornerRadius(cell * 0.28f)
    for (col in 0..1) for (row in 0..1) {
        drawRoundRect(line, Offset(col * (cell + gap), row * (cell + gap)), DrawSize(cell, cell), round)
    }
    // Tiles stand on their shelf, so a short one covers the lower cells.
    val high = cell * mark.rows + gap * (mark.rows - 1)
    val wide = cell * mark.cols + gap * (mark.cols - 1)
    drawRoundRect(tone, Offset(0f, size.height - high), DrawSize(wide, high), round)
}

private const val QUIET = 0.35f
