package dev.cordless.loft.ui.shell

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AttentionTest {
    private var minutes = 2L
    private var may = true
    private fun TestScope.attention() = Attention(backgroundScope, { currentTime }, { minutes * 60_000 }, { may }).apply { window("top", true) }

    @Test fun `the screens rest after the chosen time and the first press only wakes them`() = runTest {
        val attention = attention()
        advanceTimeBy(119_000)
        assertFalse(attention.isResting)
        assertFalse("nothing moves for nobody", attention.isActive)
        advanceTimeBy(6_000)
        assertTrue(attention.isResting)
        assertTrue(attention.touched())
        assertFalse(attention.isResting)
        assertTrue(attention.isActive)
        assertFalse("the next one counts", attention.touched())
    }

    @Test fun `every press starts the wait again`() = runTest {
        val attention = attention()
        repeat(10) {
            advanceTimeBy(100_000)
            assertFalse(attention.touched())
        }
        assertFalse(attention.isResting)
    }

    @Test fun `it never rests when that is off, during setup, or behind a game`() = runTest {
        val attention = attention()
        minutes = 0
        advanceTimeBy(4_000_000)
        assertFalse(attention.isResting)
        minutes = 2
        may = false
        advanceTimeBy(400_000)
        assertFalse(attention.isResting)
        may = true
        attention.window("top", false)
        advanceTimeBy(400_000)
        assertFalse(attention.isResting)
        assertFalse(attention.isActive)
    }

    @Test fun `coming back starts fresh, and one window is enough`() = runTest {
        val attention = attention()
        advanceTimeBy(110_000)
        attention.window("low", true)
        attention.window("top", false)
        advanceTimeBy(20_000)
        assertTrue("moving between the screens is no touch", attention.isResting)
        attention.window("low", false)
        attention.window("low", true)
        assertFalse(attention.isResting)
        advanceTimeBy(60_000)
        assertFalse(attention.isResting)
    }
}
