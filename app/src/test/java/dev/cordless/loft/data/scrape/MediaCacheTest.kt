package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var root: File
    private var limit = Long.MAX_VALUE
    private var time = 1L
    private lateinit var cache: MediaCache

    @Before fun start() {
        root = folder.root.resolve("media")
        cache = open()
    }

    private fun open() = MediaCache(root, KeepingConverter, Dispatchers.IO, { limit }, { time++ })
    private fun put(id: String, kind: MediaKind = MediaKind.Cover, content: ByteArray = pngOf(), source: ArtSource = ArtSource.ScreenScraper, system: String = "snes") =
        runBlocking { cache.put(id, system, kind, content, source) }
    private fun files() = root.walkTopDown().filter { it.isFile && it.name != "index.json" }.map { it.relativeTo(root).invariantSeparatorsPath }.toList().sorted()

    @Test fun `old short banners marked fine can be repaired once without losing framing`() = runBlocking {
        val hero = MediaKind.Hero
        put("a", hero, pngOf(1920, 620), ArtSource.Player)
        val framing = Framing(x = 0.3f, zoom = 1.2f)
        cache.frame("a", hero, framing)
        val old = cache.find("a", hero)!!
        assertTrue(old.isFine && old.needsHeroCheck)
        assertFalse(old.copy(source = ArtSource.Folder).needsHeroCheck)
        assertFalse(old.copy(width = 3840, height = 1240).needsHeroCheck)
        val original = pngOf(3840, 1240, mark = 2)
        assertTrue(cache.put("a", "snes", hero, original, old.source, repairing = old) is PutResult.Stored)
        val fixed = cache.find("a", hero)!!
        assertFalse(fixed.needsHeroCheck)
        assertEquals(framing, fixed.framing)
        assertArrayEquals(original, cache.fileOf(fixed).readBytes())
        assertEquals(PutResult.KeptPlayers, cache.put("a", "snes", hero, original, old.source, repairing = old))
    }

    @Test fun `a finished same image check survives reopening`() = runBlocking {
        put("a", MediaKind.Hero, pngOf(1600, 650), ArtSource.SteamGridDb)
        val old = cache.find("a", MediaKind.Hero)!!
        cache.settle(old)
        cache.flush()
        val reopened = open()
        reopened.load()
        assertFalse(reopened.find("a", MediaKind.Hero)!!.needsHeroCheck)
    }

    @Test fun `one file per game and kind`() {
        put("a")
        put("a", content = pngOf(mark = 1))
        put("a", MediaKind.Video, Mp4Bytes)
        put("a", MediaKind.Manual, PdfBytes)
        assertEquals(listOf("snes/cover/a.webp", "snes/manual/a.pdf", "snes/video/a.mp4"), files())
        assertArrayEquals(pngOf(mark = 1), cache.fileOf(cache.find("a", MediaKind.Cover)!!).readBytes())
        assertEquals(600 to 900, cache.find("a", MediaKind.Cover)!!.let { it.width to it.height })
    }

    @Test fun `short heroes stay original and only oversized or sensitive files need rewriting`() {
        val side = MediaKind.Hero.longestSide
        val banner = MediaShape(MediaFormat.Jpeg, 1920, 620)
        assertTrue(keepOriginal(banner, byteArrayOf(), side))
        assertTrue(keepOriginal(banner.copy(format = MediaFormat.WebP), byteArrayOf(), side))
        assertTrue(keepOriginal(MediaShape(MediaFormat.Png, 3840, 2160), pngOf(3840, 2160), side))
        assertFalse(keepOriginal(banner, "Exif".encodeToByteArray(), side))
        assertFalse(keepOriginal(banner.copy(width = 4096), byteArrayOf(), side))
        assertFalse(keepOriginal(banner.copy(format = MediaFormat.Gif), byteArrayOf(), side))
    }

    @Test fun `decoder samples before shrinking but never below target`() {
        assertEquals(1, decodeSample(1920, 3840))
        assertEquals(1, decodeSample(7679, 3840))
        assertEquals(2, decodeSample(7680, 3840))
        assertEquals(16, decodeSample(1240, 64))
        assertEquals(1, decodeSample(8, 64))
    }

    @Test fun `stage opacity follows the file version not the framing or game id`() = runBlocking {
        put("a", MediaKind.Hero)
        val first = cache.find("a", MediaKind.Hero)!!
        assertTrue(cache.isSolid(first))
        cache.frame("a", MediaKind.Hero, Framing(zoom = 2f))
        assertTrue(cache.isSolid(cache.find("a", MediaKind.Hero)!!))
        put("a", MediaKind.Hero, pngOf().also { it[25] = 6 })
        val replacement = cache.find("a", MediaKind.Hero)!!
        assertEquals(first.path, replacement.path)
        assertFalse(cache.isSolid(replacement))
        assertFalse(open().isSolid(replacement))
    }

    @Test fun `a background keeps its kind of file, and the one before it goes`() = runBlocking {
        val keeping = object : PictureConverter {
            override fun convert(content: ByteArray, shape: MediaShape, longestSide: Int) = KeepingConverter.convert(content, shape, longestSide)
            override fun keep(content: ByteArray, shape: MediaShape, longestSide: Int) = ConvertedPicture(content, shape.width, shape.height, format = shape.format)
        }
        put("a", MediaKind.Hero)
        assertEquals(listOf("snes/hero/a.webp"), files())
        cache = MediaCache(root, keeping, Dispatchers.IO, { limit }, { time++ }).also { it.load() }
        put("a", MediaKind.Hero, pngOf(mark = 2))
        assertEquals(listOf("snes/hero/a.png"), files())
        assertEquals(true, cache.find("a", MediaKind.Hero)!!.isFine)
        cache.flush()
        cache = open()
        cache.load()
        assertEquals(true, cache.find("a", MediaKind.Hero)!!.isFine)
        put("a", source = ArtSource.Player)
        assertEquals("covers are still written anew", listOf("snes/cover/a.own.webp", "snes/hero/a.png"), files())
    }

    @Test fun `art follows a renamed game`() = runBlocking {
        put("old")
        put("old", MediaKind.Logo, pngOf(mark = 1), ArtSource.Player)
        put("old", MediaKind.Hero, pngOf(mark = 2))
        put("new", MediaKind.Hero, pngOf(mark = 3), ArtSource.Player)
        put("new", MediaKind.Logo, pngOf(mark = 4))
        put("other")
        val moves = mapOf("old" to "new", "gone" to "x", "other" to "../other")
        cache.moved(moves)
        val expected = listOf("snes/cover/new.webp", "snes/cover/other.webp", "snes/hero/new.own.webp", "snes/logo/new.own.webp")
        assertEquals(expected, files())
        assertNull(cache.find("old", MediaKind.Cover))
        assertArrayEquals(pngOf(mark = 3), cache.fileOf(cache.find("new", MediaKind.Hero)!!).readBytes())
        assertArrayEquals(pngOf(mark = 1), cache.fileOf(cache.find("new", MediaKind.Logo)!!).readBytes())
        cache.moved(moves)
        cache = open()
        cache.load()
        assertEquals(expected, files())
        assertEquals(ArtSource.ScreenScraper, cache.find("new", MediaKind.Cover)?.source)
    }

    @Test fun `matches and facts follow a renamed game`() = runBlocking {
        val file = folder.root.resolve("notes.json")
        val memory = ScrapeMemory(file, Dispatchers.IO)
        memory.remember("old", SavedMatch(ArtSource.SteamGridDb, "7", "Star", Certainty.Player, 1))
        memory.addFacts("old", GameFacts("Star"))
        memory.addFacts("new", GameFacts("Star Two"))
        memory.moved(mapOf("old" to "new"))
        val again = ScrapeMemory(file, Dispatchers.IO).also { it.load() }.state.value
        assertEquals(setOf("new"), again.matches.keys)
        assertEquals("Star Two", again.facts["new"]?.title)
        assertEquals(1, again.facts.size)
    }

    @Test fun `only what the content says counts`() {
        assertEquals(PutResult.NotMedia, put("a", content = "<html>".toByteArray()))
        assertEquals(PutResult.NotMedia, put("a", content = PdfBytes))
        assertEquals(PutResult.NotMedia, put("a", MediaKind.Video, pngOf()))
        assertEquals(PutResult.NotMedia, put("a", content = ByteArray(0)))
        assertEquals("a picture that would fill the memory", PutResult.NotMedia, put("a", content = pngOf(16_000, 16_000)))
        assertEquals(PutResult.TooSmall, put("a", content = pngOf(100, 150)))
        assertEquals(emptyList<String>(), files())
    }

    @Test fun `a picture that can't be decoded is not kept`() = runBlocking {
        val broken = object : PictureConverter {
            override fun convert(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture? = null
        }
        val cache = MediaCache(root, broken, Dispatchers.IO, { limit })
        assertEquals(PutResult.NotMedia, cache.put("a", "snes", MediaKind.Cover, pngOf(), ArtSource.Folder))
    }

    @Test fun `ids can't be paths`() {
        listOf("../a", "a/b", "", ".", "A b", "a\\b").forEach { id ->
            assertTrue(id, runCatching { put(id) }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(id, runCatching { put("a", system = id) }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    @Test fun `only the player replaces the player's picture`() {
        put("a", source = ArtSource.Player, content = pngOf(50, 50))
        assertEquals(PutResult.KeptPlayers, put("a"))
        assertTrue(put("a", source = ArtSource.Player, content = pngOf(mark = 2)) is PutResult.Stored)
        assertEquals(listOf("snes/cover/a.own.webp"), files())
    }

    @Test fun `the longest unused goes first and the player's never`() {
        limit = 300
        put("mine", source = ArtSource.Player)
        put("a")
        put("b")
        cache.markUsed("a", MediaKind.Cover)
        val stored = put("c") as PutResult.Stored
        assertEquals(listOf("b"), stored.removed.map { it.gameId })
        assertEquals(listOf("snes/cover/a.webp", "snes/cover/c.webp", "snes/cover/mine.own.webp"), files())
        limit = 0
        runBlocking { cache.trim() }
        assertEquals(listOf("snes/cover/mine.own.webp"), files())
    }

    @Test fun `sizes and clearing per system`() = runBlocking {
        put("a")
        put("b", content = pngOf(size = 200))
        put("c", system = "psx")
        put("d", system = "psx", source = ArtSource.Player)
        assertEquals(mapOf("snes" to 300L, "psx" to 200L), cache.sizeOfSystems())
        cache.clear("psx")
        assertEquals(mapOf("snes" to 300L, "psx" to 100L), cache.sizeOfSystems())
        cache.clear(withPlayers = true)
        assertEquals(emptyList<String>(), files())
        assertEquals(emptyMap<MediaKey, CachedMedia>(), cache.state.value)
    }

    @Test fun `everything is back after a restart`() = runBlocking {
        put("a", content = pngOf(size = 300))
        cache.markUsed("a", MediaKind.Cover)
        cache.flush()
        val again = open()
        assertNull("nothing is read before load", again.find("a", MediaKind.Cover))
        again.load()
        val media = again.find("a", MediaKind.Cover)!!
        assertEquals(ArtSource.ScreenScraper, media.source)
        assertTrue(media.usedAt > media.addedAt)
    }

    @Test fun `without its index it still knows the files and whose they are`() = runBlocking {
        put("a")
        put("b", source = ArtSource.Player)
        root.resolve("index.json").writeText("{ broken")
        root.resolve("snes/cover/c.webp.new").writeText("half")
        root.resolve("snes/cover/d.webp").writeText("not a picture")
        val again = open()
        again.load()
        assertEquals(ArtSource.Unknown, again.find("a", MediaKind.Cover)?.source)
        assertTrue(again.find("b", MediaKind.Cover)!!.isPlayers)
        assertEquals(listOf("snes/cover/a.webp", "snes/cover/b.own.webp"), files())
    }

    @Test fun `files deleted behind its back are gone after a restart`() = runBlocking {
        put("a")
        cache.flush()
        root.resolve("snes/cover/a.webp").delete()
        val again = open()
        again.load()
        assertNull(again.find("a", MediaKind.Cover))
    }

    @Test fun `no room on the device is said so`() {
        root.mkdirs()
        // A file where the folder should be fails the same way as a full disk.
        root.resolve("snes").writeText("x")
        assertEquals(PutResult.NoSpace, put("a"))
        assertNull(cache.find("a", MediaKind.Cover))
    }

    @Test fun `picture headers`() {
        fun shape(vararg bytes: Int) = shapeOf(ByteArray(40) { bytes.getOrElse(it) { 0 }.toByte() })
        assertEquals(MediaShape(MediaFormat.Png, 600, 900), shapeOf(pngOf()))
        val gif = "GIF89a".map { it.code } + listOf(0x40, 0x01, 0xF0, 0x00)
        assertEquals(MediaShape(MediaFormat.Gif, 320, 240), shape(*gif.toIntArray()))
        // A comment block first, then the frame header: height before width.
        assertEquals(
            MediaShape(MediaFormat.Jpeg, 320, 240),
            shape(0xFF, 0xD8, 0xFF, 0xFE, 0, 4, 1, 2, 0xFF, 0xFF, 0xC2, 0, 17, 8, 0, 240, 1, 64, 3),
        )
        val webp = "RIFF".map { it.code } + listOf(0, 0, 0, 0) + "WEBP".map { it.code }
        val extended = webp + "VP8X".map { it.code } + listOf(10, 0, 0, 0, 0, 0, 0, 0, 0x3F, 0x01, 0, 0xEF, 0, 0)
        assertEquals(MediaShape(MediaFormat.WebP, 320, 240), shape(*extended.toIntArray()))
        val bits = (320 - 1) or ((240 - 1) shl 14)
        val lossless = webp + "VP8L".map { it.code } + listOf(0, 0, 0, 0, 0x2F, bits and 0xFF, bits shr 8 and 0xFF, bits shr 16 and 0xFF, bits shr 24 and 0xFF)
        assertEquals(MediaShape(MediaFormat.WebP, 320, 240), shape(*lossless.toIntArray()))
        val lossy = webp + "VP8 ".map { it.code } + listOf(0, 0, 0, 0, 0, 0, 0, 0x9D, 0x01, 0x2A, 0x40, 0x01, 0xF0, 0)
        assertEquals(MediaShape(MediaFormat.WebP, 320, 240), shape(*lossy.toIntArray()))
        // Cut off, empty or too large.
        assertNull(shapeOf(pngOf().copyOf(18)))
        assertNull(shapeOf(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertNull(shapeOf(pngOf(0, 10)))
        assertNull(shapeOf(pngOf(-5, 100)))
    }

    @Test fun `the average colour ignores what can't be seen`() {
        val (colour, brightness) = averageColour(intArrayOf(0xFFFF0000.toInt(), 0x0000FF00))
        assertEquals(0xFF0000, colour)
        assertEquals(0.2126f, brightness!!, 0.001f)
        assertNull(averageColour(intArrayOf(0)).first)
        assertNotNull(averageColour(intArrayOf(0xFFFFFFFF.toInt())).first)
        assertFalse(averageColour(intArrayOf(0xFFFFFFFF.toInt())).second!! < 0.99f)
    }
}
