package dev.cordless.loft.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Most pages share measures across tabs. Short pop-ups fit the tab on show. */
private class BoxMetrics(val columns: Int, val pills: Int, val isFlat: Boolean, val width: Dp, val cellHeight: Dp, val hero: Dp) {
    val cellWidth get() = (width - Size.gap * (columns - 1)) / columns
}

/** Where everything on one page lies. Lines of different kinds have heights of their own, and names of parts push what is under them down. */
private class PageRows(val plan: BoxPlan, private val metrics: BoxMetrics) {
    private val kinds = Array(plan.rows) { BoxKind.Box }.also { all -> plan.cells.forEach { cell -> for (row in cell.row until cell.bottom) all[row] = cell.kind } }
    private val tops = FloatArray(plan.rows + 1).also { tops ->
        var at = 0f
        for (row in 0 until plan.rows) {
            if (plan.labels.any { it.first == row }) at += LabelRoom.value
            tops[row] = at
            at += metrics.heightOf(kinds[row]).value + Size.gap.value
        }
        tops[plan.rows] = at
    }
    private val pitch get() = (metrics.width + Size.gap) / plan.columns

    fun left(cell: BoxCell) = pitch * cell.col
    fun width(cell: BoxCell) = pitch * cell.cols - Size.gap
    fun top(row: Int): Dp = tops[row].dp
    fun height(cell: BoxCell): Dp = (tops[cell.bottom - 1] - tops[cell.row]).dp + metrics.heightOf(cell.kind)
    val whole: Dp get() = (tops.last().dp - Size.gap).coerceAtLeast(0.dp)
}

private fun BoxMetrics.heightOf(kind: BoxKind): Dp = when (kind) {
    BoxKind.Hero -> hero
    BoxKind.Box -> cellHeight
    BoxKind.Pill -> BoxSize.pill
}

private val LabelRoom = 26.dp

/** How high the boxes of [plan] can be when it fills [height], and nothing else on it changes its size. */
private fun boxHeight(plan: BoxPlan, height: Dp, hero: Dp): Dp {
    val kinds = (0 until plan.rows).map(plan::kindOf)
    val boxes = kinds.count { it == BoxKind.Box }
    val taken = hero * kinds.count { it == BoxKind.Hero } + BoxSize.pill * kinds.count { it == BoxKind.Pill }
    return (height - LabelRoom * plan.labels.size - Size.gap * (plan.rows - 1).coerceAtLeast(0) - taken) / boxes.coerceAtLeast(1)
}

private fun metricsFor(state: RowListState, width: Dp, height: Dp, fixed: Int?, tabs: IntRange, fitTab: Boolean): BoxMetrics {
    val low = height < LowPage
    val hero = if (low) BoxSize.heroLow else BoxSize.hero
    val pills = pillsInLine(width.value, BoxSize.pillWidth.value, Size.gap.value)
    val natural = boxColumns(width.value, BoxSize.ideal.value, Size.gap.value)
    // A featured picture with only a couple of neighbours can stand beside them in one line.
    val line = if (!fitTab) 0 else state.items.sumOf { row ->
        val span = row.boxSpan(natural)
        if (span.kind == BoxKind.Box) span.cols else 0
    }
    val oneRow = height < BoxSize.least * 2 + Size.gap
    val together = line > 0 && (line <= natural || oneRow && fitsInLine(width.value, line, BoxSize.least.value, Size.gap.value))
    // A composed page needs all of its rows, three at most. Without room for them its boxes stand in a single line instead.
    val flat = if (fixed != null) {
        val needed = tabs.maxOf { state.planOf(it, fixed, false, pills).rows }.coerceIn(1, COMPOSED_ROWS)
        ((height + Size.gap) / (BoxSize.least + Size.gap)).toInt() < needed &&
            fitsInLine(width.value, state.cellsInLine(), BoxSize.least.value, Size.gap.value)
    } else {
        together || oneRow
    }
    val columns = when {
        fixed != null -> if (flat) state.cellsInLine() else fixed
        together -> maxOf(natural, line)
        else -> natural
    }
    val cell = (width - Size.gap * (columns - 1)) / columns
    val plans = tabs.map { state.planOf(it, columns, flat, pills) }
    // A tab with more rows than fit well scrolls, instead of making the boxes of every other tab small.
    val composed = plans.filter { plan -> plan.cells.any { it.kind != BoxKind.Box } || plan.rows <= COMPOSED_ROWS }
    val comfortable = if (composed.size < plans.size) (height - Size.gap * (COMPOSED_ROWS - 1)) / COMPOSED_ROWS else height
    val tallest = minOf(comfortable, composed.ifEmpty { plans }.minOf { boxHeight(it, height, hero) })
    // Under a card the boxes are wide on a low screen, and a wide box needs less height.
    val least = if (low && plans.any { it.hasHero }) BoxSize.leastWide else BoxSize.least
    return BoxMetrics(columns, pills, flat, width, tallest.coerceIn(least, maxOf(cell * TALLER, least)), hero)
}

