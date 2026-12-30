package dev.cordless.loft.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.flow.collectLatest

/** Rows between two headings, which share one card. */
private class RowGroup(val key: String, val name: UiText?, val rows: MutableList<IndexedRow> = mutableListOf())

private class IndexedRow(val index: Int, val row: RowItem)

/** A feature and a line of cards stand on their own; everything else joins the card above it. */
private fun grouped(items: List<RowItem>): List<RowGroup> {
    val groups = mutableListOf<RowGroup>()
    var closed = true
    items.forEachIndexed { index, row ->
        when {
            row is RowItem.Header -> { groups += RowGroup(row.id, row.label); closed = false }
            row is RowItem.Gap -> closed = true
            row.standsAlone -> { groups += RowGroup(row.id, null, mutableListOf(IndexedRow(index, row))); closed = true }
            else -> {
                if (closed) groups += RowGroup("group ${row.id}", null)
                closed = false
                groups.last().rows += IndexedRow(index, row)
            }
        }
    }
    return groups
}

private val RowItem.standsAlone get() = this is RowItem.Cards || (this is RowItem.Action && isFeature)

/**
 * Rows in cards, with drop-down lists that open in place. [onPanel] is for lists that already lie on
 * a raised panel. [hue] colours the marks and the feature.
 */
