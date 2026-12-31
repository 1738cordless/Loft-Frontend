package dev.cordless.loft.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class GameMovesTest {
    private val big = 700_000_000L

    private fun file(id: String, name: String, folder: Int = 0, size: Long = big, modified: Long = 50) = GameFile(id, name, folder, size, modified)

    private fun game(id: String, name: String, folder: Int = 0, size: Long = big, modified: Long = 50, system: String = "psx", parts: List<GameFile> = emptyList()) =
        LibraryGame(id, system, name.substringBeforeLast('.'), file("doc-$id", name, folder, size, modified), parts)

    private fun index(vararg games: LibraryGame) = GameIndex(
        1, TREE, "Games", 1, true, listOf(IndexedFolder("root", "Games", null), IndexedFolder("sub", "Sub", 0)), games.toList(), emptyList(), emptyList(), 0,
    )

    private fun moves(before: List<LibraryGame>, after: List<LibraryGame>) = movedGames(index(*before.toTypedArray()), index(*after.toTypedArray()))

    @Test fun `a file in another folder is the same game, also when its date changed`() {
        assertEquals(mapOf("a" to "b"), moves(listOf(game("a", "Star.chd")), listOf(game("b", "Star.chd", folder = 1))))
        assertEquals(mapOf("a" to "b"), moves(listOf(game("a", "Star.chd")), listOf(game("b", "Star.chd", folder = 1, modified = 99))))
    }

    @Test fun `a file with another name in the same folder is the same game`() {
        assertEquals(mapOf("a" to "b"), moves(listOf(game("a", "SLUS_1234.chd")), listOf(game("b", "Star Racer.chd"))))
    }

    @Test fun `cartridges often have the same size, so their names have to have something in common`() {
        val small = 524_288L
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star Racer (USA).sfc", size = small)), listOf(game("b", "Moon Quest (USA).sfc", size = small))))
        assertEquals(mapOf("a" to "b"), moves(listOf(game("a", "Star Racer (USA).sfc", size = small)), listOf(game("b", "Star Racer.sfc", size = small))))
    }

    @Test fun `a guess is never made`() {
        // Two could be it.
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd")), listOf(game("b", "One.chd"), game("c", "Two.chd"))))
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "One.chd"), game("b", "Two.chd")), listOf(game("c", "Star.chd"))))
        // Another size, system, ending, or nothing known.
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd")), listOf(game("b", "Star.chd", size = big + 1))))
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd")), listOf(game("b", "Star.chd", system = "ps2"))))
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd")), listOf(game("b", "Other.iso"))))
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd", size = -1)), listOf(game("b", "Star.chd", folder = 1, size = -1))))
        assertEquals(emptyMap<String, String>(), moves(listOf(game("a", "Star.chd", modified = -1)), listOf(game("b", "Other.chd", modified = -1))))
    }

    @Test fun `games that stayed or only came or went have no part in it`() {
        val stays = game("s", "Same.chd")
        assertEquals(emptyMap<String, String>(), moves(listOf(stays), listOf(stays, game("b", "New.chd"))))
        assertEquals(emptyMap<String, String>(), moves(listOf(stays, game("a", "Old.chd")), listOf(stays)))
        assertEquals(emptyMap<String, String>(), movedGames(null, index(stays)))
    }

    @Test fun `discs become their playlist, and the first disc takes over when it goes`() {
        val one = game("d1", "Star (Disc 1).chd")
        val two = game("d2", "Star (Disc 2).chd", size = big + 5)
        val set = game("set", "Star.m3u", size = 40, parts = listOf(one.file, two.file))
        assertEquals(mapOf("d1" to "set", "d2" to "set"), moves(listOf(one, two), listOf(set)))
        assertEquals(mapOf("set" to "d1"), moves(listOf(set), listOf(one, two)))
    }

    @Test fun `shortcuts go by their number, because they are all the same size`() {
        fun shortcut(id: String, name: String, folder: Int = 0, modified: Long = 50) = game(id, name, folder, size = 62, modified = modified, system = "switch")
        val before = listOf(shortcut("a", "Star [0100AB00CD00E000].nutshell"))
        assertEquals(mapOf("a" to "b"), moves(before, listOf(shortcut("b", "Star Racer DX [0100ab00cd00e000].nutshell", folder = 1, modified = 99))))
        assertEquals(emptyMap<String, String>(), moves(before, listOf(shortcut("b", "Star [0100AB00CD00E001].nutshell"))))
    }

    @Test fun `folders that are one game go by their name, because the file in them is always called the same`() {
        fun folderGame(id: String, title: String, modified: Long = 50) =
            LibraryGame(id, "ps3", title, file("doc-$id", "PARAM.SFO", 1, size = 1200, modified = modified))
        assertEquals(mapOf("a" to "b"), moves(listOf(folderGame("a", "Star")), listOf(folderGame("b", "Star", modified = 99))))
        assertEquals("another game must not get its play time", emptyMap<String, String>(), moves(listOf(folderGame("a", "Star")), listOf(folderGame("b", "Star Racer"))))
    }

    @Test fun `store shortcuts of the same size and date are not the same game`() {
        fun shortcut(id: String, name: String, folder: Int = 0) = game(id, name, folder, size = 3, system = "steam")
        assertEquals(emptyMap<String, String>(), moves(listOf(shortcut("a", "Star Racer.steam")), listOf(shortcut("b", "Star Racer 2.steam"))))
        assertEquals(mapOf("a" to "b"), moves(listOf(shortcut("a", "Star Racer.steam")), listOf(shortcut("b", "Star Racer.steam", folder = 1))))
    }

    @Test fun `an index knows where a pinned game went`() {
        val after = index(game("b", "Star.chd")).copy(moves = mapOf("a" to "b"))
        assertEquals(listOf("b", "b", "x"), listOf("a", "b", "x").map(after::currentId))
    }
}
