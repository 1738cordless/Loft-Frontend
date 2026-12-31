package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.CollectionResult
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.browse.groupOf
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarryTest {
    private fun def(id: String) = SystemDef(id, id, id, listOf(id), listOf(id), 1f)
    private val games = listOf("a", "b", "c", "d", "e").map { Game(it, "nes", it.uppercase()) }
    private val mine = groupOf("collection-1")
    private fun group(vararg ids: String, id: String = mine) = SystemEntry(def(id), ids.map { wanted -> games.first { it.id == wanted } }, isSample = false)

    private fun state(prefs: LibraryPrefs = LibraryPrefs()) = LibraryState({ 0 }).apply {
        load(listOf(SystemEntry(def("nes"), games, isSample = false)), prefs)
        loadGroups(listOf(group("a", "b", "c", "d", "e"), group("a", "b", id = FAVOURITES_GROUP)))
        gameColumns = 3
        showShelf(mine)
    }

    private fun LibraryState.order(id: String = mine) = games(id).joinToString("") { it.id }

    @Test
    fun `a carried game moves through the shelf and stays under the outline`() {
        val state = state()
        assertTrue(state.lift())
        assertEquals("a", state.carried)
        assertEquals(PadResult.Moved, state.carry(PadAction.Right))
        assertEquals("bacde", state.order())
        assertEquals(PadResult.Moved, state.carry(PadAction.Down))
        assertEquals("a row down in a short last row is its end", "bcdea", state.order())
        assertEquals("a", state.game?.id)
        assertEquals(PadResult.Edge, state.carry(PadAction.Down))
    }

    @Test
    fun `putting it down says where, and the shelf waits for the collection`() {
        val state = state()
        state.focusGame(mine, "d")
        state.lift()
        state.carry(PadAction.Up)
        assertEquals("dabce", state.order())
        val placed = state.drop()!!
        assertEquals(LibraryState.Placed("collection-1", "d", "a"), placed)
        assertNull(state.carried)
        assertEquals("nothing jumps back while it is saved", "dabce", state.order())
        val (made, result) = LibraryMarks().create("Mine")
        val id = (result as CollectionResult.Done).id
        val marks = made.withGames(id, listOf("a", "b", "c", "d", "e")).moveGame(id, placed.gameId, placed.before)
        assertEquals("dabce", marks.collection(id)?.games?.joinToString(""))
        state.loadGroups(listOf(group("d", "a", "b", "c", "e")))
        state.loadGroups(listOf(group("e", "d", "a", "b", "c")))
        assertEquals("then it follows the collection again", "edabc", state.order())
    }

    @Test
    fun `letting go of it where it was, or giving up, changes nothing`() {
        val state = state()
        state.lift()
        state.carry(PadAction.Right)
        state.carry(PadAction.Left)
        assertNull(state.drop())
        state.lift()
        state.carry(PadAction.Right)
        state.cancelCarry()
        assertEquals("abcde", state.order())
        assertNull(state.carried)
    }

    @Test
    fun `only a collection of the player's own can be put in order, and it goes back to that order`() {
        val state = state(LibraryPrefs().withSort(mine, GameSort.NameReversed).with(mine) { it.copy(show = GameShow.NeverPlayed) })
        assertEquals("edcba", state.order())
        state.focusGame(mine, "c")
        assertTrue(state.lift())
        assertEquals("abcde", state.order())
        assertEquals("c", state.game?.id)
        assertNull(state.prefs.sortOf(mine))
        state.cancelCarry()
        state.showShelf(FAVOURITES_GROUP)
        assertFalse(state.canLift)
        assertFalse(state.lift())
        state.showShelf("nes")
        assertFalse(state.canLift)
    }

    @Test
    fun `a game that disappears while it is carried is let go of`() {
        val state = state()
        state.lift()
        state.loadGroups(listOf(group("b", "c")))
        assertNull(state.carried)
        assertEquals("bc", state.order())
    }

    @Test
    fun `opening a collection from Home brings collections back to the shelf`() {
        val state = state(LibraryPrefs(groups = false))
        assertTrue(state.prefs.groups)
        assertEquals(mine, state.system?.system?.id)
        assertEquals(Level.Games, state.level)
    }
}
