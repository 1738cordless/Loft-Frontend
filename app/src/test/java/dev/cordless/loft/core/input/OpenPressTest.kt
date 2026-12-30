package dev.cordless.loft.core.input

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenPressTest {
    @Test fun `Android long press repeat before the timer fires lifts once and suppresses release`() = runTest {
        val press = OpenPress(backgroundScope, { target }) { events.add(it) }
        press.down(96, 0L)
        advanceTimeBy(390)
        press.longPress(96)
        press.longPress(96)
        press.up(96, 390L)
        advanceTimeBy(1000)
        assertEquals(listOf(PadEvent(PadAction.Open, isHold = true)), events)
    }

    private val events = mutableListOf<PadEvent>()
    private var target: String? = "pin"

    @Test fun `queued releases without repeats lift from 450 ms even before the timer runs`() = runTest {
        val press = OpenPress(backgroundScope, { target }) { events.add(it) }
        advanceTimeBy(1000)
        for (duration in listOf(449L, 450L, 600L)) {
            // Both events arrive together after the physical press has ended.
            val downTime = testScheduler.currentTime
            advanceTimeBy(duration)
            press.down(96, downTime)
            press.up(96, testScheduler.currentTime)
        }
        advanceTimeBy(1000)
        assertEquals(listOf(false, true, true), events.map { it.isHold })
    }

    @Test fun `tap on pin waits for release and hold never taps as well`() = runTest {
        val press = OpenPress(backgroundScope, { target }) { events.add(it) }
        press.down(96, 0L)
        advanceTimeBy(80)
        assertEquals(0, events.size)
        press.up(96, 80L)
        press.down(96, 80L)
        advanceTimeBy(900)
        assertEquals(2, events.size)
        press.up(96, 980L)
        assertEquals(listOf(PadEvent(PadAction.Open), PadEvent(PadAction.Open, isHold = true)), events)
    }

    @Test fun `reset wrong key and focus changes cannot launch an app`() = runTest {
        val press = OpenPress(backgroundScope, { target }) { events.add(it) }
        press.down(96, 0L)
        press.up(23, 0L)
        press.cancel()
        press.up(96, 600L)
        press.down(96, 600L)
        target = "other"
        advanceTimeBy(1000)
        press.up(96, 1600L)
        assertEquals(0, events.size)
    }

    @Test fun `other controls still open immediately`() = runTest {
        val press = OpenPress(backgroundScope, { null }) { events.add(it) }
        press.down(96, 0L)
        assertEquals(listOf(PadEvent(PadAction.Open)), events)
        advanceTimeBy(1000)
        press.up(96, 1000L)
        assertEquals(1, events.size)
    }
}
