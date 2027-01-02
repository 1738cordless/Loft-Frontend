package dev.cordless.loft.ui.screens.home.shelves

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.channel
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.rememberEntrance
import dev.cordless.loft.ui.components.softTop
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.screens.systems.step
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a tap does and what a tile contains. The shelves themselves know nothing about widgets. */
class ShelfActions(
    val onTap: (shelfId: String, tileId: String) -> Unit,
    val onLongPress: (shelfId: String, tileId: String) -> Unit,
    /** Where the focused tile is, so its menu can grow from it. */
    val onFocusPlaced: (LayoutCoordinates) -> Unit,
    val playing: (visible: List<Tile>) -> Set<String>,
    /** The colour a tile lends to the ring that answers its landing. */
    val hue: (Tile) -> Color?,
    /** True for a tile that is a plain card, with nothing pressed into it. */
    val isPlain: (Tile) -> Boolean,
    val content: @Composable (tile: Tile, box: TileBox, live: Boolean) -> Unit,
)

/** One tile or "Add" with everything needed to place it, flattened so a tile can cross shelves without being rebuilt. */
private class Standing(val key: String, val shelfId: String, val slot: Slot, val tile: Tile?, val place: Rect)

@Composable
fun ShelvesView(state: HomeState, actions: ShelfActions, live: Boolean, arrivingId: String?, modifier: Modifier = Modifier) {
    val isEntering = rememberEntrance(isWanted = arrivingId == null)
    BoxWithConstraints(modifier) {
        val room = maxHeight - pageFoot
        val metrics = remember(maxWidth, room) { ShelfMetrics(maxWidth.value, room.value) }
        SideEffect { state.onViewport(metrics) }
        if (!state.isLoaded) return@BoxWithConstraints

        val scroll = remember { ShelfScroll(state) }
        val scope = rememberCoroutineScope()
        val reduced = Loft.reduceMotion
        val touch = LocalOnTouch.current
        LaunchedEffect(state.scrollY, reduced) { scroll.glide(scroll.down, state.scrollY, reduced) }

        val shelves = state.shelves
        val standing by remember(state, metrics) { derivedStateOf { standingTiles(state, metrics) } }
        val visible = remember(standing) { standing.mapNotNull { it.tile } }
        val playing by remember(actions, visible) { derivedStateOf { actions.playing(visible) } }
        FocusArea(
            Modifier.fillMaxSize().softTop { scroll.down.value > 0.5f }.clipToBounds().dragShelves(scroll, metrics, scope, touch),
            active = LocalHandsActive.current,
        ) {
            shelves.forEachIndexed { index, shelf ->
                key(shelf.id) {
                    val target = state.scrollOf(shelf.id)
                    LaunchedEffect(target, reduced) { scroll.glide(scroll.along(shelf.id), target, reduced) }
                    ShelfFrame(
                        stringResource(state.layout.shelves[index].name.label),
                        isFocused = index == state.cursor.shelf,
                        top = metrics.shelfTop(shelves, index),
                        scroll,
                    )
                }
            }
            standing.forEach { item ->
                key(item.key) {
                    val held = state.heldId
                    StandingTile(
                        item.shelfId, item.slot, item.tile, item.place, metrics, scroll, actions,
                        isFocused = state.cursor.id == item.slot.id && state.focusedShelf?.id == item.shelfId,
                        isHeld = held == item.slot.id,
                        isAside = held != null && held != item.slot.id,
                        isLive = live && item.slot.id in playing,
                        isArriving = item.slot.id == arrivingId,
                        order = if (isEntering) entranceOf(item, state) else null,
                    )
                }
            }
        }
    }
}

/** Left to right along each shelf, one shelf after the other. */
private fun entranceOf(item: Standing, state: HomeState): Int {
    val shelf = state.shelves.indexOfFirst { it.id == item.shelfId }
    return shelf * 2 + ((item.slot.col - state.scrollOf(item.shelfId)).toInt().coerceAtLeast(0)) + item.slot.row
}

/** Everything on a shelf within a screen's width of view. The rest is not composed at all. */
private fun standingTiles(state: HomeState, metrics: ShelfMetrics): List<Standing> =
    state.shelves.flatMapIndexed { index, shelf ->
        val top = metrics.shelfTop(state.shelves, index)
        val from = state.scrollOf(shelf.id) - metrics.columnsInView
        val to = state.scrollOf(shelf.id) + metrics.columnsInView * 2
        shelf.slots.filter { (it.endCol > from && it.col < to) || it.id == state.heldId }.map { slot ->
            val isAdd = slot.id == ADD_TILE
            Standing(
                if (isAdd) "$ADD_TILE ${shelf.id}" else slot.id, shelf.id, slot,
                if (isAdd) null else state.layout.tile(slot.id), metrics.place(slot, top),
            )
        }
    }

/** The shelf's name above its tiles. */
@Composable
private fun ShelfFrame(name: String, isFocused: Boolean, top: Float, scroll: ShelfScroll) {
    val reduced = Loft.reduceMotion
    val y = remember { Animatable(top) }
    val spec = Motion.focus<Float>()
    LaunchedEffect(top, reduced) {
        if (y.value == top) return@LaunchedEffect
        if (reduced) y.snapTo(top) else y.animateTo(top, spec)
    }
    val colors = Loft.colors
    val tone by animateColorAsState(if (isFocused) colors.textPrimary else colors.textMuted, Motion.fast(), label = "shelf name")
    Box(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, (y.value - scroll.down.value).dp.roundToPx()) }
            .padding(horizontal = Size.marginHands),
    ) {
        LoftText(name, Loft.type.label, color = tone)
    }
}

