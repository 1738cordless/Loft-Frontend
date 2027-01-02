package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Two panels, one above the other on a shared centre line, as large as fits. The top one starts at x 0. */
fun panelRects(panels: Panels, width: Float, height: Float, hinge: Float): Pair<Rect, Rect?> {
    val top = panels.top
    val bottom = panels.bottom
    if (bottom == null) {
        val wide = minOf(width, height * top.aspect)
        val tall = wide / top.aspect
        return Rect(Offset(0f, (height - tall) / 2), DrawSize(wide, tall)) to null
    }
    val known = top.inchesWide > 0 && bottom.inchesWide > 0
    val ratio = if (known) (bottom.inchesWide / top.inchesWide).coerceIn(0.5f, 1f) else 0.8f
    val topWidth = minOf(width, (height - hinge) / (1 / top.aspect + ratio / bottom.aspect))
    val topHeight = topWidth / top.aspect
    val bottomWidth = topWidth * ratio
    val bottomHeight = bottomWidth / bottom.aspect
    val y = (height - topHeight - hinge - bottomHeight) / 2
    return Rect(Offset(0f, y), DrawSize(topWidth, topHeight)) to
        Rect(Offset((topWidth - bottomWidth) / 2, y + topHeight + hinge), DrawSize(bottomWidth, bottomHeight))
}

private val LabelWidth = 128.dp
private val BEZEL = 3.dp
private val GLASS = Color(0xFF23252E)