@Composable
fun RowList(
    state: RowListState,
    onResult: (PadResult) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    padding: PaddingValues = PaddingValues(Space.x2),
    onPanel: Boolean = false,
    hue: Color? = null,
) {
    val scroll = rememberScrollState()
    val follow = remember { Follow(scroll) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(follow, reduced) { follow.run(reduced) }
    val items = state.items
    val focus = state.focus
    val colors = Loft.colors
    val look = RowLook(hue ?: colors.accent, colors.ringFor(hue), if (onPanel) colors.surface else null)
    FocusArea(modifier, active) {
        Column(
            Modifier
                .onGloballyPositioned { follow.height = it.size.height }
                .then(if (onPanel) Modifier.fadeEnds(scroll) else Modifier)
                .verticalScroll(scroll)
                .onGloballyPositioned { follow.content = it }
                .padding(padding),
            Arrangement.spacedBy(Size.gap),
        ) {
            grouped(items).forEachIndexed { order, group ->
                key(group.key) {
                    Column(Modifier.domino(order), Arrangement.spacedBy(Space.x1)) {
                        group.name?.let {
                            LoftText(it.get(), Loft.type.label, Modifier.padding(start = Space.x3, top = Space.x1), colors.textMuted)
                        }
                        val single = group.rows.singleOrNull()?.takeIf { it.row.standsAlone }
                        if (single != null) {
                            RowView(state, single, active && single.index == focus, look, follow, onResult)
                        } else if (group.rows.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().card(look.card).padding(Space.x2)) {
                                group.rows.forEach { item ->
                                    key(item.row.id) { RowView(state, item, active && item.index == focus, look, follow, onResult) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Rows that go on beyond the edge of a panel dissolve there. An end with nothing behind it stays crisp. */
private fun Modifier.fadeEnds(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val deep = Space.x6.toPx()
        val above = minOf(scroll.value.toFloat(), deep)
        val below = minOf((scroll.maxValue - scroll.value).toFloat(), deep)
        if (above > 0) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, above), Offset.Zero,
                androidx.compose.ui.geometry.Size(size.width, above), blendMode = BlendMode.DstIn,
            )
        }
        if (below > 0) {
            val from = size.height - below
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, size.height), Offset(0f, from),
                androidx.compose.ui.geometry.Size(size.width, below), blendMode = BlendMode.DstIn,
            )
        }
    }

private class RowLook(val hue: Color, val mark: Color, val card: Color?)

@Composable
private fun Modifier.card(fill: Color?): Modifier =
    if (fill == null) puffyPanel(Radius.lg) else drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(Radius.lg.toPx())) }

/** Keeps whatever has focus in view while drop-downs open and close around it. */
@Stable
private class Follow(private val scroll: ScrollState) {
    var height by mutableStateOf(0)
    var content: LayoutCoordinates? = null
    private var target by mutableStateOf<Rect?>(null)

    fun onPlaced(at: LayoutCoordinates) {
        val content = content?.takeIf { it.isAttached && at.isAttached } ?: return
        target = content.localBoundingBoxOf(at, clipBounds = false)
    }

    private fun wanted(): Float {
        val target = target ?: return scroll.value.toFloat()
        val now = scroll.value.toFloat()
        // A row's height of margin, so there is always a hint of what comes next.
        val margin = minOf(target.height * 1.3f, ((height - target.height) / 2).coerceAtLeast(0f))
        val wanted = when {
            target.top - margin < now -> target.top - margin
            target.bottom + margin > now + height -> target.bottom + margin - height
            else -> now
        }
        return wanted.coerceIn(0f, scroll.maxValue.toFloat())
    }

    suspend fun run(jump: Boolean) = snapshotFlow { Triple(target, height, scroll.maxValue) }.collectLatest {
        if (height == 0 || scroll.maxValue == Int.MAX_VALUE) return@collectLatest
        var last = 0L
        var exact = scroll.value.toFloat()
        while (true) {
            val to = wanted()
            if (abs(to - exact) < 1f) return@collectLatest
            withFrameNanos { now ->
                val seconds = if (last == 0L) 1 / 60f else (now - last) / 1e9f
                last = now
                exact = if (jump) to else exact + (to - exact) * (1 - exp(-seconds * CATCHES_UP))
            }
            scroll.scrollTo(exact.toInt() + if (to > exact) 1 else 0)
        }
    }

    private companion object {
        const val CATCHES_UP = 16f
    }
}

@Composable
private fun Modifier.followedBy(follow: Follow, isTarget: Boolean): Modifier {
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(isTarget) { if (isTarget) coords[0]?.let(follow::onPlaced) }
    return onGloballyPositioned {
        coords[0] = it
        if (isTarget) follow.onPlaced(it)
    }
}

@Composable
private fun RowView(
    state: RowListState,
    item: IndexedRow,
    focused: Boolean,
    look: RowLook,
    follow: Follow,
    onResult: (PadResult) -> Unit,
) {
    val tap = { onResult(state.activate(item.index)) }
    when (val row = item.row) {
        is RowItem.Header, is RowItem.Gap -> Unit
        is RowItem.Cards -> CardsRow(row, focused, look, follow) { onResult(state.pick(row, it)) }
        is RowItem.Action -> if (row.isFeature) {
            FeatureRow(row, focused, look, follow, tap)
        } else {
            LineRow(row, focused, focused, look, follow, tap) {
                row.value?.let { LoftText(it.get(), Loft.type.label, color = Loft.colors.textSecondary) }
                if (row.goesDeeper) LoftIcon(R.drawable.ic_caret_right, size = Size.iconXs, tint = Loft.colors.textMuted)
            }
        }
        is RowItem.Toggle -> LineRow(row, focused, focused, look, follow, tap) { Switch(row.isOn, look.hue) }
        is RowItem.Slider -> {
            val held = state.held?.id == row.id
            LineRow(row, focused && !held, focused, look, follow, tap) {
                // While it is held, the cursor closes around the bars alone.
                Box(Modifier.focusTarget(focused && held, Radius.sm, scale = 1f, look.hue).padding(horizontal = Space.x2, vertical = Space.x1)) {
                    Bars(row.value, row.steps, look.mark)
                }
            }
        }
        is RowItem.Choice -> Column {
            val open = state.open?.id == row.id
            LineRow(row, focused && !open, focused, look, follow, tap) { ChoiceValue(row, open) }
            Options(state, row, open && focused, open, look, follow, onResult)
        }
    }
}

/** One line: a mark, a name, and what it is set to. [lit] keeps its fill while a list hangs from it. */
@Composable
private fun LineRow(
    row: RowItem,
    focused: Boolean,
    lit: Boolean,
    look: RowLook,
    follow: Follow,
    onTap: () -> Unit,
    value: @Composable () -> Unit,
) {
    val colors = Loft.colors
    val shows = lit && LocalPadInUse.current
    val fill by animateFloatAsState(if (shows) 1f else 0f, Motion.fast(), label = "row fill")
    val danger = row is RowItem.Action && row.isDanger
    val tone = if (danger) colors.danger else look.mark
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (row.enabled) 1f else Motion.DISABLED_ALPHA)
            .followedBy(follow, focused)
            .focusTarget(focused, Radius.sm, scale = 1f, if (danger) colors.danger else look.hue, snug = true)
            .drawBehind { drawRoundRect(tone, cornerRadius = CornerRadius(Radius.sm.toPx()), alpha = LIT * fill) }
            .then(if (row.enabled) Modifier.onTap { onTap() } else Modifier)
            .heightIn(min = Size.touch)
            .padding(horizontal = Space.x2, vertical = Space.x1),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        row.icon?.let { icon ->
            Box(
                Modifier.size(Space.x8).drawBehind { drawRoundRect(tone, cornerRadius = CornerRadius(size.height * 0.32f), alpha = PLATE) },
                Alignment.Center,
            ) { LoftIcon(icon, size = Size.iconSm, tint = tone) }
        }
        LoftText(row.label.get(), Loft.type.body, Modifier.weight(1f), if (danger) colors.danger else colors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x2), verticalAlignment = Alignment.CenterVertically) { value() }
    }
}

