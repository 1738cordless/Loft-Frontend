package dev.cordless.loft.ui.screens.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsTest {
    @Test
    fun `the median is the middle, or halfway between the two middles`() {
        assertNull(median(emptyList()))
        assertEquals(5f, median(listOf(5f))!!, 0f)
        assertEquals(3f, median(listOf(9f, 1f, 3f))!!, 0f)
        assertEquals(2.5f, median(listOf(4f, 1f, 2f, 3f))!!, 0f)
    }

    @Test
    fun `parts that were not measured are left out`() {
        val stats = latencyStats(
            listOf(LatencySample(1f, null, 10f), LatencySample(null, null, 30f), LatencySample(3f, null, 20f)),
        )
        assertEquals(Spread(2f, 3f), stats.pressToLoft)
        assertNull(stats.loftToSound)
        assertEquals(Spread(20f, 30f), stats.pressToFrame)
    }

    @Test
    fun `press times turn into milliseconds and never run backwards`() {
        assertEquals(12.5f, msSincePress(1_000, 1_012_500_000), 0.001f)
        assertEquals(0f, msSincePress(1_000, 999_900_000), 0f)
        assertEquals(500f, msSincePress(3_000_000_000, 3_000_000_500_000_000), 0.001f)
    }

    @Test
    fun `an old press time is not used for a tap`() {
        assertEquals(1_000L, freshPress(1_000, 1_020))
        assertNull(freshPress(1_000, 5_000))
        assertNull(freshPress(0, 20))
    }

    @Test
    fun `steady 60 Hz frames are not late`() {
        val stats = frameStats(List(120) { if (it % 2 == 0) 16.6f else 16.8f }, 60f)!!
        assertEquals(59.9f, stats.fps, 0.1f)
        assertEquals(0, stats.over16)
        assertEquals(0, stats.missed)
    }

    @Test
    fun `slow frames are counted by how slow they are`() {
        val stats = frameStats(listOf(16.7f, 25f, 33.4f, 50f), 60f)!!
        assertEquals(3, stats.over16)
        assertEquals(2, stats.over32)
        assertEquals(2, stats.missed)
        assertEquals(50f, stats.worst, 0f)
    }

    @Test
    fun `a 120 Hz screen misses a refresh well before 16 ms`() {
        val stats = frameStats(listOf(8.3f, 16.6f), 120f)!!
        assertEquals(1, stats.missed)
        assertEquals(0, stats.over16)
    }

    @Test
    fun `no frames means no figures`() {
        assertNull(frameStats(emptyList(), 60f))
    }

    @Test
    fun `the ring keeps the newest frames in order`() {
        val frames = FrameTimes(capacity = 3)
        var now = 1_000_000_000L
        frames.onFrame(now, 60f)
        assertEquals(0, frames.size)
        for (ms in listOf(10, 11, 12, 13)) {
            now += ms * 1_000_000L
            frames.onFrame(now, 60f)
        }
        assertEquals(listOf(11f, 12f, 13f), frames.toList())
    }

    @Test
    fun `a pause is not a slow frame`() {
        val frames = FrameTimes()
        frames.onFrame(1_000_000_000L, 60f)
        frames.onFrame(9_000_000_000L, 60f)
        frames.onFrame(9_016_000_000L, 60f)
        assertEquals(listOf(16f), frames.toList())
        frames.clear()
        assertEquals(0, frames.size)
    }
}
