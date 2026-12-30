package dev.cordless.loft.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun HomeGridView(
    grid: HomeGrid,
    widgets: HomeWidgets,
    columns: Int,
    onCell: (slot: Int, hold: Boolean) -> Unit,
    onPan: (Int) -> Unit,
) {
    val single = LocalSingleScreen.current
    val gap = if (single) Size.gap else Space.x4
    val clearance = if (single) Space.x1 else Space.x3
    val reduced = Loft.reduceMotion
    val touch = LocalOnTouch.current
    val start = grid.firstVisible(columns)
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = start)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Round once in pixels so the final column fits exactly, including at fractional densities.
        val density = LocalDensity.current
        val gapPx = with(density) { gap.roundToPx() }
        val sidePx = with(density) {
            minOf(
                (constraints.maxWidth - Size.marginHands.roundToPx() * 2 - gapPx * (columns - 1)) / columns,
                (constraints.maxHeight - clearance.roundToPx() * 2 - gapPx * (HomeGrid.ROWS - 1)) / HomeGrid.ROWS,
            ).coerceAtLeast(Size.iconMd.roundToPx())
        }
        val stride = sidePx + gapPx
        val edge = with(density) { sidePx.toDp() }
        val width = with(density) { (columns * stride + gapPx).toDp() }
        var dragging by remember(columns, stride) { mutableStateOf(false) }
        LaunchedEffect(start, stride, reduced, columns, dragging) {
            if (dragging) return@LaunchedEffect
            val distance = (start - scroll.firstVisibleItemIndex) * stride - scroll.firstVisibleItemScrollOffset
            if (reduced || abs(distance) > columns * stride) {
                scroll.scrollToItem(start)
            } else if (distance != 0) {
                scroll.animateScrollBy(distance.toFloat(), if (abs(distance) > stride) Motion.base() else Motion.fast())
            }
        }
        LazyRow(
            state = scroll,
            userScrollEnabled = false,
            contentPadding = PaddingValues(horizontal = gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.width(width).pointerInput(stride, columns) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        touch()
                        dragging = true
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        scroll.dispatchRawDelta(-amount)
                    },
                    onDragEnd = {
                        val nearest = scroll.firstVisibleItemIndex +
                            (scroll.firstVisibleItemScrollOffset.toFloat() / stride).roundToInt()
                        if (nearest != grid.firstVisible(columns)) onPan(nearest)
                        dragging = false
                    },
                    onDragCancel = { dragging = false },
                )
            },
        ) {
            items(HomeGrid.COLUMNS) { column ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(HomeGrid.ROWS) { row ->
                        GridCell(grid, HomeGrid.slot(column, row), widgets, edge, onCell)
                    }
                }
            }
        }
    }
}

@Composable
private fun GridCell(grid: HomeGrid, slot: Int, widgets: HomeWidgets, edge: Dp, onCell: (Int, Boolean) -> Unit) {
    val colors = Loft.colors
    val active = LocalHandsActive.current
    val tile = grid.at(slot)
    val focused = active && grid.cursor == slot
    val label = tile?.app?.label ?: tile?.game?.title ?: stringResource(R.string.home_grid_cell, slot + 1)
    LoftTile(
        focused = focused,
        onTap = { onCell(slot, false) },
        modifier = Modifier.size(edge).semantics { contentDescription = label },
        onLongPress = if (tile != null && !grid.moving) { { onCell(slot, true) } } else null,
        radius = Radius.md,
        hue = tile?.let { widgets.of(it).tint(it) },
        solid = false,
    ) {
        if (tile == null) {
            val lit = focused && LocalPadInUse.current
            Box(
                Modifier.fillMaxSize()
                    .then(if (lit) Modifier.background(colors.surfaceFocused) else Modifier)
                    .border(Size.hairline, colors.gridOutline, Shapes.md),
            )
        } else {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                widgets.of(tile).Art(tile, edge)
            }
            if (focused && grid.moving) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(Space.x1)
                        .size(Space.x8).background(colors.surfaceFocused, CircleShape),
                    Alignment.Center,
                ) {
                    LoftIcon(if (grid.swapping) R.drawable.ic_swap else R.drawable.ic_move, tint = colors.focusRing)
                }
            }
        }
    }
}
