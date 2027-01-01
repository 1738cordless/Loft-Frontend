package dev.cordless.loft.data.library

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.browse.GameFacts
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.browse.romDetails
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.scrape.GameQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DisplayNamesTest {
    private val systems = listOf(SystemDef("gba", "Advance", "GBA", listOf("gba"), listOf("gba"), 1f))
    private fun game(id: String) = LibraryGame(id, "gba", "Twin (USA)", GameFile("doc/$id", "Twin (USA).gba", 0, 7, 8))
    private val source = GameIndex(1, "tree", "Games", 1, true, listOf(IndexedFolder("root", "Games", null)), listOf(game("a"), game("b")))

    @Test fun `only the chosen copy changes its label and place, not the ROM or its artwork match`() {
        val old = LoftJson.decodeFromString(LibraryMarks.serializer(), """{"schemaVersion":1,"favourites":["a"]}""")
        val edited = old.withDisplayName("a", "  Zéro 日本  ")
        val saved = LoftJson.encodeToString(LibraryMarks.serializer(), edited)
        val restored = LoftJson.decodeFromString(LibraryMarks.serializer(), saved)
        val shown = source.withDisplayNames(restored.displayNames, systems)
        assertEquals(listOf("Twin (USA)", "Zéro 日本"), shown.entriesFor(systems).single().games.map { it.title })
        assertEquals("Zéro 日本", shown.game("a")!!.title)
        assertSame(source.game("b"), shown.game("b"))
        assertEquals(source.launchReference("a"), shown.launchReference("a"))
        assertEquals("Twin", GameQuery(source.game("a")!!).name.title)
        assertEquals(old, restored.withDisplayName("a", "   "))
        assertSame(source, source.withDisplayNames(emptyMap(), systems))
    }

    @Test fun `a known move carries the name once, and a missing card keeps its override`() {
        val named = LibraryMarks().withDisplayName("old", "My game").withDisplayName("missing", "Later")
        val moves = mapOf("old" to "a")
        val moved = named.withMoves(moves)
        assertEquals(mapOf("a" to "My game", "missing" to "Later"), moved.displayNames)
        assertSame(moved, moved.withMoves(moves))
        assertEquals("My game", source.withDisplayNames(moved.displayNames, systems).game("a")!!.title)
        assertEquals("Twin (USA)", source.withDisplayNames(moved.withDisplayName("a", null).displayNames, systems).game("a")!!.title)
        assertEquals("Existing", named.withDisplayName("a", "Existing").withMoves(moves).displayNames["a"])
    }

    @Test fun `renaming a folder game does not replace its scanned title in metadata`() {
        val folderGame = game("a").copy(file = GameFile("doc/a", "PARAM.SFO", 0, 5, 6))
        val shown = source.copy(games = listOf(folderGame)).withDisplayNames(mapOf("a" to "My label"), systems)
        val details = romDetails(shown, GameFacts(), "a", now = 9)!!
        assertEquals("My label", details.title)
        assertEquals("Twin", details.name.title)
    }
}