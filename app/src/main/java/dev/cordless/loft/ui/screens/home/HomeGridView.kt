package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.CursorFill
import dev.cordless.loft.ui.components.LocalCursorFill
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.channel
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.shell.LocalBarsHere
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.LocalEmptyCells
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val POP_FROM = 0.6f

/** What the view of the grid needs besides the grid itself. */
internal class GridLook(
    val widgets: HomeWidgets,
    /** The tile on its way down from the stage, if there is one. */
    val arrivingId: String?,
    /** May anything move, and the ids of the pictures that do. */
    val live: Boolean,
    val playing: Set<String>,
)

/** One row and one column in whole pixels, so everything stands exactly where its neighbours leave off. */
private class GridMetrics(val side: Int, val gap: Int) {
    val stride = side + gap
    fun length(cells: Int) = side * cells + gap * (cells - 1)
    fun place(slot: Int, size: TileSize) = Rect(
        Offset((HomeGrid.columnOf(slot) * stride).toFloat(), (HomeGrid.rowOf(slot) * stride).toFloat()),
        androidx.compose.ui.geometry.Size(length(size.cols).toFloat(), length(size.rows).toFloat()),
    )
}

@Composable
internal fun HomeGridView(
    grid: HomeGrid,
    look: GridLook,
    columns: Int,
    isContinuous: Boolean,
    onCell: (slot: Int, hold: Boolean) -> Unit,
    onPan: (slot: Int) -> Unit,
) {
    val single = LocalBarsHere.current
    val gap = if (single) Size.gap else Space.x4
    val clearance = if (single) Space.x1 else Space.x3
    val reduced = Loft.reduceMotion
    val touch = LocalOnTouch.current
    var slid by remember(grid, columns) { mutableIntStateOf(grid.firstVisible(columns)) }
    val start = remember(grid, columns, isContinuous) {
        derivedStateOf { if (isContinuous) grid.slideFrom(slid, columns) else grid.firstVisible(columns) }
    }.value
    SideEffect { slid = start }
    val carrying = animateFloatAsState(if (grid.moving) 1f else 0f, Motion.base(), label = "carrying")
    DisposableEffect(grid) { onDispose(grid::settled) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val metrics = remember(constraints, density, columns, gap, clearance) {
            with(density) {
                val gapPx = gap.roundToPx()
                GridMetrics(
                    minOf(
                        (constraints.maxWidth - Size.marginHands.roundToPx() * 2 - gapPx * (columns - 1)) / columns,
                        (constraints.maxHeight - clearance.roundToPx() * 2 - gapPx * (HomeGrid.ROWS - 1)) / HomeGrid.ROWS,
                    ).coerceAtLeast(Size.iconMd.roundToPx()),
                    gapPx,
                )
            }
        }
        val scroll = remember(columns, metrics.stride) { Animatable((start * metrics.stride).toFloat()) }
        val scope = rememberCoroutineScope()
        var dragging by remember(columns, metrics.stride) { mutableStateOf(false) }
        // Where a finger holds Home. Kept apart from the slide, which a late movement of the finger would stop half way.
        var pulled by remember(columns, metrics.stride) { mutableFloatStateOf(0f) }
        val along = { if (dragging) pulled else scroll.value }
        LaunchedEffect(start, scroll, reduced, dragging) {
            if (dragging) return@LaunchedEffect
            val to = (start * metrics.stride).toFloat()
            if (scroll.value == to) return@LaunchedEffect
            if (reduced) scroll.snapTo(to) else scroll.animateTo(to, Motion.focus())
        }
        // Only what is near is composed. Reading it this way redraws when a column comes in, not on every frame.
        val from by remember(scroll) { derivedStateOf { (along() / metrics.stride).toInt() - 1 } }
        val near = from.coerceAtLeast(0)..(from + columns + 2).coerceAtMost(HomeGrid.COLUMNS - 1)
        val high = with(density) { metrics.length(HomeGrid.ROWS).toDp() }
        Box(
            Modifier.fillMaxWidth().height(high).pointerInput(metrics.stride, columns, isContinuous) {
                var began = 0f
                fun letGo() {
                    scope.launch {
                        scroll.snapTo(pulled)
                        dragging = false
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        touch()
                        began = along()
                        pulled = began
                        dragging = true
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        pulled = (pulled - amount).coerceIn(0f, (grid.lastFirst(columns) * metrics.stride).toFloat())
                    },
                    onDragEnd = {
                        if (isContinuous) {
                            slid = (pulled / metrics.stride).roundToInt().coerceIn(0, grid.lastFirst(columns))
                            onPan(grid.slideTarget(slid, columns))
                            letGo()
                            return@detectHorizontalDragGestures
                        }
                        val now = grid.firstVisible(columns)
                        val went = (pulled - began) / metrics.stride
                        val nearest = if (abs(went) < TURNS_AFTER) now else if (went > 0) now + columns else now - columns
                        val target = nearest.coerceIn(0, grid.lastFirst(columns))
                        if (target != now) onPan(grid.panTarget(target, columns))
                        letGo()
                    },
                    onDragCancel = { letGo() },
                )
            },
        ) {
            Box(
                Modifier.fillMaxSize().layout { measurable, constraints ->
                    val placed = measurable.measure(constraints)
                    layout(placed.width, placed.height) {
                        val free = constraints.maxWidth - metrics.length(columns)
                        // A wide screen is filled from the left edge on, where the eye begins.
                        placed.place((if (columns > HomeGrid.SECTION) minOf(Size.marginHands.roundToPx(), free / 2) else free / 2) - along().roundToInt(), 0)
                    }
                },
            ) {
                CompositionLocalProvider(LocalCursorFill provides emptyHighlight(grid.moving)) {
                    for (column in near) for (row in 0 until HomeGrid.ROWS) {
                        val slot = HomeGrid.slot(column, row)
                        if (!grid.isFree(slot)) continue
                        key(slot) { EmptyCell(grid, slot, metrics, { carrying.value }, onCell) }
                    }
                }
                for ((slot, tile) in grid.shown) {
                    val first = HomeGrid.columnOf(slot)
                    if (first + tile.size.cols - 1 < near.first || first > near.last) {
                        if (tile.id != grid.heldId) continue
                    }
                    key(tile.id) { PinnedTile(grid, slot, tile, look, metrics, { carrying.value }, onCell) }
                }
                grid.removed?.let { (slot, tile) -> key("left " + tile.id) { LeavingTile(slot, tile, look.widgets, metrics, grid::settled) } }
            }
        }
    }
}

