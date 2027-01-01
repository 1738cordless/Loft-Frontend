package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Rect
import dev.cordless.loft.ui.theme.Motion
import kotlin.math.abs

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
 * All edges share one clock. Each move starts from the last drawn bounds, without carrying
 * velocity from the previous direction. A small lead is limited by tile size, not jump length.
 *
 * Only the distance to the target is animated. When a list scrolls under the cursor the target moves
 * and the cursor stays on it, without any lag.
 */
class CursorMotion {
    private var offset = Rect.Zero
    private var corner = 0f
    private var elapsed = 0f
    private var remaining = 0f
    private var leadX = 0f
    private var leadY = 0f

    val isMoving get() = remaining > 0f

    /** Starts from where the cursor is drawn now. The very next picture still shows it there. */
    fun travel(from: Rect, fromRadius: Float, to: Rect, toRadius: Float) {
        offset = Rect(from.left - to.left, from.top - to.top, from.right - to.right, from.bottom - to.bottom)
        corner = fromRadius - toRadius
        leadX = minOf(abs(offset.center.x), to.width) * MAX_STRETCH
        leadY = minOf(abs(offset.center.y), to.height) * MAX_STRETCH
        elapsed = 0f
        remaining = if (from == to && corner == 0f) 0f else 1f
    }

    fun stop() {
        remaining = 0f
    }

    fun step(seconds: Float) {
        if (!isMoving) return
        elapsed += seconds.coerceAtLeast(0f)
        remaining = 1f - Motion.Standard.transform((elapsed * 1000f / Motion.FAST).coerceAtMost(1f))
    }

    fun rectFor(target: Rect): Rect {
        if (!isMoving) return target
        val r = remaining
        // The previous stretch decays with r; even repeated interruptions cannot accumulate it.
        val pulse = r * (1f - r) / 2f
        val dx = leadX * pulse
        val dy = leadY * pulse
        val left = target.left + offset.left * r - dx
        val top = target.top + offset.top * r - dy
        return Rect(left, top, maxOf(left, target.right + offset.right * r + dx), maxOf(top, target.bottom + offset.bottom * r + dy))
    }

    fun radiusFor(target: Float) = (target + corner * remaining).coerceAtLeast(0f)

    private companion object {
        const val MAX_STRETCH = 0.1f
    }
}
