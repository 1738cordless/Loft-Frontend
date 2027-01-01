package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMotionTest {
    private val motion = CursorMotion()
    private val left = Rect(0f, 0f, 100f, 100f)
    private val right = Rect(200f, 0f, 300f, 100f)

    private fun assertClose(expected: Rect, actual: Rect) {
        listOf(expected.left to actual.left, expected.top to actual.top, expected.right to actual.right, expected.bottom to actual.bottom)
            .forEach { (a, b) -> assertTrue("$expected but was $actual", abs(a - b) < 0.5f) }
    }

    @Test
    fun `a move begins exactly where the cursor was, so it never flashes at its destination`() {
        motion.travel(left, 10f, right, 20f)
        assertClose(left, motion.rectFor(right))
        assertEquals(10f, motion.radiusFor(20f), 0.01f)
    }

    @Test
    fun `the fill rides between adjacent cells but does not paint over a distant menu`() {
        val next = left.translate(115f, 0f)
        assertEquals(1f, cursorFillAlpha(left, next), 0f)
        assertEquals(0f, cursorFillAlpha(left, right), 0f)
        assertEquals(0f, cursorFillAlpha(Rect.Zero, next), 0f)
        motion.travel(left, 10f, next, 10f)
        repeat(30) {
            motion.step(1 / 60f)
            assertEquals(1f, cursorFillAlpha(motion.rectFor(next), next), 0f)
        }
    }

    @Test
    fun `leaving a pin does not put a plus on its artwork`() {
        val next = left.translate(115f, 0f)
        assertEquals(0f, cursorFillAlpha(left, next, fromFilled = false), 0f)
        assertEquals(1f, cursorFillAlpha(next, next, fromFilled = false), 0f)
    }

    @Test
    fun `a resizing destination cannot squash the outline during a move`() {
        val wide = Rect(0f, 0f, 420f, 420f)
        val compact = Rect(160f, 160f, 260f, 260f)
        motion.travel(left, 10f, wide, 10f)
        repeat(9) {
            val bounds = motion.rectFor(compact)
            assertTrue("$bounds", bounds.width in 99.9f..105f && bounds.height in 99.9f..105f)
            motion.step(1 / 60f)
        }
        assertClose(compact, motion.rectFor(compact))
    }

    @Test
    fun `a scrolling destination carries the moving outline without changing its shape`() {
        motion.travel(left, 10f, right, 10f)
        motion.step(1 / 60f)
        assertClose(motion.rectFor(right).translate(0f, -35f), motion.rectFor(right.translate(0f, -35f)))
    }

    @Test
    fun `it stretches towards where it is going`() {
        motion.travel(left, 10f, right, 10f)
        motion.step(1 / 60f)
        motion.step(1 / 60f)
        val now = motion.rectFor(right)
        assertTrue("the front edge leads", now.right - left.right > now.left - left.left)
        assertTrue(now.width > left.width)
    }

    @Test
    fun `held steps keep the outline compact and reverse on the next frame`() {
        var drawn = left
        for (index in (1..12) + (11 downTo 0)) {
            val target = left.translate(index * 115f, 0f)
            motion.travel(drawn, 10f, target, 10f)
            assertClose(drawn, motion.rectFor(target))
            repeat(3) {
                val before = abs(drawn.center.x - target.center.x)
                motion.step(1 / 60f)
                drawn = motion.rectFor(target)
                assertTrue(abs(drawn.center.x - target.center.x) < before)
                assertTrue("$drawn", drawn.width in 99.9f..110.1f)
            }
            assertTrue(abs(drawn.center.x - target.center.x) < 55f)
        }
    }

    @Test
    fun `a vertical jump never stretches across intervening rows`() {
        val target = left.translate(0f, 900f)
        motion.travel(left, 10f, target, 10f)
        repeat(10) {
            motion.step(1 / 60f)
            val rect = motion.rectFor(target)
            assertTrue(rect.height in 99.9f..110.1f)
            assertEquals(left.width, rect.width, 0.01f)
        }
        assertClose(target, motion.rectFor(target))
    }

    @Test
    fun `it arrives within half a second and then rests`() {
        motion.travel(left, 10f, right, 10f)
        repeat(30) { motion.step(1 / 60f) }
        assertClose(right, motion.rectFor(right))
        repeat(30) { motion.step(1 / 60f) }
        assertFalse(motion.isMoving)
    }

    @Test
    fun `when its target scrolls away the cursor goes with it`() {
        val scrolled = right.translate(0f, -500f)
        assertClose(scrolled, motion.rectFor(scrolled))
    }

    @Test
    fun `turning round half way carries on from where it is`() {
        motion.travel(left, 10f, right, 10f)
        repeat(5) { motion.step(1 / 60f) }
        val now = motion.rectFor(right)
        motion.travel(now, 10f, left, 10f)
        assertClose(now, motion.rectFor(left))
    }

    @Test
    fun `a very slow frame does not throw it off the screen`() {
        motion.travel(left, 10f, right, 10f)
        motion.step(3f)
        val now = motion.rectFor(right)
        assertTrue("$now", now.left in -50f..350f && now.right in -50f..350f)
        assertTrue(now.width >= 0f)
    }
}
