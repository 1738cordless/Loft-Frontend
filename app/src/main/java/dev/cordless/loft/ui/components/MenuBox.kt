package dev.cordless.loft.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.asSolid

/** Sizes that belong to boxes alone. */
internal object BoxSize {
    /** What a single box would like to be on each side. */
    val ideal = 100.dp
    val least = 84.dp
    val icon = 38.dp
    val iconWide = 40.dp
    val iconBig = 88.dp
    val badge = 18.dp
    val tab = 40.dp
}

/** Paper with a breath of a colour in it: what every box is made of until it is switched on. */
internal fun LoftColors.boxFace(hue: Color): Color = if (isLight) lerp(bgRaised, hue, 0.06f) else lerp(surface, hue, 0.09f)

/**
 * The block every box on a page is made of. At rest it is paper; [solid] fills it with its colour and
 * turns everything on it white, for what is on, chosen, or the one main action.
 */
@Composable
internal fun BoxBlock(
    focused: Boolean,
    hue: Color,
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    solid: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    radius: Dp = Radius.md,
    crate: Boolean = true,
    outlined: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Loft.colors
    val tone = if (danger) colors.danger else hue
    val face by animateColorAsState(if (solid) tone.asSolid() else colors.boxFace(tone), Motion.fast(), label = "box face")
    val press = pressScale(focused)
    Box(
        modifier
            .alpha(if (enabled) 1f else Motion.DISABLED_ALPHA)
            .then(if (outlined) Modifier.focusTarget(focused, radius, scale = 1f, if (danger) colors.danger else null) else Modifier)
            .graphicsLayer { scaleX = press(); scaleY = scaleX }
            .lifted(radius)
            .puffy(face, colors, radius, if (solid) Size.rim else Size.edge)
            .drawWithContent {
                drawContent()
                if (solid) return@drawWithContent
                // A thin edge in its own colour is what tells one box from the next.
                val line = Size.edge.toPx()
                drawRoundRect(
                    tone, Offset(line / 2, line / 2), DrawSize(size.width - line, size.height - line),
                    CornerRadius(radius.toPx() - line / 2), Stroke(line), alpha = HUE_EDGE,
                )
            }
            .clip(RoundedCornerShape(radius))
            .then(if (crate) Modifier.turnedCrate(if (solid) Color.White else tone, if (solid) CRATE_ON_FACE else CRATE_ON_PAPER) else Modifier)
            .then(if (enabled && onTap != null) Modifier.onTap { onTap() } else Modifier),
    ) { if (solid) OnFace { content() } else content() }
}

/** One of the crates from the backdrop, close by: it leans in at the lower corner of every box. */
private fun Modifier.turnedCrate(color: Color, strength: Float): Modifier = drawBehind {
    val side = minOf(size.width, size.height) * 0.86f
    val at = Offset(size.width - side * 0.62f, size.height - side * 0.56f)
    rotate(CRATE_TURN, Offset(at.x + side / 2, at.y + side / 2)) {
        drawRoundRect(color, at, DrawSize(side, side), CornerRadius(side * 0.2f), alpha = strength)
    }
}

private const val HUE_EDGE = 0.4f
private const val CRATE_TURN = -14f
private const val CRATE_ON_PAPER = 0.055f
private const val CRATE_ON_FACE = 0.1f

/** Draws any row as a box. [cell] says which shape it has. */
@Composable
internal fun MenuBox(
    row: RowItem,
    cell: BoxCell,
    focused: Boolean,
    held: Boolean,
    pageHue: Color,
    modifier: Modifier,
    onTap: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val hue = row.hue ?: pageHue
    when (row) {
        is RowItem.Header, is RowItem.Gap -> Unit
        is RowItem.Action -> ActionBox(row, cell, focused, hue, modifier, onTap)
        is RowItem.Toggle -> {
            val said = stringResource(if (row.isOn) R.string.value_on else R.string.value_off)
            BoxBlock(focused, hue, onTap, modifier.semantics { stateDescription = said }, solid = row.isOn, enabled = row.enabled) {
                BoxFace(cell, row.label.get(), icon = row.icon, tone = toneOf(hue, row.isOn))
                Lamp(row.isOn, hue)
            }
        }
        is RowItem.Choice -> BoxBlock(focused, hue, onTap, modifier, enabled = row.enabled) {
            val mark = row.marks?.getOrNull(row.selected)
            BoxFace(
                cell, row.label.get(), row.options.getOrNull(row.selected)?.get(), row.icon.takeIf { mark == null }, Loft.colors.ringFor(hue),
                mark = mark?.let { { size -> Mark(it, Loft.colors.ringFor(hue), size) } }, valueFirst = true,
            )
        }
        is RowItem.Slider -> SliderBox(row, cell, focused, held, hue, modifier, onTap)
        is RowItem.Cards -> CardsBox(row, focused, hue, modifier, onPick)
    }
}