private const val LIT = 0.1f
private const val PLATE = 0.14f

/** The tall row at the top of a page, in the colour of what the page is about. */
@Composable
private fun FeatureRow(row: RowItem.Action, focused: Boolean, look: RowLook, follow: Follow, onTap: () -> Unit) {
    val press = pressScale(focused)
    val icon = row.icon ?: R.drawable.ic_check
    Box(
        Modifier
            .fillMaxWidth()
            .followedBy(follow, focused)
            .focusTarget(focused, Radius.lg, scale = 1f, look.hue)
            .graphicsLayer { scaleX = press(); scaleY = scaleX }
            .lifted(Radius.lg)
            .puffy(look.hue, Loft.colors, Radius.lg)
            .onTap { onTap() }
            .height(Size.feature)
            .clipToBounds(),
    ) {
        OnFace {
            // The same mark again, large and faint, so the row has something of a picture.
            LoftIcon(
                icon, Modifier.align(Alignment.CenterEnd).offset(x = Space.x4).graphicsLayer { alpha = 0.22f; rotationZ = -10f },
                Size.feature * 1.5f, Color.White,
            )
            Row(
                Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = Space.x4),
                Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
            ) {
                LoftIcon(icon, size = Space.x8, tint = Color.White)
                Column(Modifier.weight(1f)) {
                    LoftText(row.label.get(), Loft.type.headline)
                    row.value?.let { LoftText(it.get(), Loft.type.label) }
                }
            }
        }
    }
}

