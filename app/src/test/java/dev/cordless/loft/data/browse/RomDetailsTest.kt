package dev.cordless.loft.data.browse

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.library.AppGame
import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.IndexedFolder
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.library.withApps
import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import dev.cordless.loft.data.scrape.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomDetailsTest {
    private fun file(name: String, size: Long = 100, modified: Long = 50, folder: Int = 1) = GameFile("doc/$name", name, folder, size, modified)

    private fun index(vararg games: LibraryGame) = GameIndex(
        GameIndex.SCHEMA_VERSION, "content://tree", "Games", 1, true,
        listOf(IndexedFolder("root", "Games", null), IndexedFolder("psx", "psx", 0), IndexedFolder("sub", "Racing", 1)),
        games.toList(), emptyList(), emptyList(), 0,
    )

    private fun details(game: LibraryGame, facts: GameFacts = GameFacts(), now: Long = Long.MAX_VALUE) = romDetails(index(game), facts, game.id, now)!!

    @Test fun `a set of discs adds up`() {
        val set = LibraryGame(
            "g", "psx", "Star Racer (Europe) (En,Fr) (Rev 1)", file("Star Racer (Europe) (En,Fr) (Rev 1).m3u", 60, folder = 2),
            listOf(file("1.chd", 700), file("2.chd", 500)), missingParts = 1,
        )
        val details = details(set)
        assertEquals("Star Racer (Europe) (En,Fr) (Rev 1).m3u", details.fileName)
        assertEquals("M3U", details.format)
        assertEquals(listOf("Games", "psx", "Racing"), details.folders)
        assertEquals(1260L, details.size)
        assertEquals(50L, details.modified)
        assertEquals(listOf("1.chd", "2.chd"), details.parts.map { it.name })
        assertEquals(1, details.missingParts)
        assertEquals("Star Racer", details.name.title)
        assertEquals(setOf(Region.Europe), details.name.regions)
        assertEquals("1", details.name.revision)
        assertFalse(details.isShortcut)
    }

    @Test fun `a shortcut never shows its own size as the game's`() {
        val details = details(LibraryGame("g", "switch", "Star Racer", file("Star Racer [0100AB00CD00E000].nutshell", 62)))
        assertTrue(details.isShortcut)
        assertNull(details.size)
        assertEquals("0100AB00CD00E000", details.titleId)
        assertEquals("NUTSHELL", details.format)
        assertEquals("Star Racer", details.name.title)
    }

    @Test fun `a shortcut to a store or an installed game has no size either`() {
        listOf("steam", "epic", "gog", "amazon", "pcgame", "psvita", "ps3", "desktop").forEach {
            val details = details(LibraryGame("g", "steam", "Star", file("Star.$it", 4)))
            assertEquals(it, EntryKind.Shortcut, details.kind)
            assertNull(it, details.size)
        }
    }

    @Test fun `a game that is a folder is named after it and not after the file inside`() {
        val sfo = GameFile("doc/sfo", "PARAM.SFO", 2, 900, 50)
        val details = details(LibraryGame("g", "ps3", "Racing", sfo))
        assertEquals(EntryKind.Folder, details.kind)
        assertEquals(listOf("Games", "psx"), details.folders)
        assertEquals("psx", details.fileName)
        assertEquals("Racing", details.name.title)
        assertNull(details.size)
    }

    @Test
    fun `a folder with its program at the top is the game itself`() {
        val program = GameFile("doc/xex", "default.xex", 2, 900, 50)
        val details = details(LibraryGame("g", "xbox360", "Racing", program))
        assertEquals(EntryKind.Folder, details.kind)
        assertEquals(listOf("Games", "psx", "Racing"), details.folders)
        assertEquals("Racing", details.fileName)
        assertNull(details.size)
    }

    @Test fun `an app has no file, and a file that names one is still an app`() {
        val app = AppGame("androidgames", AppRef("test.star", "Main", "Star: The Game (2)"))
        val both = withApps(index(), emptyList(), listOf(app))!!
        val installed = romDetails(both, GameFacts(), app.id, 1)!!
        assertEquals(EntryKind.App, installed.kind)
        assertEquals("", installed.fileName)
        assertEquals(emptyList<String>(), installed.folders)
        assertNull(installed.size)
        assertNull(installed.modified)
        val named = LibraryGame("g", "androidgames", "Star", file("Star.app", 30))
        val details = romDetails(index(named), GameFacts(), "g", 1, isApp = true)!!
        assertEquals(EntryKind.App to "Star.app", details.kind to details.fileName)
        assertNull(details.size)
        assertEquals("a Nintendo 3DS file", EntryKind.File, details(named.copy(systemId = "n3ds")).kind)
    }

    @Test fun `what is not known is left out`() {
        val details = details(LibraryGame("g", "psx", "Star", file("Star", size = -1, modified = -1)))
        assertNull(details.format)
        assertNull(details.size)
        assertNull(details.modified)
        assertNull(details.titleId)
        assertNull(details.lastPlayed)
        assertNull(details.addedAt)
        assertEquals(0, details.timesPlayed)
        assertNull("the discs of a list that could not be read", details(LibraryGame("g", "psx", "A", file("A.m3u"), partsUnknown = true)).size)
        assertNull(romDetails(index(), GameFacts(), "gone", 0))
    }

    @Test fun `it knows what the player did with it`() {
        val end = at("2026-03-01T21:00")
        val facts = GameFacts(
            played(Triple("g", at("2026-03-01T20:00"), HOUR)), LibraryMarks().withFavourite("g", true).withHidden("g", true), AddedGames().withScan(listOf("g"), 5),
        )
        val game = LibraryGame("g", "psx", "Star", file("Star.chd"))
        val details = details(game, facts)
        assertEquals(1, details.timesPlayed)
        assertEquals(listOf(HOUR, end, 5L), listOf(details.played, details.lastPlayed, details.addedAt))
        assertTrue(details.isFavourite && details.isHidden)
        assertEquals("never in the future", 9L, details(game, facts, now = 9).lastPlayed)
    }
}
