package dev.cordless.loft.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion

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

/** The battery: a solid shell with a gap around what is left in it. Charging turns it green and strikes a bolt through it. */
@Composable
internal fun BatteryIcon(level: Int, isCharging: Boolean, said: String, modifier: Modifier = Modifier, height: Dp = 16.dp, ink: Color = Loft.colors.textPrimary) {
    val colors = Loft.colors
    val full by animateFloatAsState(level / 100f, Motion.base(), label = "battery")
    val fill by animateColorAsState(
        when {
            isCharging -> colors.success
            level <= 10 -> colors.danger
            level <= 20 -> colors.warning
            else -> ink
        },
        Motion.base(), label = "battery colour",
    )
    val behind = if (colors.isLight) colors.pieceTop else colors.pieceLow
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
        drawRoundRect(fill, Offset(inset, inset), room, soft, alpha = UNLIT)
        if (full > 0f) drawRoundRect(fill, Offset(inset, inset), DrawSize((room.width * full).coerceAtLeast(room.height * 0.36f), room.height), soft)
        if (isCharging) bolt(Offset(body.width / 2, body.height / 2), size.height * 0.62f, ink, behind)
    }
}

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
