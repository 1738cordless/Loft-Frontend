package dev.cordless.loft.data.emulators

private const val HEADER = 20
private const val ROW = 16
private const val TEXT = 0x0204
private const val BARE_TEXT = 0x0004

// Real files have a few dozen entries.
private const val MOST_ROWS = 256

/**
 * The texts in a PARAM.SFO, the small file in which a PlayStation game says what it is called. Null when it is not
 * one. A row that points outside the file is passed over, so a broken file can only say less.
 */
internal fun sfoTexts(content: ByteArray): Map<String, String>? {
    fun byte(at: Int) = content[at].toInt() and 0xFF
    fun short(at: Int) = byte(at) or (byte(at + 1) shl 8)
    fun int(at: Int) = short(at).toLong() or (short(at + 2).toLong() shl 16)
    fun textAt(from: Long, atMost: Long): String? {
        if (from !in 0L until content.size.toLong()) return null
        val end = minOf(from + atMost, content.size.toLong()).toInt()
        val stop = (from.toInt() until end).firstOrNull { content[it] == 0.toByte() } ?: end
        return content.decodeToString(from.toInt(), stop)
    }

    if (content.size < HEADER || byte(0) != 0 || content.decodeToString(1, 4) != "PSF") return null
    val keys = int(8)
    val values = int(12)
    val rows = minOf(int(16), MOST_ROWS.toLong()).toInt()
    return buildMap {
        for (row in 0 until rows) {
            val at = HEADER + row * ROW
            if (at + ROW > content.size) break
            if (short(at + 2) != TEXT && short(at + 2) != BARE_TEXT) continue
            val key = textAt(keys + short(at), content.size.toLong()) ?: continue
            val value = textAt(values + int(at + 12), int(at + 4)) ?: continue
            if (key.isNotEmpty()) putIfAbsent(key, value)
        }
    }
}
