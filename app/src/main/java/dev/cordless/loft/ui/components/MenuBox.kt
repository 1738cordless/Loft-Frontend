package dev.cordless.loft.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.cordless.loft.R
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.OnSolid
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Sizes that belong to boxes alone. */
internal object BoxSize {
    /** What a single box would like to be on each side. */
    val ideal = 100.dp
    val least = 84.dp
    val icon = 42.dp
    val iconWide = 46.dp
    val iconBig = 88.dp
    val leastWide = 68.dp
    val hero = 104.dp
    val heroLow = 84.dp
    val pill = 48.dp
    val pillWidth = 128.dp
    val badge = 18.dp
    val tab = 40.dp
}

/** Whether the box around something has focus. Its icon lights up with it. */
private val LocalBoxFocused = compositionLocalOf { false }

/**
 * The piece every box on a page is made of. At rest it is porcelain; [solid] glazes it in its colour and
 * turns everything on it into the ink for it, for what is on, chosen, or the one main action.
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
    lift: Lift = Lift.Tile,
    outlined: Boolean = true,
    /** How much larger it gets in focus. */
    grow: Float = Motion.BOX_SCALE,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Loft.colors
    val tone = if (danger) colors.danger else hue
    val on by animateFloatAsState(if (solid) 1f else 0f, Motion.fast(), label = "box face")
    val press = pressScale(focused)
    val reduced = Loft.reduceMotion
    val showFocus = focused && LocalPadInUse.current
    // At rest the boxes lie flat in their tray. Only the one in focus comes up, and its shadow says so.
    val raised by animateFloatAsState(if (showFocus && outlined) 1f else 0f, Motion.focus(reduced), label = "box rises")
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .alpha(if (enabled) 1f else Motion.DISABLED_ALPHA)
            .then(if (outlined) Modifier.focusTarget(focused, radius, scale = grow, tone) else Modifier)
            .graphicsLayer {
                scaleX = press() * if (reduced) 1f else 1f + (grow - 1f) * raised
                scaleY = scaleX
            }
            .piece(radius, if (showFocus || lift == Lift.Float) lift else Lift.Low)
            .drawBehind {
                if (on <= 0f) return@drawBehind
                // Switched on, the same piece is glazed, and light still falls on it from above.
                drawSolid(radius.toPx().coerceAtMost(size.minDimension / 2), colors, tone, on)
            }
            .clip(RoundedCornerShape(radius))
            .then(if (enabled && onTap != null) Modifier.onTap { onTap() } else Modifier),
    ) { CompositionLocalProvider(LocalBoxFocused provides (showFocus && outlined)) { if (solid) OnSolid(tone) { content() } else content() } }
}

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
    if (cell.kind == BoxKind.Pill) return PillBox(row, focused, hue, modifier, onTap)
    if (cell.kind == BoxKind.Hero && row is RowItem.Action && row.hero != null) return HeroBox(row, row.hero, focused, hue, modifier, onTap)
    when (row) {
        is RowItem.Header, is RowItem.Gap -> Unit
        is RowItem.Action -> ActionBox(row, cell, focused, hue, modifier, onTap)
        is RowItem.Toggle -> {
            val said = stringResource(if (row.isOn) R.string.value_on else R.string.value_off)
            BoxBlock(focused, hue, onTap, modifier.semantics { stateDescription = said }, solid = row.isOn, enabled = row.enabled) {
                BoxFace(cell, row.label.get(), icon = row.icon, chip = hue.takeUnless { row.isOn })
                Lamp(row.isOn, hue)
            }
        }
        is RowItem.Choice -> BoxBlock(focused, hue, onTap, modifier, enabled = row.enabled) {
            val mark = row.marks?.getOrNull(row.selected)
            BoxFace(
                cell, row.label.get(), row.options.getOrNull(row.selected)?.get(), if (mark is OptionMark.Icon) mark.icon else row.icon.takeIf { mark == null }, chip = hue,
                mark = mark.takeUnless { it is OptionMark.Icon }?.let { { size -> Mark(it, Loft.colors.ringFor(hue), size) } }, valueFirst = true,
            )
        }
        is RowItem.Slider -> SliderBox(row, cell, focused, held, hue, modifier, onTap)
        is RowItem.Cards -> CardsBox(row, focused, hue, modifier, onPick)
    }
}

