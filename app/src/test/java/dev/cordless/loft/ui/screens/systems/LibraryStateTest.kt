package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.SampleLibrary
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryStateTest {
    @Test fun `custom starts from current sort and keeps focus and groups when moving a platform`() {
        val state = library(LibraryPrefs(sort = SystemSort.Name))
        state.loadGroups(listOf(group(FAVOURITES_GROUP, state.entry("b")!!.games.first())))
        val before = state.platforms.map { it.system.id }
        val focused = state.system!!.system.id
        state.choosePlatformSort(null)
        assertEquals(before, saved.platformOrder)
        state.movePlatform(focused, before.lastIndex)
        val after = (before - focused) + focused
        assertEquals(after, saved.platformOrder)
        assertEquals(FAVOURITES_GROUP, state.systems.first().system.id)
        assertEquals(state.systems.lastIndex, state.systemIndex)
        state.choosePlatformSort(SystemSort.Maker)
        assertEquals("c", state.platforms.first().system.id)
        state.choosePlatformSort(null)
        assertEquals(after, state.platforms.map { it.system.id })
    }

    @Test fun `custom moves keep absent slots and append new platforms once`() {
        val state = library(LibraryPrefs(sort = null, platformOrder = listOf("b", "missing", "a", "b")))
        val entries = state.platforms
        val last = entries.last().system.id
        state.movePlatform("c", 0)
        assertEquals(listOf("c", "missing", "b", "a", last), saved.platformOrder)
        state.movePlatform("missing", 0)
        state.movePlatform("b", -1)
        state.load(entries.reversed(), saved)
        assertEquals(listOf("c", "b", "a", last), state.platforms.map { it.system.id })
    }

    @Test fun `start describes the collection and select describes one item at all depths`() {
        val state = library()
        assertEquals(CollectionScope.Platforms, state.collectionScope)
        assertEquals(SelectionScope.Platform, state.selectionScope)
        state.openSystem()
        assertEquals(CollectionScope.Games, state.collectionScope)
        assertEquals(SelectionScope.Game, state.selectionScope)
        state.openDetail()
        assertEquals(CollectionScope.Games, state.collectionScope)
        assertEquals(SelectionScope.Game, state.selectionScope)
        state.load(emptyList(), saved)
        assertEquals(SelectionScope.None, state.selectionScope)
        assertEquals(CollectionScope.Platforms, state.collectionScope)
    }

    @Test fun `live favourites come from the library and keep focus after reordering`() {
        val state = library()
        state.openSystem()
        val id = state.system!!.system.id
        state.editSystem(id) { it.copy(sort = GameSort.FavouritesFirst) }
        val game = state.games(id).last()
        state.focusGame(id, game.id)
        state.syncFavourites(setOf(game.id))
        assertEquals(0, state.gameIndex(id))
        assertEquals(true, state.isFavourite(game))
        state.syncFavourites(emptySet())
        assertEquals(game, state.game)
        assertFalse(state.isFavourite(game))
    }

    private var now = 0L
    private var saved = LibraryPrefs()

    private fun def(id: String, name: String) = SystemDef(id, name, id, listOf(id), listOf(id), 1f)

    private fun library(prefs: LibraryPrefs = row()): LibraryState {
        saved = prefs
        val samples = SampleLibrary { "Sample game $it" }
        val entries = samples.entriesFor(listOf(def("c", "Charlie"), def("a", "Alpha"), def("b", "Bravo")))
        return LibraryState({ now }, { change -> saved = change(saved) }).apply {
            load(entries + samples.longList("Long"), prefs)
        }
    }

    private fun LibraryState.press(vararg actions: PadAction) = actions.map { move(it, isRepeat = false) }.last()

    private fun cross() = LibraryPrefs(shelf = ShelfLook(view = LibraryView.Cross))

    /** Everything in one line, so left and right alone reach every cover. */
    private fun row() = LibraryPrefs(shelf = ShelfLook(view = LibraryView.Carousel))

    @Test
    fun `A opens a system and B goes back up, then leaves B to the shell`() {
        val state = library()
        state.press(PadAction.Right)
        state.openSystem()
        assertEquals(Level.Games, state.level)
        assertEquals("a", state.openSystemId)
        state.openDetail()
        assertEquals(Level.Detail, state.level)
        assertEquals(PadResult.WentBack, state.back())
        assertEquals(PadResult.WentBack, state.back())
        assertEquals(1, state.systemIndex)
        assertEquals(PadResult.Ignored, state.back())
    }

    @Test
    fun `each system remembers its own focused game`() {
        val state = library()
        state.openSystem()
        state.press(PadAction.Right, PadAction.Right, PadAction.Right)
        assertTrue(state.stepSystem(1))
        assertEquals(0, state.gameIndex("a"))
        state.press(PadAction.Right)
        state.stepSystem(-1)
        assertEquals(3, state.gameIndex("c"))
        assertEquals(1, state.gameIndex("a"))
        assertFalse(state.stepSystem(-1))
    }

    @Test
    fun `switching view keeps the same game in focus`() {
        val state = library()
        state.openSystem()
        repeat(7) { state.press(PadAction.Right) }
        val before = state.game
        LibraryView.entries.forEach {
            state.chooseView("c", it)
            assertEquals(it, state.gamesView("c"))
            assertEquals(before, state.game)
        }
        assertEquals("the other systems keep their own view", LibraryView.Carousel, state.gamesView("a"))
        assertEquals(LibraryView.Grid, saved.of("c").look.view)
    }

    @Test
    fun `changing the order keeps the same game in focus`() {
        val state = library()
        state.openSystem()
        state.press(PadAction.Right)
        state.editSystem("c") { it.copy(sort = GameSort.NameReversed) }
        assertEquals("Sample game 2", state.game?.title)
        assertEquals(18, state.gameIndex("c"))
    }

    @Test
    fun `systems can be ordered by maker, name or number of games`() {
        val state = library()
        assertEquals(listOf("c", "a", "b", "long-list"), state.systems.map { it.system.id })
        state.edit { it.copy(sort = SystemSort.Name) }
        assertEquals(listOf("a", "b", "c", "long-list"), state.systems.map { it.system.id })
        assertEquals("c", state.system?.system?.id)
        state.edit { it.copy(sort = SystemSort.MostGames) }
        assertEquals("long-list", state.systems.first().system.id)
        assertEquals("a system keeps its colour whatever the order", 3, state.lookIndexOf("long-list"))
    }

    @Test
    fun `a platform keeps its colour when others join the library`() {
        val entries = SampleLibrary { "Sample game $it" }.entriesFor(listOf(def("c", "Charlie"), def("a", "Alpha")))
        val state = LibraryState({ 0 }, placeOf = mapOf("c" to 2, "b" to 4, "a" to 5)::get)
        state.load(entries.filter { it.system.id == "a" }, LibraryPrefs())
        assertEquals(SystemHues[5], state.hueOf("a"))
        state.load(entries, LibraryPrefs())
        assertEquals(listOf(SystemHues[2], SystemHues[5]), listOf("c", "a").map(state::hueOf))
    }

    @Test
    fun `a platform wears what the player gave it, everywhere`() {
        val state = library()
        val system = state.systems.first { it.system.id == "a" }.system
        val own = state.hueOf("a")
        assertEquals(own, state.dressOf(system).hue)
        assertNull(state.dressOf(system).picture)
        state.editSystem("a") { it.copy(hue = 4, mark = SystemMark.Disc, cover = "a.png") }
        assertEquals(SystemHues[4], state.hueOf("a"))
        assertEquals(SystemDress(SystemHues[4], SystemMark.Disc, "a.png"), state.dressOf(system))
        state.editSystem("a") { SystemPrefs() }
        assertEquals(own, state.hueOf("a"))
    }

    @Test
    fun `cross platforms move vertically and right and left change depth without losing focus`() {
        val state = library(cross())
        assertEquals(PadResult.Edge, state.press(PadAction.Up))
        assertEquals(PadResult.Edge, state.press(PadAction.Left))
        state.press(PadAction.Down, PadAction.Up)
        assertEquals("c", state.system?.system?.id)
        assertEquals(PadResult.Moved, state.press(PadAction.Down))
        assertEquals(Level.Systems, state.level)
        assertEquals("a", state.system?.system?.id)
        assertEquals(PadResult.Edge, state.move(PadAction.Right, isRepeat = true))
        assertEquals(PadResult.Opened, state.press(PadAction.Right))
        assertEquals(Level.Games, state.level)
        assertEquals(0, state.gameIndex("a"))
        state.press(PadAction.Down, PadAction.Down)
        assertEquals(2, state.gameIndex("a"))
        assertEquals(PadResult.Edge, state.press(PadAction.Right))
        assertEquals(PadResult.WentBack, state.press(PadAction.Left))
        assertEquals(Level.Systems, state.level)
        assertEquals("a", state.system?.system?.id)
        state.press(PadAction.Right)
        assertEquals(2, state.gameIndex("a"))
    }

    @Test
    fun `touch switches platforms without dropping a standalone cross or forgetting the row`() {
        val state = library(row().with("c") { it.copy(look = it.look.copy(view = LibraryView.Cross)) })
        state.openSystem()
        state.press(PadAction.Down)
        state.focusSystem("a")
        assertEquals(LibraryView.Cross, state.gamesView("a"))
        state.focusSystem("c")
        assertEquals(1, state.gameIndex("c"))
        state.focusSystem("a")
        state.back()
        state.openSystem()
        assertEquals(LibraryView.Carousel, state.gamesView("a"))
    }

    @Test
    fun `cross reads minutes and launches only for the selected game`() {
        val state = library(cross())
        val id = state.games("c")[1].id
        state.syncPlays(PlayHistory(games = mapOf(id to GamePlay(times = 17, played = 1_559_999L))))
        state.press(PadAction.Right, PadAction.Down)
        val play = state.playOf(state.game!!.id)
        assertEquals("25 Minutes", crossTime(play))
        assertEquals(17, play.times)
        state.press(PadAction.Down)
        assertEquals("0 Minutes", crossTime(state.playOf(state.game!!.id)))
        assertEquals(0, state.playOf(state.game!!.id).times)
        assertEquals("1 Minute", crossTime(GamePlay(played = 60_000)))
    }

    @Test
    fun `cross rows stay centered at both edges and snap to the nearest dragged game`() {
        val plan = CrossPlan(5000, 180f, 48f, 8f, 224f)
        for (index in listOf(0, 2500, 4999)) {
            val at = plan.rest(index, 0f)
            assertEquals(88f, plan.top(index, at), 0.01f)
            assertTrue(index in plan.window(at))
            assertTrue(plan.window(at).count() < 10)
        }
        assertEquals(2, plan.focusAt(plan.dragged(0f, -100f), 0))
        assertEquals(0f, plan.dragged(0f, 100f), 0f)
        assertEquals(4999f, plan.dragged(4999f, -100f), 0f)
    }

    @Test
    fun `up at the first cross game never leaves the list`() {
        val state = library(cross())
        state.press(PadAction.Right, PadAction.Down, PadAction.Up)
        assertEquals(PadResult.Edge, state.move(PadAction.Up, isRepeat = true))
        assertEquals(PadResult.Edge, state.press(PadAction.Up))
        assertEquals(PadResult.Edge, state.move(PadAction.Left, isRepeat = true))
        assertEquals(Level.Games, state.level)
        assertEquals(0, state.gameIndex("c"))
    }

    @Test
    fun `cross selection grows without overlapping neighbours while moving`() {
        val plan = CrossPlan(10, 180f, 100f, 8f, 400f, neighbourScale = 0.6f)
        assertEquals(1f, plan.scale(3, 3f), 0.001f)
        assertEquals(0.6f, plan.scale(2, 3f), 0.001f)
        for (at in listOf(3f, 3.25f, 3.5f, 4f)) {
            for (i in 2..4) {
                val distance = plan.top(i + 1, at) - plan.top(i, at)
                val radii = 50f * (plan.scale(i, at) + plan.scale(i + 1, at))
                assertEquals(8f, distance - radii, 0.001f)
            }
        }
    }

    @Test
    fun `up goes into a platform and down comes back out of a line of games, but neither while held`() {
        val state = library(row())
        assertEquals(PadResult.Edge, state.move(PadAction.Up, isRepeat = true))
        assertEquals(Level.Systems, state.level)
        assertEquals(PadResult.Opened, state.press(PadAction.Up))
        assertEquals(Level.Games, state.level)
        assertEquals("c", state.openSystemId)
        assertEquals(PadResult.Edge, state.press(PadAction.Up))
        assertEquals(PadResult.Edge, state.move(PadAction.Down, isRepeat = true))
        assertEquals(PadResult.WentBack, state.press(PadAction.Down))
        assertEquals(Level.Systems, state.level)
    }

    @Test
    fun `up in a grid of platforms goes up the rows and opens nothing`() {
        val state = library(LibraryPrefs(shelf = ShelfLook(view = LibraryView.Grid)))
        assertEquals(PadResult.Edge, state.press(PadAction.Up))
        assertEquals(Level.Systems, state.level)
    }

    @Test
    fun `the cross stays a cross while travelling past a system that prefers another view`() {
        val state = library(cross().with("a") { it.copy(look = it.look.copy(view = LibraryView.Grid)) })
        state.press(PadAction.Down, PadAction.Right)
        assertEquals(LibraryView.Cross, state.gamesView("a"))
        assertTrue(state.gamesInShelfCross)
        state.back()
        state.openSystem()
        assertEquals("A opens it the way the player set it", LibraryView.Grid, state.gamesView("a"))
        assertFalse(state.gamesInShelfCross)
    }

    @Test
    fun `left from standalone cross returns to the original platform layout`() {
        val state = library(row().with("c") { it.copy(look = it.look.copy(view = LibraryView.Cross)) })
        state.openSystem()
        assertFalse(state.gamesInShelfCross)
        assertEquals(PadResult.Edge, state.press(PadAction.Up))
        assertEquals(PadResult.WentBack, state.press(PadAction.Left))
        assertEquals(Level.Systems, state.level)
        assertEquals(LibraryView.Carousel, state.shelfView)
    }

    @Test
    fun `the grid uses the columns the layout reported`() {
        val state = library(row().with("c") { it.copy(look = it.look.copy(view = LibraryView.Grid)) })
        state.openSystem()
        state.gameColumns = 7
        state.press(PadAction.Down)
        assertEquals(7, state.gameIndex("c"))
        repeat(5) { state.press(PadAction.Right) }
        assertEquals("20 games leave 6 in the last row", PadResult.Moved, state.press(PadAction.Down))
        assertEquals(19, state.gameIndex("c"))
        assertEquals(PadResult.Edge, state.press(PadAction.Down))
        state.press(PadAction.Up)
        assertEquals(12, state.gameIndex("c"))
    }

    @Test
    fun `favourites toggle, are saved, and can lead the list`() {
        val state = library()
        assertEquals("systems have no star", PadResult.Ignored, state.toggleFavourite())
        state.openSystem()
        state.press(PadAction.Right, PadAction.Right)
        val game = state.game!!
        assertEquals(PadResult.ToggledOn, state.toggleFavourite())
        assertEquals(setOf(game.id), saved.of("c").favourites)
        state.editSystem("c") { it.copy(sort = GameSort.FavouritesFirst) }
        assertEquals(0, state.gameIndex("c"))
        assertEquals(PadResult.ToggledOff, state.toggleFavourite())
        assertEquals("focus follows the game back to its place", game, state.game)
        assertEquals(2, state.gameIndex("c"))
    }

    @Test
    fun `the badge appears after a long hold in name order and leaves with the next press`() {
        val state = library()
        repeat(3) { state.press(PadAction.Right) }
        state.openSystem()
        assertTrue(state.hasLongList)
        state.press(PadAction.Right)
        now += 500
        state.move(PadAction.Right, isRepeat = true)
        assertNull(state.badge)
        now += 800
        state.move(PadAction.Right, isRepeat = true)
        assertEquals("every name starts with S, so the number helps more", "4", state.badge)
        state.press(PadAction.Right)
        assertNull(state.badge)
    }

    @Test
    fun `the badge stays away when the list is not in name order`() {
        val state = library(row().with("c") { it.copy(sort = GameSort.FavouritesFirst) })
        state.openSystem()
        state.press(PadAction.Right)
        now += 2000
        state.move(PadAction.Right, isRepeat = true)
        assertNull(state.badge)
    }

    @Test
    fun `touching a game in the cross opens its system on the way`() {
        val state = library(cross())
        state.enterGame("c", state.games("c")[4].id)
        assertEquals(Level.Games, state.level)
        assertTrue(state.gamesInShelfCross)
        assertEquals(4, state.gameIndex("c"))
    }

    @Test
    fun `an empty scan never invents platforms and a later scan can populate it`() {
        val state = library()
        val before = state.systems
        state.openSystem()
        state.press(PadAction.Right, PadAction.Right)
        val removed = state.game!!
        val next = state.games(removed.systemId)[3]
        val kept = before.map { it.copy(games = it.games.filterNot { g -> g.id == removed.id }) }
        state.load(kept, saved)
        assertEquals(next, state.game)
        assertEquals(Level.Games, state.level)
        state.load(kept.drop(1), saved)
        assertEquals(Level.Systems, state.level)
        assertEquals("a", state.system?.system?.id)
        state.load(emptyList(), saved)
        assertEquals(Loading.Ready, state.loading)
        assertNull(state.game)
        assertNull(state.system)
        state.load(before, saved)
        assertEquals("c", state.system?.system?.id)
    }

    @Test
    fun `a new empty library is not a catalogue failure`() {
        val state = LibraryState({ 0 })
        state.load(emptyList(), LibraryPrefs())
        assertEquals(Loading.Ready, state.loading)
        assertEquals(PadResult.Edge, state.press(PadAction.Down))
    }

    private fun group(id: String, vararg games: Game) = SystemEntry(def(id, id), games.toList(), isSample = false)

    @Test
    fun `collections stand in front but the outline starts on a platform`() {
        val state = library()
        val shared = state.entry("b")!!.games.first()
        state.loadGroups(listOf(group(FAVOURITES_GROUP, shared)))
        assertEquals("c", state.system?.system?.id)
        assertEquals(FAVOURITES_GROUP, state.systems.first().system.id)
        assertEquals("b", state.platformOf(FAVOURITES_GROUP, shared)?.id)
        state.edit { it.copy(groups = false) }
        assertEquals("c", state.systems.first().system.id)
    }

    @Test
    fun `taking the last game off an open collection leads back to the shelves`() {
        val state = library()
        val games = state.entry("b")!!.games.take(2)
        state.loadGroups(listOf(group(FAVOURITES_GROUP, *games.toTypedArray())))
        state.enterGame(FAVOURITES_GROUP, games[1].id)
        state.loadGroups(listOf(group(FAVOURITES_GROUP, games[0])))
        assertEquals(games[0].id, state.game?.id)
        state.loadGroups(emptyList())
        assertEquals(Level.Systems, state.level)
        assertEquals("c", state.system?.system?.id)
    }
}
