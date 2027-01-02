package dev.cordless.loft.core.input

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HeldButtonsTest {
    private val held = HeldButtons()

    @Test
    fun `with nothing held there is no wait`() = runTest {
        held.released()
        assertEquals(0, currentTime)
    }

    @Test
    fun `it goes on when the last button is let go`() = runTest {
        held.down(1)
        held.down(2)
        val wait = launch { held.released() }
        advanceTimeBy(90)
        held.up(1)
        runCurrent()
        assertFalse(wait.isCompleted)
        held.up(2)
        runCurrent()
        assertTrue(wait.isCompleted)
        assertEquals(90, currentTime)
    }

    @Test
    fun `a stuck button does not keep the game closed`() = runTest {
        held.down(1)
        held.released()
        assertEquals(HeldButtons.AT_MOST, currentTime)
    }

    @Test
    fun `a reset before onStop cannot authorize a pending tray launch`() = runTest {
        held.down(1)
        val pending = async { held.released() }
        runCurrent()
        held.clear()
        assertEquals(false, pending.await())
        assertEquals(true, held.released())
    }

    @Test
    fun `timeout does not count as a physical release`() = runTest {
        held.down(1)
        assertEquals(false, held.released())
        val retry = async { held.released() }
        runCurrent()
        held.up(1)
        assertEquals(true, retry.await())
    }

    @Test
    fun `losing the focus forgets what was held`() = runTest {
        held.down(1)
        held.clear()
        held.released()
        assertEquals(0, currentTime)
    }
}
