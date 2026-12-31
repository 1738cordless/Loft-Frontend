package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.ui.theme.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfMetricsTest {
    /** The hands on: dual, a wider dual panel, a single screen, and larger or upright ones. */
    private val screens = listOf(
        ShelfMetrics(472f, 359f), ShelfMetrics(620f, 298f), ShelfMetrics(731f, 208f), ShelfMetrics(731f, 203f), ShelfMetrics(960f, 480f), ShelfMetrics(411f, 380f),
    )

    @Test
    fun `cells come out at the sizes the design was checked for`() {
        assertEquals(96f, screens[0].cell)
        assertEquals(111f, screens[1].cell)
        assertEquals(76f, screens[2].cell)
        assertTrue(screens.all { it.cell <= 132f })
    }

    @Test
    fun `a tall shelf fits on every screen and four columns can be seen`() {
        screens.forEach {
            assertTrue("$it", it.top + it.shelfHeight(MAX_ROWS) <= it.height)
            assertTrue("$it", it.columnsInView >= 4f)
        }
    }

    @Test
    fun `the outline of a focused tile stays inside the air around it`() {
        val ring = Size.focusReach.value
        screens.forEach { metrics ->
            TileSize.entries.forEach { size ->
                val bounds = metrics.size(size)
                val grown = bounds.maxDimension * (metrics.focusScale(size) - 1) / 2
                assertTrue("$metrics $size", grown + ring <= metrics.air + 0.01f)
            }
        }
    }

    @Test
    fun `shelves stand below one another`() {
        val shelves = listOf(pack(shelf("a", 2)), pack(shelf("b", 1)), pack(shelf("c", 2)))
        val metrics = screens[0]
        assertEquals(metrics.top, metrics.shelfTop(shelves, 0))
        assertEquals(metrics.top + metrics.shelfHeight(2) + metrics.between, metrics.shelfTop(shelves, 1))
        assertEquals(metrics.shelfTop(shelves, 2) + metrics.shelfHeight(2) + metrics.top, metrics.contentHeight(shelves))
    }
}
