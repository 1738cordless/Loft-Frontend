package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

val LocalGlyphStyle = compositionLocalOf { GlyphStyle.Nintendo }

enum class PadButton { A, B, X, Y, L1, R1, L2, R2, Start, Select }

/** Face buttons denote Android positions. Only the printed letters change. */
internal fun PadButton.forProfile(style: GlyphStyle): PadButton = when {
    style != GlyphStyle.Nintendo -> this
    this == PadButton.A -> PadButton.B
    this == PadButton.B -> PadButton.A
    this == PadButton.X -> PadButton.Y
    this == PadButton.Y -> PadButton.X
    else -> this
}

@Composable
fun Glyph(button: PadButton, modifier: Modifier = Modifier, color: Color = Loft.colors.textPrimary) {
    val style = LocalGlyphStyle.current
    val filled = style == GlyphStyle.Nintendo
    val ink = if (filled) Loft.colors.bgRaised else color
    val isFace = button in PadButton.A..PadButton.Y
    val isSystem = button == PadButton.Start || button == PadButton.Select
    val letters = when (button) {
        PadButton.L1 -> if (filled) "L" else "LB"
        PadButton.R1 -> if (filled) "R" else "RB"
        PadButton.L2 -> if (filled) "ZL" else "LT"
        PadButton.R2 -> if (filled) "ZR" else "RT"
        PadButton.Start, PadButton.Select -> ""
        else -> button.forProfile(style).name
    }
    val shape = Modifier.drawBehind {
        val width = Size.hairline.toPx() * 1.5f
        val corner = CornerRadius(if (isFace || isSystem) size.height / 2 else size.height * 0.3f)
        if (filled) {
            drawRoundRect(color, cornerRadius = corner)
        } else {
            drawRoundRect(
                color,
                topLeft = Offset(width / 2, width / 2),
                size = androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
                cornerRadius = corner,
                style = Stroke(width),
            )
        }
        if (isSystem) {
            val arm = size.height * 0.2f
            fun bar(dy: Float, half: Float = arm) = drawLine(
                ink, Offset(center.x - half, center.y + dy), Offset(center.x + half, center.y + dy), width, StrokeCap.Round,
            )
            when {
                filled && button == PadButton.Start -> {
                    bar(0f)
                    drawLine(ink, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), width, StrokeCap.Round)
                }
                filled -> bar(0f)
                button == PadButton.Start -> { bar(-arm * 0.9f); bar(0f); bar(arm * 0.9f) }
                else -> { bar(-arm * 0.5f, arm * 0.8f); bar(arm * 0.5f, arm * 0.8f) }
            }
        }
    }
    Box(
        modifier
            .then(
                if (isFace || isSystem) Modifier.size(Size.iconSm)
                else Modifier.defaultMinSize(minWidth = Size.iconSm + Space.x2, minHeight = Size.iconSm),
            )
            .then(shape),
        contentAlignment = Alignment.Center,
    ) {
        if (letters.isNotEmpty()) {
            LoftText(
                letters,
                Loft.type.caption.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = Loft.type.body.letterSpacing),
                Modifier.padding(horizontal = if (isFace) Space.x1 * 0 else Space.x1),
                color = ink,
            )
        }
    }
}

/** A shoulder button as the little key it is, sitting on the corner of whatever it switches. */
@Composable
fun KeyCap(button: PadButton, modifier: Modifier = Modifier) {
    val isNintendo = LocalGlyphStyle.current == GlyphStyle.Nintendo
    val letters = if (button == PadButton.L1) (if (isNintendo) "L" else "LB") else (if (isNintendo) "R" else "RB")
    Box(modifier.piece(CapRadius, Lift.Low).defaultMinSize(minWidth = Space.x6).padding(horizontal = Space.x1 + Size.lip, vertical = Size.lip), Alignment.Center) {
        LoftText(letters, Loft.type.caption, color = Loft.colors.textSecondary)
    }
}

private val CapRadius = 6.dp

/** A glyph and one verb. */
data class Hint(val button: PadButton, val verb: UiText, val onTap: (() -> Unit)? = null)

@Composable
fun HintRow(hints: List<Hint>, modifier: Modifier = Modifier, isTight: Boolean = false) {
    if (hints.isEmpty()) return
    // Screens list the most useful first; on screen the buttons always stand in the same order.
    var shown = hints.take(4).map { it to it.verb.get() }
    // On a narrow screen a hint is left out rather than cut short.
    while (isTight && shown.size > 1 && shown.sumOf { HINT_ALONE + it.second.length } > TIGHT_ROOM) shown = shown.dropLast(1)
    val around = if (Loft.colors.isLight) Color.White else Loft.colors.skyFar
    Row(
        modifier.padding(start = Size.gap, end = Size.barMargin + Space.x1, top = Size.gap / 2, bottom = Size.barMargin).height(Size.bar),
        Arrangement.spacedBy(Space.x4), Alignment.CenterVertically,
    ) {
        shown.sortedBy { it.first.button }.forEach { (hint, verb) ->
            Row(
                hint.onTap?.let { tap -> Modifier.onTap { tap() } } ?: Modifier,
                Arrangement.spacedBy(Space.x2),
                Alignment.CenterVertically,
            ) {
                Glyph(
                    hint.button,
                    Modifier.drawBehind {
                        val more = OUTLINE.toPx() / 2
                        val whole = androidx.compose.ui.geometry.Size(size.width + more * 2, size.height + more * 2)
                        val isRound = size.width < size.height * 1.1f
                        drawRoundRect(around, Offset(-more, -more), whole, CornerRadius(if (isRound) whole.height / 2 else size.height * 0.3f + more))
                    },
                    if (hint.button == PadButton.A) Loft.colors.focusRing else Loft.colors.textPrimary,
                )
                // No bar behind them: an outline keeps the words readable on any picture and over any cover.
                Box {
                    val style = Loft.type.label
                    val line = with(LocalDensity.current) { OUTLINE.toPx() }
                    LoftText(verb, style.copy(drawStyle = Stroke(line, join = StrokeJoin.Round)), Modifier.clearAndSetSemantics { }, around)
                    LoftText(verb, style)
                }
            }
        }
    }
}

private val OUTLINE = 4.dp

/** Widths counted in letters: what a glyph and its gaps take, and what fits beside the dock. */
private const val HINT_ALONE = 6
private const val TIGHT_ROOM = 26
