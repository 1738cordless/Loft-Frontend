package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.zIndex
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.channel
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt

private const val POP_FROM = 0.6f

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
    // Where each pin was drawn last, so one that changes place can be seen going there.
    val stood = remember { HashMap<String, Int>() }
    val carrying = animateFloatAsState(if (grid.moving) 1f else 0f, Motion.base(), label = "carrying")
    DisposableEffect(grid) { onDispose(grid::settled) }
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
                // Whatever has focus is drawn over its neighbours, also on its way from one to the next.
                Column(Modifier.zIndex(if (grid.column == column) 1f else 0f), Arrangement.spacedBy(gap)) {
                    repeat(HomeGrid.ROWS) { row ->
                        val slot = HomeGrid.slot(column, row)
                        Box(Modifier.zIndex(if (grid.cursor == slot) 1f else 0f).size(edge)) {
                            EmptyCell(grid, slot, edge, { carrying.value }, onCell)
                            grid.at(slot)?.let { tile ->
                                val way = stood[tile.id]?.takeIf { it != slot }?.let { grid.travel(it, slot, columns) }
                                SideEffect { stood[tile.id] = slot }
                                PinnedTile(grid, slot, tile, widgets, edge, way?.let { it * stride.toFloat() }, { carrying.value }, onCell)
                            }
                            grid.removed?.takeIf { it.first == slot }?.let { (_, tile) -> LeavingTile(tile, widgets, edge, grid::settled) }
                        }
                    }
                }
            }
        }
    }
}

/** The corner of a tile. On a small one it stops before the tile turns into a disc. */
private fun cornerOf(edge: Dp): Dp = minOf(Radius.md, edge * 0.34f)

/** What is left of a place for the picture, inside the frame of its tile. */
private fun boxFor(edge: Dp) = (edge - Size.frame * 2).let { TileBox(TileSize.Small, it, it, isCompact = false) }

/** One pin. It slides to a new place, grows into an empty one, and steps back while another is being carried. */
@Composable
private fun PinnedTile(
    grid: HomeGrid, slot: Int, tile: Tile, widgets: HomeWidgets, edge: Dp, cameFrom: Offset?, carrying: () -> Float, onCell: (Int, Boolean) -> Unit,
) {
    val reduced = Loft.reduceMotion
    val focused = LocalHandsActive.current && grid.cursor == slot
    val widget = widgets.of(tile)
    val label = tile.app?.label ?: tile.game?.title.orEmpty()
    val away = remember(tile.id) { Animatable(cameFrom?.takeUnless { reduced } ?: Offset.Zero, Offset.VectorConverter) }
    val size = remember(tile.id) { Animatable(if (grid.added == tile.id && !reduced) POP_FROM else 1f) }
    LaunchedEffect(tile.id) { away.animateTo(Offset.Zero, Motion.focus()) }
    LaunchedEffect(tile.id) {
        if (size.value < 1f) size.animateTo(1f, Motion.land())
        if (grid.added == tile.id) grid.settled()
    }
    val held = focused && grid.moving
    LoftTile(
        focused = focused,
        onTap = { onCell(slot, false) },
        modifier = Modifier
            .size(edge)
            .graphicsLayer {
                translationX = away.value.x
                translationY = away.value.y
                val aside = if (held) 1f else 1f - (1f - Motion.EDIT_SCALE) * carrying()
                scaleX = size.value * aside
                scaleY = size.value * aside
                alpha = ((size.value - POP_FROM) / (1f - POP_FROM)).coerceIn(0f, 1f)
            }
            .semantics { contentDescription = label },
        onLongPress = if (!grid.moving) { { onCell(slot, true) } } else null,
        radius = cornerOf(edge),
        hue = widget.tint(tile),
    ) {
        widget.Content(tile, boxFor(edge), live = false)
        if (held) {
            CornerMark(if (grid.swapping) R.drawable.ic_swap else R.drawable.ic_move, Alignment.BottomEnd)
        }
    }
}

/** What was taken off shrinks away from where it stood. */
@Composable
private fun LeavingTile(tile: Tile, widgets: HomeWidgets, edge: Dp, onGone: () -> Unit) {
    val left = remember(tile.id) { Animatable(1f) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(tile.id) {
        if (!reduced) left.animateTo(0f, Motion.exit())
        onGone()
    }
    Box(
        Modifier.size(edge).graphicsLayer {
            val s = POP_FROM + (1f - POP_FROM) * left.value
            scaleX = s
            scaleY = s
            alpha = left.value
        }.piece(cornerOf(edge)),
    ) { Well(cornerOf(edge), Size.frame) { widgets.of(tile).Content(tile, boxFor(edge), live = false) } }
}

/**
 * A space with nothing in it: a shallow well, waiting for a tile. It opens up into a clear
 * place while something is being carried, and shows a quiet plus when it has focus.
 */
@Composable
private fun EmptyCell(grid: HomeGrid, slot: Int, edge: Dp, carrying: () -> Float, onCell: (Int, Boolean) -> Unit) {
    val colors = Loft.colors
    val isEmpty = grid.at(slot) == null
    val focused = isEmpty && LocalHandsActive.current && grid.cursor == slot
    val lit = focused && LocalPadInUse.current
    val shown = animateFloatAsState(if (lit) 1f else 0f, Motion.fast(), label = "empty space")
    val label = stringResource(R.string.home_grid_cell, slot + 1)
    val face = colors.bgRaised
    val line = colors.gridOutline
    val mark = colors.textMuted
    if (!isEmpty) return
    val radius = cornerOf(edge)
    LoftTile(
        focused = focused, onTap = { onCell(slot, false) }, radius = radius, solid = false,
        modifier = Modifier.fillMaxSize().semantics { contentDescription = label },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (colors.isLight) 0.5f else 0.42f }.channel(radius))
        Box(
            Modifier.fillMaxSize().drawBehind {
                val open = carrying()
                val on = shown.value
                val corner = CornerRadius(radius.toPx())
                val fill = maxOf(on, open * 0.4f)
                if (fill > 0f) drawRoundRect(face, cornerRadius = corner, alpha = fill * 0.8f)
                if (open > 0f) {
                    val width = Size.edge.toPx()
                    drawRoundRect(
                        line, Offset(width / 2, width / 2), androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
                        corner, Stroke(width), alpha = open,
                    )
                }
            },
            Alignment.Center,
        ) {
            if (lit && !grid.moving) {
                LoftIcon(R.drawable.ic_plus, Modifier.graphicsLayer { alpha = shown.value }, Space.x8, mark)
            }
        }
    }
}
