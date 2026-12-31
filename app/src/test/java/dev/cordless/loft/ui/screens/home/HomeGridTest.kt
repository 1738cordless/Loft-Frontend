package dev.cordless.loft.ui.screens.home

import androidx.compose.ui.geometry.Offset
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.repaired
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGridTest {
    private val saves = mutableListOf<GridLayout>()
    private val grid = HomeGrid { saves.add(it) }
    private val a = Tile("a", "app", app = AppRef("pkg", "one", "App"))
    private val b = Tile("b", "app", app = AppRef("pkg", "two", "App"))

    @Test fun `a collection has one place on the grid and survives being saved`() {
        val shelf = Tile("s", "shelf", shelf = ShelfPin("collection:collection-1", "Mine"))
        grid.focus(7)
        grid.pin(shelf)
        val saved = LoftJson.encodeToString(HomeLayout.serializer(), HomeLayout(grid = saves.last()))
        grid.load(LoftJson.decodeFromString(HomeLayout.serializer(), saved).grid)
        assertEquals(shelf, grid.at(7))
        assertEquals(true, grid.containsShelf("collection:collection-1"))
        grid.focus(9)
        grid.pin(shelf.copy(id = "again"))
        assertEquals("putting it there again only moves it", setOf(9), saves.last().pins.keys)
        assertEquals(true, grid.pinAvailable(shelf))
        assertEquals(9, grid.cursor)
        grid.load(GridLayout(pins = mapOf(1 to shelf.copy(shelf = null), 2 to shelf.copy(widget = "game"))))
        assertEquals(null, grid.at(1) ?: grid.at(2))
    }

    @Test fun `a game and an app survive swaps and an indexed file move without filling any holes`() {
        val game = Tile("g", "game", game = GamePin("old", "gba", "One"))
        grid.focus(43)
        grid.pin(game)
        grid.focus(19)
        grid.pin(a)
        grid.lift()
        grid.focus(43)
        grid.migrate(mapOf("old" to "new"))
        grid.drop()
        val home = HomeLayout(grid = saves.last())
        val saved = LoftJson.encodeToString(HomeLayout.serializer(), home)
        grid.load(LoftJson.decodeFromString(HomeLayout.serializer(), saved).grid)
        assertEquals(a, grid.at(43))
        assertEquals(game.game?.copy(id = "new"), grid.at(19)?.game)
        assertEquals(setOf(19, 43), saves.last().pins.keys)
        grid.focus(37)
        grid.pin(game.copy(id = "new tile", game = game.game!!.copy(id = "new")))
        assertEquals("g", grid.at(37)?.id)
        assertEquals(null, grid.at(19))
    }

    @Test fun `pin from outside home never overwrites an occupied cell and exposes a full grid`() {
        grid.pin(a)
        grid.focus(1)
        grid.pin(b)
        grid.focus(0)
        for (slot in 2..59) {
            val tile = Tile("g$slot", "game", game = GamePin("$slot", "gba", "One"))
            assertEquals(true, grid.pinAvailable(tile))
            assertEquals(tile, grid.focused)
        }
        assertEquals(false, grid.pinAvailable(Tile("extra", "game", game = GamePin("extra", "gba", "Other"))))
        assertEquals(true, grid.pinAvailable(a))
        assertEquals(a, grid.focused)
        assertEquals(b, grid.at(1))
        assertEquals(60, saves.size)
    }

    @Test fun `gaps survive a round trip and removing the last pin leaves an empty grid`() {
        grid.focus(59)
        grid.pin(a)
        val json = LoftJson.encodeToString(GridLayout.serializer(), saves.single())
        grid.load(LoftJson.decodeFromString(GridLayout.serializer(), json))
        assertEquals(a, grid.at(59))
        assertEquals(null, grid.at(0))
        grid.focus(59)
        grid.remove()
        assertEquals(GridLayout(), saves.last())
        grid.cancel()
        assertEquals(null, grid.focused)
    }

    @Test fun `swap preview is reversible and never writes until drop`() {
        grid.load(GridLayout(pins = mapOf(1 to a, 25 to b)))
        grid.focus(1)
        grid.lift()
        grid.step(PadAction.NextPage)
        grid.step(PadAction.NextPage)
        assertEquals(true, grid.swapping)
        assertEquals(b, grid.at(1))
        assertEquals(a, grid.at(25))
        grid.cancel()
        assertEquals(1, grid.cursor)
        assertEquals(b, grid.at(25))
        assertEquals(0, saves.size)
        grid.lift()
        grid.focus(25)
        grid.drop()
        assertEquals(mapOf(1 to b, 25 to a), saves.single().pins)
        grid.cancel()
        assertEquals(25, grid.cursor)
        assertEquals(mapOf(1 to b, 25 to a), saves.single().pins)
    }

    @Test fun `moving across page boundaries respects row and leaves source vacant`() {
        grid.focus(7)
        grid.pin(a)
        grid.lift()
        grid.step(PadAction.Right)
        assertEquals(16, grid.cursor)
        grid.drop()
        assertEquals(mapOf(16 to a), saves.last().pins)
        grid.focus(59)
        assertEquals(false, grid.step(PadAction.Right))
        assertEquals(false, grid.step(PadAction.Down))
        assertEquals(false, grid.step(PadAction.NextPage))
    }

    @Test fun `three continuous rows keep every old slot across the two panel widths`() {
        for (row in 0..2) {
            grid.focus(row * 4)
            for (column in 0..19) {
                val expected = column / 4 * 12 + row * 4 + column % 4
                assertEquals(expected, grid.cursor)
                assertEquals(column < 19, grid.step(PadAction.Right))
            }
            for (column in 19 downTo 0) {
                assertEquals(column / 4 * 12 + row * 4 + column % 4, grid.cursor)
                assertEquals(column > 0, grid.step(PadAction.Left))
            }
        }
        assertEquals(0, saves.size)
    }

    @Test fun `each view reveals the cursor at rest and every section stays reachable by swipe`() {
        for (columns in listOf(4, 7)) {
            for (slot in 0..59) {
                grid.focus(slot)
                val start = grid.firstVisible(columns)
                assertEquals(true, start in 0..20 - columns)
                assertEquals(true, grid.column in start until start + columns)
                assertEquals(slot, HomeGrid.slot(grid.column, grid.row))
                for (first in 0..20 - columns) {
                    grid.focus(grid.panTarget(first, columns))
                    assertEquals(first, grid.firstVisible(columns))
                    assertEquals(slot % 12 / 4, grid.row)
                }
            }
        }
        assertEquals(0, saves.size)
    }

    @Test fun `a held pin crosses a section in its own row and cancels on either panel`() {
        grid.focus(7)
        grid.pin(a)
        grid.lift()
        grid.step(PadAction.Right)
        assertEquals(16, grid.cursor)
        grid.step(PadAction.Down)
        assertEquals(20, grid.cursor)
        assertEquals(false, grid.step(PadAction.Down))
        grid.cancel()
        assertEquals(7, grid.cursor)
        assertEquals(a, grid.focused)
        assertEquals(1, saves.size)
    }

    @Test fun `relocating from the picker keeps launch choice and component identity`() {
        grid.pin(a)
        grid.setScreen(LaunchPreference.Bottom)
        grid.focus(34)
        grid.pin(a.copy(id = "fresh", app = AppRef("pkg", "one", "Renamed")))
        assertEquals(mapOf(34 to a.copy(opensOn = LaunchPreference.Bottom)), saves.last().pins)
        grid.toggleLayout()
        grid.toggleLayout()
        assertEquals(true, saves.last().enabled)
        assertEquals(LaunchPreference.Bottom, grid.at(34)?.opensOn)
        assertEquals(null, grid.at(0))
    }

    @Test fun `invalid pins cannot shadow a valid pin`() {
        grid.load(GridLayout(pins = mapOf(-1 to a, 60 to b, 1 to a, 2 to a.copy(id = "other"), 3 to b.copy(app = null), 5 to b)))
        grid.toggleLayout()
        assertEquals(mapOf(1 to a, 5 to b), saves.single().pins)
    }

    @Test fun `legacy shelves survive with a separate blank grid as the default`() {
        val old = """{"version":2,"shelves":[{"id":"favs","tiles":[
            {"id":"one","widget":"picture","picture":"photo.webp"},
            {"id":"two","widget":"app","opensOn":"Top"}]}]}"""
        val upgraded = LoftJson.decodeFromString(HomeLayout.serializer(), old).repaired { true }
        assertEquals("photo.webp", upgraded.tile("one")?.picture)
        assertEquals(LaunchPreference.Top, upgraded.tile("two")?.opensOn)
        val document = LoftJson.encodeToJsonElement(HomeLayout.serializer(), upgraded).jsonObject
        assertEquals("{}", document["grid"]?.jsonObject?.get("pins").toString())
        assertEquals("true", document["grid"]?.jsonObject?.get("enabled").toString())
    }

    @Test fun `what came and what went is known until the screen has shown it`() {
        grid.focus(2)
        grid.pin(a)
        assertEquals("a", grid.added)
        grid.settled()
        assertEquals(null, grid.added)
        grid.remove()
        assertEquals(2 to a, grid.removed)
        grid.settled()
        assertEquals(null, grid.removed)
    }

    @Test fun `a pin is only watched on its way when it stays in view`() {
        // Four across on each page, three down.
        assertEquals(Offset(-1f, 0f), grid.travel(from = 0, to = 1, columns = 4))
        assertEquals(Offset(0f, 2f), grid.travel(from = 8, to = 0, columns = 4))
        assertEquals(Offset(1f, 0f), grid.travel(from = 12, to = 3, columns = 4))
        assertEquals(null, grid.travel(from = 12, to = 0, columns = 4))
    }

    @Test fun `a game on the grid is found by its id`() {
        grid.pin(Tile("g", "game", game = GamePin("one", "gba", "One")))
        assertEquals(true, grid.containsGame("one"))
        assertEquals(false, grid.containsGame("two"))
    }
}
