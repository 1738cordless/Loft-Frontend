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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.onTap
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
    onPage: (Int) -> Unit,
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
                (constraints.maxHeight - Size.touch.roundToPx() - clearance.roundToPx() - gapPx * (HomeGrid.ROWS - 1)) / HomeGrid.ROWS,
            ).coerceAtLeast(Size.iconMd.roundToPx())
        }
        val stride = sidePx + gapPx
        val edge = with(density) { sidePx.toDp() }
        val width = with(density) { (columns * stride + gapPx).toDp() }
        LaunchedEffect(start, stride, reduced, columns) {
            val distance = (start - scroll.firstVisibleItemIndex) * stride - scroll.firstVisibleItemScrollOffset
            if (reduced || abs(distance) >= columns * stride) {
                scroll.scrollToItem(start)
            } else if (distance != 0) {
                scroll.animateScrollBy(distance.toFloat(), Motion.fast())
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = clearance)) {
            PageStrip(grid.page, onPage)
            LazyRow(
                state = scroll,
                userScrollEnabled = false,
                contentPadding = PaddingValues(horizontal = gap),
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.width(width).pointerInput(stride, columns) {
                    var first = 0
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            touch()
                            first = grid.firstVisible(columns)
                            distance = 0f
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            distance -= amount
                            val next = (first + (distance / stride).roundToInt()).coerceIn(0, HomeGrid.COLUMNS - columns)
                            if (next != grid.firstVisible(columns)) onPan(next)
                        },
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
}

@Composable
private fun GridCell(grid: HomeGrid, slot: Int, widgets: HomeWidgets, edge: Dp, onCell: (Int, Boolean) -> Unit) {
    val colors = Loft.colors
    val active = LocalHandsActive.current
    val tile = grid.at(slot)
    val focused = active && grid.cursor == slot
    val label = tile?.app?.label ?: stringResource(R.string.home_grid_cell, slot + 1)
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
                Alignment.Center,
            ) {
                if (lit) LoftIcon(R.drawable.ic_plus, size = Size.iconMd, tint = colors.focusRing)
            }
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

/** Full touch targets stay in place as the selected segment expands around the page number. */
@Composable
private fun PageStrip(current: Int, onPage: (Int) -> Unit) {
    val colors = Loft.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Size.touch).onTap { onPage(current - 1) }, Alignment.Center) {
            Glyph(PadButton.L2, color = if (current == 0) colors.line else colors.textSecondary)
        }
        repeat(HomeGrid.PAGES) { page ->
            val here = current == page
            val label = stringResource(R.string.home_grid_page, page + 1, HomeGrid.PAGES)
            Box(
                Modifier.size(Size.touch).semantics { contentDescription = label; selected = here }.onTap { onPage(page) },
                Alignment.Center,
            ) {
                if (here) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.x1)) {
                        Box(Modifier.size(Space.x3, Size.pill).background(colors.focusRing, CircleShape))
                        LoftText((page + 1).toString(), Loft.type.label)
                        Box(Modifier.size(Space.x3, Size.pill).background(colors.focusRing, CircleShape))
                    }
                } else {
                    Box(Modifier.size(Space.x8, Size.pill).background(colors.gridOutline, CircleShape))
                }
            }
        }
        Box(Modifier.size(Size.touch).onTap { onPage(current + 1) }, Alignment.Center) {
            Glyph(PadButton.R2, color = if (current == HomeGrid.PAGES - 1) colors.line else colors.textSecondary)
        }
    }
}
