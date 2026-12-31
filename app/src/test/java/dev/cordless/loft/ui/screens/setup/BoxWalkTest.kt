package dev.cordless.loft.ui.screens.setup

import dev.cordless.loft.core.input.PadAction.Down
import dev.cordless.loft.core.input.PadAction.Left
import dev.cordless.loft.core.input.PadAction.Right
import dev.cordless.loft.core.input.PadAction.Up
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxWalkTest {
    @Test fun `left and right stay in the row`() {
        val walk = BoxWalk()
        assertEquals(1, walk.next(listOf(2, 1), 0, Right))
        assertNull(walk.next(listOf(2, 1), 1, Right))
        assertNull(walk.next(listOf(2, 1), 2, Left))
    }

    @Test fun `down and up again ends where it began`() {
        val rows = listOf(2, 1, 3)
        for (start in 0..1) {
            val walk = BoxWalk()
            val skip = walk.next(rows, start, Down)
            assertEquals(2, skip)
            assertEquals(start, walk.next(rows, skip!!, Up))
        }
    }

    @Test fun `there is an edge at the top and at the bottom`() {
        val walk = BoxWalk()
        assertNull(walk.next(listOf(1, 2), 0, Up))
        assertNull(walk.next(listOf(1, 2), 2, Down))
        assertNull(walk.next(listOf(1), 0, Down))
    }

    @Test fun `every box can be reached`() {
        val rows = listOf(1, 3, 2, 1)
        val seen = mutableSetOf(0)
        val open = ArrayDeque(listOf(0))
        while (open.isNotEmpty()) {
            val at = open.removeFirst()
            listOf(Up, Down, Left, Right).mapNotNull { BoxWalk().next(rows, at, it) }.filter(seen::add).forEach(open::add)
        }
        assertEquals((0 until rows.sum()).toSet(), seen)
    }

    @Test fun `tiles always fit and are as large as they can be`() {
        for (count in 1..64) {
            val fit = fitTiles(count, 683f, 295f, 12f, 128f)
            val lines = (count + fit.columns - 1) / fit.columns
            assertTrue("$count", fit.columns * fit.side + (fit.columns - 1) * 12f <= 683.1f)
            assertTrue("$count", lines * fit.side + (lines - 1) * 12f <= 295.1f)
            assertTrue("$count is ${fit.side}", fit.side >= 40f)
        }
        assertEquals(TileFit(5, 126.99999f).side, fitTiles(5, 683f, 295f, 12f, 128f).side, 0.1f)
        assertEquals(4, fitTiles(4, 683f, 295f, 12f, 128f).columns)
        assertEquals("a low room", 7, fitTiles(14, 683f, 100f, 12f, 128f).columns)
    }
}
