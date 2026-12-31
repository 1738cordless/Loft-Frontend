package dev.cordless.loft.ui.components

import android.util.LruCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.PatternSize
import kotlin.math.roundToInt

/**
 * What surfaces are printed with. Each print is one small square, drawn once and then repeated by the
 * graphics chip, so a whole screen of it costs no more than one rectangle.
 */
internal object Print {
    private data class Key(val pattern: GroundPattern, val ink: Int, val density: Float, val size: PatternSize)

    private val made = LruCache<Key, ShaderBrush>(24)

    fun Density.printOf(pattern: GroundPattern, ink: Color, size: PatternSize = PatternSize.Normal): ShaderBrush? {
        if (pattern == GroundPattern.None) return null
        val key = Key(pattern, ink.toArgb(), density, size)
        return made.get(key) ?: make(pattern, ink, density * size.scale).also { made.put(key, it) }
    }

    private fun make(pattern: GroundPattern, ink: Color, density: Float): ShaderBrush {
        val pitch = pitchOf(pattern)
        val picture = ImageBitmap((pitch.width.value * density).roundToInt(), (pitch.height.value * density).roundToInt())
        val whole = DrawSize(picture.width.toFloat(), picture.height.toFloat())
        CanvasDrawScope().draw(Density(density), androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(picture), whole) { print(pattern, ink) }
        val shader = ImageShader(picture, TileMode.Repeated, TileMode.Repeated)
        return ShaderBrush(shader)
    }

    /** After how much the print repeats. */
    fun pitchOf(pattern: GroundPattern, size: PatternSize = PatternSize.Normal): DpSize = when (pattern) {
        GroundPattern.Stripes -> DpSize(10.dp, 10.dp)
        GroundPattern.Grid, GroundPattern.Plus -> DpSize(22.dp, 22.dp)
        GroundPattern.Crates -> DpSize(58.dp, 58.dp)
        GroundPattern.Waves -> DpSize(30.dp, 15.dp)
        GroundPattern.Hive -> DpSize(HIVE * 1.7320508f, HIVE * 3f)
        GroundPattern.Rings -> DpSize(52.dp, 52.dp)
        GroundPattern.Peaks -> DpSize(44.dp, 44.dp)
        GroundPattern.Pads -> DpSize(76.dp, 76.dp)
        else -> DpSize(11.dp, 11.dp)
    } * size.scale

    /** The length of one side of a comb. */
    private val HIVE = 13.dp

