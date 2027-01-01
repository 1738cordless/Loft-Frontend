package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.contrastOf

/**
 * The outline around what has focus, in the way the theme draws it. [rect] is the middle of the line, [ring]
 * the two colours that run round it, and [plain] the one colour of the quieter kinds.
 */
internal fun DrawScope.cursorShape(
    kind: CursorKind, rect: Rect, corner: Float, stroke: Float, ring: Brush, plain: Color, alpha: Float = 1f, light: Float = 1f, reach: Float = stroke * 1.9f,
    /** Every kind shows both colours then, not only the two that always do. */
    isDynamic: Boolean = false,
) {
    val round = corner.coerceAtMost(rect.minDimension / 2)
    val outer = rect.inflate(stroke / 2)
    fun shine(strength: Float, far: Float) = with(SoftShadow) {
        softShadow(outer, round + stroke / 2, far, plain, (alpha * light * strength).coerceIn(0f, 1f), hollow = true)
    }
    when (kind) {
        CursorKind.Ring -> {
            // A little of its own light falls on what is around it, never on the thing it holds.
            shine(1f, reach)
            drawRoundRect(ring, rect.topLeft, rect.size, CornerRadius(round), alpha, Stroke(stroke))
            val line = (stroke * 0.2f).coerceAtLeast(1f)
            val lit = outer.deflate(line / 2)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0f)), lit.top, lit.top + lit.height * 0.3f),
                lit.topLeft, lit.size, CornerRadius(round + stroke / 2 - line / 2), alpha, Stroke(line),
            )
        }
        CursorKind.Plain -> drawRoundRect(if (isDynamic) ring else SolidColor(plain), rect.topLeft, rect.size, CornerRadius(round), alpha, Stroke(stroke))
        CursorKind.Corners -> drawPath(corners(rect, round), ring, alpha, Stroke(stroke * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        CursorKind.Glow -> {
            shine(1.6f, reach * 2f)
            val thin = stroke * 0.5f
            val inner = rect.deflate((stroke - thin) / 2)
            drawRoundRect(if (isDynamic) ring else SolidColor(plain), inner.topLeft, inner.size, CornerRadius((round - (stroke - thin) / 2).coerceAtLeast(0f)), alpha, Stroke(thin))
        }
    }
}

/** The two colours of a dynamic outline around something of [hue]: strong ones that stand out from the page. Greys stay the theme's own. */
internal fun livelyPair(hue: Color, colors: LoftColors): Pair<Color, Color> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(hue.toArgb(), hsv)
    if (hsv[1] < LEAST_COLOUR) return colors.outlineNear to colors.outlineFar
    fun strong(turned: Float): Color {
        val tone = (hsv[0] + turned + 360f) % 360f
        var value = 1f
        var full = hsv[1].coerceIn(0.62f, 0.9f)
        repeat(20) {
            val color = Color.hsv(tone, full, value)
            if (contrastOf(color, colors.skyNear) >= READABLE) return color
            if (colors.isLight) value -= 0.04f else full -= 0.03f
        }
        return Color.hsv(tone, full.coerceIn(0f, 1f), value)
    }
    return strong(0f) to strong(SECOND_TURN)
}

private const val LEAST_COLOUR = 0.14f
private const val READABLE = 3.1f
private const val SECOND_TURN = 32f

/** Only the four corners of a rounded box, each with a short straight end on both sides. */
private fun corners(box: Rect, round: Float) = Path().apply {
    val arm = (round + box.minDimension * 0.12f).coerceAtMost(box.minDimension * 0.42f)
    val turn = round * 2
    fun arc(left: Float, top: Float, from: Float) = arcTo(Rect(left, top, left + turn, top + turn), from, 90f, false)
    moveTo(box.left, box.top + arm)
    arc(box.left, box.top, 180f)
    lineTo(box.left + arm, box.top)
    moveTo(box.right - arm, box.top)
    arc(box.right - turn, box.top, 270f)
    lineTo(box.right, box.top + arm)
    moveTo(box.right, box.bottom - arm)
    arc(box.right - turn, box.bottom - turn, 0f)
    lineTo(box.right - arm, box.bottom)
    moveTo(box.left + arm, box.bottom)
    arc(box.left, box.bottom - turn, 90f)
    lineTo(box.left, box.bottom - arm)
}
