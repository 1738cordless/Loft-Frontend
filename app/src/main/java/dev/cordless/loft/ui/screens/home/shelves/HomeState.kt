package dev.cordless.loft.ui.screens.home.shelves

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import kotlin.math.abs

/**
 * The shelves, where focus is on them, and the tile being moved. Both screens draw this and neither
 * owns it. Every finished change is saved and can be undone.
 */
class HomeState(
    private val sizesOf: (Tile) -> List<TileSize>,
    private val save: (HomeLayout) -> Unit,
) {
    private class Holding(val tileId: String, val before: HomeLayout, val cursorBefore: Cursor) {
        val steps = ArrayDeque<HomeLayout>()
    }

    var layout by mutableStateOf(HomeLayout())
        private set
    val shelves: List<PackedShelf> by derivedStateOf { layout.shelves.map { ShelfPacker.pack(it, sizesOf) } }

    var cursor by mutableStateOf(Cursor(0, ADD_TILE))
        private set
    private var holding by mutableStateOf<Holding?>(null)
    private var history by mutableStateOf<List<HomeLayout>>(emptyList())

    private var metrics by mutableStateOf<ShelfMetrics?>(null)
    private val sideways = mutableStateMapOf<String, Float>()

    /** How far down the shelves are scrolled, in dp. */
    var scrollY by mutableFloatStateOf(0f)
        private set

    val isLoaded get() = layout.shelves.isNotEmpty()
    val canUndo get() = history.isNotEmpty()

    /** The tile being carried, while moving one. */
    val heldId: String? get() = holding?.tileId

    val focusedShelf: Shelf? get() = layout.shelves.getOrNull(cursor.shelf)

    /** Null on the "Add" tile. */
    val focusedTile: Tile? get() = layout.tile(cursor.id)

    /** How far along a shelf is scrolled, in columns. */
    fun scrollOf(shelfId: String): Float {
        val wanted = sideways[shelfId] ?: return 0f
        // A shelf that has lost a tile may be shorter than when it was last scrolled.
        return minOf(wanted, shelves.firstOrNull { it.id == shelfId }?.let(::furthest) ?: 0f)
    }

    fun load(saved: HomeLayout) {
        layout = saved
        focusFirst(0)
    }

    fun onViewport(size: ShelfMetrics) {
        if (size == metrics) return
        metrics = size
        follow()
    }

    fun move(direction: PadAction): Boolean {
        cursor = ShelfNavigator.step(shelves, cursor, direction, ::scrollAt) ?: return false
        follow()
        return true
    }

    fun focusOn(shelfId: String, id: String) {
        val shelf = layout.shelves.indexOfFirst { it.id == shelfId }
        val slot = shelves.getOrNull(shelf)?.slot(id) ?: return
        cursor = Cursor(shelf, id, slot.row)
        follow()
    }

    // Moving a tile

    fun pickUp(tileId: String): Boolean {
        val shelf = layout.shelfOf(tileId) ?: return false
        focusOn(shelf.id, tileId)
        holding = Holding(tileId, layout, cursor)
        return true
    }

    fun carry(direction: PadAction): Boolean {
        val held = holding ?: return false
        return step(held, layout.nudged(held.tileId, direction, sizesOf, ::scrollAt) ?: return false)
    }

    /** Goes to the next size the shelf has room for, round and round. */
    fun cycleSize(by: Int): Boolean {
        val held = holding ?: return false
        val tile = layout.tile(held.tileId) ?: return false
        val choices = sizesFor(tile)
        if (choices.size < 2) return false
        val next = choices[Math.floorMod(choices.indexOf(sizeOf(tile)) + by, choices.size)]
        return step(held, layout.withTile(tile.id) { it.copy(size = next) })
    }

    fun stepBack(): Boolean {
        val held = holding ?: return false
        layout = held.steps.removeLastOrNull() ?: return false
        followTile(held.tileId)
        return true
    }

    fun drop() {
        val held = holding ?: return
        holding = null
        if (layout != held.before) remember(held.before)
    }

    fun cancel() {
        val held = holding ?: return
        holding = null
        layout = held.before
        cursor = held.cursorBefore
        follow()
    }

    private fun step(held: Holding, next: HomeLayout): Boolean {
        held.steps += layout
        layout = next
        followTile(held.tileId)
        return true
    }

    // Finished changes

    /** The sizes [tile] can have on the shelf it stands on. */
    fun sizesFor(tile: Tile): List<TileSize> {
        val rows = layout.shelfOf(tile.id)?.rows ?: MAX_ROWS
        return sizesOf(tile).filter { it.rows <= rows }
    }

    /** The size [tile] is drawn at. */
    fun sizeOf(tile: Tile): TileSize = tile.size.fittedTo(layout.shelfOf(tile.id)?.rows ?: MAX_ROWS, sizesOf(tile))

    fun change(edit: (HomeLayout) -> HomeLayout) {
        val before = layout
        val after = edit(before)
        if (after == before) return
        settle(after)
        remember(before)
    }

    fun undo(): Boolean {
        val previous = history.lastOrNull() ?: return false
        history = history.dropLast(1)
        settle(previous)
        save(previous)
        return true
    }

    private fun remember(before: HomeLayout) {
        history = (history + before).takeLast(HISTORY)
        save(layout)
    }

    /** Shows [next], keeping focus on the same thing, or on its nearest neighbour when it is gone. */
    private fun settle(next: HomeLayout) {
        val shelfId = focusedShelf?.id
        val from = shelves.getOrNull(cursor.shelf)?.slot(cursor.id)
        val id = cursor.id
        val index = cursor.shelf
        layout = next
        if (next.tile(id) != null) return followTile(id)

        val shelf = next.shelves.indexOfFirst { it.id == shelfId }
        if (shelf < 0) return focusFirst(index.coerceAtMost(next.shelves.lastIndex))
        val slots = shelves[shelf].slots
        val nearest = if (id == ADD_TILE) shelves[shelf].slot(ADD_TILE) else null
        val landing = nearest ?: slots.minBy { slot -> from?.let { abs(slot.middle - it.middle) } ?: 0f }
        cursor = Cursor(shelf, landing.id, landing.row)
        follow()
    }

    private fun focusFirst(shelf: Int) {
        val first = shelves.getOrNull(shelf)?.slots?.minWithOrNull(compareBy({ it.col }, { it.row })) ?: return
        cursor = Cursor(shelf, first.id, first.row)
        follow()
    }

    private fun followTile(id: String) = layout.shelfOf(id)?.let { focusOn(it.id, id) } ?: Unit

    // Scrolling

    fun scrollSideways(shelfId: String, to: Float) {
        val shelf = shelves.firstOrNull { it.id == shelfId } ?: return
        sideways[shelfId] = to.coerceIn(0f, furthest(shelf))
    }

    fun scrollDown(to: Float) {
        scrollY = to.coerceIn(0f, lowest)
    }

    fun furthest(shelf: PackedShelf): Float = (shelf.columns - (metrics?.columnsInView ?: 0f)).coerceAtLeast(0f)
    val lowest: Float get() = metrics?.let { (it.contentHeight(shelves) - it.height).coerceAtLeast(0f) } ?: 0f

    private fun scrollAt(shelf: Int): Float = shelves.getOrNull(shelf)?.let { scrollOf(it.id) } ?: 0f

    /** Scrolls so the focused tile has a column of margin and its whole shelf is in view. */
    private fun follow() {
        val metrics = metrics ?: return
        val shelf = shelves.getOrNull(cursor.shelf) ?: return
        val slot = shelf.slot(cursor.id) ?: return
        sideways[shelf.id] = keepInView(
            scrollOf(shelf.id), slot.col.toFloat(), slot.endCol.toFloat(), shelf.columns.toFloat(), metrics.columnsInView, margin = 1f,
        )
        val top = metrics.shelfTop(shelves, cursor.shelf)
        scrollY = keepInView(
            scrollY, top, top + metrics.shelfHeight(shelf.rows), metrics.contentHeight(shelves), metrics.height, metrics.between,
        )
    }

    private companion object {
        const val HISTORY = 30
    }
}