@Composable
private fun StandingTile(
    shelfId: String,
    slot: Slot,
    tile: Tile?,
    place: Rect,
    metrics: ShelfMetrics,
    scroll: ShelfScroll,
    actions: ShelfActions,
    isFocused: Boolean,
    isHeld: Boolean,
    isAside: Boolean,
    isLive: Boolean,
    isArriving: Boolean,
    order: Int?,
) {
    val reduced = Loft.reduceMotion
    val stand = remember { Animatable(place, Rect.VectorConverter) }
    val shelf = remember { arrayOf(shelfId) }
    LaunchedEffect(place, shelfId, reduced) {
        if (shelf[0] != shelfId) {
            // Each shelf has its own scroll, so stepping across would jump by the difference.
            val jump = (scroll.along(shelfId).value - scroll.along(shelf[0]).value) * metrics.step
            shelf[0] = shelfId
            stand.snapTo(stand.value.translate(jump, 0f))
        }
        if (stand.value != place) {
            if (reduced) stand.snapTo(place) else stand.animateTo(place, Motion.focus())
        }
    }
    val aside by animateFloatAsState(
        if (isAside) Motion.EDIT_SCALE else if (isHeld) 1f + (Motion.HELD_SCALE - 1f) / maxOf(slot.size.cols, slot.size.rows) else 1f, Motion.base(), label = "aside",
    )
    val raised by animateFloatAsState(if (isHeld) 1f else 0f, Motion.base(), label = "raised")
    val appear = remember { Animatable(if (order != null || isArriving) 1f else 0f) }
    val single = LocalSingleScreen.current
    val drop = remember { Animatable(if (isArriving) 1f else 0f) }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (!isArriving) return@LaunchedEffect
        delay(if (single) Motion.BASE.toLong() else Motion.DROP.toLong())
        launch {
            delay(Motion.BASE.toLong())
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(Motion.REVEAL, easing = Motion.Decelerate))
        }
        drop.animateTo(0f, Motion.land())
    }
    val hue = tile?.let(actions.hue)
    val ring = Loft.colors.ringFor(hue)
    LaunchedEffect(Unit) { if (appear.value < 1f) appear.animateTo(1f, Motion.fast()) }

    // The cursor waits until there is something to hold.
    val isAway by remember { derivedStateOf { drop.value == 1f } }
    val focused = isFocused && !isAway && LocalHandsActive.current
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(isFocused) { if (isFocused) coords[0]?.let(actions.onFocusPlaced) }

    val radius = minOf(Radius.lg, metrics.corner.dp * Cut.corners)
    LoftTile(
        focused,
        onTap = { actions.onTap(shelfId, slot.id) },
        onLongPress = { actions.onLongPress(shelfId, slot.id) },
        radius = radius,
        well = tile == null || !actions.isPlain(tile),
        focusScale = metrics.focusScale(slot.size),
        hue = hue,
        solid = tile != null,
        modifier = Modifier
            .layout { measurable, _ ->
                val now = stand.value
                val width = now.width.coerceAtLeast(1f).dp.roundToPx()
                val height = now.height.coerceAtLeast(1f).dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) {
                    val along = scroll.along(shelf[0])
                    placeable.place(
                        (now.left - along.value * metrics.step).dp.toPx().roundToInt(),
                        (now.top - scroll.down.value).dp.toPx().roundToInt(),
                    )
                }
            }
            .onGloballyPositioned {
                coords[0] = it
                if (isFocused) actions.onFocusPlaced(it)
            }
            .graphicsLayer {
                scaleX = aside
                scaleY = aside
                alpha = if (drop.value == 1f) 0f else appear.value
                // From above the upper edge, as if it had just left the other screen.
                translationY = -drop.value * (place.bottom.dp.toPx() + Size.touch.toPx()) - raised * Space.x2.toPx()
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
            .domino(order),
    ) {
        AnimatedContent(
            slot.size, Modifier.fillMaxSize(),
            transitionSpec = { takeTurns() },
            contentAlignment = Alignment.TopStart,
            label = "tile size",
        ) { size ->
            // Laid out at its final size from the start: the tile's edges move, its content never stretches.
            val room = metrics.size(size)
            val box = TileBox(size, room.width.dp - Size.frame * 2, room.height.dp - Size.frame * 2, metrics.isCompact)
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(box.width, box.height)) {
                if (tile == null) AddTile(box, focused, radius) else actions.content(tile, box, isLive)
            }
        }
        if (isHeld) CornerMark(R.drawable.ic_move, Alignment.TopEnd)
    }
}

/** An open place at the end of the shelf: a faint block with a quiet plus until focus fills it. */
@Composable
private fun AddTile(box: TileBox, focused: Boolean, radius: Dp) {
    val colors = Loft.colors
    val fill by animateFloatAsState(if (focused) 1f else 0f, Motion.fast(), label = "add fill")
    val tone by animateColorAsState(if (focused) colors.focusRing else colors.textMuted, Motion.fast(), label = "add")
    Box(
        Modifier.fillMaxSize().channel(radius).drawBehind { drawRoundRect(colors.bgRaised, cornerRadius = CornerRadius(radius.toPx()), alpha = fill) },
        Alignment.Center,
    ) {
        if (box.size.cols == 1) {
            LoftIcon(R.drawable.ic_plus, size = Space.x8, tint = tone, description = stringResource(R.string.home_add))
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.x2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoftIcon(R.drawable.ic_plus, size = Size.iconMd, tint = tone)
                LoftText(stringResource(R.string.home_add), Loft.type.label, color = tone)
            }
        }
    }
}
