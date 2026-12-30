package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Loft's own patterns for systems: flat two-colour shapes, as if screen-printed on a book cover.
 * They stand for nothing and picture no device or logo. Each fills any shape it is given, so the
 * same pattern works on a cover and across the whole stage.
 */
internal enum class Motif(private val print: DrawScope.(ink: Color, soft: Color) -> Unit) {
    Steps({ ink, soft ->
        val columns = 5
        val step = size.width / columns
        for (i in 0 until columns) {
            val height = size.height * (0.2f + 0.17f * i)
            drawRect(if (i % 2 == 0) soft else ink, Offset(i * step, size.height - height), Size(step + 1f, height))
        }
    }),
    Arches({ ink, soft ->
        val base = Offset(size.width / 2, size.height)
        val reach = min(size.width * 0.52f, size.height * 0.92f)
        listOf(1f to soft, 0.76f to ink, 0.52f to soft, 0.28f to ink).forEach { (share, color) ->
            drawCircle(color, reach * share, base)
        }
    }),
    Quarters({ ink, soft ->
        val cell = max(size.height, size.width) / 3
        for (row in 0 until ceil(size.height / cell).toInt()) {
            for (column in 0 until ceil(size.width / cell).toInt()) {
                val corner = (row * 3 + column * 2) % 4
                val centre = Offset(
                    (column + if (corner % 2 == 0) 0 else 1) * cell,
                    (row + if (corner < 2) 0 else 1) * cell,
                )
                clipRect(column * cell, row * cell, (column + 1) * cell, (row + 1) * cell) {
                    drawCircle(if ((row + column) % 2 == 0) ink else soft, cell, centre)
                }
            }
        }
    }),
    Horizon({ ink, soft ->
        val unit = min(size.width, size.height)
        drawCircle(ink, unit * 0.32f, Offset(size.width * 0.62f, size.height * 0.44f))
        var y = size.height * 0.52f
        var band = size.height * 0.035f
        while (y < size.height) {
            drawRect(soft, Offset(0f, y), Size(size.width, band))
            y += band + size.height * 0.05f
            band *= 1.5f
        }
    }),
    Columns({ ink, soft ->
        val heights = listOf(0.34f, 0.58f, 0.88f, 0.7f, 0.46f, 0.78f, 0.28f)
        val pitch = size.width / heights.size
        val width = pitch * 0.62f
        heights.forEachIndexed { i, share ->
            val height = size.height * share
            drawRoundRect(
                if (i % 3 == 2) ink else soft,
                Offset(i * pitch + (pitch - width) / 2, size.height - height),
                Size(width, height + width),
                CornerRadius(width / 2),
            )
        }
    }),
    Rafters({ ink, soft ->
        val band = max(size.width, size.height) * 0.16f
        var x = -size.height
        var i = 0
        while (x < size.width) {
            val path = Path().apply {
                moveTo(x, size.height)
                lineTo(x + size.height, 0f)
                lineTo(x + size.height + band, 0f)
                lineTo(x + band, size.height)
                close()
            }
            drawPath(path, if (i % 3 == 1) ink else soft)
            x += band * 1.7f
            i++
        }
    }),
    Pair({ ink, soft ->
        val unit = min(size.width, size.height)
        drawCircle(soft, unit * 0.4f, Offset(size.width * 0.38f, size.height * 0.44f))
        drawCircle(ink, unit * 0.24f, Offset(size.width * 0.68f, size.height * 0.64f))
    }),
    Checks({ ink, soft ->
        val cell = max(size.width, size.height) / 4
        for (row in 0..ceil(size.height / cell).toInt()) {
            for (column in 0..ceil(size.width / cell).toInt()) {
                val centre = Offset(column * cell, row * cell)
                val half = cell * 0.42f
                val path = Path().apply {
                    moveTo(centre.x, centre.y - half)
                    lineTo(centre.x + half, centre.y)
                    lineTo(centre.x, centre.y + half)
                    lineTo(centre.x - half, centre.y)
                    close()
                }
                drawPath(path, if ((row + column) % 3 == 0) ink else soft)
            }
        }
    }),
    Waves({ ink, soft ->
        val rows = 4
        for (row in 0 until rows) {
            val top = size.height * (0.3f + 0.19f * row)
            val swell = size.height * 0.055f
            val path = Path().apply {
                moveTo(0f, top)
                for (i in 0..WAVE_POINTS) {
                    val along = i / WAVE_POINTS.toFloat()
                    lineTo(size.width * along, top + swell * sin(along * 3 * PI + row * PI / 2).toFloat())
                }
                lineTo(size.width, top + size.height * 0.1f)
                for (i in WAVE_POINTS downTo 0) {
                    val along = i / WAVE_POINTS.toFloat()
                    lineTo(size.width * along, top + size.height * 0.1f + swell * sin(along * 3 * PI + row * PI / 2).toFloat())
                }
                close()
            }
            drawPath(path, if (row == 1) ink else soft)
        }
    }),
    Peaks({ ink, soft ->
        fun peak(centre: Float, half: Float, height: Float, color: Color) = drawPath(
            Path().apply {
                moveTo(size.width * (centre - half), size.height)
                lineTo(size.width * centre, size.height * (1 - height))
                lineTo(size.width * (centre + half), size.height)
                close()
            },
            color,
        )
        peak(0.3f, 0.42f, 0.62f, soft)
        peak(0.66f, 0.46f, 0.86f, ink)
        peak(0.94f, 0.34f, 0.5f, soft)
    }),
    Orbits({ ink, soft ->
        val centre = Offset(size.width * 0.66f, size.height * 0.4f)
        val reach = max(size.width, size.height)
        for (i in 1..4) drawCircle(soft, reach * 0.19f * i, centre, style = Stroke(reach * 0.045f))
        drawCircle(ink, reach * 0.09f, centre)
    }),
    Leaves({ ink, soft ->
        val cell = max(size.width, size.height) / 3
        for (row in 0 until ceil(size.height / cell).toInt()) {
            for (column in 0 until ceil(size.width / cell).toInt()) {
                val left = column * cell
                val top = row * cell
                val rising = (row + column) % 2 == 0
                val startY = if (rising) top + cell else top
                val endY = if (rising) top else top + cell
                val path = Path().apply {
                    moveTo(left, startY)
                    quadraticTo(left, endY, left + cell, endY)
                    quadraticTo(left + cell, startY, left, startY)
                    close()
                }
                drawPath(path, if ((row * 2 + column) % 3 == 0) ink else soft)
            }
        }
    }),
    ;

    fun draw(scope: DrawScope, ink: Color, soft: Color) = scope.clipRect { print(ink, soft) }

    companion object {
        /** Goes round every pattern before one repeats. */
        fun at(index: Int): Motif = entries[index % entries.size]
    }
}

private const val WAVE_POINTS = 36
