package dev.cordless.loft.ui.theme

import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.ThemeRecipe
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/** What a theme takes from a picture: its strongest colour, the next one that is clearly different, and how bright it is. */
data class PictureColours(val near: Int, val far: Int, val vivid: Int, val isDark: Boolean) {
    /** [theme] in these colours, on a calm ground that lets the picture speak. */
    fun on(theme: ThemeRecipe) = theme.copy(
        near = near, far = far, vivid = vivid, tintHue = near, tint = 2, fill = GroundFill.Calm, pattern = GroundPattern.None,
    )
}

/** The colours of a small copy of a picture. Null when there is hardly any colour in it. */
fun coloursOf(pixels: IntArray): PictureColours? {
    val weight = FloatArray(PLACES)
    var light = 0f
    var colour = 0f
    var seen = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        seen++
        val (l, a, b) = labOf(pixel)
        light += l
        val strength = hypot(a, b)
        colour += strength
        // Near black and near white look grey, whatever the numbers say about their colour.
        val counts = (strength - 0.03f).coerceAtLeast(0f) * (1f - abs(l - 0.6f)).coerceIn(0.1f, 1f)
        weight[(Math.toDegrees(atan2(b, a).toDouble()).mod(360.0) / 360 * PLACES).toInt().coerceIn(0, PLACES - 1)] += counts
    }
    if (seen == 0) return null
    // Each place with its neighbours, so a colour on the line between two is not split in half.
    val wide = FloatArray(PLACES) { i -> weight[i] + 0.5f * (weight[(i + 1) % PLACES] + weight[(i + PLACES - 1) % PLACES]) }
    val first = wide.indices.maxBy { wide[it] }
    if (wide[first] / seen < LEAST) return null
    fun apart(i: Int) = abs(i - first).let { minOf(it, PLACES - it) }
    val second = wide.indices.filter { apart(it) >= APART }.maxBy { wide[it] }
    val near = middleOf(first, weight)
    val far = if (wide[second] > wide[first] * 0.2f) middleOf(second, weight) else (near + 45) % 360
    return PictureColours(near, far, (colour / seen * 90).roundToInt().coerceIn(6, ThemeRecipe.STEPS), light / seen < 0.62f)
}

private const val PLACES = 36
private const val APART = 4
private const val LEAST = 0.004f

/** The hue in the middle of a place and its two neighbours, by how much colour each holds. */
private fun middleOf(place: Int, weight: FloatArray): Int {
    val parts = (-1..1).map { it to weight[(place + it).mod(PLACES)] }
    val sum = parts.sumOf { it.second.toDouble() }.coerceAtLeast(1e-9)
    val shift = parts.sumOf { it.first * it.second.toDouble() } / sum
    return ((place + 0.5 + shift) * 360 / PLACES).roundToInt().mod(360)
}

/** The way back from the colours of a screen to the wheel that [oklch] works with. */
private fun labOf(pixel: Int): Triple<Float, Float, Float> {
    fun linear(shift: Int) = ((pixel shr shift and 255) / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    val r = linear(16)
    val g = linear(8)
    val b = linear(0)
    val long = cbrt(0.41222146f * r + 0.53633255f * g + 0.051445995f * b)
    val mid = cbrt(0.2119035f * r + 0.6806996f * g + 0.10739696f * b)
    val short = cbrt(0.08830246f * r + 0.28171885f * g + 0.6299787f * b)
    return Triple(
        0.21045426f * long + 0.7936178f * mid - 0.004072047f * short,
        1.9779985f * long - 2.4285922f * mid + 0.4505937f * short,
        0.025904037f * long + 0.78277177f * mid - 0.80867577f * short,
    )
}
