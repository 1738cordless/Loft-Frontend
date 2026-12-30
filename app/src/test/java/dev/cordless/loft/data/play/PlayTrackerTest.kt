package dev.cordless.loft.data.play

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlayTrackerTest {
    private fun onDevice(body: TestScope.(Device) -> Unit) = runTest {
        val device = Device(backgroundScope)
        runCurrent()
        body(device)
    }

    /** Lets the short wait after a return run out. */
    private fun TestScope.settle() {
        advanceTimeBy(2_000)
        runCurrent()
    }

    @Test
    fun `a game on one screen ends when Loft is back on that screen`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.clock.pass(SECOND)
        device.tracker.screenCovered(TOP)
        assertEquals("a", device.history.open?.gameId)
        device.clock.pass(HOUR)
        assertEquals(HOUR + SECOND, device.tracker.playingFor())
        device.tracker.screenBack(TOP)
        settle()
        assertNull(device.history.open)
        assertEquals(HOUR + SECOND, device.history.of("a").played)
        assertEquals(SessionEnd.Returned, device.tracker.lastEnded.value?.end)
    }

    @Test
    fun `the other screen staying in Loft, or sleeping and waking, ends nothing`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.clock.pass(SECOND)
        device.tracker.screenCovered(TOP)
        device.tracker.screenBack(BOTTOM)
        device.clock.pass(HOUR)
        device.tracker.screenCovered(BOTTOM)
        device.clock.sleep(HOUR)
        device.tracker.screenBack(BOTTOM)
        settle()
        assertNotNull(device.history.open)
        // Something else may still cover the other screen when the game closes.
        device.tracker.screenCovered(BOTTOM)
        device.tracker.screenBack(TOP)
        settle()
        assertEquals(HOUR + SECOND, device.history.of("a").played)
    }

    @Test
    fun `a game on both screens ends when both are back`() = onDevice { device ->
        device.tracker.launched("a", "nds")
        device.clock.pass(SECOND)
        device.tracker.screenCovered(TOP)
        device.tracker.screenCovered(BOTTOM)
        device.clock.pass(HOUR)
        device.tracker.screenBack(BOTTOM)
        settle()
        assertNotNull(device.history.open)
        device.clock.pass(HOUR)
        device.tracker.screenBack(TOP)
        settle()
        assertEquals(2 * HOUR + SECOND, device.history.of("a").played)
    }

    @Test
    fun `Loft showing for a moment between two pages of an emulator ends nothing`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.screenCovered(TOP)
        device.clock.pass(3 * SECOND)
        device.tracker.screenBack(TOP)
        advanceTimeBy(500)
        device.tracker.screenCovered(TOP)
        settle()
        assertNotNull(device.history.open)
        assertNull(device.tracker.lastEnded.value)
        device.clock.pass(HOUR)
        device.tracker.screenBack(TOP)
        settle()
        assertEquals(HOUR + 3 * SECOND, device.history.of("a").played)
    }

    @Test
    fun `the length stops at the return, not at the end of the short wait`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.screenCovered(TOP)
        device.clock.pass(HOUR)
        device.tracker.screenBack(TOP)
        device.clock.pass(1_500)
        settle()
        assertEquals(HOUR, device.history.of("a").played)
    }

    @Test
    fun `an explicit return needs no screen events and does not wait`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.clock.pass(HOUR)
        device.tracker.returned()
        assertEquals(HOUR, device.history.of("a").played)
        device.tracker.returned()
        assertEquals(1, device.history.of("a").times)
    }

    @Test
    fun `starting another game settles the one before`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.clock.pass(HOUR)
        device.tracker.launched("b", "psx")
        assertEquals(HOUR, device.history.of("a").played)
        assertEquals("b", device.history.open?.gameId)
        assertNull(device.tracker.lastEnded.value)
    }

    @Test
    fun `pressing play twice is one session`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.clock.pass(300)
        device.tracker.launched("a", "psx")
        device.clock.pass(HOUR)
        device.tracker.returned()
        assertEquals(1, device.history.sessions.size)
        assertEquals(HOUR + 300, device.history.of("a").played)
    }

    @Test
    fun `trying again after a game closed at once is a new session`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.screenCovered(TOP)
        device.clock.pass(2 * SECOND)
        device.tracker.screenBack(TOP)
        device.clock.pass(SECOND)
        device.tracker.launched("a", "psx")
        assertEquals(listOf(SessionEnd.ClosedAtOnce), device.history.sessions.map { it.end })
        assertNotNull(device.history.open)
    }

    @Test
    fun `a launch Android refused leaves no trace`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.launchFailed()
        assertNull(device.history.open)
        assertEquals(emptyList<PlaySession>(), device.history.sessions)
        assertEquals(GamePlay(), device.history.of("a"))
    }

    @Test
    fun `an open session is saved at once and survives Loft being closed`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.screenCovered(TOP)
        runCurrent()
        assertEquals("a", device.store.saved?.open?.gameId)
        device.clock.pass(3 * HOUR)

        val next = device.restartLoft()
        runCurrent()
        // Starting the process alone proves nothing: an update check could have done it.
        settle()
        assertEquals("a", next.history.open?.gameId)
        next.tracker.screenBack(BOTTOM)
        settle()
        assertEquals("a", next.history.open?.gameId)
        next.tracker.screenBack(TOP)
        settle()
        assertEquals(3 * HOUR, next.history.of("a").played)
        assertEquals(SessionEnd.Returned, next.tracker.lastEnded.value?.end)
    }

    @Test
    fun `events that arrive before the file was read are not lost`() = runTest {
        val first = Device(backgroundScope)
        runCurrent()
        first.tracker.launched("a", "psx")
        runCurrent()
        first.clock.pass(HOUR)
        val next = first.restartLoft()
        next.tracker.screenBack(TOP)
        settle()
        assertEquals(HOUR, next.history.of("a").played)
    }

    @Test
    fun `after a reboot any screen ends the session with an unknown length`() = onDevice { device ->
        device.tracker.launched("a", "psx")
        device.tracker.screenCovered(TOP)
        runCurrent()
        device.clock.pass(HOUR)
        device.clock.reboot()
        val next = device.restartLoft()
        next.tracker.screenBack(BOTTOM)
        settle()
        assertEquals(SessionEnd.UnknownLength, next.history.sessions.single().end)
        assertNull(next.tracker.playingFor())
    }

    private companion object {
        const val TOP = 0
        const val BOTTOM = 4
    }
}
