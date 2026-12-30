package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.ui.screens.home.widgets.firstLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomeStateTest {
    private val saved = mutableListOf<HomeLayout>()
    private val directions = listOf(PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right)

    private fun stateOf(vararg shelves: Shelf) = HomeState(::testSizes) { saved += it }.apply {
        onViewport(ShelfMetrics(472f, 359f))
        load(HomeLayout(shelves = shelves.toList()))
    }

    private fun HomeState.order(shelf: Int = 0) = layout.shelves[shelf].tiles.map { it.id }

    @Test
    fun `focus starts on the first tile`() {
        assertEquals("a", stateOf(shelf("s", 2, large("a"), small("b"))).focusedTile?.id)
        assertNull(stateOf(shelf("s", 1)).focusedTile)
    }

    @Test
    fun `carrying a tile right goes past its neighbours one at a time`() {
        val state = stateOf(shelf("s", 1, small("a"), small("b"), small("c")))
        state.pickUp("a")
        assertTrue(state.carry(PadAction.Right))
        assertEquals(listOf("b", "a", "c"), state.order())
        assertTrue(state.carry(PadAction.Right))
        assertFalse(state.carry(PadAction.Right))
        assertEquals(listOf("b", "c", "a"), state.order())
        assertEquals("a", state.focusedTile?.id)
        assertTrue("nothing is saved before it is put down", saved.isEmpty())
        state.drop()
        assertEquals(listOf(state.layout), saved)
    }

    @Test
    fun `carrying a tile down goes to the next shelf near the same column`() {
        val state = stateOf(shelf("s", 1, small("a"), small("b"), small("c")), shelf("t", 1, small("d"), small("e"), small("f")))
        state.pickUp("b")
        assertTrue(state.carry(PadAction.Down))
        assertEquals(listOf("a", "c"), state.order(0))
        assertEquals(listOf("d", "b", "e", "f"), state.order(1))
        assertFalse(state.carry(PadAction.Down))
    }

    @Test
    fun `a large tile shrinks on a short shelf and grows back`() {
        val state = stateOf(shelf("s", 2, large("a")), shelf("t", 1))
        state.pickUp("a")
        state.carry(PadAction.Down)
        assertEquals(TileSize.Wide, state.shelves[1].slot("a")?.size)
        state.carry(PadAction.Up)
        assertEquals(TileSize.Large, state.shelves[0].slot("a")?.size)
    }

    @Test
    fun `cancelling puts everything back exactly`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val state = stateOf(*Array(3) { randomShelf(random, "s$it").let { s -> s.copy(tiles = s.tiles + small("extra$it")) } })
            val before = state.layout
            val cursor = state.cursor
            val held = before.shelves.flatMap { it.tiles }.random(random).id
            state.focusOn(before.shelfOf(held)!!.id, held)
            val start = state.cursor
            state.pickUp(held)
            repeat(12) { if (random.nextInt(4) == 0) state.cycleSize(1) else state.carry(directions.random(random)) }
            state.cancel()
            assertEquals("seed $seed", before, state.layout)
            assertEquals("seed $seed", start, state.cursor)
            assertFalse(state.canUndo)
            state.focusOn(before.shelves[cursor.shelf].id, cursor.id)
        }
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `carrying never loses or repeats a tile`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val state = stateOf(*Array(3) { randomShelf(random, "s$it").let { s -> s.copy(tiles = s.tiles + small("extra$it")) } })
            val ids = state.layout.shelves.flatMap { it.tiles }.map { it.id }.sorted()
            state.pickUp(ids.random(random))
            repeat(30) { state.carry(directions.random(random)) }
            assertEquals("seed $seed", ids, state.layout.shelves.flatMap { it.tiles }.map { it.id }.sorted())
        }
    }

    @Test
    fun `a held tile can be carried to both ends of its shelf`() {
        repeat(200) { seed ->
            val state = stateOf(randomShelf(Random(seed), "s").let { it.copy(tiles = it.tiles + small("x") + small("y")) })
            state.pickUp("x")
            var steps = 0
            while (state.carry(PadAction.Left)) assertTrue("seed $seed", ++steps < 60)
            assertEquals("seed $seed", 0, state.shelves[0].slot("x")?.col)
            while (state.carry(PadAction.Right)) assertTrue("seed $seed", ++steps < 120)
        }
    }

    @Test
    fun `steps can be taken back one by one while moving`() {
        val state = stateOf(shelf("s", 1, small("a"), small("b"), small("c")))
        val before = state.layout
        state.pickUp("a")
        state.carry(PadAction.Right)
        val once = state.layout
        state.cycleSize(1)
        assertTrue(state.stepBack())
        assertEquals(once, state.layout)
        assertTrue(state.stepBack())
        assertEquals(before, state.layout)
        assertFalse(state.stepBack())
    }

    @Test
    fun `sizes go round, and the shelf grows for a big one`() {
        val state = stateOf(shelf("s", 1, tile("a", TileSize.Small, "SWL")))
        state.pickUp("a")
        assertEquals(listOf(TileSize.Small, TileSize.Wide, TileSize.Large), state.sizesFor(state.focusedTile!!))
        state.cycleSize(1)
        assertEquals(TileSize.Wide, state.shelves[0].slot("a")?.size)
        assertEquals(1, state.shelves[0].rows)
        state.cycleSize(1)
        assertEquals(TileSize.Large, state.shelves[0].slot("a")?.size)
        assertEquals(2, state.shelves[0].rows)
        state.cycleSize(1)
        assertEquals(TileSize.Small, state.shelves[0].slot("a")?.size)
        state.cycleSize(-1)
        assertEquals(TileSize.Large, state.shelves[0].slot("a")?.size)
    }

    @Test
    fun `resizing moves what follows`() {
        val state = stateOf(shelf("s", 1, small("a"), small("b")))
        state.change { it.withTile("a") { tile -> tile.copy(size = TileSize.Wide) } }
        assertEquals(2, state.shelves[0].slot("b")?.col)
    }

    @Test
    fun `removing a tile focuses its neighbour, and undo brings it back with focus`() {
        val state = stateOf(shelf("s", 1, small("a"), small("b"), small("c")))
        val before = state.layout
        state.focusOn("s", "b")
        state.change { it.withoutTile("b") }
        assertEquals("c", state.focusedTile?.id)
        assertTrue(state.undo())
        assertEquals(before, state.layout)
        assertEquals(before, saved.last())
        assertFalse(state.undo())
    }

    @Test
    fun `focus survives losing its whole shelf`() {
        val state = stateOf(shelf("s", 1, small("a")), shelf("t", 1, small("b")))
        state.focusOn("t", "b")
        state.change { it.withoutShelf("t") }
        assertEquals("a", state.focusedTile?.id)
    }

    @Test
    fun `focus follows its shelf when the shelf moves`() {
        val state = stateOf(shelf("s", 1, small("a")), shelf("t", 1, small("b")))
        state.change { it.withShelfMoved("s", 1) }
        assertEquals("a", state.focusedTile?.id)
        assertEquals(1, state.cursor.shelf)

        state.focusOn("s", ADD_TILE)
        state.change { it.withShelfMoved("s", -1) }
        assertEquals("s", state.focusedShelf?.id)
        assertEquals(ADD_TILE, state.cursor.id)
    }

    @Test
    fun `the last shelf stays`() {
        val layout = HomeLayout(shelves = listOf(shelf("s", 1)))
        assertEquals(layout, layout.withoutShelf("s"))
        assertEquals(layout, layout.withShelfMoved("s", 1))
    }

    @Test
    fun `a change that changes nothing cannot be undone`() {
        val state = stateOf(shelf("s", 1, small("a")))
        state.change { it }
        assertFalse(state.canUndo)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `the focused tile is always in view`() {
        val metrics = ShelfMetrics(472f, 359f)
        repeat(100) { seed ->
            val random = Random(seed)
            val state = stateOf(*Array(4) { randomShelf(random, "s$it") })
            repeat(60) {
                state.move(directions.random(random))
                val shelf = state.shelves[state.cursor.shelf]
                val slot = shelf.slot(state.cursor.id)!!
                val scroll = state.scrollOf(shelf.id)
                assertTrue("seed $seed", slot.col >= scroll - 0.001f && slot.endCol <= scroll + metrics.columnsInView + 0.001f)
                val top = metrics.shelfTop(state.shelves, state.cursor.shelf)
                assertTrue("seed $seed", top >= state.scrollY - 0.01f)
                assertTrue("seed $seed", top + metrics.shelfHeight(shelf.rows) <= state.scrollY + metrics.height + 0.01f)
            }
        }
    }

    @Test
    fun `a layout survives being saved`() {
        val app = small("app").copy(app = AppRef("com.example", "com.example.Main", "Example"))
        val layout = firstLayout().withNewTile("none", app).let { it.withNewTile(it.shelves[1].id, app) }
        assertEquals(layout, LoftJson.decodeFromString(HomeLayout.serializer(), LoftJson.encodeToString(HomeLayout.serializer(), layout)))
    }

    @Test
    fun `saved app tiles decode legacy Top or Bottom as well as Ask and Default`() {
        val json = """{"version":1,"shelves":[{"id":"s","tiles":[
            {"id":"a","widget":"app","opensOn":"Top"},
            {"id":"b","widget":"app","opensOn":"Bottom"},
            {"id":"c","widget":"app","opensOn":"Ask"},
            {"id":"d","widget":"app"},
            {"id":"e","widget":"app","opensOn":"Unknown"}
        ]}]}"""
        val layout = LoftJson.decodeFromString(HomeLayout.serializer(), json)
        assertEquals(LaunchPreference.Top, layout.tile("a")?.opensOn)
        assertEquals(LaunchPreference.Bottom, layout.tile("b")?.opensOn)
        assertEquals(LaunchPreference.Ask, layout.tile("c")?.opensOn)
        assertNull(layout.tile("d")?.opensOn)
        assertNull(layout.tile("e")?.opensOn)
    }

    @Test
    fun `v1 layout migration clears legacy default Top while preserving Bottom, and v2 preserves explicit Top`() {
        val v1Json = """{"version":1,"shelves":[{"id":"s","tiles":[
            {"id":"a","widget":"app","opensOn":"Top"},
            {"id":"b","widget":"app","opensOn":"Bottom"},
            {"id":"c","widget":"app","opensOn":"Ask"}
        ]}]}"""
        val migrated = LoftJson.decodeFromString(HomeLayout.serializer(), v1Json).repaired { true }
        assertEquals(HomeLayout.CURRENT_VERSION, migrated.version)
        assertNull(migrated.tile("a")?.opensOn)
        assertEquals(LaunchPreference.Bottom, migrated.tile("b")?.opensOn)
        assertEquals(LaunchPreference.Ask, migrated.tile("c")?.opensOn)

        val v2ExplicitTop = migrated.withTile("a") { it.copy(opensOn = LaunchPreference.Top) }.repaired { true }
        assertEquals(HomeLayout.CURRENT_VERSION, v2ExplicitTop.version)
        assertEquals(LaunchPreference.Top, v2ExplicitTop.tile("a")?.opensOn)
        assertEquals(LaunchPreference.Bottom, v2ExplicitTop.tile("b")?.opensOn)
    }

    @Test
    fun `a damaged layout is repaired`() {
        val broken = HomeLayout(
            shelves = listOf(
                Shelf("s", rows = 7, tiles = listOf(small("a"), small("a"), small(ADD_TILE), small("b").copy(widget = "?"))),
                Shelf("s"),
            ),
        )
        val fixed = broken.repaired { it.widget != "?" }
        assertEquals(listOf(Shelf("s", rows = 2, tiles = listOf(small("a")))), fixed.shelves)
        assertEquals(1, HomeLayout().repaired { true }.shelves.size)
    }
}