/** How much of a cell a finger has to move before the page turns. */
private const val TURNS_AFTER = 0.5f

/** The corner of a tile. On a small one it stops before the tile turns into a disc. */
private fun cornerOf(edge: Dp): Dp = minOf(Radius.md, edge * 0.34f)

private fun Modifier.standsAt(place: () -> Rect): Modifier = layout { measurable, _ ->
    val now = place()
    val placed = measurable.measure(Constraints.fixed(now.width.roundToInt().coerceAtLeast(1), now.height.roundToInt().coerceAtLeast(1)))
    layout(placed.width, placed.height) { placed.place(now.left.roundToInt(), now.top.roundToInt()) }
}

/** What is left of a place for the picture, inside the frame of its tile. */
@Composable
private fun boxFor(size: TileSize, metrics: GridMetrics): TileBox = with(LocalDensity.current) {
    TileBox(
        size, metrics.length(size.cols).toDp() - Size.frame * 2, metrics.length(size.rows).toDp() - Size.frame * 2,
        isCompact = metrics.side.toDp() < CompactBelow,
    )
}

private val CompactBelow = 80.dp

/** Moving across a wide pin keeps the same anchor. Only the two cells exchanging focus need to redraw. */
@Composable
private fun cellFocused(grid: HomeGrid, slot: Int): Boolean {
    val selected by remember(grid, slot) { derivedStateOf { grid.place == slot } }
    return LocalHandsActive.current && selected
}