/**
 * A page of rows as a grid of boxes. It is as high as its boxes need, up to the room it is given, and
 * scrolls only when that is not enough. The choices of a setting open over it as boxes of their own.
 */
@Composable
fun BoxGrid(
    state: RowListState,
    onResult: (PadResult) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    padding: PaddingValues = PaddingValues(Space.x3),
    hue: Color = Loft.colors.accent,
    /** Set for pages composed for a certain number of columns; otherwise the room decides. */
    columns: Int? = null,
    /** Keep a short sheet from inheriting the height of an unrelated tab. */
    fitTab: Boolean = false,
) {
    BoxWithConstraints(modifier) {
        val side = padding.calculateStartPadding(LayoutDirection.Ltr) + padding.calculateEndPadding(LayoutDirection.Ltr)
        val ends = padding.calculateTopPadding() + padding.calculateBottomPadding()
        val tabs = if (fitTab) state.tab..state.tab else 0 until state.tabs.size.coerceAtLeast(1)
        val metrics = metricsFor(state, maxWidth - side, maxHeight - ends, columns, tabs, fitTab)
        SideEffect {
            state.columns = metrics.columns
            state.isFlat = metrics.isFlat
            state.pills = metrics.pills
        }
        val high = tabs.maxOf { PageRows(state.planOf(it, metrics.columns, metrics.isFlat, metrics.pills), metrics).whole.value }.dp + ends
        val open = state.open
        // A one-line page can be shorter than its picker. Grow only while it is needed.
        val picker = if (fitTab && open != null) {
            val lines = state.optionPlan(open).rows
            Space.x4 + TitleRoom + Space.x3 + OptionLeast * lines + Size.gap * (lines - 1)
        } else 0.dp
        val room = min(maxOf(high, picker), maxHeight)
        val stepsBack = animateFloatAsState(if (open != null) 1f else 0f, Motion.base(), label = "page steps back")
        Box(Modifier.fillMaxWidth().height(room)) {
            FocusArea(Modifier.graphicsLayer { alpha = 1f - STEPS_BACK * stepsBack.value }, active && open == null) {
                TakeTurns(state.tab, Modifier.fillMaxWidth().height(room)) { tab ->
                    BoxTab(state, tab, metrics, room, onResult, padding, hue)
                }
            }
            Choices(state, open, metrics, room, active, hue, onResult)
        }
    }
}

private const val COMPOSED_ROWS = 3

/** Below this a page has the height of a handheld with one screen. */
private val LowPage = 330.dp

/** How much higher than wide a box may be where there is room to spare. */
private const val TALLER = 1.12f
private const val STEPS_BACK = 0.78f

@Composable
private fun BoxTab(
    state: RowListState,
    tab: Int,
    metrics: BoxMetrics,
    room: Dp,
    onResult: (PadResult) -> Unit,
    padding: PaddingValues,
    hue: Color,
) {
    val items = state.itemsOf(tab)
    val plan = state.planOf(tab, metrics.columns, metrics.isFlat, metrics.pills)
    val lines = PageRows(plan, metrics)
    val here = tab == state.tab
    val focus = if (here) state.focus else -1
    val entering = rememberEntrance()
    val density = LocalDensity.current
    val topPadding = padding.calculateTopPadding()
    val left = padding.calculateStartPadding(LayoutDirection.Ltr)
    val focused = plan.cellOf(focus)

    /** Where to scroll so [cell] is in sight with a part of its neighbours. */
    fun scrollFor(cell: BoxCell, now: Int): Int = with(density) {
        val margin = metrics.cellHeight.toPx() * 0.4f
        val top = (topPadding + lines.top(cell.row)).toPx() - margin
        val bottom = (topPadding + lines.top(cell.row) + lines.height(cell)).toPx() + margin
        when {
            top < now -> top.toInt().coerceAtLeast(0)
            bottom > now + room.toPx() -> (bottom - room.toPx()).toInt()
            else -> now
        }
    }
    val scroll = rememberScrollState(focused?.let { scrollFor(it, 0) } ?: 0)
    val reduced = Loft.reduceMotion
    LaunchedEffect(focused, room) {
        val to = scrollFor(focused ?: return@LaunchedEffect, scroll.value)
        if (to == scroll.value) return@LaunchedEffect
        if (reduced) scroll.scrollTo(to) else scroll.animateScrollTo(to, Motion.focus())
    }
    val step = with(density) { (metrics.cellHeight + Size.gap).toPx() }
    val screens by remember(step) { derivedStateOf { (scroll.value / step).toInt() } }
    val inSight = with(density) { (step * (screens - SPARE_ROWS)).toDp()..(step * (screens + 1 + SPARE_ROWS)).toDp() + room }
    Box(Modifier.fillMaxWidth().height(room).verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(lines.whole + topPadding + padding.calculateBottomPadding()))
        for ((row, index) in plan.labels) {
            LoftText(
                items[index].label.get(), Loft.type.label,
                Modifier.offset(left + Space.x1, topPadding + lines.top(row) - LabelRoom), Loft.colors.textSecondary,
            )
        }
        for (cell in plan.cells) {
            // Only what is near the page is drawn, so a long list of games costs no more than a short one.
            val top = topPadding + lines.top(cell.row)
            val high = lines.height(cell)
            if (top + high < inSight.start || top > inSight.endInclusive) continue
            val row = items[cell.index]
            key(row.id) {
                MenuBox(
                    row, cell,
                    focused = cell.index == focus && !state.onRail,
                    held = here && state.held?.id == row.id,
                    pageHue = hue,
                    modifier = Modifier
                        .offset(left + lines.left(cell), top)
                        .size(lines.width(cell), high)
                        .domino((cell.col * metrics.columns / plan.columns + cell.row).takeIf { entering }),
                    onTap = { if (state.open == null) onResult(state.activate(cell.index)) else { state.settle(); onResult(PadResult.Closed) } },
                    onPick = { choice -> (row as? RowItem.Cards)?.let { onResult(state.pick(it, choice)) } },
                )
            }
        }
    }
}

