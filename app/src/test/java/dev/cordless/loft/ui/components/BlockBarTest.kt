package dev.cordless.loft.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockBarTest {
    private val frame = 1 / 60f

    @Test fun `the bar never goes back and never jumps`() {
        val bar = BlockProgress()
        var before = 0f
        val reports = listOf(null, null, 0f, 0.1f, 0.1f, 0.8f, 0.4f, 0.9f, 1f)
        for (report in reports) repeat(30) {
            bar.step(frame, report)
            assertTrue(bar.shown >= before)
            assertTrue("${bar.shown - before}", bar.shown - before <= 0.05f)
            before = bar.shown
        }
        assertEquals(1f, bar.shown)
    }

    @Test fun `a full bar takes under a second`() {
        val bar = BlockProgress()
        var frames = 0
        while (bar.shown < 1f) { bar.step(frame, 1f); frames++ }
        assertTrue("$frames", frames * frame in 0.4f..0.95f)
    }

    @Test fun `it creeps on while a large part is read but does not claim it is done`() {
        val bar = BlockProgress()
        repeat(120) { bar.step(frame, 0.2f, 0.4f) }
        val soon = bar.shown
        repeat(60 * 60) { bar.step(frame, 0.2f, 0.4f) }
        assertTrue(soon > 0.2f)
        assertTrue(bar.shown > soon && bar.shown < 0.4f)
    }

    @Test fun `without a total only the light moves`() {
        val bar = BlockProgress()
        repeat(60) { bar.step(frame, null) }
        assertEquals(0f, bar.shown)
        assertEquals(0f, bar.known)
        assertEquals(1f, bar.clock, 0.01f)
    }

    @Test fun `a long pause between two frames is no leap`() {
        val bar = BlockProgress()
        bar.step(frame, 1f)
        val before = bar.shown
        bar.step(30f, 1f)
        assertTrue(bar.shown - before < 0.25f)
    }

    @Test fun `the last block only falls at the very end`() {
        assertEquals(0, blocksDropped(0f, 14))
        assertEquals(7, blocksDropped(0.5f, 14))
        assertEquals(13, blocksDropped(0.999f, 14))
        assertEquals(14, blocksDropped(1f, 14))
        assertEquals(1, blocksDropped(1f, 1))
        assertEquals(0, blocksDropped(0.9f, 1))
    }

    @Test fun `blocks fall one after another and stay down`() {
        val drops = Drops(4)
        drops.update(1f, 1f)
        val firstMoment = (0 until 4).map { drops.fallen(it, 1.05f) ?: -1f }
        assertEquals(firstMoment.sortedDescending(), firstMoment)
        assertNull(drops.fallen(3, 1f))
        drops.update(0.2f, 5f)
        assertTrue((0 until 4).all { drops.fallen(it, 5f) == 1f })
    }

    @Test fun `the light visits every block`() {
        val count = 14
        val lit = (0 until 600).flatMap { tick -> (0 until count).filter { lightOn(it, count, tick / 60f) > 0.9f } }.toSet()
        assertEquals((0 until count).toSet(), lit)
        assertTrue((0 until 600).all { tick -> (0 until count).all { lightOn(it, count, tick / 60f) in 0f..1f } })
    }
}