    private fun DrawScope.print(pattern: GroundPattern, ink: Color) {
        val side = size.width
        when (pattern) {
            GroundPattern.Dots -> drawCircle(ink, 1.2.dp.toPx())
            // The same line three times, so it runs on over the edges of its square.
            GroundPattern.Stripes -> for (step in -1..1) {
                drawLine(ink, Offset(step * side - side, side * 2), Offset(step * side + side * 2, -side), 1.dp.toPx())
            }
            GroundPattern.Grid -> {
                val line = 1.dp.toPx()
                drawRect(ink, size = DrawSize(side, line))
                drawRect(ink, size = DrawSize(line, side))
            }
            GroundPattern.Plus -> {
                val arm = 2.6.dp.toPx()
                val line = 1.4.dp.toPx()
                drawLine(ink, center - Offset(arm, 0f), center + Offset(arm, 0f), line, StrokeCap.Round)
                drawLine(ink, center - Offset(0f, arm), center + Offset(0f, arm), line, StrokeCap.Round)
            }
            GroundPattern.Crates -> rotate(SCENE_LEAN) {
                for (share in floatArrayOf(0.6f, 0.26f)) {
                    val box = side * share
                    drawRoundRect(ink, center - Offset(box / 2, box / 2), DrawSize(box, box), CornerRadius(box * 0.26f), Stroke(1.4.dp.toPx()))
                }
            }
            // One whole swell, drawn a little past both sides so the ends of the line meet.
            GroundPattern.Waves -> {
                val high = size.height * 0.24f
                val swell = Path().apply {
                    moveTo(-side / 2, center.y)
                    repeat(4) { i -> relativeQuadraticTo(side / 4, if (i % 2 == 0) -high * 2 else high * 2, side / 2, 0f) }
                }
                drawPath(swell, ink, style = Stroke(1.4.dp.toPx()))
            }
            GroundPattern.Hive -> {
                val a = size.height / 3
                val line = Stroke(1.3.dp.toPx(), join = StrokeJoin.Round)
                val comb = Path().apply {
                    // From the middle of the lower edge of one comb up around its sides, and on to the row above.
                    moveTo(0f, a / 2); lineTo(side / 2, 0f); lineTo(side, a / 2)
                    moveTo(0f, a / 2); lineTo(0f, a * 1.5f); lineTo(side / 2, a * 2f); lineTo(side, a * 1.5f); lineTo(side, a / 2)
                    moveTo(side / 2, a * 2f); lineTo(side / 2, a * 3f)
                }
                drawPath(comb, ink, style = line)
            }
            GroundPattern.Rings -> {
                val line = Stroke(1.4.dp.toPx())
                drawCircle(ink, side * 0.27f, center, style = line)
                drawCircle(ink, side * 0.15f, center, style = line)
                for (x in 0..1) for (y in 0..1) drawCircle(ink, side * 0.055f, Offset(x * side, y * side))
            }
            GroundPattern.Peaks -> {
                val line = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round)
                fun peak(at: Offset, up: Boolean) {
                    val r = side * 0.17f * if (up) 1f else -1f
                    drawPath(
                        Path().apply {
                            moveTo(at.x, at.y - r); lineTo(at.x + r * 0.9f, at.y + r * 0.55f); lineTo(at.x - r * 0.9f, at.y + r * 0.55f); close()
                        },
                        ink, style = line,
                    )
                }
                peak(Offset(side * 0.25f, side * 0.27f), true)
                peak(Offset(side * 0.75f, side * 0.73f), false)
            }
            // What every pad has: a cross, two round buttons and the small slanted ones in the middle.
            GroundPattern.Pads -> {
                val line = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round)
                rotate(SCENE_LEAN, Offset(side * 0.27f, side * 0.29f)) {
                    val arm = side * 0.14f
                    val half = side * 0.048f
                    val at = Offset(side * 0.27f, side * 0.29f)
                    drawPath(
                        Path().apply {
                            moveTo(at.x - half, at.y - arm)
                            for ((x, y) in listOf(half to -arm, half to -half, arm to -half, arm to half, half to half, half to arm, -half to arm, -half to half, -arm to half, -arm to -half, -half to -half)) {
                                lineTo(at.x + x, at.y + y)
                            }
                            close()
                        },
                        ink, style = line,
                    )
                }
                drawCircle(ink, side * 0.07f, Offset(side * 0.69f, side * 0.79f), style = line)
                drawCircle(ink, side * 0.07f, Offset(side * 0.86f, side * 0.66f), style = line)
                for (shift in 0..1) {
                    val at = Offset(side * (0.7f + 0.13f * shift), side * 0.2f)
                    drawLine(ink, at, at + Offset(side * 0.05f, -side * 0.05f), side * 0.045f, StrokeCap.Round)
                }
                drawCircle(ink, side * 0.022f, Offset(side * 0.24f, side * 0.76f))
            }
            GroundPattern.None -> Unit
        }
    }
}

/**
 * The cut across a corner that Loft's cards have: a corner of [face], and a thin line running along it.
 * [reach] is how far along the lower edge it starts, in pixels.
 */
internal fun DrawScope.cornerCut(face: Color, reach: Float, line: Float, gap: Float) {
    fun wedge(from: Float) = Path().apply {
        moveTo(size.width, size.height - from)
        lineTo(size.width, size.height)
        lineTo(size.width - from, size.height)
        close()
    }
    drawPath(wedge(reach), face)
    val far = reach + gap * 1.414f
    drawLine(face, Offset(size.width - far - line, size.height + line), Offset(size.width + line, size.height - far - line), line)
}
