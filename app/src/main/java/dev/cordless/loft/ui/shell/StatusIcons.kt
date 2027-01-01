package dev.cordless.loft.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.contrastOf

/** How strong the parts of a status icon are that are not lit. */
private const val UNLIT = 0.2f

/** The strongest signal Loft tells apart. */
internal const val FULL_SIGNAL = 3

/** Wi-Fi as thick, round strokes in the weight of the platform cards: a dot and two arcs, lit from the dot outwards. */
@Composable
internal fun WifiIcon(signal: Int, said: String, modifier: Modifier = Modifier, height: Dp = 17.dp, tint: Color = Loft.colors.textPrimary) {
    val lit by animateFloatAsState(signal.toFloat(), Motion.base(), label = "signal")
    Canvas(modifier.size(height * 1.36f, height).semantics { contentDescription = said }) {
        val thick = size.height * 0.2f
        val foot = Offset(size.width / 2, size.height - thick * 0.72f)
        fun strength(place: Int) = UNLIT + (1 - UNLIT) * (lit - place).coerceIn(0f, 1f)
        drawCircle(tint, thick * 0.72f, foot, alpha = strength(0))
        for (place in 1..2) {
            val reach = size.height * (0.12f + 0.34f * place)
            drawArc(
                tint, -90f - ARC / 2, ARC, false, foot - Offset(reach, reach), DrawSize(reach * 2, reach * 2),
                alpha = strength(place), style = Stroke(thick, cap = StrokeCap.Round),
            )
        }
        if (signal == 0) {
            val away = size.height * 0.3f
            val middle = Offset(size.width / 2, size.height * 0.5f)
            drawLine(tint, middle - Offset(away, away), middle + Offset(away, away), thick * 0.8f, StrokeCap.Round)
        }
    }
}

private const val ARC = 88f

/** The battery: a solid shell with a gap around what is left in it. Charging strikes a bolt through it. [behind] is what it lies on. */
@Composable
internal fun BatteryIcon(level: Int, isCharging: Boolean, said: String, modifier: Modifier = Modifier, height: Dp = 16.dp, ink: Color, behind: Color) {
    val full by animateFloatAsState(level / 100f, Motion.base(), label = "battery")
    Canvas(modifier.size(height * 1.95f, height).semantics { contentDescription = said }) {
        val line = size.height * 0.145f
        val cap = size.height * 0.2f
        val body = DrawSize(size.width - cap - line * 0.4f, size.height)
        val round = size.height * 0.32f
        drawRoundRect(ink, Offset(line / 2, line / 2), DrawSize(body.width - line, body.height - line), CornerRadius(round - line / 2), Stroke(line))
        drawRoundRect(ink, Offset(body.width + line * 0.4f, size.height * 0.31f), DrawSize(cap, size.height * 0.38f), CornerRadius(cap * 0.45f))
        val inset = line * 1.75f
        val room = DrawSize(body.width - inset * 2, body.height - inset * 2)
        val soft = CornerRadius((round - inset).coerceAtLeast(room.height * 0.18f))
        drawRoundRect(ink, Offset(inset, inset), room, soft, alpha = UNLIT)
        if (full > 0f) drawRoundRect(ink, Offset(inset, inset), DrawSize((room.width * full).coerceAtLeast(room.height * 0.36f), room.height), soft)
        if (isCharging) bolt(Offset(body.width / 2, body.height / 2), size.height * 0.62f, ink, behind)
    }
}

/**
 * The battery as one solid pill that empties from the right, with the number cut out of it. So the picture and the
 * number are one thing. Almost empty, it turns to the warning colour.
 */
@Composable
internal fun BatteryPill(level: Int, isCharging: Boolean, showsNumber: Boolean, said: String, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    val full by animateFloatAsState(level / 100f, Motion.base(), label = "battery")
    val fill = if (level <= LOW_BATTERY && !isCharging) colors.danger else colors.textPrimary
    val cut = if (contrastOf(fill, Color.White) >= contrastOf(fill, Color.Black)) Color.White else Color(0xFF14161C)
    val style = Loft.type.label
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val number = remember(level, showsNumber, style) { if (showsNumber) measurer.measure(level.toString(), style, maxLines = 1) else null }
    Canvas(modifier.size(if (isCharging && showsNumber) PILL_CHARGING else PILL, PILL_HIGH).semantics { contentDescription = said }) {
        val nub = size.height * 0.13f
        val body = DrawSize(size.width - nub * 1.7f, size.height)
        val round = CornerRadius(size.height * 0.36f)
        val shell = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, body), round)) }
        drawPath(shell, fill, alpha = EMPTY)
        drawRoundRect(fill, Offset(body.width + nub * 0.7f, size.height * 0.32f), DrawSize(nub, size.height * 0.36f), CornerRadius(nub / 2), alpha = if (full > 0.97f) 1f else 0.5f)
        val edge = body.width * full
        clipPath(shell) { drawRect(fill, size = DrawSize(edge, body.height)) }
        fun face(ink: Color) {
            val bolt = if (isCharging) size.height * 0.34f else 0f
            val gap = if (isCharging && number != null) size.height * 0.16f else 0f
            val wide = (number?.size?.width ?: 0) + bolt + gap
            val left = (body.width - wide) / 2
            number?.let { drawText(it, ink, Offset(left, (body.height - it.size.height) / 2)) }
            if (isCharging) {
                val at = Offset(body.width - left - bolt / 2, body.height / 2)
                val reach = size.height * 0.34f
                drawPath(
                    Path().apply {
                        BOLT.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(at.x + x * reach, at.y + y * reach) else lineTo(at.x + x * reach, at.y + y * reach) }
                        close()
                    },
                    ink,
                )
            }
        }
        clipRect(right = edge) { face(cut) }
        clipRect(left = edge) { face(fill) }
    }
}

private const val LOW_BATTERY = 15
private const val EMPTY = 0.22f
private val PILL = 38.dp
private val PILL_CHARGING = 50.dp
private val PILL_HIGH = 21.dp

/** A bolt with an edge in the colour of what it lies on, so it is clear in front of a full battery and an empty one. */
private fun DrawScope.bolt(at: Offset, reach: Float, ink: Color, edge: Color) {
    val shape = Path().apply {
        BOLT.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(at.x + x * reach, at.y + y * reach) else lineTo(at.x + x * reach, at.y + y * reach) }
        close()
    }
    drawPath(shape, edge, style = Stroke(reach * 0.42f, join = StrokeJoin.Round))
    drawPath(shape, ink)
    drawPath(shape, ink, style = Stroke(reach * 0.1f, join = StrokeJoin.Round))
}

private val BOLT = listOf(0.14f to -0.95f, -0.52f to 0.14f, -0.04f to 0.14f, -0.14f to 0.95f, 0.52f to -0.16f, 0.04f to -0.16f)
