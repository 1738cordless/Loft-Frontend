package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.core.input.PadAction
import kotlin.math.abs

/** Every change to the layout, as plain functions from one layout to the next. */

fun HomeLayout.withTile(id: String, change: (Tile) -> Tile): HomeLayout =
    copy(shelves = shelves.map { shelf -> shelf.copy(tiles = shelf.tiles.map { if (it.id == id) change(it) else it }) })

fun HomeLayout.withoutTile(id: String): HomeLayout =
    copy(shelves = shelves.map { shelf -> shelf.copy(tiles = shelf.tiles.filter { it.id != id }) })

fun HomeLayout.withShelf(id: String, change: (Shelf) -> Shelf): HomeLayout =
    copy(shelves = shelves.map { if (it.id == id) change(it) else it })

fun HomeLayout.withNewTile(shelfId: String, tile: Tile): HomeLayout = 
    withShelf(shelfId) { it.copy(rows = maxOf(it.rows, tile.size.rows), tiles = it.tiles + tile) }

fun HomeLayout.withNewShelfAfter(id: String, shelf: Shelf): HomeLayout {
    val at = shelves.indexOfFirst { it.id == id } + 1
    return copy(shelves = shelves.toMutableList().apply { add(at, shelf) })
}

/** The last shelf cannot be removed: Home always has somewhere to put things. */
fun HomeLayout.withoutShelf(id: String): HomeLayout =
    if (shelves.size == 1) this else copy(shelves = shelves.filter { it.id != id })

fun HomeLayout.withShelfMoved(id: String, by: Int): HomeLayout {
    val from = shelves.indexOfFirst { it.id == id }
    val to = from + by
    if (from < 0 || to !in shelves.indices) return this
    return copy(shelves = shelves.toMutableList().apply { add(to, removeAt(from)) })
}

private fun HomeLayout.withTileAt(tile: Tile, shelfIndex: Int, index: Int): HomeLayout {
    val without = withoutTile(tile.id)
    return without.withShelf(shelves[shelfIndex].id) { it.copy(tiles = it.tiles.toMutableList().apply { add(index, tile) }) }
}

/**
 * Carries the tile [id] one step. Order decides where tiles stand, so this tries every place in the
 * order and takes the one that puts the tile nearest in [direction]. Null at an edge.
 */
fun HomeLayout.nudged(
    id: String,
    direction: PadAction,
    sizesOf: (Tile) -> List<TileSize>,
    scrollOf: (Int) -> Float = { 0f },
): HomeLayout? {
    val tile = tile(id) ?: return null
    val at = shelves.indexOfFirst { shelf -> shelf.tiles.any { it.id == id } }
    val here = ShelfPacker.pack(shelves[at], sizesOf).slot(id) ?: return null

    fun placesOn(shelfIndex: Int): List<Pair<HomeLayout, Slot>> {
        val others = shelves[shelfIndex].tiles.count { it.id != id }
        return (0..others).map { index ->
            val layout = withTileAt(tile, shelfIndex, index)
            layout to ShelfPacker.pack(layout.shelves[shelfIndex], sizesOf).slot(id)!!
        }
    }

    if (direction == PadAction.Left || direction == PadAction.Right) {
        val way = if (direction == PadAction.Right) 1 else -1
        return placesOn(at)
            .filter { (_, slot) -> (slot.col - here.col) * way > 0 }
            .minWithOrNull(compareBy({ (_, slot) -> abs(slot.col - here.col) }, { (_, slot) -> abs(slot.row - here.row) }))
            ?.first
    }

    val way = if (direction == PadAction.Down) 1 else -1
    val within = placesOn(at)
        .filter { (_, slot) -> (slot.row - here.row) * way > 0 && abs(slot.col - here.col) <= 1 }
        .minByOrNull { (_, slot) -> abs(slot.col - here.col) }
    if (within != null) return within.first

    val next = at + way
    if (next !in shelves.indices) return null
    val column = here.middle - scrollOf(at) + scrollOf(next)
    return placesOn(next)
        .minWithOrNull(compareBy({ (_, slot) -> abs(slot.middle - column) }, { (_, slot) -> slot.row * way }))
        ?.first
}
