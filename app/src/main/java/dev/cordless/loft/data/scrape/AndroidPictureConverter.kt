package dev.cordless.loft.data.scrape

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Android's own decoder and WebP writer. Writing the picture anew also drops any hidden data that came with it. */
class AndroidPictureConverter : PictureConverter {
    override fun convert(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture? {
        val longest = max(shape.width, shape.height)
        val options = BitmapFactory.Options().apply {
            // Decoding at half or a quarter of the size already saves most of the memory.
            inSampleSize = generateSequence(1) { it * 2 }.takeWhile { longest / it >= longestSide }.lastOrNull() ?: 1
        }
        val decoded = try {
            BitmapFactory.decodeByteArray(content, 0, content.size, options)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        val scale = longestSide.toFloat() / max(decoded.width, decoded.height)
        val fitted = if (scale >= 1f) decoded else decoded.scale(
            max(1, (decoded.width * scale).roundToInt()), max(1, (decoded.height * scale).roundToInt()), true,
        )
        val out = ByteArrayOutputStream()
        if (!fitted.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, out)) return null
        val (colour, brightness) = averageOf(fitted)
        val result = ConvertedPicture(out.toByteArray(), fitted.width, fitted.height, colour, brightness)
        if (fitted !== decoded) fitted.recycle()
        decoded.recycle()
        return result
    }

    private fun averageOf(picture: Bitmap): Pair<Int?, Float?> {
        val small = picture.scale(SAMPLE, SAMPLE, true)
        val pixels = IntArray(SAMPLE * SAMPLE)
        small.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        if (small !== picture) small.recycle()
        return averageColour(pixels)
    }

    private companion object {
        const val QUALITY = 86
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
