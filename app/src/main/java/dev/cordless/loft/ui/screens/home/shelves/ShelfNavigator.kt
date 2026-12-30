package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.core.input.PadAction
import kotlin.math.abs

/**
 * Where focus is. [lane] is the row the player is travelling along, so passing a tall tile does not
 * change it. [aim] is the on-screen column a vertical move started from, so going down and back up
 * returns to the same place.
 */
data class Cursor(val shelf: Int, val id: String, val lane: Int = 0, val aim: Float? = null)

/** Moves focus by geometry. Knows nothing about widgets, pixels or Compose. */
object ShelfNavigator {
    /** The next place to be, or null at an edge. [scrollOf] is how many columns a shelf is scrolled by. */
    fun step(shelves: List<PackedShelf>, from: Cursor, direction: PadAction, scrollOf: (Int) -> Float): Cursor? {
        val shelf = shelves.getOrNull(from.shelf) ?: return null
        val here = shelf.slot(from.id) ?: return null
        return when (direction) {
            PadAction.Left -> beside(shelf, here, from, toRight = false)
            PadAction.Right -> beside(shelf, here, from, toRight = true)
            PadAction.Up -> vertical(shelves, from, here, up = true, scrollOf)
            PadAction.Down -> vertical(shelves, from, here, up = false, scrollOf)
            else -> null
        }
    }

    private fun beside(shelf: PackedShelf, here: Slot, from: Cursor, toRight: Boolean): Cursor? {
        val beyond = shelf.slots.filter { if (toRight) it.col >= here.endCol else it.endCol <= here.col }
        // Nearest first, so a lone tile is never jumped over; the lane only settles ties.
        val next = beyond.minWithOrNull(
            compareBy({ if (toRight) it.col else -it.endCol }, { if (from.lane in it.row until it.endRow) 0 else 1 }),
        ) ?: return null
        val lane = if (from.lane in next.row until next.endRow) from.lane else next.row
        return Cursor(from.shelf, next.id, lane)
    }

    private fun vertical(shelves: List<PackedShelf>, from: Cursor, here: Slot, up: Boolean, scrollOf: (Int) -> Float): Cursor? {
        val aim = from.aim ?: (here.middle - scrollOf(from.shelf))
        val shelf = shelves[from.shelf]
        val within = shelf.slots.filter {
            it.overlapsColumnsOf(here) && if (up) it.endRow <= here.row else it.row >= here.endRow
        }
        nearest(within, aim + scrollOf(from.shelf))?.let { return Cursor(from.shelf, it.id, it.row, aim) }

        val next = from.shelf + if (up) -1 else 1
        val target = shelves.getOrNull(next) ?: return null
        val open = target.slots.filter { if (up) target.isOpenBelow(it) else target.isOpenAbove(it) }
        val landing = nearest(open, aim + scrollOf(next)) ?: return null
        return Cursor(next, landing.id, if (up) landing.endRow - 1 else landing.row, aim)
    }

    private fun nearest(slots: List<Slot>, column: Float): Slot? = slots.minWithOrNull(
        compareBy(
            { maxOf(it.col - column, column - it.endCol, 0f) },
            { abs(it.middle - column) },
        ),
    )
}

/**
 * The scroll offset that keeps [start]..[end] in view with [margin] either side, moving as little as
 * possible from [offset] and never past the ends.
 */
fun keepInView(offset: Float, start: Float, end: Float, total: Float, view: Float, margin: Float): Float {
    if (total <= view) return 0f
    val spare = view - (end - start)
    if (spare <= 0f) return start.coerceIn(0f, total - view)
    val room = minOf(margin, spare / 2)
    return offset.coerceIn(end + room - view, maxOf(start - room, end + room - view)).coerceIn(0f, total - view)
}
