package dev.cordless.loft.data.scrape

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import javax.xml.parsers.ParserConfigurationException
import javax.xml.parsers.SAXParserFactory

/** One game of a gamelist.xml. [path] and [media] are written by another program and are only ever looked up, never opened. */
data class GameListEntry(val path: String, val facts: GameFacts, val media: Map<MediaKind, String>)

/** [isWhole] is false when the file broke off or had too much in it, and only its first part is here. */
data class GameList(val entries: List<GameListEntry>, val isWhole: Boolean)

internal const val MOST_GAME_LIST_BYTES = 16 * 1024 * 1024
private const val MOST_ENTRIES = 50_000
private const val MOST_DEPTH = 32

private val XmlDeclaration = Regex("""^\s*<\?xml[^>]*\?>""")
private val Declarations = Regex("""<!\s*(?:DOCTYPE|ENTITY)""", RegexOption.IGNORE_CASE)

/**
 * Null when it is not a file Loft wants to read. A document type is refused before any parser sees it: that is
 * the only door to outside files and to entities that grow without end, and Android's parser has no switch for it.
 */
fun parseGameList(content: ByteArray): GameList? {
    if (content.size > MOST_GAME_LIST_BYTES) return null
    // The text is decoded here, so the parser can't read it in another encoding than the one that was checked.
    val text = decoded(content) ?: return null
    if (Declarations.containsMatchIn(text)) return null

    val reader = GameListReader()
    val isWhole = try {
        val parser = SAXParserFactory.newInstance().apply { isNamespaceAware = false; isValidating = false }.newSAXParser()
        // Some of these files have two top elements, which XML does not allow. One around them makes it valid.
        parser.parse(InputSource(StringReader("<all>${text.replaceFirst(XmlDeclaration, "")}</all>")), reader)
        true
    } catch (_: SAXException) {
        false
    } catch (_: IOException) {
        false
    } catch (_: ParserConfigurationException) {
        return null
    }
    return if (!isWhole && reader.entries.isEmpty()) null else GameList(reader.entries, isWhole)
}

private fun decoded(content: ByteArray): String? {
    fun startsWith(a: Int, b: Int) = content.size >= 2 && content[0] == a.toByte() && content[1] == b.toByte()
    val charset = when {
        startsWith(0xFF, 0xFE) -> Charsets.UTF_16LE
        startsWith(0xFE, 0xFF) -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    return try {
        charset.newDecoder().decode(ByteBuffer.wrap(content)).toString().removePrefix("\uFEFF").takeUnless { '\u0000' in it }
    } catch (_: CharacterCodingException) {
        null
    }
}

private class GameListReader : DefaultHandler() {
    val entries = mutableListOf<GameListEntry>()
    private var depth = 0
    private var gameDepth = 0
    private var fields = mutableMapOf<String, String>()
    private val text = StringBuilder()

    override fun startElement(uri: String?, localName: String?, name: String, attributes: Attributes?) {
        if (++depth > MOST_DEPTH) throw SAXException("too deep")
        if (name == "game" && gameDepth == 0) {
            gameDepth = depth
            fields = mutableMapOf()
        }
        text.setLength(0)
    }

    override fun characters(characters: CharArray, start: Int, length: Int) {
        if (gameDepth == 0) return
        text.append(characters, start, length.coerceAtMost(GameFacts.LONGEST_TEXT - text.length))
    }

    override fun endElement(uri: String?, localName: String?, name: String) {
        if (gameDepth > 0 && depth == gameDepth + 1) text.trim().toString().takeIf { it.isNotEmpty() }?.let { fields[name] = it }
        if (gameDepth > 0 && depth == gameDepth) {
            entryOf(fields)?.let(entries::add)
            gameDepth = 0
            if (entries.size > MOST_ENTRIES) throw SAXException("too many games")
        }
        text.setLength(0)
        depth--
    }

    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

    override fun fatalError(e: org.xml.sax.SAXParseException): Unit = throw e
}

private fun entryOf(fields: Map<String, String>): GameListEntry? {
    val path = fields["path"] ?: return null
    val media = buildMap {
        fun take(kind: MediaKind, vararg tags: String) = tags.firstNotNullOfOrNull { fields[it] }?.let { put(kind, it) }
        // Programs disagree on whether <image> is the box or a screenshot. <thumbnail> is the box whenever both are there.
        take(MediaKind.Cover, "cover", "boxart", "thumbnail")
        take(MediaKind.Screenshot, "screenshot", "image")
        take(MediaKind.BackCover, "boxback", "backcover")
        take(MediaKind.Box3d, "box3d")
        take(MediaKind.TitleScreen, "titlescreen", "titleshot")
        take(MediaKind.Logo, "wheel", "logo", "marquee")
        take(MediaKind.Hero, "fanart")
        take(MediaKind.Video, "video")
        take(MediaKind.Manual, "manual")
    }
    val facts = GameFacts(
        title = fields["name"],
        description = fields["desc"],
        year = fields["releasedate"]?.take(4)?.toIntOrNull()?.takeIf { it in 1950..2100 },
        developer = fields["developer"],
        publisher = fields["publisher"],
        genres = fields["genre"]?.split(',', '/')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
        players = fields["players"],
        releaseDate = fields["releasedate"]?.let(::releaseDayOf)?.toString(),
        subgenre = fields["subgenre"],
        rating = fields["rating"]?.toDoubleOrNull()?.takeIf { it in 0.0..1.0 },
    )
    return GameListEntry(path, facts, media)
}
