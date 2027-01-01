package dev.cordless.loft.ui.screens.systems

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossPlanTest {
    @Test fun `the default wheel shows partial cards at both edges`() {
        for (viewport in listOf(160f, 320f, 720f)) {
            val gap = 8f
            val height = crossHeight(viewport, gap, ShelfLook().sizeFraction)
            val plan = CrossPlan(11, 240f, height, gap, viewport, CROSS_SCALE)
            for ((index, edge) in listOf(3 to 0f, 7 to viewport)) {
                val center = plan.top(index, 5f) + height / 2
                val radius = height * plan.scale(index, 5f) / 2
                assertTrue(center - radius < edge && center + radius > edge)
            }
        }
    }

    @Test fun `no row leaves the window while still visible during a glide`() {
        val plan = CrossPlan(100, 180f, 100f, 8f, 400f, CROSS_SCALE)
        for (step in 0..100) {
            val at = 45f + step / 100f
            val window = plan.window(at)
            assertTrue(window.count() < 15)
            for (i in 0 until plan.count) {
                val center = plan.top(i, at) + plan.height(i) / 2
                val radius = plan.height(i) * plan.scale(i, at) / 2
                if (center + radius >= 0 && center - radius <= 400) assertTrue(i in window)
            }
        }
        assertEquals(0, plan.window(0f).first)
        assertEquals(99, plan.window(99f).last)
    }
}