/** The device's own panels and what each shows. Swapping carries the two parts past each other. */
@Composable
fun PanelsPreview(model: SettingsModel, maxWidth: Dp, maxHeight: Dp) {
    val panels = model.previewPanels
    val target = if (panels.stageOnTop) 0f else 1f
    val swap = remember { Animatable(model.settledSwap ?: target) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(target, reduced) {
        if (swap.value != target) {
            // The screens themselves are still fading; start once this drawing can be seen.
            delay(Motion.FAST.toLong())
            swap.animateTo(target, if (reduced) Motion.fast() else Motion.enter())
        }
        model.settledSwap = target
    }

    val height = minOf(maxHeight, 212.dp)
    val density = LocalDensity.current
    val (top, bottom) = with(density) {
        panelRects(panels, minOf(maxWidth - LabelWidth - Space.x4, 224.dp).toPx(), height.toPx(), Space.x2.toPx())
    }
    val drawingWidth = with(density) { top.width.toDp() }
    val colors = Loft.colors
    val split = panels.usesBoth && bottom != null
    // On one panel the stage sits above the hands, in the same shares the shell uses.
    val stageHome = if (split) top else Rect(top.left, top.top, top.right, top.top + top.height * 0.42f)
    val handsHome = if (split) bottom!! else Rect(top.left, stageHome.bottom, top.right, top.bottom)

    fun stageAt(t: Float) = if (split) lerp(top, bottom!!, t) else stageHome
    fun handsAt(t: Float) = if (split) lerp(bottom!!, top, t) else handsHome

    // Labels switch anchors at the midpoint of the fade instead of traversing the panel.
    fun anchor(t: Float) = if (!reduced) t else if (t < 0.5f) 0f else 1f
    Box(Modifier.size(drawingWidth + Space.x4 + LabelWidth, height)) {
        Canvas(Modifier.size(drawingWidth, height)) {
            panel(top, colors)
            bottom?.let { panel(it, colors) }
            val t = swap.value
            if (reduced && split) {
                stagePart(top, colors, 1f - t)
                stagePart(bottom!!, colors, t)
                handsPart(bottom, colors, 1f - t)
                handsPart(top, colors, t)
            } else {
                handsPart(handsAt(t), colors, 1f)
                stagePart(stageAt(t), colors, 1f)
            }
        }
        PanelLabel(stringResource(R.string.settings_shows_stage), drawingWidth, { swap.value }) { stageAt(anchor(it)).center.y }
        PanelLabel(stringResource(R.string.settings_shows_hands), drawingWidth, { swap.value }) { handsAt(anchor(it)).center.y }
        if (bottom != null && !split) {
            PanelLabel(stringResource(R.string.value_off), drawingWidth, { 0f }) { bottom.center.y }
        }
    }
}

/** Sits beside its part, and steps aside while the two parts cross. */
@Composable
private fun PanelLabel(words: String, after: Dp, swap: () -> Float, centerY: (Float) -> Float) {
    LoftText(
        words, Loft.type.label,
        Modifier
            .layout { measurable, constraints ->
                val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(text.width, text.height) {
                    text.place((after + Space.x4).roundToPx(), (centerY(swap()) - text.height / 2f).roundToInt())
                }
            }
            .graphicsLayer { alpha = abs(1f - 2f * swap()).coerceIn(0f, 1f) }
            .width(LabelWidth),
        Loft.colors.textSecondary,
    )
}

private fun DrawScope.panel(rect: Rect, colors: LoftColors) {
    val corner = CornerRadius(Radius.sm.toPx())
    drawRoundRect(GLASS, rect.topLeft, rect.size, corner)
    drawRoundRect(colors.edge, rect.topLeft, rect.size, corner, Stroke(Size.hairline.toPx() * 1.5f))
}

/** A large picture with two lines of words. */
private fun DrawScope.stagePart(rect: Rect, colors: LoftColors, alpha: Float) {
    val inside = rect.deflate(BEZEL.toPx())
    if (inside.width <= 0 || inside.height <= 0) return
    val bar = (inside.height * 0.1f).coerceAtMost(Space.x1.toPx())
    val whole = Path().apply { addRoundRect(RoundRect(inside, CornerRadius(Radius.sm.toPx() - BEZEL.toPx()))) }
    drawPath(whole, colors.pieceLow, alpha)
    clipPath(whole) {
        // The same leaning band of colour as on the real screen.
        val lean = inside.height * 0.17f
        val at = inside.left + inside.width * 0.6f
        drawPath(
            Path().apply { moveTo(at + lean, inside.top); lineTo(inside.right, inside.top); lineTo(inside.right, inside.bottom); lineTo(at - lean, inside.bottom); close() },
            Brush.linearGradient(colors.sceneOf(colors.accent).toList(), Offset(at, inside.bottom), Offset(inside.right, inside.top)), alpha,
        )
    }
    val left = inside.left + inside.width * 0.08f
    val base = inside.bottom - inside.height * 0.16f
    drawRoundRect(
        colors.textPrimary, Offset(left, base - bar * 3), DrawSize(inside.width * 0.42f, bar), CornerRadius(bar / 2), alpha = alpha,
    )
    drawRoundRect(
        colors.textMuted, Offset(left, base - bar), DrawSize(inside.width * 0.26f, bar), CornerRadius(bar / 2), alpha = alpha,
    )
}

/** Two rows of tiles, the first one focused. */
private fun DrawScope.handsPart(rect: Rect, colors: LoftColors, alpha: Float) {
    val inside = rect.deflate(BEZEL.toPx())
    if (inside.width <= 0 || inside.height <= 0) return
    drawRoundRect(colors.trayLow, inside.topLeft, inside.size, CornerRadius(Radius.sm.toPx() - BEZEL.toPx()), alpha = alpha)
    val gap = Space.x2.toPx()
    val columns = 4
    val rows = 2
    val tile = DrawSize((inside.width - gap * (columns + 1)) / columns, (inside.height - gap * (rows + 1)) / rows)
    val corner = CornerRadius(minOf(Space.x1.toPx(), tile.height / 4))
    repeat(rows) { row ->
        repeat(columns) { column ->
            val at = Offset(inside.left + gap + column * (tile.width + gap), inside.top + gap + row * (tile.height + gap))
            if (row == 0 && column == 0) {
                drawRoundRect(Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), at, at + Offset(tile.width, tile.height)), at, tile, corner, alpha = alpha)
            } else {
                drawRoundRect(colors.chipLow, at, tile, corner, alpha = alpha * 0.24f)
            }
        }
    }
}
