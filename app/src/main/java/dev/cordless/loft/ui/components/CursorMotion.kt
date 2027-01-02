package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import dev.cordless.loft.ui.theme.Motion
import kotlin.math.abs

/** Fade the complete ring before it touches the floating dock, not just the part under it. */
internal fun cursorClearance(outline: Rect, dock: Rect?, fade: Float): Float {
    if (dock == null || dock.isEmpty) return 1f
    val horizontal = maxOf(dock.left - outline.right, outline.left - dock.right)
    val vertical = maxOf(dock.top - outline.bottom, outline.top - dock.bottom)
    return (maxOf(horizontal, vertical) / fade.coerceAtLeast(1f)).coerceIn(0f, 1f)
}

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
    private var offset = Offset.Zero
    private var start = Rect.Zero
    private var corner = 0f
    private var elapsed = 0f
    private var remaining = 0f

    val isMoving get() = remaining > 0f

    /** Starts from where the cursor is drawn now. The very next picture still shows it there. */
    fun travel(from: Rect, fromRadius: Float, to: Rect, toRadius: Float) {
        start = from
        offset = from.center - to.center
        corner = fromRadius - toRadius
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
        val pulse = r * (1f - r) * MAX_STRETCH / 2f
        // Follow scrolling by the centre. Interpolate actual sizes, not stale edge offsets:
        // a row measured again while its parent scales can otherwise collapse to a line.
        val center = target.center + offset * r
        val halfWidth = lerp(target.width, start.width, r) / 2f + minOf(abs(offset.x), target.width) * pulse
        val halfHeight = lerp(target.height, start.height, r) / 2f + minOf(abs(offset.y), target.height) * pulse
        return Rect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight)
    }

    fun radiusFor(target: Float) = (target + corner * remaining).coerceAtLeast(0f)

    private companion object {
        const val MAX_STRETCH = 0.1f
    }
}
