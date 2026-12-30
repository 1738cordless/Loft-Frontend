package dev.cordless.loft.core.input

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Only a target that supports pickup delays the normal Open until button release. */
internal class OpenPress(
    private val scope: CoroutineScope,
    private val target: () -> String?,
    private val send: (PadEvent) -> Unit,
) {
    private var pending: Job? = null
    private var key: Int? = null
    private var pin: String? = null
    private var downTime = 0L

    fun down(code: Int, eventTime: Long) {
        cancel()
        val id = target() ?: return send(PadEvent(PadAction.Open))
        key = code
        pin = id
        downTime = eventTime
        pending = scope.launch {
            delay(HOLD_MS)
            longPress(code)
        }
    }

    // Android can signal a long press before our timer. Some controllers never repeat at all.
    fun longPress(code: Int) = finish(code, held = true)

    // Queued down and up events can both arrive before the timer gets to run.
    fun up(code: Int, eventTime: Long) = finish(code, held = eventTime - downTime >= HOLD_MS)

    private fun finish(code: Int, held: Boolean) {
        if (key != code) return
        val same = pin == target()
        cancel()
        if (same) send(PadEvent(PadAction.Open, isHold = held))
    }

    fun cancel() {
        pending?.cancel()
        pending = null
        key = null
        pin = null
    }

    private companion object { const val HOLD_MS = 450L }
}