@Composable
private fun toneOf(hue: Color, solid: Boolean) = if (solid) Color.White else Loft.colors.ringFor(hue)

@Composable
private fun ActionBox(row: RowItem.Action, cell: BoxCell, focused: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val colors = Loft.colors
    val art = row.art
    if (art != null || (row.isFeature && cell.rows > 1)) {
        BoxBlock(focused, hue, onTap, modifier, solid = true, enabled = row.enabled) {
            ArtBox(row, cell, hue, colors, art)
        }
        return
    }
    val solid = row.isChosen || row.isFeature
    BoxBlock(focused, hue, onTap, modifier.semantics { selected = row.isChosen }, solid, row.isDanger, row.enabled) {
        val tone = if (row.isDanger && !solid) colors.danger else toneOf(hue, solid)
        BoxFace(cell, row.label.get(), row.value?.get(), row.icon, tone, danger = row.isDanger && !solid, mark = row.mark)
        if (row.isChosen) Lamp(true, hue)
    }
}

/** Art from edge to edge. The name stands on a tab that grows out of the lower corner, as the bars do. */
@Composable
private fun BoxScope.ArtBox(row: RowItem.Action, cell: BoxCell, hue: Color, paper: LoftColors, art: (@Composable () -> Unit)?) {
    if (art == null) {
        LoftIcon(row.icon ?: R.drawable.ic_play, Modifier.align(Alignment.Center).padding(bottom = Space.x4), BoxSize.iconBig, Color.White)
    } else {
        Box(Modifier.fillMaxSize().padding(Size.rim).clip(RoundedCornerShape(Radius.md - Size.rim))) { art() }
    }
    NameTab(row.label.get(), row.icon, hue, paper, isBig = cell.rows > 1, row.value?.get())
}

/** A name on a tab that grows out of the lower corner of a picture. */
@Composable
internal fun BoxScope.NameTab(name: String, icon: Int?, hue: Color, paper: LoftColors, isBig: Boolean, value: String? = null) = Row(
    Modifier.align(Alignment.BottomStart).height(if (isBig) BoxSize.tab else Space.x8)
        .drawBehind {
            val corner = Radius.md.toPx()
            drawRoundRect(paper.bgRaised, Offset(-corner, 0f), DrawSize(size.width + corner, size.height + corner), CornerRadius(corner))
        }
        .padding(start = Space.x3, end = Space.x4),
    Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
) {
    icon?.let { LoftIcon(it, size = if (isBig) Size.iconMd else Size.iconSm, tint = paper.ringFor(hue)) }
    LoftText(name, if (isBig) Loft.type.headline else Loft.type.label, Modifier.weight(1f, fill = false), paper.textPrimary)
    value?.let { LoftText(it, Loft.type.label, color = paper.textSecondary) }
}

/** What every box says: a large mark, and its name in one or two lines under it, or beside it when there is room. */
@Composable
internal fun BoxScope.BoxFace(
    cell: BoxCell,
    name: String,
    value: String? = null,
    icon: Int? = null,
    tone: Color = Loft.colors.textPrimary,
    danger: Boolean = false,
    mark: (@Composable (Dp) -> Unit)? = null,
    /** The setting is what matters and its name explains it, rather than the other way round. */
    valueFirst: Boolean = false,
) {
    val colors = Loft.colors
    val type = Loft.type
    val nameColor = if (danger) colors.danger else colors.textPrimary
    val isWide = cell.cols > cell.rows
    if (isWide) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = Space.x4, vertical = Space.x2), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
        ) {
            if (mark != null) mark(BoxSize.iconWide) else icon?.let { LoftIcon(it, size = BoxSize.iconWide, tint = tone) }
            Column(Modifier.weight(1f)) {
                if (valueFirst && value != null) {
                    LoftText(value, type.headline, color = nameColor, maxLines = 2)
                    LoftText(name, type.label, color = colors.textSecondary, maxLines = 2)
                } else {
                    LoftText(name, type.headline, color = nameColor, maxLines = 2)
                    value?.let { LoftText(it, type.label, color = colors.textSecondary, maxLines = 2) }
                }
            }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = Space.x1 + Size.rim, vertical = Space.x2),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        val pictured = mark != null || icon != null
        if (pictured) {
            Box(Modifier.weight(1f), Alignment.Center) {
                val size = if (cell.rows > 1) BoxSize.iconBig else if (value == null) BoxSize.icon else BoxSize.icon - Space.x1
                if (mark != null) mark(size) else LoftIcon(icon!!, size = size, tint = tone)
            }
        }
        if (value != null) {
            LoftText(if (valueFirst) value else name, if (cell.rows > 1) type.headline else type.label, color = nameColor, align = TextAlign.Center)
            LoftText(if (valueFirst) name else value, type.label, color = colors.textSecondary, align = TextAlign.Center)
        } else {
            LoftText(name, if (cell.rows > 1) type.headline else if (pictured) type.label else type.body, color = nameColor, maxLines = if (pictured) 2 else 3, align = TextAlign.Center)
        }
    }
}

