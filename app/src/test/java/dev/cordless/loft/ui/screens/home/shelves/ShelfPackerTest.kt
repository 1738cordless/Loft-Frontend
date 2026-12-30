package dev.cordless.loft.ui.screens.home.shelves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShelfPackerTest {
    private fun PackedShelf.at(id: String) = slot(id)!!.let { it.col to it.row }

    @Test
    fun `the first layout fills four columns without a gap`() {
        val packed = pack(shelf("s", 2, large("continue"), small("clock"), wide("playtime"), small("systems"), large("picture")))
        assertEquals(0 to 0, packed.at("continue"))
        assertEquals(2 to 0, packed.at("clock"))
        assertEquals(3 to 0, packed.at("systems"))
        assertEquals(2 to 1, packed.at("playtime"))
        assertEquals(4 to 0, packed.at("picture"))
        assertEquals(Slot(ADD_TILE, 6, 0, TileSize.Tall), packed.slot(ADD_TILE))
    }

    @Test
    fun `tiles never overlap or leave the shelf, and Add is always last`() {
        repeat(500) { seed ->
            val shelf = randomShelf(Random(seed), "s")
            val packed = pack(shelf)
            assertEquals(shelf.tiles.size + 1, packed.slots.size)
            val cells = packed.slots.flatMap { slot ->
                (slot.col until slot.endCol).flatMap { c -> (slot.row until slot.endRow).map { r -> c to r } }
            }
            assertEquals("seed $seed", cells.size, cells.toSet().size)
            assertTrue("seed $seed", cells.all { (c, r) -> c >= 0 && r in 0 until shelf.rows })
            assertEquals("seed $seed", packed.columns, packed.slot(ADD_TILE)!!.endCol)
        }
    }

    @Test
    fun `no column is ever left empty`() {
        repeat(500) { seed ->
            val packed = pack(randomShelf(Random(seed), "s"))
            assertTrue("seed $seed", (0 until packed.columns).all { col -> (0 until packed.rows).any { packed.isTaken(col, it) } })
        }
    }

    @Test
    fun `free space ends up above tiles more than below them`() {
        repeat(500) { seed ->
            val packed = pack(randomShelf(Random(seed), "s", rows = 2))
            val above = (0 until packed.columns).count { !packed.isTaken(it, 0) }
            val below = (0 until packed.columns).count { !packed.isTaken(it, 1) }
            assertTrue("seed $seed: $above above, $below below", above >= below)
        }
    }

    @Test
    fun `a lone small tile stands on the shelf`() {
        val packed = pack(shelf("s", 2, small("a"), large("b")))
        assertEquals(0 to 1, packed.at("a"))
        assertEquals(1 to 0, packed.at("b"))
    }

    @Test
    fun `later small tiles fill the space beside big ones`() {
        val packed = pack(shelf("s", 2, wide("a"), large("b"), small("c"), small("d")))
        assertEquals(setOf(0 to 1, 1 to 1), setOf(packed.at("c"), packed.at("d")))
    }

    @Test
    fun `Add takes the free place at the end`() {
        assertEquals(Slot(ADD_TILE, 2, 1, TileSize.Small), pack(shelf("s", 2, large("a"), small("b"))).slot(ADD_TILE))
        assertEquals(Slot(ADD_TILE, 0, 1, TileSize.Wide), pack(shelf("s", 2, wide("a"))).slot(ADD_TILE))
        assertEquals(Slot(ADD_TILE, 1, 0, TileSize.Small), pack(shelf("s", 1, small("a"))).slot(ADD_TILE))
    }

    @Test
    fun `an empty shelf is an invitation`() {
        assertEquals(listOf(Slot(ADD_TILE, 0, 0, TileSize.Wide)), pack(shelf("s", 1)).slots)
        assertEquals(listOf(Slot(ADD_TILE, 0, 0, TileSize.Large)), pack(shelf("s", 2)).slots)
    }

    @Test
    fun `a tile takes the best size its shelf has room for`() {
        assertEquals(TileSize.Wide, TileSize.Large.fittedTo(1, TileSize.entries))
        assertEquals(TileSize.Small, TileSize.Tall.fittedTo(1, TileSize.entries))
        assertEquals(TileSize.Wide, TileSize.Large.fittedTo(1, listOf(TileSize.Wide, TileSize.Large)))
        assertEquals(TileSize.Wide, TileSize.Small.fittedTo(1, listOf(TileSize.Wide, TileSize.Large)))
        assertEquals(TileSize.Large, TileSize.Large.fittedTo(2, TileSize.entries))
    }
}
