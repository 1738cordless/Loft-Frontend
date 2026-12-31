package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.GameVersions
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.groupOf
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOrderTest {
    private val titles = listOf("Anvil", "Aster", "Birch", "Birch 2", "Cedar", "Dune", "Écho", "Elm", "7 Seas")
    private val games = titles.mapIndexed { place, title -> Game("g$place", "nes", title) }
    private fun def(id: String) = SystemDef(id, id, id, listOf(id), listOf(id), 1f)
    private var saved = LibraryPrefs()

    private fun library(prefs: LibraryPrefs = LibraryPrefs()): LibraryState {
        saved = prefs
        return LibraryState({ 0 }, { change -> saved = change(saved) }).apply {
            load(listOf(SystemEntry(def("nes"), games, isSample = false)), prefs)
            syncFavourites(setOf("g4", "g1"))
            syncPlays(played(Triple("g2", at("2026-03-01T10:00"), 3 * HOUR), Triple("g5", at("2026-03-02T10:00"), HOUR)))
            syncAdded(AddedGames().withScan(games.map { it.id } - "g3", 100).withScan(listOf("g3"), 200))
            openSystem()
        }
    }

    private fun LibraryState.titles(id: String = "nes") = games(id).map { it.title }

    @Test
    fun `every order, with the rest by name`() {
        val state = library()
        fun first(sort: GameSort) = state.edit { it.withSort("nes", sort) }.let { state.titles().take(3) }
        assertEquals(listOf("7 Seas", "Anvil", "Aster"), first(GameSort.Name))
        assertEquals("Cedar", state.apply { edit { it.withSort("nes", GameSort.FavouritesFirst) } }.titles()[1])
        assertEquals(listOf("Dune", "Birch", "7 Seas"), first(GameSort.RecentlyPlayed))
        assertEquals(listOf("Birch", "Dune", "7 Seas"), first(GameSort.MostPlayed))
        assertEquals(listOf("Birch 2", "7 Seas", "Anvil"), first(GameSort.RecentlyAdded))
        assertEquals(GameSort.RecentlyAdded, saved.of("nes").sort)
    }

    @Test
    fun `a shelf shows only what it was told to, and says when that is nothing`() {
        val state = library()
        fun show(show: GameShow) = state.editSystem("nes") { it.copy(show = show) }.let { state.titles() }
        assertEquals(listOf("Aster", "Cedar"), show(GameShow.Favourites))
        assertEquals(7, show(GameShow.NeverPlayed).size)
        assertFalse(state.isFilteredEmpty("nes"))
        assertEquals(emptyList<String>(), show(GameShow.Versions))
        assertTrue(state.isFilteredEmpty("nes"))
        assertNull(state.game)
        assertEquals(PadResult.Edge, state.move(PadAction.Down, isRepeat = false))
        assertEquals(PadResult.Edge, state.jump(1))
        state.syncVersions(GameVersions(several = setOf("g0", "g1")))
        assertEquals(listOf("Anvil", "Aster"), state.titles())
        state.showAll("nes")
        assertEquals(9, state.titles().size)
    }

    @Test
    fun `a game that leaves the shelf hands the outline to its neighbour`() {
        val state = library(LibraryPrefs().with("nes") { it.copy(show = GameShow.NeverPlayed) })
        state.focusGame("nes", "g3")
        val at = state.gameIndex("nes")
        val next = state.games("nes")[at + 1]
        state.openDetail()
        state.syncPlays(played(*listOf("g2", "g3", "g5").map { Triple(it, at("2026-03-01T10:00"), HOUR) }.toTypedArray()))
        assertFalse(state.games("nes").any { it.id == "g3" })
        assertEquals(next.id, state.game?.id)
        assertEquals("its page does not turn into that of another game", Level.Games, state.level)
    }

    @Test
    fun `loading again with nothing left to show keeps the shelf open`() {
        val state = library(LibraryPrefs().with("nes") { it.copy(show = GameShow.Favourites) })
        state.load(listOf(SystemEntry(def("nes"), games.filterNot { it.id in setOf("g4", "g1") }, isSample = false)), saved)
        assertTrue(state.isFilteredEmpty("nes"))
        assertEquals(Level.Games, state.level)
    }

    @Test
    fun `going to one game by name shows it even on a shelf that leaves it out`() {
        val state = library(LibraryPrefs().with("nes") { it.copy(show = GameShow.Favourites) })
        state.enterGame("nes", "g5")
        assertEquals("g5", state.game?.id)
        assertEquals(GameShow.All, saved.of("nes").show)
    }

    @Test
    fun `L2 and R2 go from letter to letter`() {
        val state = library()
        fun jump(by: Int) = state.jump(by).let { state.badge to state.game?.title }
        assertEquals("A" to "Anvil", jump(1))
        assertEquals("#" to "B", state.badgeAround)
        assertEquals("B" to "Birch", jump(1))
        assertEquals("C" to "Cedar", jump(1))
        jump(1)
        assertEquals("an accent is no letter of its own", "E", jump(1).first)
        assertEquals("D" to null, state.badgeAround)
        assertEquals("Écho", state.game?.title)
        assertEquals("the last letter runs to its end", "Elm", jump(1).second)
        assertEquals(PadResult.Edge, state.jump(1))
        assertEquals("back is first to the start of the same letter", "Écho", jump(-1).second)
        assertEquals("Dune", jump(-1).second)
    }

    @Test
    fun `in any other order the same buttons turn a page`() {
        val state = library(LibraryPrefs().withSort("nes", GameSort.MostPlayed))
        state.gameColumns = 2
        assertEquals(PadResult.Moved, state.jump(1))
        assertEquals("7", state.badge)
        assertNull(state.badgeAround)
        state.jump(1)
        assertEquals(8, state.gameIndex("nes"))
        assertEquals(PadResult.Edge, state.jump(1))
    }

    @Test
    fun `collections keep their own order until the player picks one`() {
        val state = library()
        val mine = groupOf("collection-1")
        val list = listOf(games[4], games[0], games[2])
        state.loadGroups(listOf(FAVOURITES_GROUP, RECENT_GROUP, mine).map { SystemEntry(def(it), list, isSample = false) })
        assertEquals(listOf("Cedar", "Anvil", "Birch"), state.titles(mine))
        assertEquals(listOf("Cedar", "Anvil", "Birch"), state.titles(RECENT_GROUP))
        assertEquals(listOf("Anvil", "Birch", "Cedar"), state.titles(FAVOURITES_GROUP))
        state.edit { it.withSort(mine, GameSort.Name) }
        assertEquals(listOf("Anvil", "Birch", "Cedar"), state.titles(mine))
        state.edit { it.withSort(mine, null) }
        assertEquals("Cedar", state.titles(mine).first())
        for (id in listOf("nes", FAVOURITES_GROUP, RECENT_GROUP, mine)) assertTrue(LibraryPrefs().sortOf(id) in sortsOf(id))
    }

    @Test
    fun `order and selection survive being saved, and older files have neither`() {
        val prefs = LibraryPrefs().with("nes") { it.copy(sort = GameSort.RecentlyAdded, groupSort = GameSort.Name, show = GameShow.Versions) }
        assertEquals(prefs, LoftJson.decodeFromString(LibraryPrefs.serializer(), LoftJson.encodeToString(LibraryPrefs.serializer(), prefs)))
        val old = LoftJson.decodeFromString(LibraryPrefs.serializer(), """{"perSystem":{"nes":{"sort":"NameReversed"}}}""")
        assertEquals(GameShow.All, old.of("nes").show)
        assertEquals(GameSort.NameReversed, old.sortOf("nes"))
    }
}
