package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.IndexedFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtFinderTest {
    @get:Rule val folder = TemporaryFolder()
    private val star = gameOf("star", "Star Moon (USA)")
    private val sun = gameOf("sun", "Sun Two (Europe)")
    private val saga = gameOf("saga", "Long Saga (USA)", "psx", ending = "m3u", parts = listOf("Long Saga (USA) (Disc 1).chd", "Long Saga (USA) (Disc 2).chd"))
    private val library = libraryOf(star, sun, saga)

    private fun find(vararg files: Pair<String, ByteArray>, name: String = "Media", library: GameIndex = this.library) =
        runBlocking { ArtFinder(FakeTree(files.toMap(), name), Systems).find(library) }

    private fun FoundCollection.short() = art.map { "${it.gameId} ${it.kind} ${it.file.id}${if (it.isSure) "" else " ?"}" }.sorted()

    @Test fun `the usual media folders are matched by name`() {
        val found = find(
            "snes/covers/Star Moon (USA).png" to pngOf(), "snes/screenshots/Star Moon (USA).jpg" to pngOf(),
            "snes/marquees/Star Moon (USA).png" to pngOf(), "snes/fanart/Star Moon (USA).png" to pngOf(),
            "snes/videos/Star Moon (USA).mp4" to Mp4Bytes, "snes/3dboxes/Star Moon (USA).png" to pngOf(),
            "snes/titlescreens/Star Moon (USA).png" to pngOf(), "snes/manuals/Star Moon (USA).pdf" to PdfBytes,
        )
        assertEquals(
            setOf(
                MediaKind.Cover, MediaKind.Screenshot, MediaKind.Logo, MediaKind.Hero, MediaKind.Video, MediaKind.Box3d,
                MediaKind.TitleScreen, MediaKind.Manual,
            ),
            found.art.map { it.kind }.toSet(),
        )
        assertTrue(found.art.all { it.gameId == "star" && it.systemId == "snes" && it.isSure })
        assertTrue(found.isWhole)
    }

    @Test fun `the picked folder may be the system, and the order may be the other way round`() {
        assertEquals(listOf("star Cover covers/Star Moon (USA).png"), find("covers/Star Moon (USA).png" to pngOf(), name = "SNES").short())
        assertEquals(listOf("star Cover covers/sfc/Star Moon (USA).png"), find("covers/sfc/Star Moon (USA).png" to pngOf()).short())
        assertEquals(emptyList<String>(), find("covers/Star Moon (USA).png" to pngOf()).short())
    }

    @Test fun `a file of the wrong kind is not taken`() {
        assertEquals(emptyList<String>(), find("snes/covers/Star Moon (USA).mp4" to Mp4Bytes, "snes/videos/Star Moon (USA).png" to pngOf()).short())
    }

    @Test fun `art of a disc belongs to its game`() {
        assertEquals(listOf("saga Cover psx/covers/Long Saga (USA) (Disc 1).png"), find("psx/covers/Long Saga (USA) (Disc 1).png" to pngOf()).short())
    }

    @Test fun `renamed files are found but not sure, and another number is not`() {
        val found = find("snes/covers/Star Moon.png" to pngOf(), "snes/covers/Star Moon 2.png" to pngOf(), "snes/covers/Sun II.png" to pngOf())
        assertEquals(listOf("star Cover snes/covers/Star Moon.png ?"), found.short())
        assertEquals(2, found.unmatched)
    }

    @Test fun `an exact name wins over a similar one`() {
        val found = find("snes/covers/Star Moon.png" to pngOf(), "snes/covers/Star Moon (USA).png" to pngOf())
        assertEquals(listOf("star Cover snes/covers/Star Moon (USA).png"), found.short())
    }

    @Test fun `two files with one name are told apart by their folders`() {
        val folders = listOf(IndexedFolder("r", "Games", null), IndexedFolder("a", "Hacks", 0), IndexedFolder("b", "Originals", 0))
        val library = libraryOf(gameOf("a", "Same", folder = 1), gameOf("b", "Same", folder = 2), folders = folders)
        assertEquals(listOf("b Cover snes/covers/Originals/Same.png"), find("snes/covers/Originals/Same.png" to pngOf(), library = library).short())
        assertEquals("no guess", emptyList<String>(), find("snes/covers/Same.png" to pngOf(), library = library).short())
    }

    @Test fun `gamelist entries bring files and facts`() {
        val list = """<gameList><game><path>./Star Moon (USA).sfc</path><name>Star</name><desc>About a star</desc>
            <image>./images/shot.png</image><thumbnail>./IMAGES/Box.png</thumbnail></game>
            <game><path>/storage/emulated/0/roms/snes/Sun Two (Europe).sfc</path><name>Sun</name></game></gameList>"""
        val found = find("snes/gamelist.xml" to list.toByteArray(), "snes/images/shot.png" to pngOf(), "snes/images/box.png" to pngOf())
        assertEquals(listOf("star Cover snes/images/box.png", "star Screenshot snes/images/shot.png"), found.short())
        assertEquals("About a star", found.facts["star"]?.description)
        assertEquals("Sun", found.facts["sun"]?.title)
    }

    @Test fun `paths never lead out of the picked folder`() {
        fun list(address: String) = "<gameList><game><path>./Star Moon (USA).sfc</path><image>$address</image></game></gameList>".toByteArray()
        listOf(
            "../../secret.png", "../../../Media/snes/a.png", "/storage/emulated/0/a.png", "~/a.png", "file:///a.png", "content://x/a.png",
            "C:\\a.png", "..\\..\\a.png", "%ROMPATH%/a.png",
        ).forEach { address ->
            val tree = FakeTree(mapOf("snes/gamelist.xml" to list(address), "snes/a.png" to pngOf(), "a.png" to pngOf()))
            val found = runBlocking { ArtFinder(tree, Systems).find(library) }
            assertEquals(address, 0, found.art.size)
            assertEquals(address, 1, found.refusedPaths)
            assertEquals("only the list was opened", listOf("snes/gamelist.xml"), tree.reads)
        }
        // Up, but still inside.
        assertEquals(1, find("snes/gamelist.xml" to list("../media/a.png"), "media/a.png" to pngOf()).art.size)
    }

    @Test fun `resolve stays inside`() {
        assertEquals(listOf("Media", "b"), resolve(listOf("Media", "a"), "../b", false))
        assertNull(resolve(listOf("Media", "a"), "../../b", false))
        assertNull(resolve(listOf("Media"), "..", false))
        assertNull(resolve(listOf("Media"), "a\u0000b", false))
        assertEquals(listOf("storage", "a"), resolve(emptyList(), "/storage/a", true))
    }

    @Test fun `trouble in one place does not hide the rest`() = runBlocking {
        val tree = FakeTree(mapOf("snes/covers/Star Moon (USA).png" to pngOf(), "psx/covers/x.png" to pngOf(), "snes/gamelist.xml" to "<!DOCTYPE a>".toByteArray()))
        tree.closed += "psx"
        val found = ArtFinder(tree, Systems).find(library)
        assertEquals(1, found.art.size)
        assertEquals(1, found.unreadableLists)
        assertFalse(found.isWhole)
    }

    @Test(expected = StorageException::class) fun `a folder that is gone is said so`(): Unit = runBlocking {
        val tree = FakeTree(mapOf("snes/covers/a.png" to pngOf()))
        tree.closed += ""
        ArtFinder(tree, Systems).find(library)
    }

    @Test fun `importing fills gaps, keeps the player's pictures and checks the content`() = runBlocking {
        val tree = FakeTree(
            mapOf(
                "snes/covers/Star Moon (USA).png" to pngOf(), "snes/covers/Sun Two (Europe).png" to "not a picture".toByteArray(),
                "snes/screenshots/Star Moon (USA).png" to pngOf(160, 144), "snes/fanart/Star Moon (USA).png" to pngOf(100, 50),
            ),
        )
        val cache = MediaCache(folder.root.resolve("media"), KeepingConverter, Dispatchers.IO, { Long.MAX_VALUE })
        val memory = ScrapeMemory(folder.root.resolve("notes.json"), Dispatchers.IO)
        val importer = ArtImporter(tree, cache, memory)
        cache.put("star", "snes", MediaKind.Cover, pngOf(mark = 7), ArtSource.Player)
        val found = ArtFinder(tree, Systems).find(library)
        assertEquals(ImportResult(stored = 2, skipped = 1, failed = 1), importer.import(found))
        assertTrue(cache.find("star", MediaKind.Cover)!!.isPlayers)
        assertFalse(cache.find("star", MediaKind.Screenshot)!!.isLowQuality)
        assertTrue("the player has nothing better", cache.find("star", MediaKind.Hero)!!.isLowQuality)
        assertEquals(ImportResult(stored = 2, skipped = 1, failed = 1), importer.import(found, replace = true))
    }
}
