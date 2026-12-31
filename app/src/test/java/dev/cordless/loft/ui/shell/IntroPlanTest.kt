package dev.cordless.loft.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroPlanTest {
    private val frames = (0..300).map { it / 120f }

    @Test
    fun `letters land one after another, then the bar joins them and only then it opens`() {
        assertTrue(IntroPlan.lands.toList().zipWithNext().all { (a, b) -> a < b })
        assertTrue(IntroPlan.lands.last() < IntroPlan.CLICKS && IntroPlan.CLICKS < IntroPlan.OPENS && IntroPlan.OPENS < IntroPlan.ENDS)
        assertTrue("the first press is never far away", IntroPlan.ENDS < 2.5f)
    }

    @Test
    fun `a letter only ever falls, and is on the ground when its knock is heard`() {
        for (letter in IntroPlan.lands.indices) {
            assertTrue(frames.map { IntroPlan.fallen(letter, it) }.zipWithNext().all { (a, b) -> b >= a })
            assertEquals(1f, IntroPlan.fallen(letter, IntroPlan.lands[letter]), 0.001f)
        }
    }

    @Test
    fun `everything has settled before the screens open`() {
        for (letter in IntroPlan.lands.indices) {
            assertEquals(0f, IntroPlan.squash(letter, IntroPlan.OPENS), 0.01f)
            assertEquals(0f, IntroPlan.hop(letter, IntroPlan.OPENS), 0.001f)
        }
        assertEquals(1f, IntroPlan.joined(IntroPlan.OPENS), 0.01f)
        assertEquals(0f, IntroPlan.opened(IntroPlan.OPENS), 0.001f)
        assertEquals(1f, IntroPlan.opened(IntroPlan.ENDS), 0.001f)
    }

    @Test
    fun `a press goes to the opening and never back`() {
        val intro = Intro()
        intro.skip()
        assertEquals(IntroPlan.OPENS, intro.time, 0f)
        intro.cancel()
        assertTrue(intro.isOver)
    }

    @Test
    fun `the word stands still while Home is drawn behind it`() {
        assertTrue(IntroPlan.STANDS < IntroPlan.OPENS)
        assertEquals(1f, IntroPlan.joined(IntroPlan.STANDS), 0.03f)
        for (letter in IntroPlan.lands.indices) assertEquals(0f, IntroPlan.squash(letter, IntroPlan.STANDS), 0.01f)
        assertEquals(0f, IntroPlan.opened(IntroPlan.STANDS), 0f)
    }
}
