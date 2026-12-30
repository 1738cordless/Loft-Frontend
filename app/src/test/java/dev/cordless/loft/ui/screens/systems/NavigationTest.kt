package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction.Down
import dev.cordless.loft.core.input.PadAction.Left
import dev.cordless.loft.core.input.PadAction.Right
import dev.cordless.loft.core.input.PadAction.Up
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationTest {
    private fun grid(from: Int, action: dev.cordless.loft.core.input.PadAction, column: Int? = null) =
        step(LibraryView.Grid, Cursor(from, column), count = 10, columns = 4, action = action)

    @Test
    fun `the carousel moves sideways only and never wraps`() {
        fun row(from: Int, action: dev.cordless.loft.core.input.PadAction) =
            step(LibraryView.Carousel, Cursor(from), count = 3, columns = 1, action = action)?.index
        assertEquals(1, row(0, Right))
        assertEquals(1, row(2, Left))
        assertNull(row(2, Right))
        assertNull(row(0, Left))
        assertNull(row(1, Up))
        assertNull(row(1, Down))
    }

    @Test
    fun `the grid stops at each side of a row`() {
        assertEquals(1, grid(0, Right)?.index)
        assertNull(grid(3, Right))
        assertNull(grid(4, Left))
        assertNull(grid(9, Right))
        assertNull(grid(2, Up))
    }

    @Test
    fun `down into a short last row lands on its last cover and up returns to the same column`() {
        val down = grid(7, Down)!!
        assertEquals(9, down.index)
        val up = grid(down.index, Up, down.column)!!
        assertEquals(7, up.index)
    }

    @Test
    fun `down keeps its column when the short row reaches that far`() {
        assertEquals(8, grid(4, Down)?.index)
        assertNull(grid(8, Down))
    }

    @Test
    fun `moving sideways forgets the remembered column`() {
        val down = grid(7, Down)!!
        val left = grid(down.index, Left, down.column)!!
        assertEquals(8, left.index)
        assertEquals(4, grid(left.index, Up, left.column)?.index)
    }

    @Test
    fun `an empty or single list is all edges`() {
        LibraryView.entries.forEach { view ->
            listOf(Up, Down, Left, Right).forEach { action ->
                assertNull(step(view, Cursor(0), 0, 4, action))
                assertNull(step(view, Cursor(0), 1, 4, action))
            }
        }
    }

    @Test
    fun `the place mark is a letter, or a number when every letter is the same`() {
        assertEquals("M", placeMark("Apple" to "Zebra", "moon", 40))
        assertEquals("#", placeMark("1942" to "Zebra", "1942", 0))
        assertEquals("120", placeMark("Sample game 1" to "Sample game 500", "Sample game 120", 119))
    }
}
