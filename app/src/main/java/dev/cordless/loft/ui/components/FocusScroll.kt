package dev.cordless.loft.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import dev.cordless.loft.ui.theme.Motion

/** Signed movement inside the usable window. An oversized row keeps its leading edge visible. */
internal fun edgeDelta(offset: Int, size: Int, start: Int, end: Int): Int =
    offset - offset.coerceIn(start, maxOf(start, end - size))

/** Expose one pixel of the next row for measurement, not a guessed row height. */
internal fun edgeProbe(forward: Boolean, edge: Int, boundary: Int, spacing: Int): Int =
    if (forward) maxOf(1, edge + spacing + 1 - boundary) else minOf(-1, edge - spacing - 1 - boundary)

internal suspend fun ScrollableState.moveFocusBy(distance: Int, reduced: Boolean) {
    if (distance == 0 || (distance < 0 && !canScrollBackward) || (distance > 0 && !canScrollForward)) {
        if (isScrollInProgress) stopScroll()
        return
    }
    if (reduced) scrollBy(distance.toFloat()) else animateScrollBy(distance.toFloat(), Motion.fast())
}

/** The physical window includes the padding. Only the final resting position must clear it. */
internal data class FocusStep(val distance: Int, val measured: Boolean)

internal fun focusStep(
    index: Int, item: Int, offset: Int, size: Int, start: Int, end: Int, before: Int, after: Int, gap: Int,
    inset: Int = 0,
): FocusStep = when {
    item < index -> FocusStep(edgeProbe(true, offset + size, end, gap), false)
    item > index -> FocusStep(edgeProbe(false, offset, start, gap), false)
    else -> {
        val fade = minOf(inset, maxOf(0, end - after - start - before - size) / 2)
        FocusStep(edgeDelta(offset, size, start + before + fade, end - after - fade), true)
    }
}

/** Called from a focus-keyed effect: a new press or touch cancels the previous glide. */
internal suspend fun LazyGridState.revealFocus(index: Int, reduced: Boolean) {
    if (index < 0) return
    followFocus(reduced, seek = { forward -> scrollToItem(index, if (forward) 1 - layoutInfo.viewportEndOffset else 0) }) {
        val info = layoutInfo
        val shown = info.visibleItemsInfo
        if (index >= info.totalItemsCount || shown.isEmpty()) return@followFocus null
        val cell = shown.firstOrNull { it.index == index } ?: if (index < shown.first().index) shown.first() else shown.last()
        focusStep(index, cell.index, cell.offset.y, cell.size.height, info.viewportStartOffset, info.viewportEndOffset,
            info.beforeContentPadding, info.afterContentPadding, info.mainAxisItemSpacing)
    }
}

/** Lists may mix small rows, headings and tall previews, or run horizontally. */
internal suspend fun LazyListState.revealFocus(index: Int, reduced: Boolean, inset: Int = 0) {
    if (index < 0) return
    followFocus(reduced, seek = { forward -> scrollToItem(index, if (forward) 1 - layoutInfo.viewportEndOffset else 0) }) {
        val info = layoutInfo
        val shown = info.visibleItemsInfo
        if (index >= info.totalItemsCount || shown.isEmpty()) return@followFocus null
        val row = shown.firstOrNull { it.index == index } ?: if (index < shown.first().index) shown.first() else shown.last()
        focusStep(index, row.index, row.offset, row.size, info.viewportStartOffset, info.viewportEndOffset,
            info.beforeContentPadding, info.afterContentPadding, info.mainAxisItemSpacing, inset)
    }
}

private suspend fun ScrollableState.followFocus(
    reduced: Boolean, seek: suspend (forward: Boolean) -> Unit, measure: () -> FocusStep?,
) {
    // Entering scroll waits for first layout and stops a leftover fling on the handoff to pad.
    // At most two rows of catch-up, even when repeats arrive faster than frames.
    scroll {
        repeat(2) {
            val next = measure() ?: return@scroll
            if (next.measured || scrollBy(next.distance.toFloat()) == 0f) return@scroll
        }
    }
    val next = measure() ?: return
    if (next.measured) return moveFocusBy(next.distance, reduced)

    // A distant restoration or page shortcut skips intervening rows. Enter from the near
    // edge here too, then finish using the destination's real size rather than an estimate.
    seek(next.distance > 0)
    val at = measure() ?: return
    if (at.measured) moveFocusBy(at.distance, reduced)
}