@Composable
private fun CardsRow(row: RowItem.Cards, focused: Boolean, look: RowLook, follow: Follow, onPick: (Int) -> Unit) {
    val colors = Loft.colors
    Row(Modifier.fillMaxWidth().padding(vertical = Space.x1).followedBy(follow, focused), Arrangement.spacedBy(Size.gap)) {
        row.options.forEachIndexed { index, name ->
            val chosen = index == row.selected
            val fill by animateFloatAsState(if (chosen) 1f else 0f, Motion.fast(), label = "card")
            val rise by animateFloatAsState(if (chosen) 1f else 0.94f, Motion.settle(Loft.reduceMotion), label = "card rise")
            Column(
                Modifier
                    .weight(1f)
                    .focusTarget(focused && chosen, Radius.md, scale = 1f, look.hue)
                    .graphicsLayer { scaleX = rise; scaleY = rise }
                    .puffy(if (colors.isLight) colors.bgRaised else colors.surfaceFocused, colors, Radius.md)
                    .drawBehind { drawRoundRect(look.mark, cornerRadius = CornerRadius(Radius.md.toPx()), alpha = PLATE * fill) }
                    .onTap { onPick(index) }
                    .padding(vertical = Space.x3),
                Arrangement.spacedBy(Space.x2),
                Alignment.CenterHorizontally,
            ) {
                row.marks.getOrNull(index)?.let { Mark(it, if (chosen) look.mark else colors.textMuted, Space.x8) }
                LoftText(name.get(), Loft.type.label, color = if (chosen) colors.textPrimary else colors.textSecondary, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ChoiceValue(row: RowItem.Choice, open: Boolean) {
    val colors = Loft.colors
    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.focus(Loft.reduceMotion), label = "caret")
    row.marks?.getOrNull(row.selected)?.let { Mark(it, colors.textSecondary, Size.iconSm) }
    LoftText(row.options.getOrNull(row.selected)?.get().orEmpty(), Loft.type.label, color = colors.textSecondary)
    LoftIcon(R.drawable.ic_caret_down, Modifier.graphicsLayer { rotationZ = turn }, Size.iconXs, colors.textMuted)
}

/** The drop-down: every choice in sight, a tick on the one in use. */
@Composable
private fun Options(
    state: RowListState,
    row: RowItem.Choice,
    focused: Boolean,
    open: Boolean,
    look: RowLook,
    follow: Follow,
    onResult: (PadResult) -> Unit,
) {
    val colors = Loft.colors
    val reduced = Loft.reduceMotion
    AnimatedVisibility(
        open,
        enter = expandVertically(Motion.settle(reduced), Alignment.Top) + fadeIn(tween(Motion.BASE)),
        exit = shrinkVertically(Motion.focus(reduced), Alignment.Top) + fadeOut(tween(Motion.FAST)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = Space.x2, bottom = Space.x1)
                .drawBehind { drawRoundRect(colors.line, cornerRadius = CornerRadius(Radius.md.toPx()), alpha = WELL) }
                .padding(Space.x2),
        ) {
            row.options.forEachIndexed { index, name ->
                val here = focused && index == state.shownOption(row)
                val chosen = index == row.selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .followedBy(follow, here)
                        .focusTarget(here, Radius.sm, scale = 1f, look.hue, snug = true)
                        .drawBehind { if (here) drawRoundRect(look.mark, cornerRadius = CornerRadius(Radius.sm.toPx()), alpha = LIT) }
                        .onTap { onResult(state.pick(row, index)) }
                        .height(Size.option)
                        .padding(horizontal = Space.x3),
                    Arrangement.spacedBy(Space.x3),
                    Alignment.CenterVertically,
                ) {
                    row.marks?.getOrNull(index)?.let { Mark(it, if (chosen) look.mark else colors.textSecondary, Size.iconMd) }
                    LoftText(name.get(), Loft.type.body, Modifier.weight(1f), if (chosen || here) colors.textPrimary else colors.textSecondary)
                    if (chosen) LoftIcon(R.drawable.ic_check, size = Size.iconSm, tint = look.mark)
                }
            }
        }
    }
}

private const val WELL = 0.35f

@Composable
private fun Mark(mark: OptionMark, tone: Color, size: androidx.compose.ui.unit.Dp) {
    val line = Loft.colors.line
    when (mark) {
        is OptionMark.Icon -> LoftIcon(mark.icon, size = size, tint = tone)
        is OptionMark.Dot -> Box(Modifier.size(size).padding(size * 0.08f).drawBehind { drawCircle(mark.color) })
        is OptionMark.Paper -> Box(
            Modifier.size(size).puffy(mark.colors.skyNear, mark.colors, size * 0.3f, Size.hairline).drawBehind {
                drawRoundRect(line, cornerRadius = CornerRadius(this.size.height * 0.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(Size.hairline.toPx()))
            },
            Alignment.Center,
        ) { Box(Modifier.size(size * 0.44f).drawBehind { drawRoundRect(mark.colors.textPrimary, cornerRadius = CornerRadius(this.size.height * 0.36f)) }) }
        is OptionMark.Shape -> Box(
            Modifier.size(size).drawBehind {
                val gap = this.size.width * 0.1f
                val cell = (this.size.width - gap) / 2
                val round = CornerRadius(cell * 0.32f)
                for (col in 0..1) for (row in 0..1) {
                    drawRoundRect(line, Offset(col * (cell + gap), row * (cell + gap)), androidx.compose.ui.geometry.Size(cell, cell), round)
                }
                // Tiles stand on their shelf, so a short one covers the lower cells.
                val high = cell * mark.rows + gap * (mark.rows - 1)
                val wide = cell * mark.cols + gap * (mark.cols - 1)
                drawRoundRect(tone, Offset(0f, this.size.height - high), androidx.compose.ui.geometry.Size(wide, high), round)
            },
        )
    }
}

@Composable
private fun Switch(isOn: Boolean, hue: Color) {
    val colors = Loft.colors
    val shift by animateDpAsState(if (isOn) 16.dp else 0.dp, Motion.focus(Loft.reduceMotion), label = "switch")
    val track by animateColorAsState(if (isOn) hue else colors.line, Motion.fast(), label = "track")
    val knob by animateColorAsState(if (isOn || colors.isLight) Color.White else colors.textMuted, Motion.fast(), label = "knob")
    Box(
        Modifier
            .size(40.dp, 24.dp)
            .drawBehind { drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2)) }
            .padding(Space.x1),
    ) {
        Box(Modifier.offset { IntOffset(shift.roundToPx(), 0) }.size(16.dp).drawBehind { drawCircle(knob) })
    }
}

@Composable
private fun Bars(value: Int, steps: Int, on: Color) {
    val off = Loft.colors.line
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x1)) {
        repeat(steps) { i ->
            Box(
                Modifier.size(Space.x1 + Space.x1 / 2, Space.x4 + Space.x1).drawBehind {
                    drawRoundRect(if (i < value) on else off, cornerRadius = CornerRadius(size.width / 2))
                },
            )
        }
    }
}
