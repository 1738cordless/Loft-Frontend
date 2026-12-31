package dev.cordless.loft.ui.components

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.shell.startRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The same rows as a grid of boxes. */
class BoxPageTest {
    private var choice = 0
    private var volume = 3
    private var rows: List<RowItem> = emptyList()
    private val page = RowListState(columns = 4) { rows }

    private fun press(action: PadAction) = page.onPad(PadEvent(action))
    private fun box(id: String, enabled: Boolean = true) = RowItem.Action(id, text(id), enabled = enabled) { PadResult.Opened }
    private fun boxes(vararg ids: String) = ids.map(::box)
    private fun pick(options: Int) =
        RowItem.Choice("pick", text("Pick"), options = List(options) { text("$it") }, selected = choice) { choice = it }

    @Test
    fun `all four directions move and every side is an edge`() {
        rows = boxes("a", "b", "c", "d", "e", "f", "g", "h")
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(PadResult.Moved, press(PadAction.Down))
        assertEquals("f", page.focused?.id)
        assertEquals(PadResult.Edge, press(PadAction.Down))
    }

    @Test
    fun `focus stays on its box when others come and go`() {
        rows = boxes("a", "b", "c", "d", "e")
        page.focusOn("d")
        rows = boxes("new", "a", "b", "c", "d", "e")
        assertEquals("d", page.focused?.id)
        rows = boxes("a", "d")
        assertEquals("d", page.focused?.id)
        rows = boxes("a", "b")
        assertEquals("b", page.focused?.id)
    }

    @Test
    fun `choices open as boxes, are looked at in two directions and change with A`() {
        rows = listOf(pick(8), box("next"))
        press(PadAction.Open)
        assertEquals(PadResult.Edge, press(PadAction.Left))
        press(PadAction.Right)
        press(PadAction.Down)
        assertEquals(5, page.shownOption(page.open!!))
        assertEquals("nothing changes while looking", 0, choice)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(5, choice)
        assertNull(page.open)
    }

    @Test
    fun `B closes the choices and changes nothing`() {
        rows = listOf(pick(3))
        press(PadAction.Open)
        press(PadAction.Right)
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertEquals(0, choice)
    }

    @Test
    fun `a slider keeps left and right only while it is held`() {
        rows = listOf(RowItem.Slider("size", text("Size"), steps = 6, value = volume) { volume = it }, box("next"), box("last"))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        press(PadAction.Left)
        press(PadAction.Open)
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(4, volume)
        assertEquals("size", page.focused?.id)
    }

    @Test
    fun `in a low space every box is one row high and all of them stand in line`() {
        rows = listOf(RowItem.Action("big", text("Big"), span = BoxSpan.Big) { PadResult.Opened }) + boxes("a", "b", "c", "d", "e", "f")
        assertEquals(8, page.cellsInLine())
        page.isFlat = true
        page.columns = page.cellsInLine()
        assertEquals("0 0 1 2 3 4 5 6", page.planOf(0, page.columns).toString())
        assertEquals(PadResult.Edge, press(PadAction.Down))
    }

    @Test
    fun `tabs hold their own boxes and remember where the player was`() {
        rows = listOf(RowItem.Header("one", text("1"), isTab = true)) + boxes("a", "b") +
            RowItem.Header("two", text("2"), isTab = true) + boxes("c", "d")
        assertEquals(listOf("a", "b"), page.items.map { it.id })
        press(PadAction.Right)
        assertEquals(PadResult.Edge, page.stepTab(-1))
        assertEquals(PadResult.TabChanged, page.stepTab(1))
        assertEquals("c", page.focused?.id)
        assertEquals(PadResult.Edge, page.stepTab(1))
        page.stepTab(-1)
        assertEquals("b", page.focused?.id)
        page.focusOn("d")
        assertEquals(1, page.tab)
        assertEquals("d", page.focused?.id)
    }

    @Test
    fun `L and R turn tabs, and ZL and ZR go to the neighbour`() {
        val went = mutableListOf<Int>()
        val tabs = listOf(RowItem.Header("one", text("1"), isTab = true), box("a"), RowItem.Header("two", text("2"), isTab = true), box("b"))
        fun page(rows: List<RowItem>) = MenuSpec({ SheetFace(text("Page")) }, step = { went += it; PadResult.TabChanged }) { rows }
        page(tabs).turn(1)
        assertEquals(emptyList<Int>(), went)
        page(tabs).skip(1)
        page(boxes("a")).turn(-1)
        assertEquals(listOf(1, -1), went)
    }

    @Test
    fun `Start puts Loft first only when the screen brings a tab of its own`() {
        assertEquals(listOf("tile", "settings"), startRows(boxes("tile"), boxes("settings")).map { it.id })
        val withTab = startRows(boxes("folder") + RowItem.Header("covers", text("Covers"), isTab = true) + box("view"), boxes("settings"))
        assertEquals(listOf("tab loft", "settings", "folder", "covers", "view"), withTab.map { it.id })
    }
}
