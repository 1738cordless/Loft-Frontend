package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import dev.cordless.loft.core.input.RepeatTimings
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtPaceTest {
    @Test fun `a reversal to the last displayed selection needs no new wait`() = runTest {
        val pace = ArtPace { currentTime }
        pace.await("A")
        val skipped = launch { pace.await("C") }
        advanceTimeBy(Motion.REST / 2)
        skipped.cancelAndJoin()
        pace.await("A")
        assertEquals(Motion.REST / 2, currentTime)
    }

    @Test fun `reversing to a tile passed over does not flash its marquee`() = runTest {
        val pace = ArtPace { currentTime }
        val seen = mutableListOf<String>()
        pace.await("A")
        for (id in listOf("B", "C", "B", "C")) {
            val step = launch { pace.await(id); seen += id }
            advanceTimeBy(95)
            step.cancelAndJoin()
        }
        assertEquals(emptyList<String>(), seen)
        pace.await("D")
        assertEquals(380L + Motion.BASE, currentTime)
    }

    @Test fun `opening and backing out reset the held direction on both shelves`() = runTest {
        val pace = ArtPace { currentTime }
        pace.await("platform-a")
        pace.await("first", games = true)
        pace.await("platform-b")
        assertEquals(0L, currentTime)
    }

    @Test fun `a finished read survives a reversal before composition sees the intermediate tile`() = runTest {
        val selected = mutableStateOf("A")
        val shown = mutableListOf<String>()
        selected.value = "B"
        val read = launch {
            awaitStageSelection { selected.value == "A" }
            shown += "A"
        }
        runCurrent()
        assertEquals(emptyList<String>(), shown)
        selected.value = "A"
        Snapshot.sendApplyNotifications()
        read.join()
        assertEquals(listOf("A"), shown)
    }

    @Test fun `one step settles before loading and held steps only load the landing`() = runTest {
        val pace = ArtPace { currentTime }
        val reads = mutableListOf<String>()
        fun select(id: String) = launch { pace.await(id); reads += id }

        select("initial").join()
        select("tap").join()
        assertEquals(Motion.BASE.toLong(), currentTime)
        val repeat = RepeatTimings()
        advanceTimeBy(repeat.first)
        var pending = select("first repeat")
        for ((id, interval) in listOf("second" to repeat.steady, "third" to repeat.steady, "last" to repeat.fast)) {
            advanceTimeBy(interval)
            pending.cancelAndJoin()
            pending = select(id)
        }
        advanceTimeBy(Motion.BASE.toLong())
        assertEquals(listOf("initial", "tap"), reads)
        runCurrent()
        assertEquals(listOf("initial", "tap", "last"), reads)
    }

    @Test fun `a new selection cancels an old read before waiting for rest`() = runTest {
        val pace = ArtPace { currentTime }
        val events = mutableListOf<String>()
        pace.await("A")
        val previous = launch {
            pace.await("B")
            try { awaitCancellation() } finally { events += "cancel B" }
        }
        advanceTimeBy(Motion.BASE.toLong())
        runCurrent()
        previous.cancelAndJoin()
        val next = launch { pace.await("C"); events += "read C" }
        advanceTimeBy(Motion.REST / 2)
        assertEquals(listOf("cancel B"), events)
        // A new file version or a resize shouldn't bypass or restart the remaining rest.
        next.cancelAndJoin()
        pace.await("C")
        assertEquals(Motion.BASE * 2L, currentTime)
        pace.await("C")
        assertEquals(Motion.BASE * 2L, currentTime)
    }
}