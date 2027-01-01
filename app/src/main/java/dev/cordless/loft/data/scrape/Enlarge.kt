package dev.cordless.loft.data.scrape

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A larger copy of a picture, made with a curve through four pixels each way instead of a straight line through two. Edges
 * stay edges, where the graphics chip would stretch them soft. [pixels] are 0xAARRGGBB, and the copy is solid.
 */
internal fun enlarged(pixels: IntArray, width: Int, height: Int, toWidth: Int, toHeight: Int): IntArray {
    require(pixels.size == width * height && toWidth >= width && toHeight >= height)
    val across = Taps(width, toWidth)
    val wide = IntArray(toWidth * height)
    for (y in 0 until height) for (x in 0 until toWidth) {
        wide[y * toWidth + x] = mixed(across, x) { pixels[y * width + it] }
    }
    val down = Taps(height, toHeight)
    val out = IntArray(toWidth * toHeight)
    for (y in 0 until toHeight) for (x in 0 until toWidth) {
        out[y * toWidth + x] = mixed(down, y) { wide[it * toWidth + x] }
    }
    return out
}

/** Which four pixels each new one is made of, and how much of each. */
private class Taps(from: Int, to: Int) {
    val places = IntArray(to * 4)
    val shares = FloatArray(to * 4)

    init {
        for (i in 0 until to) {
            val at = (i + 0.5f) * from / to - 0.5f
            val first = floor(at).toInt() - 1
            for (tap in 0 until 4) {
                places[i * 4 + tap] = (first + tap).coerceIn(0, from - 1)
                shares[i * 4 + tap] = curve(abs(at - (first + tap)))
            }
        }
    }

    /** The well known cubic curve, a little steeper than usual so that it also sharpens. */
    private fun curve(x: Float): Float = when {
        x < 1f -> ((STEEP + 2) * x - (STEEP + 3)) * x * x + 1
        x < 2f -> ((STEEP * x - 5 * STEEP) * x + 8 * STEEP) * x - 4 * STEEP
        else -> 0f
    }

    private companion object { const val STEEP = -0.75f }
}

private inline fun mixed(taps: Taps, index: Int, pixel: (Int) -> Int): Int {
    var red = 0f
    var green = 0f
    var blue = 0f
    for (i in index * 4 until index * 4 + 4) {
        val share = taps.shares[i]
        val colour = pixel(taps.places[i])
        red += (colour shr 16 and 0xFF) * share
        green += (colour shr 8 and 0xFF) * share
        blue += (colour and 0xFF) * share
    }
    return (0xFF shl 24) or (whole(red) shl 16) or (whole(green) shl 8) or whole(blue)
}

private fun whole(value: Float) = value.roundToInt().coerceIn(0, 255)

/** How far two small sketches of a picture are apart, from 0 for the same one to 255. */
internal fun apart(one: IntArray, other: IntArray): Float {
    if (one.size != other.size || one.isEmpty()) return 255f
    var sum = 0L
    for (i in one.indices) for (shift in intArrayOf(0, 8, 16)) sum += abs((one[i] shr shift and 0xFF) - (other[i] shr shift and 0xFF))
    return sum / (one.size * 3f)
}