@Composable
private fun toneOf(hue: Color, solid: Boolean) = if (solid) Loft.colors.solidInk(hue) else Loft.colors.ringFor(hue)

@Composable
private fun ActionBox(row: RowItem.Action, cell: BoxCell, focused: Boolean, hue: Color, modifier: Modifier, onTap: () -> Unit) {
    val colors = Loft.colors
    val art = row.art
    if (art != null || (row.isFeature && cell.rows > 1)) {
        BoxBlock(focused, hue, onTap, modifier, solid = art == null, enabled = row.enabled) {
            ArtBox(row, cell, hue, colors, art)
        }
        return
    }
    val solid = row.isChosen || row.isFeature
    BoxBlock(focused, hue, onTap, modifier.semantics { selected = row.isChosen }, solid, row.isDanger, row.enabled) {
        BoxFace(cell, row.label.get(), row.value?.get(), row.icon, if (solid) null else if (row.isDanger) colors.danger else hue, danger = row.isDanger && !solid, mark = row.mark)
        if (row.isChosen) Lamp(true, hue)
    }
}

/** Art from edge to edge, and the name on a small piece in its lower corner. */
@Composable
private fun BoxScope.ArtBox(row: RowItem.Action, cell: BoxCell, hue: Color, paper: LoftColors, art: (@Composable () -> Unit)?) {
    if (art == null) {
        RaisedMark(row.icon ?: R.drawable.ic_play, BoxSize.iconBig, Modifier.align(Alignment.Center).padding(bottom = Space.x6))
    } else {
        Box(Modifier.fillMaxSize().padding(Size.frame).clip(RoundedCornerShape(innerRadius(Radius.md, Size.frame))).wellEdge(innerRadius(Radius.md, Size.frame))) { art() }
    }
    NameTab(row.label.get(), row.icon.takeIf { row.value == null }, hue, paper, isBig = cell.rows > 1, row.value?.get())
}

/** A name on a small piece that lies on the lower corner of a picture. */
@Composable
internal fun BoxScope.NameTab(name: String, icon: Int?, hue: Color, paper: LoftColors, isBig: Boolean, value: String? = null) = Row(
    Modifier.align(Alignment.BottomStart).padding(Space.x2 + Size.rim).height(if (isBig) BoxSize.tab else Space.x8)
        .softLift(Radius.full, Lift.Low).drawBehind { drawPiece(size.minDimension / 2, paper) }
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
    /** The colour of the chip its icon stands on. Null on a glazed box, where the icon is cut out of white. */
    chip: Color? = null,
    danger: Boolean = false,
    mark: (@Composable (Dp) -> Unit)? = null,
    /** The setting is what matters and its name explains it, rather than the other way round. */
    valueFirst: Boolean = false,
) {
    val colors = Loft.colors
    val type = Loft.type
    val nameColor = if (danger) colors.danger else colors.textPrimary
    val isWide = cell.across > cell.rows
    if (isWide) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = Space.x4, vertical = Space.x2), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
        ) {
            if (mark != null) mark(BoxSize.iconWide) else icon?.let { BoxIcon(it, chip, BoxSize.iconWide) }
            Column(Modifier.weight(1f)) {
                if (valueFirst && value != null) {
                    WholeWords(value, nameColor)
                    LoftText(name, type.label, color = colors.textSecondary, maxLines = 2)
                } else {
                    WholeWords(name, nameColor)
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
                if (mark != null) mark(size) else BoxIcon(icon!!, chip, size)
            }
        }
        if (value != null) {
            val said = if (valueFirst) value else name
            WhereItFits(listOf(name, value)) { fits ->
                // Two lines that can be read to their end, or else the name alone over both of them.
                if (fits || valueFirst || cell.rows > 1) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LoftText(said, if (cell.rows > 1) type.headline else type.label, color = nameColor, align = TextAlign.Center)
                    LoftText(if (valueFirst) name else value, type.label, color = colors.textSecondary, align = TextAlign.Center)
                } else LoftText(name, type.label, color = nameColor, maxLines = 2, align = TextAlign.Center)
            }
        } else {
            LoftText(name, if (cell.rows > 1) type.headline else if (pictured) type.label else type.body, color = nameColor, maxLines = if (pictured) 2 else 3, align = TextAlign.Center)
        }
    }
}

