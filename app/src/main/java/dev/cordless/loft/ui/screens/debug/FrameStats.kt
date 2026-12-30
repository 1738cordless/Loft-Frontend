package dev.cordless.loft.ui.screens.debug

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class FrameStats(
    val frames: Int,
    val fps: Float,
    val worst: Float,
    /** Frames that took longer than one 60 Hz frame, and longer than two. */
    val over16: Int,
    val over32: Int,
    /** Frames that missed at least one refresh of this display, whatever its rate. */
    val missed: Int,
    val refreshRate: Float,
)

const val FRAME_60 = 16.7f
const val FRAME_30 = 32f

/** Display clocks wander a little, so a frame counts as late only once it is clearly over. */
const val CLOCK_SLACK = 0.5f

fun frameStats(times: List<Float>, refreshRate: Float): FrameStats? {
    if (times.isEmpty()) return null
    val refresh = if (refreshRate > 0) 1000f / refreshRate else FRAME_60
    return FrameStats(
        frames = times.size,
        fps = 1000f * times.size / times.sum(),
        worst = times.max(),
        over16 = times.count { it > FRAME_60 + CLOCK_SLACK },
        over32 = times.count { it > FRAME_30 + CLOCK_SLACK },
        missed = times.count { it > refresh * 1.5f },
        refreshRate = refreshRate,
    )
}

/** The last [capacity] frame times in milliseconds. Written on every frame, so it never allocates. */
class FrameTimes(private val capacity: Int = 120) {
    private val ring = FloatArray(capacity)
    private var next = 0
    var size = 0
        private set

    /** Read this where the graph is drawn: it changes with each frame. */
    var version by mutableIntStateOf(0)
        private set

    var stats by mutableStateOf<FrameStats?>(null)
        private set
    private var lastNanos = 0L

    /** The gap after a pause is not a slow frame, so the first frame only starts the clock. */
    fun restartClock() {
        lastNanos = 0
    }

    fun onFrame(nanos: Long, refreshRate: Float) {
        val before = lastNanos
        lastNanos = nanos
        if (before == 0L || nanos <= before) return
        val ms = msBetween(before, nanos)
        if (ms > PAUSE_MS) return
        ring[next] = ms
        next = (next + 1) % capacity
        size = minOf(size + 1, capacity)
        version++
        // The figures change twice a second, slowly enough to read.
        if (version % STATS_EVERY == 0) stats = frameStats(toList(), refreshRate)
    }

    /** 0 is the oldest frame kept. */
    operator fun get(index: Int): Float = ring[(next - size + index + capacity) % capacity]

    fun toList(): List<Float> = List(size) { get(it) }

    fun clear() {
        size = 0
        next = 0
        stats = null
        version++
        restartClock()
    }

    private companion object {
        const val STATS_EVERY = 30
        const val PAUSE_MS = 1000f
    }
}
