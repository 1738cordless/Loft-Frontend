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

    /** Keeps the file itself where it fits. What has to be written anew gets nearly no loss, and a low one becomes as high as a screen. */
    override fun keep(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture? {
        val isLow = shape.width >= shape.height * 1.4f && shape.height in LEAST_ENLARGED until SHARP_BACKGROUND
        val fits = max(shape.width, shape.height) <= longestSide
        // Photos can say where they were taken. Those are written anew, which leaves that out.
        val isPlain = shape.format == MediaFormat.WebP || (shape.format == MediaFormat.Jpeg && !mentionsCamera(content)) ||
            (shape.format == MediaFormat.Png && content.size <= MOST_KEPT)
        return try {
            if (fits && !isLow && isPlain) {
                val small = BitmapFactory.decodeByteArray(content, 0, content.size, BitmapFactory.Options().apply { inSampleSize = 8 }) ?: return null
                val (colour, brightness) = averageOf(small)
                small.recycle()
                return ConvertedPicture(content, shape.width, shape.height, colour, brightness, shape.format)
            }
            val decoded = BitmapFactory.decodeByteArray(content, 0, content.size) ?: return null
            val fitted = when {
                isLow && !decoded.hasAlpha() -> larger(decoded)
                fits -> decoded
                else -> (longestSide.toFloat() / max(decoded.width, decoded.height)).let { decoded.scale((decoded.width * it).roundToInt(), (decoded.height * it).roundToInt(), true) }
            }
            val out = ByteArrayOutputStream()
            if (!fitted.compress(Bitmap.CompressFormat.WEBP_LOSSY, FINE, out)) return null
            val (colour, brightness) = averageOf(fitted)
            ConvertedPicture(out.toByteArray(), fitted.width, fitted.height, colour, brightness).also {
                if (fitted !== decoded) fitted.recycle()
                decoded.recycle()
            }
        } catch (_: OutOfMemoryError) {
            convert(content, shape, longestSide)
        }
    }

    private fun larger(small: Bitmap): Bitmap {
        val scale = (SCREEN_HEIGHT.toFloat() / small.height).coerceIn(1f, MOST_ENLARGED)
        val width = (small.width * scale).roundToInt()
        val height = (small.height * scale).roundToInt()
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        return Bitmap.createBitmap(enlarged(pixels, small.width, small.height, width, height), width, height, Bitmap.Config.ARGB_8888)
    }

    private fun mentionsCamera(content: ByteArray): Boolean =
        String(content, 0, minOf(content.size, 4096), Charsets.ISO_8859_1).contains("Exif")

    /** A picture in a few pixels, to tell whether two files show the same one. */
    fun sketch(content: ByteArray): IntArray? {
        val picture = BitmapFactory.decodeByteArray(content, 0, content.size, BitmapFactory.Options().apply { inSampleSize = 2 }) ?: return null
        val small = picture.scale(SAMPLE, SAMPLE, true)
        return IntArray(SAMPLE * SAMPLE).also { small.getPixels(it, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE) }
    }

    private fun averageOf(picture: Bitmap): Pair<Int?, Float?> {
        val small = picture.scale(SAMPLE, SAMPLE, true)
        val pixels = IntArray(SAMPLE * SAMPLE)
        small.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        if (small !== picture) small.recycle()
        return averageColour(pixels)
    }

    private companion object {
        const val QUALITY = 90
        const val FINE = 96
        const val MOST_KEPT = 6 * 1024 * 1024
        const val SCREEN_HEIGHT = 1080
        const val MOST_ENLARGED = 2f
        const val LEAST_ENLARGED = 400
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
