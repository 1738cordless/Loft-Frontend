package dev.cordless.loft.ui.screens.home.shelves

/** Where a tile stands: its first column and row, and the size it is drawn at. */
data class Slot(val id: String, val col: Int, val row: Int, val size: TileSize) {
    val endCol get() = col + size.cols
    val endRow get() = row + size.rows
    val middle get() = col + size.cols / 2f
    fun overlapsColumnsOf(other: Slot) = col < other.endCol && other.col < endCol
}

data class PackedShelf(val id: String, val rows: Int, val slots: List<Slot>) {
    val columns: Int = slots.maxOfOrNull { it.endCol } ?: 0
    fun slot(id: String): Slot? = slots.firstOrNull { it.id == id }

    /** True when nothing stands above this tile, so focus coming from the shelf above can reach it. */
    fun isOpenAbove(slot: Slot) = slots.none { it.endRow <= slot.row && it.overlapsColumnsOf(slot) }
    fun isOpenBelow(slot: Slot) = slots.none { it.row >= slot.endRow && it.overlapsColumnsOf(slot) }
}

/**
 * Packs a shelf from left to right. Each tile takes the first free place, so small ones fill the
 * space beside big ones, and the "Add" tile closes the end. Whatever space is still left ends up
 * above a tile, never below one: things stand on a shelf.
 */
object ShelfPacker {
    fun pack(shelf: Shelf, sizesOf: (Tile) -> List<TileSize>): PackedShelf {
        val taken = Cells(shelf.rows)
        val placed = shelf.tiles.map { tile ->
            val size = tile.size.fittedTo(shelf.rows, sizesOf(tile))
            taken.placeFirstFree(tile.id, size)
        }
        val slots = placed + addSlot(taken)
        return PackedShelf(shelf.id, shelf.rows, if (shelf.rows == 1) slots else settle(slots, shelf.rows))
    }

    private fun addSlot(taken: Cells): Slot {
        val end = taken.columns
        if (end == 0) return Slot(ADD_TILE, 0, 0, if (taken.rows == 1) TileSize.Wide else TileSize.Large)
        val (row, free) = (0 until taken.rows).map { it to taken.freeAtEnd(it) }.maxBy { it.second }
        return when {
            free >= 2 -> Slot(ADD_TILE, end - free, row, TileSize.Wide)
            free == 1 -> Slot(ADD_TILE, end - 1, row, TileSize.Small)
            taken.rows == 1 -> Slot(ADD_TILE, end, 0, TileSize.Small)
            else -> Slot(ADD_TILE, end, 0, TileSize.Tall)
        }
    }

    /**
     * Turns a stretch of the shelf upside down when more of it is empty below than above. A stretch
     * runs between two columns that no tile crosses, so turning it never makes tiles collide.
     */
    private fun settle(slots: List<Slot>, rows: Int): List<Slot> {
        val columns = slots.maxOf { it.endCol }
        val cuts = (0..columns).filter { edge -> slots.none { it.col < edge && it.endCol > edge } }
        val settled = cuts.zipWithNext().flatMap { (from, to) ->
            val stretch = slots.filter { it.col in from until to }
            fun filled(row: Int) = stretch.filter { row in it.row until it.endRow }.sumOf { it.size.cols }
            if (filled(rows - 1) >= filled(0)) stretch else stretch.map { it.copy(row = rows - it.endRow) }
        }
        val order = slots.withIndex().associate { (index, slot) -> slot.id to index }
        return settled.sortedBy { order.getValue(it.id) }
    }

    private class Cells(val rows: Int) {
        private val used = mutableListOf<BooleanArray>()
        val columns get() = used.size

        fun placeFirstFree(id: String, size: TileSize): Slot {
            var col = 0
            while (true) {
                for (row in 0..rows - size.rows) {
                    if (isFree(col, row, size)) return take(id, col, row, size)
                }
                col++
            }
        }

        fun freeAtEnd(row: Int): Int = used.reversed().takeWhile { !it[row] }.size

        private fun isFree(col: Int, row: Int, size: TileSize) =
            (col until col + size.cols).all { c -> (row until row + size.rows).all { r -> used.getOrNull(c)?.get(r) != true } }

        private fun take(id: String, col: Int, row: Int, size: TileSize): Slot {
            while (used.size < col + size.cols) used += BooleanArray(rows)
            for (c in col until col + size.cols) for (r in row until row + size.rows) used[c][r] = true
            return Slot(id, col, row, size)
        }
    }
}
