package dev.cordless.loft.ui.screens.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanShowTest {
    private val frame = 1 / 60f
    private fun systems(count: Int) = List(count) { FoundSystem("s$it", "System $it", "S$it", games = 1) }
    private fun finished(count: Int, games: Int = 100) = ScanGoal(ScanView(1f, games = games, arrived = systems(count)), isFinished = true)

    private fun ScanShow.runToEnd(goal: ScanGoal): Float {
        var time = 0f
        while (!isOver && time < 10f) { step(frame, goal); time += frame }
        return time
    }

    @Test fun `a scan that is over at once is still seen, but only for a moment`() {
        val show = ScanShow()
        val time = show.runToEnd(finished(5))
        assertTrue("$time", time in ScanShow.SHORTEST..1.4f)
        assertEquals(1f, show.bar.shown)
        assertEquals(100f, show.games)
        assertEquals(5, show.arrived.size)
    }

    @Test fun `many platforms do not make the player wait`() {
        val time = ScanShow().runToEnd(finished(60))
        assertTrue("$time", time < 1.6f)
    }

    @Test fun `it never ends while the scan goes on`() {
        val show = ScanShow()
        repeat(1200) { show.step(frame, ScanGoal(ScanView(share = 0.5f, reach = 0.6f, games = 40, arrived = systems(3)))) }
        assertFalse(show.isOver)
        assertTrue(show.bar.shown in 0.5f..0.6f)
        assertEquals(40f, show.games)
    }

    @Test fun `platforms arrive one at a time and never twice`() {
        val show = ScanShow()
        val sizes = mutableListOf(0)
        repeat(120) {
            show.step(frame, ScanGoal(ScanView(arrived = systems(4))))
            sizes += show.arrived.size
        }
        assertTrue(sizes.zipWithNext().all { (a, b) -> b - a in 0..1 })
        assertEquals(4, show.arrived.size)
        // The finished library lists them in another order.
        show.runToEnd(ScanGoal(ScanView(1f, games = 9, arrived = systems(5).reversed()), isFinished = true))
        assertEquals(5, show.arrived.map { it.id }.distinct().size)
        assertEquals(5, show.arrived.size)
    }

    @Test fun `the finished library keeps the order the platforms arrived in`() {
        val found = systems(5)
        val arrived = listOf(found[3], found[0], found[4])
        assertEquals(listOf(found[3], found[0], found[4], found[1], found[2]), inOrderOf(arrived, found))
        assertEquals(found, inOrderOf(emptyList(), found))
    }

    @Test fun `the count only goes up`() {
        val show = ScanShow()
        var before = 0f
        listOf(10, 10, 300, 280, 5000).forEach { games ->
            repeat(20) {
                show.step(frame, ScanGoal(ScanView(games = games)))
                assertTrue(show.games >= before)
                before = show.games
            }
        }
    }

    @Test fun `a name stays long enough to be read`() {
        val show = ScanShow()
        val names = mutableListOf<String?>()
        repeat(60) { turn ->
            show.step(frame, ScanGoal(ScanView(reading = "Platform $turn")))
            if (names.lastOrNull() != show.reading) names += show.reading
        }
        assertTrue("$names", names.size in 2..3)
    }

    @Test fun `a platform has arrived when the scan moves on and the number grew`() {
        val tracker = FoundTracker()
        assertEquals(emptyList<String>(), tracker.onProgress("nes", 0))
        assertEquals(emptyList<String>(), tracker.onProgress("nes", 12))
        assertEquals(listOf("nes"), tracker.onProgress("snes", 12))
        assertEquals(listOf("nes"), tracker.onProgress("gba", 12))
        assertEquals(listOf("nes", "gba"), tracker.onProgress(null, 20))
    }
}
