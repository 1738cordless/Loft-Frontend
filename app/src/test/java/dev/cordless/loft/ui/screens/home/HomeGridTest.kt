package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.play.at
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.shelves.repaired
import dev.cordless.loft.ui.screens.systems.step
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HomeGridTest {
    private val saves = mutableListOf<GridLayout>()
    private val grid = HomeGrid { saves.add(it) }
    private val a = Tile("a", "app", app = AppRef("pkg", "one", "App"))
    private val b = Tile("b", "app", app = AppRef("pkg", "two", "App"))

    @Test fun `focus reuses page pins but a folder move or rename updates the preview`() {
        val folder = Tile("folder", ShelfPin.WIDGET, TileSize.Wide, shelf = ShelfPin("psx", "PlayStation"))
        grid.load(GridLayout(pins = mapOf(0 to folder, 2 to a, HomeGrid.PER_PAGE to b)))
        val pins = grid.onPage()
        assertEquals(listOf(folder, a), pins)
        grid.focus(1)
        assertEquals(folder, grid.focused)
        grid.focus(2)
        assertSame(pins, grid.onPage())
        grid.focus(HomeGrid.PER_PAGE)
        assertEquals(listOf(b), grid.onPage())
        grid.focus(0)
        grid.change(folder.id) { it.copy(shelf = ShelfPin("psx", "PS1")) }
        assertEquals("PS1", grid.onPage().first().shelf?.title)
        grid.lift()
        grid.focus(HomeGrid.PER_PAGE + 1)
        assertEquals(setOf(b.id, folder.id), grid.onPage().map { it.id }.toSet())
        grid.cancel()
        assertEquals(listOf(folder.id, a.id), grid.onPage().map { it.id })
    }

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
        val last = HomeGrid.PAGES * HomeGrid.PER_PAGE - 1
        for (slot in 2..last) {
            val tile = Tile("g$slot", "game", game = GamePin("$slot", "gba", "One"))
            assertEquals(true, grid.pinAvailable(tile))
            assertEquals(tile, grid.focused)
        }
        assertEquals(false, grid.pinAvailable(Tile("extra", "game", game = GamePin("extra", "gba", "Other"))))
        assertEquals(true, grid.pinAvailable(a))
        assertEquals(a, grid.focused)
        assertEquals(b, grid.at(1))
        assertEquals(last + 1, saves.size)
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
        grid.focus(HomeGrid.PAGES * HomeGrid.PER_PAGE - 1)
        assertEquals(false, grid.step(PadAction.Right))
        assertEquals(false, grid.step(PadAction.Down))
        assertEquals(false, grid.step(PadAction.NextPage))
    }

    @Test fun `three continuous rows keep every old slot across the two panel widths`() {
        for (row in 0..2) {
            grid.focus(row * 4)
            for (column in 0 until HomeGrid.COLUMNS) {
                val expected = column / 4 * 12 + row * 4 + column % 4
                assertEquals(expected, grid.cursor)
                assertEquals(column < HomeGrid.COLUMNS - 1, grid.step(PadAction.Right))
            }
            for (column in HomeGrid.COLUMNS - 1 downTo 0) {
                assertEquals(column / 4 * 12 + row * 4 + column % 4, grid.cursor)
                assertEquals(column > 0, grid.step(PadAction.Left))
            }
        }
        assertEquals(0, saves.size)
    }

    @Test fun `two screens turn whole pages and a swipe keeps the place on them`() {
        for (slot in 0 until HomeGrid.PAGES * 12) {
            grid.focus(slot)
            assertEquals(slot / 12 * 4, grid.firstVisible(4))
            for (page in 0 until HomeGrid.PAGES) {
                grid.focus(grid.panTarget(page * 4, 4))
                assertEquals(page * 4, grid.firstVisible(4))
                assertEquals(slot % 12, grid.cursor % 12)
            }
        }
    }

    @Test fun `one wide screen shows two whole pages and every page stays reachable by swipe`() {
        val columns = 8
        for (slot in 0 until HomeGrid.PAGES * 12) {
            grid.focus(slot)
            val start = grid.firstVisible(columns)
            assertEquals(true, start in 0..HomeGrid.COLUMNS - columns)
            assertEquals(true, grid.column in start until start + columns)
            assertEquals(slot, HomeGrid.slot(grid.column, grid.row))
            assertEquals("always a whole screen, never half of two", 0, start % 8)
            for (first in listOf(0, 8, 16, 24)) {
                grid.focus(grid.panTarget(first, columns))
                assertEquals(first, grid.firstVisible(columns))
                assertEquals(slot % 12, grid.cursor % 12)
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

    private fun game(id: String, size: TileSize = TileSize.Small) = Tile(id, "game", size, game = GamePin(id, "gba", id))
    private fun place(vararg pins: Pair<Int, Tile>) = grid.load(GridLayout(pins = mapOf(*pins)))

    @Test fun `widget preview and placement agree even if only a narrow gap remains`() {
        val home = HomeGrid(isWidget = { it == "clock" }) { saves.add(it) }
        home.load(GridLayout(pins = mapOf(0 to a, 2 to b)))
        home.focus(1)
        val tile = Tile("time", "clock", TileSize.Large)
        assertEquals(TileSize.Tall, home.previewSize(tile))
        assertEquals(0, saves.size)
        home.pin(tile)
        assertEquals(tile.copy(size = TileSize.Tall), saves.single().pins[1])
    }

    @Test fun `moving a saved large pin from Add covers the selected corner without losing its settings`() {
        val pin = a.copy(size = TileSize.Large, opensOn = LaunchPreference.Bottom)
        place(0 to pin, 18 to b)
        grid.focus(23)
        grid.pin(a.copy(id = "replacement"))
        assertEquals(pin, grid.focused)
        assertEquals(18, grid.place)
        assertEquals(b, saves.single().pins[0])
    }

    @Test fun `a touch drop fits the tapped edge and an invalid target never confirms a stale position`() {
        val big = game("big", TileSize.Large)
        place(0 to big, 11 to a)
        grid.lift()
        grid.focus(1)
        assertEquals(false, grid.dropAt(-1))
        assertEquals(true, grid.moving)
        assertEquals(1, grid.cursor)
        assertEquals(0, saves.size)
        assertEquals(true, grid.dropAt(11))
        assertEquals(mapOf(6 to big, 0 to a), saves.single().pins)
        assertEquals(false, grid.moving)
    }

    @Test fun `move preview counts other pins not cells and distinguishes a direct swap from making room`() {
        place(0 to game("big", TileSize.Large), 2 to a, 3 to b)
        grid.lift()
        grid.focus(1)
        assertEquals(listOf(a), grid.displaced)
        assertEquals(true, grid.directSwap)
        grid.focus(2)
        assertEquals(listOf(a, b), grid.displaced)
        assertEquals(false, grid.directSwap)
        grid.cancel()
        assertEquals(emptyList<Tile>(), grid.displaced)
        assertEquals(0, saves.size)
    }

    @Test fun `a blocked touch drop on a full grid keeps the previous preview cancellable`() {
        val pins = (0 until HomeGrid.PAGES * HomeGrid.PER_PAGE).associateWith { game("g$it") }.toMutableMap()
        pins[6] = game("large", TileSize.Large)
        listOf(7, 10, 11).forEach { pins.remove(it) }
        grid.load(GridLayout(pins = pins))
        grid.lift()
        grid.focus(1)
        assertEquals(false, grid.dropAt(6))
        assertEquals(1, grid.cursor)
        assertEquals(true, grid.moving)
        grid.cancel()
        assertEquals(pins, grid.shown)
        assertEquals(0, saves.size)
    }

    @Test fun `resizing into a free space beside the pin leaves occupied neighbours alone`() {
        place(1 to a, 2 to b)
        grid.focus(1)
        assertEquals(true, grid.resize(TileSize.Wide))
        assertEquals(mapOf(0 to a.copy(size = TileSize.Wide), 2 to b), saves.single().pins)
    }

    @Test fun `a new pin from the library stays near the current tile instead of jumping to page one`() {
        place(53 to a)
        grid.focus(53)
        assertEquals(true, grid.pinAvailable(b))
        assertEquals(52, grid.cursor)
        assertEquals(mapOf(53 to a, 52 to b), saves.single().pins)
    }

    private fun board(page: Int = 0) = (0..2).joinToString("/") { row ->
        (0..3).joinToString("") { column ->
            val cell = page * 12 + row * 4 + column
            grid.shown.entries.firstOrNull { (slot, tile) -> cell in HomeGrid.cellsOf(slot, tile.size).orEmpty() }?.value?.id ?: "."
        }
    }

    @Test fun `a tile grows over free cells and stays on its page`() {
        place(0 to game("a"), 11 to game("b"))
        assertEquals(true, grid.resize(TileSize.Large))
        assertEquals("aa../aa../...b", board())
        grid.focus(11)
        assertEquals(true, grid.resize(TileSize.Large))
        assertEquals("aa../aabb/..bb", board())
        assertEquals("b", grid.focused?.id)
    }

    @Test fun `neighbours make room for a growing tile and nothing is lost`() {
        place(0 to game("a"), 1 to game("b"), 4 to game("c"), 5 to game("d", TileSize.Wide))
        grid.focus(0)
        assertEquals(true, grid.resize(TileSize.Large))
        assertEquals("aab./aadd/c...", board())
        assertEquals(setOf("a", "b", "c", "d"), saves.last().pins.values.map { it.id }.toSet())
    }

    @Test fun `the cursor goes from tile to tile and keeps its line`() {
        place(0 to game("a"), 1 to game("b", TileSize.Large), 3 to game("c"), 7 to game("d"))
        grid.focus(4)
        grid.step(PadAction.Right)
        assertEquals("b", grid.focused?.id)
        grid.step(PadAction.Right)
        assertEquals("d", grid.focused?.id)
        grid.step(PadAction.Left)
        grid.step(PadAction.Up)
        assertEquals("b", grid.focused?.id)
        grid.step(PadAction.Down)
        assertEquals(null, grid.focused)
        assertEquals(2, grid.row)
    }

    @Test fun `a carried wide tile pushes others aside only while it is over them`() {
        place(0 to game("a", TileSize.Wide), 2 to game("b"), 3 to game("c"))
        grid.focus(1)
        grid.lift()
        assertEquals(0, grid.cursor)
        grid.step(PadAction.Right)
        assertEquals("baac/..../....", board())
        assertEquals(true, grid.swapping)
        grid.step(PadAction.Right)
        assertEquals("bcaa/..../....", board())
        grid.step(PadAction.Down)
        assertEquals("..bc/..aa/....", board())
        assertEquals(0, saves.size)
        grid.step(PadAction.Right)
        assertEquals("over the edge of the page in one step", 16, grid.cursor)
        grid.cancel()
        assertEquals("aabc/..../....", board())
        assertEquals(0, saves.size)
    }

    @Test fun `a size tried while carrying is only kept when it is put down`() {
        place(3 to game("a"), 2 to game("b"))
        grid.focus(3)
        grid.lift()
        assertEquals(true, grid.stepSize(1))
        assertEquals(TileSize.Tall, grid.focused?.size)
        assertEquals(true, grid.stepSize(1))
        assertEquals(".baa/..../....", board())
        grid.cancel()
        assertEquals("..ba/..../....", board())
        grid.lift()
        grid.stepSize(1)
        grid.drop()
        assertEquals("..ba/...a/....", board())
        assertEquals(1, saves.size)
        assertEquals(false, grid.stepSize(1))
    }

    @Test fun `a full home refuses to grow anything`() {
        grid.load(GridLayout(pins = (0 until HomeGrid.PAGES * HomeGrid.PER_PAGE).associateWith { game("g" + it) }))
        assertEquals(false, grid.resize(TileSize.Wide))
        assertEquals(0, saves.size)
    }

    @Test fun `a new tile takes the largest size that fits around the cell in focus`() {
        place(0 to game("a"), 2 to game("b"), 4 to game("c"), 6 to game("d"), 9 to game("e"))
        grid.focus(1)
        grid.pin(game("n", TileSize.Large))
        assertEquals("anb./cnd./.e..", board())
        grid.focus(11)
        grid.pin(game("w", TileSize.Wide))
        assertEquals("anb./cnd./.eww", board())
        assertEquals("w", grid.focused?.id)
    }

    @Test fun `only widgets loft knows are kept and saved pages that overlap are put right`() {
        val known = HomeGrid(isWidget = { it == "clock" }) { saves.add(it) }
        known.load(GridLayout(pins = mapOf(0 to game("a", TileSize.Large), 5 to game("b"), 3 to game("c", TileSize.Wide), 8 to Tile("t", "clock"), 9 to Tile("x", "gone"))))
        assertEquals(setOf("a", "b", "c", "t"), known.tiles.map { it.id }.toSet())
        assertEquals(TileSize.Large, known.at(0)?.size)
        assertEquals("across an edge is a place like any other on continuous Home", TileSize.Wide, known.at(3)?.size)
        assertEquals("b", known.tiles.first { it.id == "b" }.id)
        assertEquals(null, known.at(5))
    }

    @Test fun `home is filled once and only when nobody has touched it`() {
        val first = HomeGrid.firstPins(listOf("psx", "gba", "snes").map { ShelfPin(it, it) }, listOf(GamePin("one", "gba", "One")), "continue_playing")
        val fresh = HomeGrid(isWidget = { true }) { saves.add(it) }
        fresh.load(GridLayout())
        fresh.seed(first)
        assertEquals(setOf(0, 2, 3, 4, 6, 8), saves.single().pins.keys)
        fresh.load(saves.single())
        assertEquals(first, saves.single().pins)
        fresh.seed(mapOf(9 to a))
        assertEquals(1, saves.size)
        grid.pin(a)
        grid.seed(first)
        assertEquals(mapOf(0 to a), saves.last().pins)
        assertEquals(true, saves.last().seeded)
    }

    @Test fun `a large library fills a second page, and nothing on it overlaps`() {
        val ids = (1..9).map { "p$it" }
        val first = HomeGrid.firstPins(ids.map { ShelfPin(it, it) }, ids.map { GamePin("game $it", it, it) }, "continue_playing")
        val fresh = HomeGrid(isWidget = { true }) { saves.add(it) }
        fresh.load(GridLayout())
        fresh.seed(first)
        val again = HomeGrid(isWidget = { true }) { saves.add(it) }
        again.load(saves.last())
        first.forEach { (slot, tile) -> assertEquals(tile, again.at(slot)) }
        assertEquals(24, first.values.sumOf { it.size.cols * it.size.rows })
    }

    @Test fun `before there are games home shows widgets, and gives way to games only while it is untouched`() {
        val first = HomeGrid.firstPins(listOf(ShelfPin("gba", "gba")), listOf(GamePin("one", "gba", "One")), "continue_playing")
        val fresh = HomeGrid(isWidget = { true }) { saves.add(it) }
        fresh.load(GridLayout())
        fresh.start()
        val started = saves.last()
        assertEquals(false, started.seeded)
        assertEquals(HomeGrid.starterPins, started.pins)

        val again = HomeGrid(isWidget = { true }) { saves.add(it) }
        again.load(started)
        assertEquals(started.pins.values.map { it.size }, started.pins.keys.map { again.at(it)?.size })
        again.seed(first)
        assertEquals(first, saves.last().pins)
        assertEquals(true, saves.last().seeded)

        val changed = started.copy(pins = started.pins - 4)
        val touched = HomeGrid(isWidget = { true }) { saves.add(it) }
        touched.load(changed)
        touched.seed(first)
        assertEquals(changed.pins, saves.last().pins)
        assertEquals(true, saves.last().seeded)
        val before = saves.size
        touched.start()
        assertEquals(before, saves.size)
    }

    @Test fun `a game on the grid is found by its id`() {
        grid.pin(Tile("g", "game", game = GamePin("one", "gba", "One")))
        assertEquals(true, grid.containsGame("one"))
        assertEquals(false, grid.containsGame("two"))
    }

    @Test fun `sliding along, the outline is always in sight and Home only moves as far as it has to`() {
        for (columns in listOf(4, 8)) {
            var first = 0
            val walk = List(30) { PadAction.Right } + List(30) { PadAction.Left } + listOf(PadAction.NextPage, PadAction.NextPage, PadAction.Down, PadAction.PrevPage)
            grid.focus(0)
            for (action in walk) {
                val before = first
                val page = action == PadAction.NextPage || action == PadAction.PrevPage
                val stood = grid.column
                grid.step(action)
                first = grid.slideFrom(first, columns)
                assertEquals(true, first in 0..HomeGrid.COLUMNS - columns)
                assertEquals(true, grid.column in first until first + columns)
                if (!page) assertEquals(true, kotlin.math.abs(first - before) <= kotlin.math.abs(grid.column - stood) + 1)
                assertEquals("it rests once it is there", first, grid.slideFrom(first, columns))
            }
        }
    }

    @Test fun `sliding along, a finger leaves Home where it let go`() {
        for (columns in listOf(4, 8)) for (slot in 0 until HomeGrid.PAGES * 12) for (first in 0..HomeGrid.COLUMNS - columns) {
            grid.focus(slot)
            val row = grid.row
            grid.focus(grid.slideTarget(first, columns))
            assertEquals(row, grid.row)
            assertEquals(first, grid.slideFrom(first, columns))
        }
    }

    @Test fun `every cell remains reachable beyond empty and sparse screens`() {
        for (columns in listOf(4, 8)) for (continuous in listOf(false, true)) for (pins in listOf(emptyMap(), mapOf(0 to a))) {
            grid.load(GridLayout(pins = pins))
            grid.flow(continuous)
            grid.focus(0)
            var first = 0
            repeat(HomeGrid.COLUMNS - 1) {
                assertEquals(true, grid.step(PadAction.Right, columns))
                first = if (continuous) grid.slideFrom(first, columns) else grid.firstVisible(columns)
                assertEquals(true, grid.column in first until first + columns)
            }
            assertEquals(HomeGrid.COLUMNS - columns, first)
            assertEquals(false, grid.step(PadAction.Right, columns))
            assertEquals(grid.cursor, grid.slideTarget(first, columns))
        }
    }

    @Test fun `triggers reach both ends and retain the row on either screen`() {
        for (columns in listOf(4, 8)) for (continuous in listOf(false, true)) {
            place(HomeGrid.slot(columns, 0) to a)
            grid.flow(continuous)
            grid.focus(HomeGrid.slot(0, 2))
            val turns = HomeGrid.COLUMNS / columns - 1
            repeat(turns) { assertEquals(true, grid.step(PadAction.NextPage, columns)) }
            if (continuous) assertEquals(true, grid.step(PadAction.NextPage, columns))
            assertEquals(false, grid.step(PadAction.NextPage, columns))
            assertEquals(2, grid.row)
            repeat(turns + if (continuous) 1 else 0) { assertEquals(true, grid.step(PadAction.PrevPage, columns)) }
            assertEquals(HomeGrid.slot(0, 2), grid.cursor)
        }
    }

    @Test fun `page swipes keep the screen column and row even from the right half of the upper screen`() {
        for (columns in listOf(4, 8)) for (column in 0 until columns) {
            grid.focus(HomeGrid.slot(column, 2))
            assertEquals(HomeGrid.slot(columns + column, 2), grid.panTarget(columns, columns))
            assertEquals(grid.cursor, grid.panTarget(-columns, columns))
            grid.focus(HomeGrid.slot(HomeGrid.COLUMNS - columns + column, 2))
            assertEquals(grid.cursor, grid.panTarget(HomeGrid.COLUMNS, columns))
        }
    }

    @Test fun `a swap in the middle of empty pages keeps the same cursor and can continue`() {
        place(0 to a)
        grid.focus(HomeGrid.slot(15, 1))
        assertEquals(8, grid.firstVisible(8))
        assertEquals(12, grid.firstVisible(4))
        assertEquals(true, grid.step(PadAction.Right, 4))
        assertEquals(16, grid.firstVisible(8))
        assertEquals(true, grid.step(PadAction.NextPage, 8))
        assertEquals(HomeGrid.slot(24, 1), grid.cursor)
        assertEquals(true, grid.step(PadAction.PrevPage, 4))
        assertEquals(HomeGrid.slot(20, 1), grid.cursor)
    }

    @Test fun `on continuous Home a tile can stand anywhere, and with pages it moves off the edge`() {
        val big = Tile("big", ShelfPin.WIDGET, TileSize.Large, shelf = ShelfPin("nes", "NES"))
        grid.load(GridLayout(pins = mapOf(0 to big)))
        grid.flow(true)
        grid.focus(0)
        grid.lift()
        val stands = mutableListOf(grid.column)
        repeat(6) { grid.step(PadAction.Right); stands += grid.column }
        assertEquals("every column, without leaping over an edge", (0..6).toList(), stands)
        repeat(3) { grid.step(PadAction.Left) }
        grid.drop()
        assertEquals(setOf(3), saves.last().pins.keys)
        val kept = HomeGrid { }
        kept.load(saves.last())
        kept.flow(true)
        assertEquals("it is there again the next time", setOf(3), kept.shown.keys)
        grid.flow(false)
        val at = saves.last().pins.keys.single()
        assertEquals(true, at % 4 + big.size.cols <= 4)
        assertEquals("nothing is lost on the way", "big", saves.last().pins.values.single().id)
    }
}
