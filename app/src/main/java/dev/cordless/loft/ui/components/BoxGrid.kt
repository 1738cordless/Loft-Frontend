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

/** The measures of one page of boxes, worked out once for all of its tabs so turning them changes no size. */
private class BoxMetrics(val columns: Int, val isFlat: Boolean, val cellWidth: Dp, val cellHeight: Dp) {
    fun left(cell: BoxCell) = (cellWidth + Size.gap) * cell.col
    fun width(cell: BoxCell) = cellWidth * cell.cols + Size.gap * (cell.cols - 1)
    fun height(cell: BoxCell) = cellHeight * cell.rows + Size.gap * (cell.rows - 1)

    /** Names of parts push everything below them down. */
    fun top(plan: BoxPlan, row: Int) = (cellHeight + Size.gap) * row + LabelRoom * plan.labels.count { it.first <= row }
    fun whole(plan: BoxPlan) =
        (top(plan, plan.rows) - LabelRoom * plan.labels.count { it.first == plan.rows } - Size.gap).coerceAtLeast(0.dp)
}

private val LabelRoom = 26.dp

private fun metricsFor(state: RowListState, width: Dp, height: Dp, fixed: Int?): BoxMetrics {
    // A composed page needs all of its rows, three at most. Without room for them its boxes stand in a single line instead.
    val rowsInRoom = ((height + Size.gap) / (BoxSize.least + Size.gap)).toInt()
    val needed = if (fixed != null) (0 until state.tabs.size.coerceAtLeast(1)).maxOf { state.planOf(it, fixed, false).rows }.coerceIn(1, COMPOSED_ROWS) else 2
    val flat = rowsInRoom < needed && (fixed == null || fitsInLine(width.value, state.cellsInLine(), BoxSize.least.value, Size.gap.value))
    val columns = if (fixed != null) { if (flat) state.cellsInLine() else fixed } else boxColumns(width.value, BoxSize.ideal.value, Size.gap.value)
    val cell = (width - Size.gap * (columns - 1)) / columns
    val plans = (0 until state.tabs.size.coerceAtLeast(1)).map { state.planOf(it, columns, flat) }
    // A tab with more rows than fit well scrolls, instead of making the boxes of every other tab small.
    val tallest = (plans.filter { it.rows <= COMPOSED_ROWS }.ifEmpty { plans }).minOf { plan ->
        val rows = plan.rows.coerceAtLeast(1)
        (height - LabelRoom * plan.labels.size - Size.gap * (rows - 1)) / rows
    }
    return BoxMetrics(columns, flat, cell, tallest.coerceIn(BoxSize.least, maxOf(cell, BoxSize.least)))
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
) {
    BoxWithConstraints(modifier) {
        val side = padding.calculateStartPadding(LayoutDirection.Ltr) + padding.calculateEndPadding(LayoutDirection.Ltr)
        val ends = padding.calculateTopPadding() + padding.calculateBottomPadding()
        val metrics = metricsFor(state, maxWidth - side, maxHeight - ends, columns)
        SideEffect {
            state.columns = metrics.columns
            state.isFlat = metrics.isFlat
        }
        val high = (0 until state.tabs.size.coerceAtLeast(1)).maxOf { metrics.whole(state.planOf(it, metrics.columns, metrics.isFlat)).value }.dp + ends
        val room = min(high, maxHeight)
        val open = state.open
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
    val plan = state.planOf(tab, metrics.columns, metrics.isFlat)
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
        val top = (topPadding + metrics.top(plan, cell.row)).toPx() - margin
        val bottom = (topPadding + metrics.top(plan, cell.row) + metrics.height(cell)).toPx() + margin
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
    val rowsInSight = with(density) { (room.toPx() / step).toInt() + 1 }
    val firstRow by remember(step) { derivedStateOf { (scroll.value / step).toInt() } }
    Box(Modifier.fillMaxWidth().height(room).verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(metrics.whole(plan) + topPadding + padding.calculateBottomPadding()))
        for ((row, index) in plan.labels) {
            LoftText(
                items[index].label.get(), Loft.type.label,
                Modifier.offset(left + Space.x1, topPadding + metrics.top(plan, row) - LabelRoom), Loft.colors.textSecondary,
            )
        }
        for (cell in plan.cells) {
            // Only what is near the page is drawn, so a long list of games costs no more than a short one.
            if (cell.bottom < firstRow - SPARE_ROWS || cell.row > firstRow + rowsInSight + SPARE_ROWS) continue
            val row = items[cell.index]
            key(row.id) {
                MenuBox(
                    row, cell,
                    focused = cell.index == focus,
                    held = here && state.held?.id == row.id,
                    pageHue = hue,
                    modifier = Modifier
                        .offset(left + metrics.left(cell), topPadding + metrics.top(plan, cell.row))
                        .size(metrics.width(cell), metrics.height(cell))
                        .domino((cell.col + cell.row).takeIf { entering }),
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
    val from = state.planOf(state.tab, metrics.columns, metrics.isFlat).cellOf(state.items.indexOfFirst { it.id == row.id })
    val origin = if (from == null) TransformOrigin.Center else TransformOrigin((from.col + from.cols / 2f) / metrics.columns, 0.5f)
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
