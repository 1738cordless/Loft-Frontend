package dev.cordless.loft.data.scrape

import kotlinx.serialization.Serializable

/** Below this many lines a background has to be stretched on the screen of a handheld. */
internal const val SHARP_BACKGROUND = 1080

/** Vertical detail remaining after a 16:9 crop. Extra width in a banner gets discarded. */
internal fun cropLines(width: Int, height: Int): Int =
    minOf(width.toLong() * 9 / 16, height.toLong()).coerceAtLeast(0).toInt()

/**
 * Which part of a picture shows where it is cut to fit. [x] and [y] run from -1, the left or upper end, to 1, and 0 is
 * the middle. [zoom] is how much closer it is than it has to be.
 */
@Serializable
data class Framing(val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f) {
    val isPlain get() = this == Framing()

    /** The share of the picture that shows in a window, across and down. Both are shapes, width divided by height. */
    fun share(picture: Float, window: Float): Pair<Float, Float> =
        minOf(1f, window / picture) / zoom to minOf(1f, picture / window) / zoom

    /** Pushes the picture by this share of the window. The same one when it already ends there. */
    fun pushed(across: Float, down: Float, picture: Float, window: Float): Framing {
        val (wide, high) = share(picture, window)
        return copy(x = pushed(x, across, wide), y = pushed(y, down, high))
    }

    private fun pushed(at: Float, by: Float, share: Float): Float {
        // What does not show on both sides together, in windows.
        val spare = 1f / share - 1f
        return if (by == 0f || spare < 0.005f) at else (at - 2f * by / spare).coerceIn(-1f, 1f)
    }

    fun zoomed(by: Float) = copy(zoom = (zoom + by).coerceIn(1f, CLOSEST))

    companion object {
        const val CLOSEST = 2.5f
    }
}