/** On or off without needing its colour: a tick on a white seal, or an empty ring. */
@Composable
private fun BoxScope.Lamp(isOn: Boolean, hue: Color) {
    val line = Loft.colors.textMuted
    val shown by animateFloatAsState(if (isOn) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "lamp")
    Box(
        Modifier.align(Alignment.TopEnd).padding(Space.x2).size(BoxSize.badge).drawBehind {
            val stroke = Size.rim.toPx()
            drawCircle(line, (size.minDimension - stroke) / 2, style = Stroke(stroke), alpha = LAMP_OFF * (1 - shown).coerceIn(0f, 1f))
            drawCircle(Color.White, size.minDimension / 2 * shown.coerceIn(0f, 1f))
        },
        Alignment.Center,
    ) {
        LoftIcon(R.drawable.ic_check, Modifier.graphicsLayer { alpha = shown.coerceIn(0f, 1f) }, Space.x3, hue.asSolid())
    }
}

private const val LAMP_OFF = 0.6f

/** A value as thick blocks. While it is held, the outline closes around the blocks alone. */
@Composable
private fun SliderBox(row: RowItem.Slider, cell: BoxCell, focused: Boolean, held: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val colors = Loft.colors
    val tone = colors.ringFor(hue)
    BoxBlock(focused && !held, hue, onTap, modifier, enabled = row.enabled) {
        Column(Modifier.fillMaxSize().padding(horizontal = Space.x3, vertical = Space.x3), Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
                row.icon?.let { LoftIcon(it, size = Size.iconMd, tint = tone) }
                LoftText(row.label.get(), Loft.type.body, Modifier.weight(1f))
                LoftText(row.value.toString(), Loft.type.headline, color = tone)
            }
            val isTall = cell.rows > 1
            Blocks(
                row.value, row.steps, tone, rising = isTall,
                Modifier.fillMaxWidth().height(if (isTall) BoxSize.iconBig else Size.iconMd)
                    .focusTarget(focused && held, Radius.sm / 2, scale = 1f),
            )
        }
    }
}

@Composable
private fun Blocks(value: Int, steps: Int, on: Color, rising: Boolean, modifier: Modifier) {
    val off = Loft.colors.line
    val shown by animateFloatAsState(value.toFloat(), Motion.fast(), label = "blocks")
    Box(
        modifier.drawBehind {
            val gap = Space.x1.toPx()
            val wide = (size.width - gap * (steps - 1)) / steps
            val round = CornerRadius(minOf(wide, size.height) * 0.24f)
            repeat(steps) { i ->
                // In a tall box the blocks climb like stairs, so more looks like more.
                val high = if (rising) size.height * (FIRST_STAIR + (1 - FIRST_STAIR) * i / (steps - 1).coerceAtLeast(1)) else size.height
                val at = Offset(i * (wide + gap), size.height - high)
                drawRoundRect(off, at, DrawSize(wide, high), round, alpha = BLOCK_OFF)
                drawRoundRect(on, at, DrawSize(wide, high), round, alpha = (shown - i).coerceIn(0f, 1f))
            }
        },
    )
}

private const val FIRST_STAIR = 0.24f
private const val BLOCK_OFF = 0.7f

/** A few choices side by side. The outline stands on the one in use, because moving is choosing. */
@Composable
private fun CardsBox(row: RowItem.Cards, focused: Boolean, hue: Color, modifier: Modifier, onPick: (Int) -> Unit) {
    Row(modifier, Arrangement.spacedBy(Size.gap)) {
        row.options.forEachIndexed { index, name ->
            val chosen = index == row.selected
            BoxBlock(focused && chosen, hue, { onPick(index) }, Modifier.weight(1f).fillMaxSize(), solid = chosen, enabled = row.enabled) {
                val tone = toneOf(hue, chosen)
                BoxFace(OneCell, name.get(), mark = row.marks.getOrNull(index)?.let { { size -> Mark(it, tone, size) } })
                if (chosen) Lamp(true, hue)
            }
        }
    }
}

/** One of the choices that open over a page. */
@Composable
internal fun OptionBox(name: String, mark: OptionMark?, chosen: Boolean, focused: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val own = (mark as? OptionMark.Dot)?.color ?: hue
    BoxBlock(focused, own, onTap, modifier.semantics { selected = chosen }, solid = chosen) {
        val tone = toneOf(own, chosen)
        BoxFace(OneCell, name, mark = mark?.let { { size -> Mark(it, tone, size) } })
        if (chosen) Lamp(true, own)
    }
}

private val OneCell = BoxCell(0, 0, 0, 1, 1)
