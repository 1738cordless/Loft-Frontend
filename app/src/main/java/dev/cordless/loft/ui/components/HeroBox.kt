package dev.cordless.loft.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.R
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.OnPaper
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * The card on top of a page: what the page is about, lit in the accent, with the one thing you most likely want
 * to do on a button at its end.
 */
@Composable
internal fun HeroBox(row: RowItem.Action, hero: HeroFace, focused: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val paper = Loft.colors
    val inner = innerRadius(Radius.lg, Size.frame)
    BoxBlock(focused, hue, onTap, modifier, enabled = row.enabled, radius = Radius.lg, grow = 1f) { OnFace {
        // The same frame as every tile, so the outline never touches a colour of its own kind.
        Box(Modifier.fillMaxSize().padding(Size.frame).clip(RoundedCornerShape(inner)).accented(paper).slants().wellEdge(inner)) { hero.ground?.invoke() }
        BoxWithConstraints { Row(
            Modifier.fillMaxSize().padding(start = Space.x4 + Size.rim, end = Space.x4),
            Arrangement.spacedBy(Space.x4), Alignment.CenterVertically,
        ) {
            // The picture stands a little crooked, as it does on the stage.
            Box(Modifier.graphicsLayer { rotationZ = LEANS }) { OnPaper(paper) { hero.art(this@BoxWithConstraints.maxHeight * ART) } }
            Column(Modifier.weight(1f)) {
                hero.kicker?.let { LoftText(it.get(), Loft.type.label) }
                val title = hero.title.get()
                LoftText(title, if (title.length > LONG) Loft.type.headline else Loft.type.title, maxLines = 2)
            }
            HeroButton(row, paper, hue)
        } }
    } }
}

@Composable
private fun HeroButton(row: RowItem.Action, paper: LoftColors, hue: Color) = Row(
    Modifier.height(BoxSize.tab).softLift(Radius.full, Lift.Low).drawBehind { drawPiece(size.minDimension / 2, paper) }
        .padding(start = Space.x3, end = Space.x4),
    Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
) {
    row.icon?.let { LoftIcon(it, size = Size.iconSm, tint = paper.ringFor(hue)) }
    LoftText(row.label.get(), Loft.type.body, color = paper.textPrimary)
}

/** Broad bands of light that lean like the ones on the stage. */
private fun Modifier.slants() = drawBehind {
    fun band(from: Float, wide: Float, light: Float) = drawPath(
        Path().apply {
            val lean = size.height * 0.36f
            val left = size.width * from
            val right = left + size.width * wide
            moveTo(left + lean, 0f); lineTo(right + lean, 0f); lineTo(right - lean, size.height); lineTo(left - lean, size.height); close()
        },
        Color.White, alpha = light,
    )
    band(0.58f, 0.5f, 0.09f)
    band(0.54f, 0.018f, 0.2f)
    band(0.515f, 0.008f, 0.16f)
}

/** An everyday thing: its icon and its name in one low piece. What can be on says so at its end. */
@Composable
internal fun PillBox(row: RowItem, focused: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val colors = Loft.colors
    val isOn = (row as? RowItem.Toggle)?.isOn
    val solid = (row as? RowItem.Action)?.isFeature == true
    val said = isOn?.let { stringResource(if (it) R.string.value_on else R.string.value_off) }
    BoxBlock(focused, hue, onTap, modifier.semantics { said?.let { stateDescription = it } }, solid = solid, enabled = row.enabled, radius = Radius.md) {
        // Next to a switch there is no room for a plate.
        val isPlain = solid || isOn != null
        Row(Modifier.fillMaxSize().padding(start = if (isPlain) Space.x3 else Space.x2, end = Space.x2), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
            row.icon?.let { if (isPlain) LoftIcon(it, size = Size.iconSm, tint = if (solid) colors.solidInk(hue) else colors.ringFor(hue)) else LitPlate(it, hue, Space.x8) }
            LoftText(row.label.get(), Loft.type.label, Modifier.weight(1f), maxLines = 2)
            isOn?.let { PillSwitch(it) }
        }
    }
}

/** A small switch: where its knob stands says it as well as its colour. */
@Composable
private fun PillSwitch(isOn: Boolean) {
    val colors = Loft.colors
    val at by animateFloatAsState(if (isOn) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "switch")
    Box(
        Modifier.size(Space.x6 + Size.rim, Space.x4).drawBehind {
            val round = size.height / 2
            drawRoundRect(colors.textMuted, cornerRadius = CornerRadius(round), alpha = 0.55f)
            drawSolid(round, colors, colors.accent, at.coerceIn(0f, 1f))
            drawCircle(lerp(Color.White, colors.onSolid, at.coerceIn(0f, 1f)), round - Size.rim.toPx(), Offset(round + (size.width - size.height) * at, round))
        },
    )
}

private const val ART = 0.69f
private const val LEANS = -6f
private const val LONG = 16
