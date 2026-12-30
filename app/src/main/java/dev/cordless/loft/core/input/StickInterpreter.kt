package dev.cordless.loft.core.input

import kotlin.math.abs

/**
 * Turns an analogue stick into one direction at a time.
 *
 * A direction starts when the stick passes [engage] and ends only when it falls below [release].
 * The gap between the two is what stops a small nudge from counting twice while the stick wobbles.
 */
class StickInterpreter(
    private val engage: Float = 0.5f,
    private val release: Float = 0.35f,
    private val axisLead: Float = 0.18f,
) {
    var direction: PadAction? = null
        private set

    /** Returns the direction now held, or null when the stick is at rest. */
    fun update(x: Float, y: Float): PadAction? {
        val current = direction
        val along = when (current) {
            PadAction.Left -> -x
            PadAction.Right -> x
            PadAction.Up -> -y
            PadAction.Down -> y
            else -> 0f
        }
        val across = if (current == PadAction.Left || current == PadAction.Right) abs(y) else abs(x)
        val keep = current != null && along >= release && across - along < axisLead
        if (!keep) direction = strongest(x, y)
        return direction
    }

    fun reset() {
        direction = null
    }

    private fun strongest(x: Float, y: Float): PadAction? = when {
        maxOf(abs(x), abs(y)) < engage -> null
        abs(x) >= abs(y) -> if (x < 0) PadAction.Left else PadAction.Right
        else -> if (y < 0) PadAction.Up else PadAction.Down
    }
}