/**
 * One pin. It slides to a new place, stretches to a new size, grows into an empty one, and steps back while
 * another is being carried. A new one falls in from the other screen.
 */
@Composable
private fun PinnedTile(
    grid: HomeGrid, slot: Int, tile: Tile, look: GridLook, metrics: GridMetrics, carrying: () -> Float, onCell: (Int, Boolean) -> Unit,
) {
    val reduced = Loft.reduceMotion
    val focused = cellFocused(grid, slot)
    val widget = look.widgets.of(tile)
    val label = tile.app?.label ?: tile.game?.title ?: widget.name(tile).get()
    val place = metrics.place(slot, tile.size)
    val stand = remember(metrics.stride) { Animatable(place, Rect.VectorConverter) }
    LaunchedEffect(place, stand, reduced) {
        if (stand.value != place) {
            if (reduced) stand.snapTo(place) else stand.animateTo(place, Motion.focus())
        }
    }
    val isArriving = look.arrivingId == tile.id && !reduced
    val grown = remember { Animatable(if (grid.added == tile.id && !reduced && !isArriving) POP_FROM else 1f) }
    val drop = remember { Animatable(if (isArriving) 1f else 0f) }
    val pulse = remember { Animatable(1f) }
    val single = LocalSingleScreen.current
    LaunchedEffect(Unit) {
        if (grown.value < 1f) grown.animateTo(1f, Motion.land())
        if (isArriving) {
            delay(if (single) Motion.BASE.toLong() else Motion.DROP.toLong())
            launch {
                delay(Motion.BASE.toLong())
                pulse.snapTo(0f)
                pulse.animateTo(1f, tween(Motion.REVEAL, easing = Motion.Decelerate))
            }
            drop.animateTo(0f, Motion.land())
        }
        if (grid.added == tile.id) grid.settled()
    }
    val held = grid.heldId == tile.id
    // The cursor waits until there is something to hold.
    val isAway by remember { derivedStateOf { drop.value == 1f } }
    val dropping by remember { derivedStateOf { drop.value > 0f } }
    val edge = with(LocalDensity.current) { metrics.side.toDp() }
    val radius = cornerOf(edge)
    val hue = widget.tint(tile)
    val ring = Loft.colors.ringFor(hue)
    LoftTile(
        focused = focused && !isAway,
        onTap = { onCell(slot, false) },
        modifier = Modifier
            .zIndex(if (held || dropping) 2f else if (focused) 1f else 0f)
            .standsAt { stand.value }
            .graphicsLayer {
                val aside = if (held) 1f + (Motion.HELD_SCALE - 1f) * carrying() / maxOf(tile.size.cols, tile.size.rows) else 1f - (1f - Motion.EDIT_SCALE) * carrying()
                scaleX = grown.value * aside
                scaleY = grown.value * aside
                alpha = if (drop.value == 1f) 0f else ((grown.value - POP_FROM) / (1f - POP_FROM)).coerceIn(0f, 1f)
                // From above the upper edge, as if it had just left the other screen.
                translationY = -drop.value * (place.bottom + Size.touch.toPx()) - if (held) Space.x2.toPx() * carrying() else 0f
            }
            .drawBehind {
                val p = pulse.value
                if (p >= 1f) return@drawBehind
                val out = Space.x6.toPx() * p
                drawRoundRect(
                    ring, Offset(-out, -out), androidx.compose.ui.geometry.Size(size.width + out * 2, size.height + out * 2),
                    CornerRadius(radius.toPx() + out), Stroke(Size.focusStroke.toPx()), alpha = 1f - p,
                )
            }
            .semantics { contentDescription = label },
        onLongPress = if (!grid.moving) { { onCell(slot, true) } } else null,
        radius = radius,
        // A wide tile grows by the same few dp as a small one, not the same share.
        focusScale = 1f + (Motion.FOCUS_SCALE - 1f) / maxOf(tile.size.cols, tile.size.rows),
        hue = hue,
        well = !widget.isPlain(tile),
    ) {
        AnimatedContent(tile.size, Modifier.fillMaxSize(), transitionSpec = { takeTurns() }, contentAlignment = Alignment.TopStart, label = "tile size") { size ->
            // Laid out at its final size from the start: the tile's edges move, its content never stretches.
            val box = boxFor(size, metrics)
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(box.width, box.height)) {
                widget.Content(tile, box, live = look.live && (tile.picture == null || tile.id in look.playing))
            }
        }
        if (held) CornerMark(if (grid.directSwap) R.drawable.ic_swap else R.drawable.ic_move, Alignment.BottomEnd)
        else if (grid.moving && tile in grid.displaced) CornerMark(R.drawable.ic_move, Alignment.BottomEnd, size = Size.iconSm)
    }
}

