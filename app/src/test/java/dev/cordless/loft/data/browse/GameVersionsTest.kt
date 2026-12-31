package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.IndexedFolder
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.scrape.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameVersionsTest {
    private fun file(id: String, name: String, system: String = "psx", folder: Int = 0) =
        LibraryGame(id, system, name.substringBeforeLast('.'), GameFile("doc/$id", name, folder, 1, 1))

    private fun versions(vararg games: LibraryGame) =
        versionsOf(indexOf(games.toList()).copy(folders = listOf(IndexedFolder("r", "psx", null), IndexedFolder("h", "Hacks", 0))))

    @Test
    fun `two regions of one title are told apart by region alone`() {
        val found = versions(file("a", "Harbor Lights (USA).chd"), file("b", "Harbor Lights (Europe).chd"), file("c", "Anvil (USA).chd"))
        assertEquals(listOf(VersionMark.Place(Region.Usa)), found.of("a"))
        assertEquals(listOf(VersionMark.Place(Region.Europe)), found.of("b"))
        assertEquals(emptyList<VersionMark>(), found.of("c"))
        assertTrue(found.hasSeveral("a"))
        assertFalse(found.hasSeveral("c"))
    }

    @Test
    fun `as soon as all of them are told apart nothing more is said`() {
        val names = listOf("Harbor (USA).chd", "Harbor (Europe) (Rev 1).chd", "Harbor (Japan) (Beta).chd")
        val found = versions(*names.mapIndexed { place, name -> file("$place", name) }.toTypedArray())
        assertEquals(listOf(VersionMark.Place(Region.Europe)), found.of("1"))
        val more = versions(*(names + "Harbor (Europe).chd").mapIndexed { place, name -> file("$place", name) }.toTypedArray())
        assertEquals(listOf(VersionMark.Place(Region.Europe), VersionMark.Revision("1")), more.of("1"))
        assertEquals(listOf(VersionMark.Place(Region.Europe)), more.of("3"))
    }

    @Test
    fun `what all of them share is not said`() {
        val found = versions(file("a", "Harbor (USA).chd"), file("b", "Harbor (USA) (Rev 1).chd"))
        assertEquals(emptyList<VersionMark>(), found.of("a"))
        assertEquals(listOf(VersionMark.Revision("1")), found.of("b"))
    }

    @Test
    fun `the discs of one set carry their number but are one version`() {
        val discs = arrayOf(file("a", "Harbor (USA) (Disc 1).chd"), file("b", "Harbor (USA) (Disc 2).chd"))
        val found = versions(*discs)
        assertEquals(listOf(VersionMark.Disc(2)), found.of("b"))
        assertFalse(found.hasSeveral("a"))
        val both = versions(*discs, file("c", "Harbor (Japan).chd"))
        assertTrue(both.hasSeveral("a"))
        assertTrue(both.hasSeveral("c"))
    }

    @Test
    fun `files with the same name are told apart by folder, then by kind of file`() {
        val apart = versions(file("a", "Harbor.chd"), file("b", "Harbor.chd", folder = 1))
        assertEquals("the platform's own folder needs no word", emptyList<VersionMark>(), apart.of("a"))
        assertTrue(apart.hasSeveral("a"))
        assertEquals(listOf(VersionMark.Folder("Hacks")), apart.of("b"))
        val beside = versions(file("a", "Harbor.chd"), file("b", "Harbor.pbp"))
        assertEquals(listOf(VersionMark.Format("PBP")), beside.of("b"))
    }

    @Test
    fun `numbers and platforms keep games apart`() {
        val found = versions(
            file("a", "Harbor 2.chd"), file("b", "Harbor 3.chd"), file("c", "Anvil.chd"), file("d", "Anvil.nes", system = "nes"),
        )
        listOf("a", "b", "c", "d").forEach { assertFalse(found.hasSeveral(it)) }
    }
}
