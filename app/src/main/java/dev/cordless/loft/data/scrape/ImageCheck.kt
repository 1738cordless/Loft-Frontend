package dev.cordless.loft.data.scrape

enum class MediaFormat(val ending: String) { Png("png"), Jpeg("jpg"), WebP("webp"), Gif("gif"), Mp4("mp4"), WebM("webm"), Pdf("pdf") }

/** What the content itself says it is. The size is 0 when it is not a picture. */
data class MediaShape(val format: MediaFormat, val width: Int = 0, val height: Int = 0) {
    val isPicture get() = format <= MediaFormat.Gif
}

private const val LONGEST_SIDE = 16_384
private const val MOST_PIXELS = 50_000_000L
private const val LEAST_SIDE = 8

/**
 * Looks at the first bytes, never at the name or what the server called it. Null when it is none of the known
 * kinds, or a picture so large that decoding it could take all memory.
 */
fun shapeOf(content: ByteArray): MediaShape? {
    val bytes = Bytes(content)
    val shape = when {
        bytes.has(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) && bytes.text(12, "IHDR") ->
            MediaShape(MediaFormat.Png, bytes.big32(16), bytes.big32(20))
        bytes.has(0, 0xFF, 0xD8, 0xFF) -> jpegShape(bytes)
        bytes.text(0, "GIF87a") || bytes.text(0, "GIF89a") -> MediaShape(MediaFormat.Gif, bytes.little16(6), bytes.little16(8))
        bytes.text(0, "RIFF") && bytes.text(8, "WEBP") -> webpShape(bytes)
        bytes.text(4, "ftyp") -> MediaShape(MediaFormat.Mp4)
        bytes.has(0, 0x1A, 0x45, 0xDF, 0xA3) -> MediaShape(MediaFormat.WebM)
        bytes.text(0, "%PDF-") -> MediaShape(MediaFormat.Pdf)
        else -> null
    } ?: return null
    if (!shape.isPicture) return shape
    val isSane = shape.width in LEAST_SIDE..LONGEST_SIDE && shape.height in LEAST_SIDE..LONGEST_SIDE &&
        shape.width.toLong() * shape.height <= MOST_PIXELS
    return shape.takeIf { isSane }
}

/** Reads past the end give 0, so a file that was cut off fails the size check instead of crashing. */
private class Bytes(private val content: ByteArray) {
    val size get() = content.size
    fun at(place: Int): Int = if (place in content.indices) content[place].toInt() and 0xFF else 0
    fun has(from: Int, vararg values: Int) = content.size >= from + values.size && values.indices.all { at(from + it) == values[it] }
    fun text(from: Int, value: String) = content.size >= from + value.length && value.indices.all { at(from + it) == value[it].code }
    fun big16(from: Int) = (at(from) shl 8) or at(from + 1)
    fun big32(from: Int) = (big16(from) shl 16) or big16(from + 2)
    fun little16(from: Int) = at(from) or (at(from + 1) shl 8)
    fun little24(from: Int) = little16(from) or (at(from + 2) shl 16)
}

private fun jpegShape(bytes: Bytes): MediaShape? {
    var place = 2
    while (place + 9 < bytes.size) {
        if (bytes.at(place) != 0xFF) return null
        val marker = bytes.at(place + 1)
        when {
            marker == 0xFF -> place++
            // The frame header. C4, C8 and CC are in the same range but are other tables.
            marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC ->
                return MediaShape(MediaFormat.Jpeg, bytes.big16(place + 7), bytes.big16(place + 5))
            marker == 0x01 || marker in 0xD0..0xD7 -> place += 2
            else -> {
                val length = bytes.big16(place + 2)
                if (length < 2) return null
                place += 2 + length
            }
        }
    }
    return null
}

private fun webpShape(bytes: Bytes): MediaShape? {
    val (width, height) = when {
        bytes.text(12, "VP8X") -> bytes.little24(24) + 1 to bytes.little24(27) + 1
        bytes.text(12, "VP8L") && bytes.at(20) == 0x2F -> {
            val low = bytes.little16(21)
            val high = bytes.little16(23)
            ((low and 0x3FFF) + 1) to (((low shr 14) or (high shl 2)) and 0x3FFF) + 1
        }
        bytes.text(12, "VP8 ") && bytes.has(23, 0x9D, 0x01, 0x2A) -> (bytes.little16(26) and 0x3FFF) to (bytes.little16(28) and 0x3FFF)
        else -> return null
    }
    return MediaShape(MediaFormat.WebP, width, height)
}

/** The same for every kind of picture Loft keeps. */
internal fun isSolidPicture(head: ByteArray): Boolean {
    fun byte(at: Int) = if (at in head.indices) head[at].toInt() and 0xFF else -1
    return when {
        byte(0) == 0xFF && byte(1) == 0xD8 && byte(2) == 0xFF -> true
        // Plain grey and plain colour are the only two kinds of PNG without a place for transparency.
        byte(0) == 0x89 && byte(1) == 0x50 -> byte(25) == 0 || byte(25) == 2
        else -> isSolidWebp(head)
    }
}

/**
 * Whether nothing can be seen through a WebP, told from its first bytes. Android calls every picture in the memory of
 * the graphics chip see-through, so it can't be asked. Anything unclear counts as see-through.
 */
internal fun isSolidWebp(head: ByteArray): Boolean {
    fun says(at: Int, word: String) = head.size >= at + word.length && word.indices.all { head[at + it].toInt() == word[it].code }
    if (!says(0, "RIFF") || !says(8, "WEBP")) return false
    return when {
        says(12, "VP8 ") -> true
        says(12, "VP8L") -> head.size > 24 && head[24].toInt() and 0x10 == 0
        says(12, "VP8X") -> head.size > 20 && head[20].toInt() and 0x12 == 0
        else -> false
    }
}
