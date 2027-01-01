package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import org.junit.Assert.assertEquals
import org.junit.Test

class GamePinNamesTest {
    @Test fun `existing pins follow a name edit and reset without changing slots or rewriting unchanged pins`() {
        var saves = 0
        val grid = HomeGrid { saves++ }
        grid.focus(7)
        val tile = Tile("tile", GamePin.WIDGET, game = GamePin("old", "gba", "One"))
        grid.pin(tile)
        val game = LibraryGame("new", "gba", "Two", GameFile("doc", "One.gba", 0, 1, 1))
        val index = GameIndex(1, "tree", "Games", 1, true, emptyList(), listOf(game), moves = mapOf("old" to "new"))
        grid.syncGamePins(index)
        assertEquals(tile.copy(game = GamePin("new", "gba", "Two")), grid.at(7))
        val before = saves
        grid.syncGamePins(index)
        grid.syncGamePins(index.copy(games = emptyList()))
        assertEquals(before, saves)
        grid.syncGamePins(index.copy(games = listOf(game.copy(title = "One"))))
        assertEquals(tile.copy(game = GamePin("new", "gba", "One")), grid.at(7))
    }
}