/** What was taken off shrinks away from where it stood. */
@Composable
private fun LeavingTile(slot: Int, tile: Tile, widgets: HomeWidgets, metrics: GridMetrics, onGone: () -> Unit) {
    val left = remember { Animatable(1f) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(Unit) {
        if (!reduced) left.animateTo(0f, Motion.exit())
        onGone()
    }
    val radius = cornerOf(with(LocalDensity.current) { metrics.side.toDp() })
    Box(
        Modifier.standsAt { metrics.place(slot, tile.size) }.graphicsLayer {
            val s = POP_FROM + (1f - POP_FROM) * left.value
            scaleX = s
            scaleY = s
            alpha = left.value
        }.piece(radius),
    ) { Well(radius, Size.frame) { widgets.of(tile).Content(tile, boxFor(tile.size, metrics), live = false) } }
}

/** The fill and plus share the outline's exact bounds, even mid-scroll or on a reversal. */
@Composable
private fun emptyHighlight(moving: Boolean): CursorFill {
    val face = Loft.colors.bgRaised
    val mark = Loft.colors.textMuted
    val plus = painterResource(R.drawable.ic_plus)
    return remember(face, mark, plus, moving) {
        val tint = ColorFilter.tint(mark)
        val paint: CursorFill = { bounds, radius, opacity ->
            if (opacity > 0f) {
                drawRoundRect(face, bounds.topLeft, bounds.size, CornerRadius(radius), alpha = opacity * 0.8f)
                if (!moving) {
                    val side = minOf(Space.x8.toPx(), bounds.minDimension)
                    translate(bounds.center.x - side / 2, bounds.center.y - side / 2) {
                        with(plus) { draw(androidx.compose.ui.geometry.Size(side, side), opacity, tint) }
                    }
                }
            }
        }
        paint
    }
}

/** The stationary wells remain available as drop targets even when normally hidden. */
@Composable
private fun EmptyCell(grid: HomeGrid, slot: Int, metrics: GridMetrics, carrying: () -> Float, onCell: (Int, Boolean) -> Unit) {
    val colors = Loft.colors
    val focused = cellFocused(grid, slot)
    val visible = LocalEmptyCells.current
    val label = stringResource(R.string.home_grid_cell, slot + 1)
    val face = colors.bgRaised
    val line = colors.gridOutline
    val radius = cornerOf(with(LocalDensity.current) { metrics.side.toDp() })
    LoftTile(
        focused = focused, onTap = { onCell(slot, false) }, radius = radius, solid = false,
        modifier = Modifier.standsAt { metrics.place(slot, TileSize.Small) }.semantics { contentDescription = label },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (if (colors.isLight) 0.5f else 0.42f) * (if (visible) 1f else carrying()) }.channel(radius))
        Box(
            Modifier.fillMaxSize().drawBehind {
                val open = if (visible) 1f else carrying()
                val corner = CornerRadius(radius.toPx())
                if (open > 0f) {
                    drawRoundRect(face, cornerRadius = corner, alpha = open * 0.32f)
                    val width = Size.edge.toPx()
                    drawRoundRect(
                        line, Offset(width / 2, width / 2), androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
                        corner, Stroke(width), alpha = open,
                    )
                }
            },
        )
    }
}
