package dev.cordless.loft.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingTest {
    @Test
    fun `a way starts over at its end and never leaves it`() {
        assertEquals(0.25f, along(10.0, 20f, 0.75f), 1e-4f)
        for (second in 0..100_000 step 37) assertTrue(along(second.toDouble(), 46f, 0.3f) in 0f..1f)
    }

    @Test
    fun `a swing is smooth, also after days`() {
        val late = 400_000.0
        for (i in 0..600) {
            val step = swing(late + (i + 1) / 30.0, 11f, 0.2f) - swing(late + i / 30.0, 11f, 0.2f)
            assertTrue("$step", kotlin.math.abs(step) < 0.03f)
        }
    }
}
