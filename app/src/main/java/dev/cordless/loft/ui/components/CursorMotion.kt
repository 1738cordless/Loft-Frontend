package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.sqrt

/** Carry the fill a cell and its gutter. On longer jumps only the outline crosses the intervening UI. */
internal fun cursorFillAlpha(bounds: Rect, target: Rect, fromFilled: Boolean = true): Float {
    if (bounds.isEmpty || target.isEmpty) return 0f
    val away = maxOf(
        abs(bounds.left - target.left), abs(bounds.right - target.right),
        abs(bounds.top - target.top), abs(bounds.bottom - target.bottom),
    ) / target.minDimension
    // From a pin, wait until the trailing edge is inside the destination half of the move.
    return if (fromFilled) ((2f - away) / 0.75f).coerceIn(0f, 1f) else (1f - 2f * away).coerceIn(0f, 1f)
}

/**
 * How the cursor travels. Its four edges are springs of their own: the ones in front go ahead and the
 * ones behind catch up, so it stretches towards where you are going and then closes around it.
 *
 * Only the distance to the target is animated. When a list scrolls under the cursor the target moves
 * and the cursor stays on it, without any lag.
 */
class CursorMotion {
    private val away = FloatArray(EDGES)
    private val speed = FloatArray(EDGES)
    private val stiffness = FloatArray(EDGES) { FRONT }

    val isMoving get() = away.indices.any { abs(away[it]) > CLOSE || abs(speed[it]) > SLOW }

    /** Starts from where the cursor is drawn now. The very next picture still shows it there. */
    fun travel(from: Rect, fromRadius: Float, to: Rect, toRadius: Float) {
        away[LEFT] = from.left - to.left
        away[TOP] = from.top - to.top
        away[RIGHT] = from.right - to.right
        away[BOTTOM] = from.bottom - to.bottom
        away[CORNER] = fromRadius - toRadius
        val across = to.center.x - from.center.x
        val down = to.center.y - from.center.y
        stiffness[LEFT] = if (across > 1f) BEHIND else FRONT
        stiffness[RIGHT] = if (across < -1f) BEHIND else FRONT
        stiffness[TOP] = if (down > 1f) BEHIND else FRONT
        stiffness[BOTTOM] = if (down < -1f) BEHIND else FRONT
    }

    fun stop() {
        away.fill(0f)
        speed.fill(0f)
    }

    /** Small fixed steps, so a slow frame can never make the springs overshoot wildly. */
    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, LONGEST_FRAME)
        while (left > 0f) {
            val dt = minOf(left, STEP)
            for (i in 0 until EDGES) {
                val pull = -stiffness[i] * away[i] - 2 * DAMPING * sqrt(stiffness[i]) * speed[i]
                speed[i] += pull * dt
                away[i] += speed[i] * dt
            }
            left -= dt
        }
        if (!isMoving) stop()
    }

    fun rectFor(target: Rect): Rect {
        val left = target.left + away[LEFT]
        val top = target.top + away[TOP]
        return Rect(left, top, maxOf(left, target.right + away[RIGHT]), maxOf(top, target.bottom + away[BOTTOM]))
    }

    fun radiusFor(target: Float) = (target + away[CORNER]).coerceAtLeast(0f)

    private companion object {
        const val LEFT = 0
        const val TOP = 1
        const val RIGHT = 2
        const val BOTTOM = 3
        const val CORNER = 4
        const val EDGES = 5
        const val FRONT = 1100f
        const val BEHIND = 420f
        const val DAMPING = 0.88f
        const val STEP = 0.004f
        const val LONGEST_FRAME = 0.05f
        const val CLOSE = 0.3f
        const val SLOW = 4f
    }
}