private const val SPARE_ROWS = 2

/** The choices of a setting, on a sheet of their own that comes out of its box. */
@Composable
private fun Choices(
    state: RowListState,
    open: RowItem.Choice?,
    metrics: BoxMetrics,
    room: Dp,
    active: Boolean,
    hue: Color,
    onResult: (PadResult) -> Unit,
) {
    // Keeps the last one on show while it leaves.
    val last = remember { arrayOfNulls<RowItem.Choice>(1) }
    if (open != null) last[0] = open
    val row = open ?: last[0] ?: return
    val plan = state.planOf(state.tab, metrics.columns, metrics.isFlat, metrics.pills)
    val from = plan.cellOf(state.items.indexOfFirst { it.id == row.id })
    val origin = if (from == null) TransformOrigin.Center else TransformOrigin((from.col + from.cols / 2f) / plan.columns, 0.5f)
    val reduced = Loft.reduceMotion
    AnimatedVisibility(
        open != null, Modifier.fillMaxWidth().height(room),
        enter = fadeIn(tween(Motion.FAST)) + if (reduced) fadeIn() else scaleIn(Motion.settle(), OPENS_FROM, origin),
        exit = fadeOut(tween(Motion.FAST)),
    ) {
        Box(Modifier.onTap { state.settle(); onResult(PadResult.Closed) }, Alignment.Center) {
            CursorFollows {
                FocusArea(active = active && open != null) {
                    val plan = state.optionPlan(row)
                    val pad = Space.x3
                    val widest = metrics.cellWidth * metrics.columns + Size.gap * (metrics.columns - 1)
                    val cell = min(metrics.cellWidth, (widest - pad * 2 - Size.gap * (plan.columns - 1)) / plan.columns)
                    val rows = plan.rows
                    val free = (room - Space.x4 - TitleRoom - pad - Size.gap * (rows - 1)) / rows
                    val high = min(cell, free).coerceAtLeast(OptionLeast)
                    val shown = state.shownOption(row)
                    Column(
                        Modifier.width(cell * plan.columns + Size.gap * (plan.columns - 1) + pad * 2).puffyPanel(Radius.lg).onTap { }
                            .padding(start = pad, end = pad, bottom = pad),
                    ) {
                        Row(Modifier.fillMaxWidth().height(TitleRoom), Arrangement.Center, Alignment.CenterVertically) {
                            LoftText(row.label.get(), Loft.type.body)
                        }
                        Box(Modifier.height(high * rows + Size.gap * (rows - 1))) {
                            for (at in plan.cells) {
                                OptionBox(
                                    row.options[at.index].get(), row.marks?.getOrNull(at.index),
                                    chosen = at.index == row.selected, focused = open != null && at.index == shown, hue = row.hue ?: hue,
                                    modifier = Modifier
                                        .offset((cell + Size.gap) * at.col, (high + Size.gap) * at.row)
                                        .size(cell * at.cols + Size.gap * (at.cols - 1), high),
                                ) { onResult(state.pick(row, at.index)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val OPENS_FROM = 0.8f
private val TitleRoom = 44.dp
private val OptionLeast = 72.dp
