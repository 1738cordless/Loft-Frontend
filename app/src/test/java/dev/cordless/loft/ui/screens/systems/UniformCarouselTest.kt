package dev.cordless.loft.ui.screens.systems

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniformCarouselTest {
    private fun row(count: Int, height: Float = 100f) =
        CarouselPlan(count, 0.7f, height, 10f, 160f, 5f, 480f)

    @Test fun `same slots and touch response as a row of equal boxes`() {
        for (height in listOf(80f, 100f, 200f)) {
            val old = CarouselPlan(List(40) { 0.7f }, height, 10f, 160f, 5f, 480f)
            val plan = row(40, height)
            for (at in listOf(0f, 0.25f, 19.5f, 38.75f, 39f)) {
                assertEquals(old.window(at), plan.window(at))
                for (i in old.window(at)) {
                    assertEquals(old.width(i), plan.width(i), 0f)
                    assertEquals(old.left(i, at), plan.left(i, at), 0.001f)
                    assertEquals(old.top(i, at), plan.top(i, at), 0f)
                }
                for (by in listOf(-5000f, -63f, 0f, 63f, 5000f)) {
                    assertEquals(old.dragged(at, by), plan.dragged(at, by), 0.001f)
                }
            }
        }
    }

    @Test fun `fractional pixels stay local to the visible covers far down a long shelf`() {
        val plan = row(100_000, 217.5f)
        val last = plan.count - 1
        val at = plan.rest(last, 0f)
        assertEquals(160f, plan.left(last, at) + plan.width(last) / 2, 0.001f)
        assertEquals(10f, plan.left(last, at) - plan.left(last - 1, at) - plan.width(last - 1), 0.001f)
        assertEquals(plan.left(last, at) + (plan.width(last) + 10f) / 2, plan.left(last, at - 0.5f), 0.001f)
        assertEquals(last, plan.window(at).last)
        assertTrue(plan.window(at).count() < 10)
    }

    @Test fun `empty and single cover shelves have no drag travel`() {
        assertTrue(row(0).window(0f).isEmpty())
        assertEquals(0..0, row(1).window(0f))
        for (count in 0..1) assertEquals(0f, row(count).dragged(0f, -500f), 0f)
    }
}
