package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.core.input.PadAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShelfNavigatorTest {
    private val directions = listOf(PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right)

    private fun go(shelves: List<PackedShelf>, from: Cursor, vararg way: PadAction, scroll: (Int) -> Float = { 0f }): Cursor =
        way.fold(from) { at, direction -> ShelfNavigator.step(shelves, at, direction, scroll) ?: error("edge at ${at.id} going $direction") }

    private fun reachable(shelves: List<PackedShelf>, from: Cursor, scroll: (Int) -> Float): Set<Pair<Int, String>> {
        val seen = mutableSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val at = queue.removeFirst()
            directions.mapNotNull { ShelfNavigator.step(shelves, at, it, scroll) }.filter(seen::add).forEach(queue::add)
        }
        return seen.map { it.shelf to it.id }.toSet()
    }

    @Test
    fun `every tile can be reached from every shelf's first tile`() {
        repeat(300) { seed ->
            val random = Random(seed)
            val shelves = List(random.nextInt(1, 5)) { pack(randomShelf(random, "s$it")) }
            val scrolls = shelves.map { random.nextInt(0, it.columns) * 0.5f }
            val everything = shelves.flatMapIndexed { index, shelf -> shelf.slots.map { index to it.id } }.toSet()
            shelves.forEachIndexed { index, shelf ->
                val start = Cursor(index, shelf.slots.minBy { it.col }.id)
                assertEquals("seed $seed", everything, reachable(shelves, start) { scrolls[it] })
            }
        }
    }

    @Test
    fun `the first layout moves the way it looks`() {
        val shelves = listOf(
            pack(shelf("a", 2, large("continue"), small("clock"), wide("playtime"), small("systems"), large("picture"))),
            pack(shelf("b", 1)),
        )
        val start = Cursor(0, "continue")
        assertEquals("clock", go(shelves, start, PadAction.Right).id)
        assertEquals("systems", go(shelves, start, PadAction.Right, PadAction.Right).id)
        assertEquals("playtime", go(shelves, start, PadAction.Right, PadAction.Down).id)
        assertEquals("systems", go(shelves, start, PadAction.Right, PadAction.Right, PadAction.Down, PadAction.Up).id)
        assertEquals("picture", go(shelves, start, PadAction.Right, PadAction.Down, PadAction.Right).id)
        assertEquals(Cursor(1, ADD_TILE, 0, 1f), go(shelves, start, PadAction.Down))
    }

    @Test
    fun `passing a big tile keeps the row`() {
        val shelves = listOf(pack(shelf("a", 2, small("a1"), small("a2"), large("b"), small("c1"), small("c2"))))
        assertEquals("c2", go(shelves, Cursor(0, "a2", lane = 1), PadAction.Right, PadAction.Right).id)
        assertEquals("c1", go(shelves, Cursor(0, "a1", lane = 0), PadAction.Right, PadAction.Right).id)
    }

    @Test
    fun `down and back up returns to the same tile`() {
        val shelves = listOf(
            pack(shelf("a", 1, small("a0"), small("a1"), small("a2"), small("a3"))),
            pack(shelf("b", 1, small("b0"))),
        )
        assertEquals(ADD_TILE, go(shelves, Cursor(0, "a3"), PadAction.Down).id)
        assertEquals("a3", go(shelves, Cursor(0, "a3"), PadAction.Down, PadAction.Up).id)
    }

    @Test
    fun `the next shelf is entered at the column under the focus as it looks on screen`() {
        val shelves = listOf(
            pack(shelf("a", 1, *Array(8) { small("a$it") })),
            pack(shelf("b", 1, *Array(8) { small("b$it") })),
        )
        val scroll = { shelf: Int -> if (shelf == 0) 5f else 1f }
        assertEquals("b2", go(shelves, Cursor(0, "a6"), PadAction.Down, scroll = scroll).id)
    }

    @Test
    fun `a tall shelf is entered from its near side`() {
        val shelves = listOf(
            pack(shelf("a", 1, small("a0"))),
            pack(shelf("b", 2, small("top"), small("bottom"), large("l"))),
            pack(shelf("c", 1, small("c0"))),
        )
        assertEquals("top", go(shelves, Cursor(0, "a0"), PadAction.Down).id)
        assertEquals("bottom", go(shelves, Cursor(2, "c0"), PadAction.Up).id)
    }

    @Test
    fun `edges are edges`() {
        val shelves = listOf(pack(shelf("a", 1, small("a0"))))
        assertNull(ShelfNavigator.step(shelves, Cursor(0, "a0"), PadAction.Left) { 0f })
        assertNull(ShelfNavigator.step(shelves, Cursor(0, "a0"), PadAction.Up) { 0f })
        assertNull(ShelfNavigator.step(shelves, Cursor(0, "a0"), PadAction.Down) { 0f })
        assertNull(ShelfNavigator.step(shelves, Cursor(0, ADD_TILE), PadAction.Right) { 0f })
        assertNull(ShelfNavigator.step(shelves, Cursor(0, "gone"), PadAction.Right) { 0f })
    }

    @Test
    fun `scrolling keeps a margin, moves as little as it can and stops at the ends`() {
        assertEquals(0f, keepInView(3f, 0f, 1f, total = 4f, view = 5f, margin = 1f))
        assertEquals(0f, keepInView(0f, 2f, 3f, total = 10f, view = 4f, margin = 1f))
        assertEquals(1f, keepInView(0f, 3f, 4f, total = 10f, view = 4f, margin = 1f))
        assertEquals(6f, keepInView(0f, 9f, 10f, total = 10f, view = 4f, margin = 1f))
        assertEquals(0f, keepInView(5f, 0f, 1f, total = 10f, view = 4f, margin = 1f))
        assertEquals(2f, keepInView(0f, 2f, 7f, total = 10f, view = 4f, margin = 1f))
        assertTrue(keepInView(0f, 4f, 8f, total = 20f, view = 4.2f, margin = 1f) in 3.8f..4f)
    }
}
