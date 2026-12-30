package dev.cordless.loft.ui.screens.debug

private const val NANOS_PER_MS = 1_000_000f

/** Times of one test, in milliseconds. Null means that part could not be measured. */
data class LatencySample(
    /** From Android stamping the press to Loft receiving it. Null after a tap, which has no button press. */
    val pressToLoft: Float?,
    /** From Loft receiving it to the sound call returning. Null when no tone could be made. */
    val loftToSound: Float?,
    /** From the press to the next frame being handed to the screen. */
    val pressToFrame: Float?,
)

data class Spread(val median: Float, val worst: Float)

data class LatencyStats(val pressToLoft: Spread?, val loftToSound: Spread?, val pressToFrame: Spread?)

fun median(values: List<Float>): Float? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}

fun spreadOf(values: List<Float>): Spread? = median(values)?.let { Spread(it, values.max()) }

fun latencyStats(samples: List<LatencySample>) = LatencyStats(
    pressToLoft = spreadOf(samples.mapNotNull { it.pressToLoft }),
    loftToSound = spreadOf(samples.mapNotNull { it.loftToSound }),
    pressToFrame = spreadOf(samples.mapNotNull { it.pressToFrame }),
)

/** Event times are whole milliseconds of uptime; nanoTime counts from the same start on Android. */
fun msSincePress(pressUptime: Long, nowNanos: Long): Float =
    ((nowNanos - pressUptime * NANOS_PER_MS.toLong()) / NANOS_PER_MS).coerceAtLeast(0f)

fun msBetween(fromNanos: Long, toNanos: Long): Float = (toNanos - fromNanos) / NANOS_PER_MS

/** A tap reaches the same code without a button press, leaving an old press time behind. */
fun freshPress(pressUptime: Long, nowUptime: Long): Long? = pressUptime.takeIf { it > 0 && nowUptime - it in 0..FRESH_MS }

private const val FRESH_MS = 500L
