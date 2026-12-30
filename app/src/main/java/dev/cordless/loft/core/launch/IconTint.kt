package dev.cordless.loft.core.launch

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val LEAST_COLOUR = 0.04f

/**
 * The mood of a picture: its average hue, weighted towards its colourful pixels, held to a muted
 * strength so it can sit behind text. [pixels] are ARGB. Null when there is no real colour in it.
 */
fun mutedTint(pixels: IntArray): Int? {
    var x = 0.0
    var y = 0.0
    var saturation = 0.0
    var value = 0.0
    var weight = 0.0
    var opaque = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        opaque++
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val high = maxOf(r, g, b)
        val spread = high - minOf(r, g, b)
        if (spread == 0f) continue
        val hue = when (high) {
            r -> ((g - b) / spread + 6) % 6
            g -> (b - r) / spread + 2
            else -> (r - g) / spread + 4
        } * PI / 3
        // The hue is an angle, so it is averaged as a direction: red and red-violet stay red.
        x += cos(hue) * spread
        y += sin(hue) * spread
        saturation += spread / high * spread
        value += high * spread
        weight += spread
    }
    if (opaque == 0 || weight / opaque < LEAST_COLOUR) return null
    val hue = ((atan2(y, x) / (PI / 3) + 6) % 6).toFloat()
    return argb(
        hue,
        (saturation / weight).toFloat().coerceIn(0.25f, 0.5f),
        (value / weight).toFloat().coerceIn(0.55f, 0.75f),
    )
}

/** [hue] runs from 0 to 6. */
private fun argb(hue: Float, saturation: Float, value: Float): Int {
    fun channel(shift: Int): Int {
        val k = (shift + hue) % 6
        return ((value - value * saturation * minOf(k, 4 - k, 1f).coerceAtLeast(0f)) * 255 + 0.5f).toInt()
    }
    return (0xFF shl 24) or (channel(5) shl 16) or (channel(3) shl 8) or channel(1)
}
