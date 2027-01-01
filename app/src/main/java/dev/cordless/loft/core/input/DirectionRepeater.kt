package dev.cordless.loft.core.input

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Key-repeat timings from docs/navigation-and-sound.md, in milliseconds. */
data class RepeatTimings(
    val first: Long = 350,
    val steady: Long = 90,
    val fast: Long = 45,
    val fastAfter: Long = 1200,
)

/**
 * Repeats a held direction. The first step is immediate. Each repeat waits for the one before it,
 * so a slow frame delays the next step instead of releasing a burst of them.
 */
class DirectionRepeater(
    private val scope: CoroutineScope,
    private val timings: RepeatTimings = RepeatTimings(),
    /** Long lists may speed up after a while; everything else keeps the steady pace. */
    private val mayGoFast: () -> Boolean = { false },
    private val onStep: (PadAction, isRepeat: Boolean) -> Unit,
) {
    var held: PadAction? = null
        private set
    private var job: Job? = null

    fun press(direction: PadAction) {
        if (held == direction) return
        job?.cancel()
        held = direction
        onStep(direction, false)
        job = scope.launch {
            delay(timings.first)
            var heldFor = timings.first
            while (true) {
                onStep(direction, true)
                val wait = if (heldFor >= timings.fastAfter && mayGoFast()) timings.fast else timings.steady
                delay(wait)
                heldFor += wait
            }
        }
    }

    fun release(direction: PadAction) {
        if (held == direction) stop()
    }

    fun stop() {
        job?.cancel()
        job = null
        held = null
    }
}
