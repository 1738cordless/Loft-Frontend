package dev.cordless.loft.data.library

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

private val CueFile = Regex(
    """^\s*FILE\s+(?:"([^"]+)".*|(.+?)(?:\s+(?:BINARY|MOTOROLA|AIFF|WAVE|MP3|FLAC|OGG))?)\s*$""", RegexOption.IGNORE_CASE,
)

/** The files a cue sheet names, once each and in order. Null when it is not text. */
internal fun cueFiles(content: ByteArray): List<String>? = textOf(content)?.lineSequence()
    ?.mapNotNull { line -> CueFile.matchEntire(line)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } }
    ?.distinct()?.toList()

/** The entries of an M3U playlist, once each and in order. Null when it is not text. */
internal fun m3uEntries(content: ByteArray): List<String>? = textOf(content)?.lineSequence()
    ?.map { it.trim() }?.filterNot { it.isEmpty() || it.startsWith("#") }
    ?.distinct()?.toList()

/** Old tools wrote these lists in whatever encoding their computer used. */
private fun textOf(content: ByteArray): String? {
    fun startsWith(vararg mark: Int) = content.size >= mark.size && mark.indices.all { content[it] == mark[it].toByte() }
    val text = when {
        startsWith(0xFF, 0xFE) -> String(content, Charsets.UTF_16LE)
        startsWith(0xFE, 0xFF) -> String(content, Charsets.UTF_16BE)
        else -> strictUtf8(content) ?: String(content, Charset.forName("windows-1252"))
    }
    return text.removePrefix("\uFEFF").takeUnless { '\u0000' in it }
}

private fun strictUtf8(content: ByteArray): String? = try {
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString()
} catch (_: CharacterCodingException) {
    null
}
