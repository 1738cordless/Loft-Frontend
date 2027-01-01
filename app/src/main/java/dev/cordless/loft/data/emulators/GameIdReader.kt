package dev.cordless.loft.data.emulators

import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** The small text files that stand for a game an emulator has installed. Their first line says which one. */
private val storeShortcuts = setOf("steam", "epic", "gog", "amazon", "pcgame")
private val titleShortcuts = setOf("psvita", "ps3")

/** Files that only stand for a game kept somewhere else, by their ending. Their size says nothing about it. */
val shortcutEndings: Set<String> = storeShortcuts + titleShortcuts + setOf("nutshell", "desktop", "scummvm")

private const val LINE_AT_MOST = 1024
private const val SFO_AT_MOST = 64 * 1024
private const val PACKAGE_HEADER = 0x60
private const val CONTENT_ID = 0x30
private const val CONTENT_ID_LENGTH = 36
private const val ENTRIES_AT_MOST = 20_000
private const val PACKED_AT_MOST = 64L * 1024 * 1024
private const val UNPACKED_AT_MOST = 256L * 1024 * 1024

private val label = Regex("""^\[[A-Za-z_]{1,24}]\s*""")
private val storeNumber = Regex("[1-9][0-9]{0,19}")
private val vitaTitle = Regex("[A-Z0-9]{9}")
private val ps3Title = Regex("[A-Z]{4}[0-9]{5}")

// A ScummVM target, maybe with its engine in front. It ends up on a command line, so it can't start with a dash.
private val scummTarget = Regex("(?:[A-Za-z0-9_]{1,32}:)?[A-Za-z0-9_][A-Za-z0-9_-]{0,63}")
private val vitaInName = Regex("(?<![A-Za-z0-9])PCS[A-Z][0-9]{5}(?![A-Za-z0-9])")
private val ps3InName = Regex("(?<![A-Za-z0-9])[BNM][A-Z]{3}[0-9]{5}(?![A-Za-z0-9])")
private val contentId = Regex("[A-Z]{2}[0-9]{4}-([A-Z0-9]{9})_[0-9]{2}-[A-Za-z0-9_-]{16}")
private val sfoInside = Regex("(?:.*/)?sce_sys/param\\.sfo", RegexOption.IGNORE_CASE)

/**
 * What an emulator calls the game in this file, or null when the file does not say. It only ever returns a plain
 * number, a title ID or a ScummVM target, never any other text. [open] gives the content; it is read from the start, up to a
 * limit, and closed again.
 */
fun readGameId(fileName: String, open: () -> InputStream?): String? {
    val ending = extensionOf(fileName)
    val inside = try {
        open()?.use { content ->
            when (ending) {
                in storeShortcuts -> idInText(content, storeNumber)
                "scummvm" -> firstLine(content).takeIf(scummTarget::matches)
                "ps3" -> idInText(content, ps3Title)
                "psvita" -> idInText(content, vitaTitle)
                "sfo" -> idInSfo(content.upTo(SFO_AT_MOST + 1))
                "vpk", "zip" -> idInArchive(content)
                "pkg" -> idInPackage(content.upTo(PACKAGE_HEADER))
                else -> null
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        // A name in the archive that is not text.
        null
    }
    // An empty shortcut or a damaged archive can still have it in its name.
    return inside ?: when (ending) {
        "ps3" -> ps3InName.find(fileName)?.value
        "psvita", "vpk", "zip", "pkg" -> vitaInName.find(fileName)?.value
        else -> null
    }
}

private fun firstLine(content: InputStream): String =
    content.upTo(LINE_AT_MOST).decodeToString().removePrefix("\uFEFF").lineSequence().first().trim()

private fun idInText(content: InputStream, shape: Regex): String? =
    firstLine(content).replaceFirst(label, "").uppercase().takeIf(shape::matches)

private fun idInSfo(content: ByteArray): String? =
    if (content.size > SFO_AT_MOST) null else sfoTexts(content)?.get("TITLE_ID")?.takeIf(vitaTitle::matches)

/** Reads from the front and stops at the first file that says it, so a big archive is not unpacked. */
private fun idInArchive(content: InputStream): String? {
    var left = UNPACKED_AT_MOST
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    ZipInputStream(Capped(content, PACKED_AT_MOST)).use { zip ->
        repeat(ENTRIES_AT_MOST) {
            val entry = zip.nextEntry ?: return null
            if (!entry.isDirectory && sfoInside.matches(entry.name.replace('\\', '/'))) {
                idInSfo(zip.upTo(SFO_AT_MOST + 1))?.let { return it }
            }
            while (true) {
                if (Thread.interrupted()) throw InterruptedException()
                val count = zip.read(buffer)
                if (count < 0) break
                left -= count
                if (left < 0) return null
            }
        }
    }
    return null
}

private fun idInPackage(header: ByteArray): String? {
    if (header.size < CONTENT_ID + CONTENT_ID_LENGTH) return null
    if (header[0] != 0x7F.toByte() || header.decodeToString(1, 4) != "PKG") return null
    val id = header.decodeToString(CONTENT_ID, CONTENT_ID + CONTENT_ID_LENGTH)
    return contentId.matchEntire(id)?.groupValues?.get(1)
}

/** Everything up to [most] bytes. Streams of other apps may hand over a few bytes at a time. */
internal fun InputStream.upTo(most: Int): ByteArray {
    val content = ByteArray(most)
    var size = 0
    while (size < most) {
        val count = read(content, size, most - size)
        if (count < 0) break
        size += count
    }
    return content.copyOf(size)
}

/** Ends with an error after [left] bytes, so nothing reads a whole disc by accident. */
private class Capped(private val source: InputStream, private var left: Long) : InputStream() {
    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(into: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left <= 0) throw IOException("too long")
        val count = source.read(into, offset, minOf(length.toLong(), left).toInt())
        if (count > 0) left -= count
        return count
    }
}
