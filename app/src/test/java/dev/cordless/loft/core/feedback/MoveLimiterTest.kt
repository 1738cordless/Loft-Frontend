package dev.cordless.loft.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveLimiterTest {
    private val limiter = MoveLimiter()

    @Test
    fun `slow moves always play at full level`() {
        assertEquals(listOf(1f, 1f, 1f), listOf(0L, 90L, 180L).map(limiter::gainFor))
    }

    @Test
    fun `fast moves play every other one, 4 dB quieter`() {
        assertEquals(1f, limiter.gainFor(0)!!, 0f)
        assertNull(limiter.gainFor(45))
        assertEquals(0.631f, limiter.gainFor(90)!!, 0.001f)
        assertNull(limiter.gainFor(135))
        assertEquals(0.631f, limiter.gainFor(180)!!, 0.001f)
    }

    @Test
    fun `83 ms is still faster than twelve moves per second`() {
        assertEquals(1f, limiter.gainFor(0)!!, 0f)
        assertNull(limiter.gainFor(83))
        assertEquals(0.631f, limiter.gainFor(166)!!, 0.001f)
        assertEquals(1f, limiter.gainFor(250)!!, 0f)
    }

    @Test
    fun `a burst cannot stack ticks or postpone the next audible step`() {
        assertEquals(1f, limiter.gainFor(0)!!, 0f)
        for (time in listOf(0L, 5L, 20L, 45L, 70L)) assertNull(limiter.gainFor(time))
        assertEquals(0.631f, limiter.gainFor(90)!!, 0.001f)
        assertNull(limiter.gainFor(135))
        assertEquals(0.631f, limiter.gainFor(180)!!, 0.001f)
    }

    @Test
    fun `a pause brings back full level`() {
        limiter.gainFor(0)
        limiter.gainFor(45)
        limiter.gainFor(90)
        assertEquals(1f, limiter.gainFor(500)!!, 0f)
        assertNull(limiter.gainFor(545))
    }

    @Test
    fun `the very first move plays whatever the clock says`() {
        assertEquals(1f, MoveLimiter().gainFor(Long.MAX_VALUE / 4)!!, 0f)
    }
}
