package dev.cordless.loft.ui.screens.search

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchModelTest {
    private var played: Game? = null
    private val model = SearchModel({ played = it; PadResult.Launched }, { PadResult.Opened })
    private val games = listOf("a", "b").map { Game(it, "nes", it) }

    private fun press(vararg actions: PadAction) = actions.map { model.onPad(PadEvent(it)) }.last()

    @Test
    fun `submit and tap cannot launch a previous match while typing`() {
        model.show(games)
        press(PadAction.Open)
        assertEquals(PadResult.Edge, press(PadAction.Options))
        assertNull(model.focused)
        assertEquals(PadResult.Edge, model.tapGame(0, "a"))
        press(PadAction.Open)
        assertNull(played)
        assertEquals("Qq", model.pad.text)
        model.show(games, "Q")
        assertTrue(model.pending)
        model.show(games.reversed(), "Qq")
        model.show(games, "Q")
        assertEquals(PadResult.Edge, model.tapGame(0, "a"))
        assertEquals(PadResult.Moved, press(PadAction.Options))
        assertEquals(games.last(), model.focused)
        assertNull(played)
    }

    @Test
    fun `delete edits the query and submit goes to matches without playing or appending a space`() {
        press(PadAction.Open, PadAction.Open, PadAction.Favourite)
        assertEquals("Q", model.pad.text)
        assertEquals(PadResult.Edge, press(PadAction.Options))
        assertFalse(model.onGames)
        model.show(games)
        assertEquals(PadResult.Moved, press(PadAction.Options))
        assertTrue(model.onGames)
        assertEquals("Q", model.pad.text)
        assertNull(played)
        assertEquals(PadResult.Opened, press(PadAction.Options))
    }

    @Test
    fun `touching space and search has the same effect as the controller`() {
        press(PadAction.Open)
        val row = model.pad.rows.lastIndex
        assertEquals(PadResult.Selected, model.tapKey(row, 0))
        assertEquals("Q ", model.pad.text)
        model.show(games)
        assertEquals(PadResult.Moved, model.tapKey(row - 1, model.pad.rows[row - 1].lastIndex))
        assertTrue(model.onGames)
        assertNull(played)
    }

    @Test
    fun `up leads from the keys to the games and down leads back`() {
        model.show(games)
        press(PadAction.Up, PadAction.Up)
        assertTrue(model.onGames)
        press(PadAction.Right, PadAction.Open)
        assertEquals(games[1], played)
        press(PadAction.Down)
        assertFalse(model.onGames)
    }

    @Test
    fun `with nothing found the keys keep the outline`() {
        assertEquals(PadResult.Edge, press(PadAction.Up, PadAction.Up))
        assertFalse(model.onGames)
    }

    @Test
    fun `back leaves the games first and then the page`() {
        model.show(games)
        press(PadAction.Up, PadAction.Up)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test
    fun `new results start at the best one`() {
        model.show(games)
        press(PadAction.Up, PadAction.Up, PadAction.Right)
        model.show(games.reversed())
        assertEquals(0, model.index)
        model.show(emptyList())
        assertFalse(model.onGames)
    }
}
