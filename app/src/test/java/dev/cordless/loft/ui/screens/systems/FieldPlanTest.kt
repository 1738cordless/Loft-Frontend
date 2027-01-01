package dev.cordless.loft.ui.screens.systems

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldPlanTest {
    private val tolerance = 0.01f

    private fun row(aspects: List<Float>) = CarouselPlan(aspects, coverHeight = 100f, gap = 10f, anchor = 160f, top = 5f, viewport = 480f)
    private val mixed = row(listOf(0.7f, 1.4f, 0.6f, 1f, 1f, 0.7f, 1.4f, 1f, 0.6f, 1f))

    private fun grid(count: Int, viewport: Float = 300f) = GridPlan(
        count, columns = 3, cellWidth = 90f, cellHeight = 100f, under = 20f, gapAcross = 10f, gapDown = 10f,
        startX = 16f, padTop = 16f, padBottom = 16f, viewport = viewport,
    )

    @Test
    fun `carousel and cross aim at the resting centre regardless of the moving neighbour`() {
        val cross = CrossPlan(10, 200f, 100f, 10f, 400f, neighbourScale = 0.58f)
        for (i in listOf(0, 1, 2, 1, 0, 9)) {
            val horizontal = requireNotNull(mixed.cursorAnchor(i))
            assertEquals(160f, horizontal.x, tolerance)
            assertEquals(55f, horizontal.y, tolerance)
            val vertical = requireNotNull(cross.cursorAnchor(i))
            assertEquals(100f, vertical.x, tolerance)
            assertEquals(200f, vertical.y, tolerance)
        }
        assertTrue(grid(10).cursorAnchor(1) == null)
    }

    @Test
    fun `whatever its shape, the focused cover rests with its centre on the anchor`() {
        for (i in 0 until mixed.count) {
            val at = mixed.rest(i, from = 0f)
            assertEquals(160f, mixed.left(i, at) + mixed.width(i) / 2, tolerance)
        }
    }

    @Test
    fun `covers share a height, follow their shape and keep an even gap`() {
        for (i in 0 until mixed.count - 1) {
            assertEquals(100f, mixed.height(i), tolerance)
            assertEquals(10f, mixed.left(i + 1, 2f) - (mixed.left(i, 2f) + mixed.width(i)), tolerance)
        }
        assertEquals(140f, mixed.width(1), tolerance)
    }

    @Test
    fun `half way between two covers the row is half way too`() {
        val a = mixed.left(3, 1f)
        val b = mixed.left(3, 2f)
        assertEquals((a + b) / 2, mixed.left(3, 1.5f), tolerance)
    }

    @Test
    fun `everything on screen is composed, and little else, even with 500 covers`() {
        val long = row(List(500) { 0.7f })
        for (at in listOf(0f, 0.4f, 250.5f, 499f)) {
            val window = long.window(at)
            val visible = (0 until 500).filter { long.left(it, at) + long.width(it) > 0 && long.left(it, at) < 480f }
            assertTrue(visible.all { it in window })
            assertTrue("composed ${window.count()}", window.count() <= 14)
        }
    }

    @Test
    fun `a finger moves the row by exactly as far as it travels, up to the ends`() {
        val before = mixed.left(5, 4f)
        val at = mixed.dragged(4f, -63f)
        assertEquals(before - 63f, mixed.left(5, at), 0.05f)
        assertEquals(0f, mixed.dragged(1f, 5000f), tolerance)
        assertEquals(9f, mixed.dragged(1f, -5000f), tolerance)
    }

    @Test
    fun `letting go settles on one whole cover`() {
        assertEquals(3f, mixed.settle(3.4f), 0f)
        assertEquals(4f, mixed.settle(3.6f), 0f)
        assertEquals(4, mixed.focusAt(3.6f, focus = 1))
        assertEquals(9f, mixed.settle(9.2f), 0f)
    }

    @Test
    fun `a single cover and an empty row are safe`() {
        val one = row(listOf(1f))
        assertEquals(0..0, one.window(0f))
        assertEquals(0f, one.dragged(0f, 200f), tolerance)
        assertTrue(row(emptyList()).window(0f).isEmpty())
        assertTrue(grid(0).window(0f).isEmpty())
    }

    @Test
    fun `the grid keeps every focused cover fully in view with room for its outline`() {
        val plan = grid(50)
        var at = 0f
        for (i in (0 until 50) + (49 downTo 0)) {
            at = plan.rest(i, at)
            assertTrue("cover $i top", plan.top(i, at) >= 16f - tolerance)
            assertTrue("cover $i bottom", plan.top(i, at) + 120f <= 300f - 16f + tolerance)
            assertTrue(i in plan.window(at))
        }
    }

    @Test
    fun `the grid does not scroll for a move that needs no scrolling`() {
        val plan = grid(50, viewport = 700f)
        val at = plan.rest(24, 6f)
        assertEquals(6f, at, 0f)
    }

    @Test
    fun `the grid starts at the top and ends with its last row in view`() {
        val plan = grid(50)
        assertEquals(0f, plan.rest(0, 5f), tolerance)
        val end = plan.rest(49, 0f)
        assertEquals(300f - 16f, plan.top(49, end) + 120f, tolerance)
        assertEquals("a finger can't pull past the end", end, plan.dragged(end, -999f), tolerance)
        assertEquals(end, plan.settle(end), tolerance)
    }

    @Test
    fun `the grid rests on whole rows, so none is left half under a bar`() {
        val plan = grid(50, viewport = 420f)
        var at = 0f
        for (i in (0 until 45) + (44 downTo 0)) {
            at = plan.rest(i, at)
            assertEquals("cover $i", at.toInt().toFloat(), at, 0f)
        }
        assertEquals("the second row needs no scrolling", 0f, plan.rest(4, 0f), 0f)
    }

    @Test
    fun `a grid that fits never scrolls`() {
        val plan = grid(5)
        assertEquals(0f, plan.rest(4, 0f), tolerance)
        assertEquals(0f, plan.dragged(0f, -200f), tolerance)
    }

    @Test
    fun `after a touch, focus stays put when in view and otherwise keeps its column`() {
        val plan = grid(50, viewport = 500f)
        assertEquals(4, plan.focusAt(0f, focus = 4))
        val moved = plan.focusAt(8f, focus = 4)
        assertEquals(1, moved % 3)
        assertEquals(8f, plan.rest(moved, 8f), tolerance)
    }

    @Test
    fun `positions survive a change of cover size`() {
        val small = CarouselPlan(List(9) { 0.7f }, 80f, 10f, 160f, 0f, 480f)
        val large = CarouselPlan(List(9) { 0.7f }, 200f, 10f, 160f, 0f, 480f)
        listOf(small, large).forEach { assertEquals(160f, it.left(6, 6f) + it.width(6) / 2, tolerance) }
    }
}
