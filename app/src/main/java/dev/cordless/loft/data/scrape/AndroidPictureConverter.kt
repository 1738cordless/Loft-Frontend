package dev.cordless.loft.data.scrape

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** The largest power of two that still leaves enough pixels for the final resize. */
internal fun decodeSample(side: Int, target: Int) = Integer.highestOneBit(max(1, side / target))

/** MediaCache has already checked byte and pixel limits. Never manufacture detail by enlarging a short banner. */
internal fun keepOriginal(shape: MediaShape, content: ByteArray, longestSide: Int): Boolean =
    max(shape.width, shape.height) <= longestSide && when (shape.format) {
        MediaFormat.WebP, MediaFormat.Png -> true
        MediaFormat.Jpeg -> !String(content, 0, minOf(content.size, 4096), Charsets.ISO_8859_1).contains("Exif")
        else -> false
    }

/** Android's own decoder and WebP writer. */
class AndroidPictureConverter : PictureConverter {
    override fun convert(content: ByteArray, shape: MediaShape, longestSide: Int) = encode(content, shape, longestSide, QUALITY)

    override fun keep(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture? {
        if (keepOriginal(shape, content, longestSide)) {
            val (colour, brightness) = averageColour(sketch(content, shape) ?: return null)
            return ConvertedPicture(content, shape.width, shape.height, colour, brightness, shape.format)
        }
        // Limit the working bitmap for large photos that have to be rewritten.
        val side = if (shape.width < shape.height * 2) minOf(longestSide, 2560) else longestSide
        return encode(content, shape, side, FINE)
    }

    private fun encode(content: ByteArray, shape: MediaShape, side: Int, quality: Int): ConvertedPicture? =
        decoded(content, decodeSample(max(shape.width, shape.height), side)) { picture ->
            val scale = side.toFloat() / max(picture.width, picture.height)
            val fitted = if (scale >= 1f) picture else picture.scale(
                max(1, (picture.width * scale).roundToInt()), max(1, (picture.height * scale).roundToInt()), true,
            )
            try {
                val out = ByteArrayOutputStream()
                if (!fitted.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out)) return@decoded null
                val (colour, brightness) = averageColour(pixelsOf(fitted))
                ConvertedPicture(out.toByteArray(), fitted.width, fitted.height, colour, brightness)
            } finally {
                if (fitted !== picture) fitted.recycle()
            }
        }

    /** A picture in a few pixels, to tell whether two files show the same one. */
    fun sketch(content: ByteArray): IntArray? = shapeOf(content)?.takeIf { it.isPicture }?.let { sketch(content, it) }

    private fun sketch(content: ByteArray, shape: MediaShape): IntArray? =
        decoded(content, decodeSample(minOf(shape.width, shape.height), SAMPLE * 4), ::pixelsOf)

    private fun <T> decoded(content: ByteArray, sample: Int, use: (Bitmap) -> T?): T? = try {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(content, 0, content.size, options)?.let { picture ->
            try { use(picture) } finally { picture.recycle() }
        }
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun pixelsOf(picture: Bitmap): IntArray {
        val small = picture.scale(SAMPLE, SAMPLE, true)
        return try {
            IntArray(SAMPLE * SAMPLE).also { small.getPixels(it, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE) }
        } finally {
            if (small !== picture) small.recycle()
        }
    }

    private companion object {
        const val QUALITY = 90
        const val FINE = 96
        const val SAMPLE = 16
    }
}

/** The average of the pixels that can be seen, and its brightness as the eye weighs it. */
internal fun averageColour(pixels: IntArray): Pair<Int?, Float?> {
    var weight = 0L
    var red = 0L
    var green = 0L
    var blue = 0L
    for (pixel in pixels) {
        val alpha = pixel ushr 24
        weight += alpha
        red += alpha * (pixel shr 16 and 0xFF)
        green += alpha * (pixel shr 8 and 0xFF)
        blue += alpha * (pixel and 0xFF)
    }
    if (weight == 0L) return null to null
    val r = (red / weight).toInt()
    val g = (green / weight).toInt()
    val b = (blue / weight).toInt()
    return ((r shl 16) or (g shl 8) or b) to (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
}