/** Tells [content] whether each of [lines] fits into the width there is. */
@Composable
private fun WhereItFits(lines: List<String>, content: @Composable (Boolean) -> Unit) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = Loft.type.label
    val room = constraints.maxWidth
    content(remember(lines, room, style) { lines.all { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= room } })
}

/** The name in a wide box, a size smaller where one of its words would have to be broken in two. */
@Composable
private fun WholeWords(text: String, color: Color) = BoxWithConstraints {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val large = Loft.type.headline
    val room = constraints.maxWidth
    val fits = remember(text, room, large) { text.split(' ').all { measurer.measure(it, large, maxLines = 1, softWrap = false).size.width <= room } }
    LoftText(text, if (fits) large else Loft.type.label, color = color, maxLines = 2)
}

@Composable
private fun BoxIcon(icon: Int, chip: Color?, size: Dp) =
    if (chip != null) LitPlate(icon, chip, size) else RaisedMark(icon, size * 0.86f)

/** The plate of an icon in a menu: a quiet tint at rest, and the full colour while its box has focus. */
@Composable
internal fun LitPlate(icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) {
    val lit by animateFloatAsState(if (LocalBoxFocused.current) 1f else 0f, Motion.fast(), label = "plate")
    val quiet = Loft.colors.ringFor(hue)
    val corner = (size * 0.28f * Cut.corners).coerceAtMost(size / 2)
    Box(modifier.size(size), Alignment.Center) {
        if (lit < 1f) {
            Box(Modifier.fillMaxSize().drawBehind { drawRoundRect(quiet, cornerRadius = CornerRadius(corner.toPx()), alpha = QUIET_PLATE) })
            LoftIcon(icon, size = size * 0.58f, tint = quiet)
        }
        if (lit > 0f) IconPlate(icon, hue, size, Modifier.graphicsLayer { alpha = lit })
    }
}

private const val QUIET_PLATE = 0.1f

/** On or off without needing its colour: a tick on a seal, or an empty ring. */
@Composable
private fun BoxScope.Lamp(isOn: Boolean, hue: Color) {
    val tick = Loft.colors.solidOf(hue).first
    val line = Loft.colors.textMuted
    val seal = Loft.colors.faceInk
    val shown by animateFloatAsState(if (isOn) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "lamp")
    Box(
        Modifier.align(Alignment.TopEnd).padding(Size.dot).size(BoxSize.badge).drawBehind {
            val stroke = Size.rim.toPx()
            drawCircle(line, (size.minDimension - stroke) / 2, style = Stroke(stroke), alpha = LAMP_OFF * (1 - shown).coerceIn(0f, 1f))
            drawCircle(seal, size.minDimension / 2 * shown.coerceIn(0f, 1f))
        },
        Alignment.Center,
    ) {
        LoftIcon(R.drawable.ic_check, Modifier.graphicsLayer { alpha = shown.coerceIn(0f, 1f) }, Space.x3, tick)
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
                row.icon?.let { LitPlate(it, hue, Space.x8) }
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

/** A few choices side by side. The one in use is glazed; the outline stands on the one being looked at. */
@Composable
private fun CardsBox(row: RowItem.Cards, focused: Boolean, hue: Color, modifier: Modifier, onPick: (Int) -> Unit) {
    Row(modifier, Arrangement.spacedBy(Size.gap)) {
        row.options.forEachIndexed { index, name ->
            val chosen = index == (row.current ?: row.selected)
            BoxBlock(focused && index == row.selected, hue, { onPick(index) }, Modifier.weight(1f).fillMaxSize(), solid = chosen, enabled = row.enabled) {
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
