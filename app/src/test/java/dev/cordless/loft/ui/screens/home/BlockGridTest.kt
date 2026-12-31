package dev.cordless.loft.ui.screens.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockGridTest {
    @Test
    fun `as many blocks as fit, and always one`() {
        assertEquals(5, columnsIn(width = 445, least = 74, gap = 12))
        assertEquals(1, columnsIn(width = 30, least = 74, gap = 12))
        // Exactly enough room is enough.
        assertEquals(2, columnsIn(width = 160, least = 74, gap = 12))
        assertEquals(1, columnsIn(width = 159, least = 74, gap = 12))
    }

    @Test
    fun `a page is a screenful and stops at both ends`() {
        assertEquals(15, pageStep(from = 0, count = 40, columns = 5, rows = 3, by = 1))
        assertEquals(39, pageStep(from = 30, count = 40, columns = 5, rows = 3, by = 1))
        assertNull(pageStep(from = 39, count = 40, columns = 5, rows = 3, by = 1))
        assertEquals(0, pageStep(from = 7, count = 40, columns = 5, rows = 3, by = -1))
        assertNull(pageStep(from = 0, count = 0, columns = 5, rows = 3, by = 1))
    }

    @Test
    fun `a low tray gets more and smaller blocks, a tall one keeps them`() {
        assertEquals(8, columnsFor(8, width = 1000, gap = 12, aspect = 1f, room = 400))
        assertEquals(10, columnsFor(8, width = 1000, gap = 12, aspect = 1f, room = 90))
        assertEquals("never tiny", 8, columnsFor(8, width = 1000, gap = 12, aspect = 1f, room = 20))
    }
}
