package dev.cordless.loft.ui.components

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowListStateTest {
    @Test
    fun `up and down include Settings in both directions without opening it`() {
        val menu = MenuSpec(text("Page")) {
            listOf("First", "Middle", "Last").flatMap { name -> listOf(
                RowItem.Header(name, text(name), isTab = true),
                RowItem.Action("open $name", text(name)) { PadResult.Opened },
            ) }
        }
        fun tap(action: PadAction, repeat: Boolean = false): PadResult {
            val event = PadEvent(action, isRepeat = repeat)
            return menu.railAction(event) { error("Settings requires a fresh Open press") } ?: menu.list.onPad(event)
        }
        tap(PadAction.Left)
        assertEquals(PadResult.Moved, tap(PadAction.Up))
        assertEquals(true, menu.gearFocused)
        assertEquals(PadResult.Quiet, tap(PadAction.Open, repeat = true))
        tap(PadAction.Up, repeat = true)
        assertEquals(2, menu.list.tab)
        assertEquals(false, menu.gearFocused)
        tap(PadAction.Down)
        assertEquals(true, menu.gearFocused)
        tap(PadAction.Down, repeat = true)
        assertEquals(0, menu.list.tab)
        assertEquals(false, menu.gearFocused)
        tap(PadAction.Up)
        tap(PadAction.Right)
        assertEquals("open First", menu.list.focused?.id)
    }

    @Test
    fun `settings on the rail waits for explicit confirmation`() {
        val menu = MenuSpec(text("Platforms")) {
            listOf("Layout", "Library").flatMap { name -> listOf(
                RowItem.Header(name, text(name), isTab = true),
                RowItem.Action("open $name", text(name)) { PadResult.Opened },
            ) }
        }
        var opened = 0
        fun tap(action: PadAction): PadResult {
            val event = PadEvent(action)
            return menu.railAction(event) { opened++; PadResult.Opened } ?: menu.list.onPad(event)
        }
        tap(PadAction.Left)
        assertEquals(PadResult.Edge, menu.turn(-1))
        tap(PadAction.Down)
        assertEquals(PadResult.Edge, menu.turn(1))
        assertEquals(false, menu.gearFocused)
        tap(PadAction.Down)
        assertEquals(true, menu.gearFocused)
        assertEquals(PadResult.Edge, menu.turn(1))
        assertEquals(false, menu.gearFocused)
        tap(PadAction.Down)
        assertEquals(PadResult.TabChanged, menu.turn(-1))
        assertEquals(0, menu.list.tab)
        assertEquals(false, menu.gearFocused)
        tap(PadAction.Down)
        tap(PadAction.Down)
        tap(PadAction.Up)
        assertEquals(false, menu.gearFocused)
        assertEquals(0, opened)
        tap(PadAction.Down)
        tap(PadAction.Open)
        assertEquals(1, opened)
    }

    private var isOn = false
    private var choice = 0
    private var volume = 9
    private var actionEnabled = true

    private val all: List<RowItem>
        get() = listOf(
            RowItem.Header("header", text("Header")),
            RowItem.Action("action", text("Action"), enabled = actionEnabled) { PadResult.Opened },
            RowItem.Toggle("toggle", text("Toggle"), isOn = isOn) { isOn = it },
            RowItem.Choice("choice", text("Choice"), options = listOf(text("A"), text("B"), text("C")), selected = choice) { choice = it },
            RowItem.Slider("slider", text("Slider"), steps = 10, value = volume) { volume = it },
        )
    private var rows: () -> List<RowItem> = { all }
    private val list = RowListState { rows() }

    private fun press(action: PadAction) = list.onPad(PadEvent(action))

    @Test
    fun `focus starts on the first row that can be used`() {
        assertEquals("action", list.focused?.id)
        actionEnabled = false
        assertEquals("toggle", list.focused?.id)
    }

    @Test
    fun `moving skips rows that cannot be used and stops at the ends`() {
        assertEquals(PadResult.Edge, press(PadAction.Up))
        assertEquals("action", list.focused?.id)
        repeat(3) { assertEquals(PadResult.Moved, press(PadAction.Down)) }
        assertEquals("slider", list.focused?.id)
        assertEquals(PadResult.Edge, press(PadAction.Down))
    }

    @Test
    fun `a toggle changes with A, and left and right are left alone`() {
        list.focusOn("toggle")
        assertEquals(PadResult.ToggledOn, press(PadAction.Open))
        assertEquals(PadResult.Ignored, press(PadAction.Left))
        assertEquals(PadResult.Ignored, press(PadAction.Right))
        assertEquals(true, isOn)
        assertEquals(PadResult.ToggledOff, press(PadAction.Open))
    }

    @Test
    fun `left and right never change a choice that is closed`() {
        list.focusOn("choice")
        assertEquals(PadResult.Ignored, press(PadAction.Left))
        assertEquals(PadResult.Ignored, press(PadAction.Right))
        assertEquals(0, choice)
    }

    @Test
    fun `A opens a drop-down, up and down look and A chooses`() {
        list.focusOn("choice")
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals("choice", list.open?.id)
        assertEquals(PadResult.Edge, press(PadAction.Up))
        repeat(2) { assertEquals(PadResult.Moved, press(PadAction.Down)) }
        assertEquals(PadResult.Edge, press(PadAction.Down))
        assertEquals("nothing changes while looking", 0, choice)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(2, choice)
        assertNull(list.open)
        assertEquals("choice", list.focused?.id)
    }

    @Test
    fun `B and left close a drop-down and change nothing`() {
        list.focusOn("choice")
        listOf(PadAction.Back, PadAction.Left).forEach { button ->
            press(PadAction.Open)
            press(PadAction.Down)
            assertEquals(PadResult.Closed, press(button))
            assertNull(list.open)
            assertEquals(0, choice)
        }
    }

    @Test
    fun `a drop-down opens on the choice in use`() {
        choice = 1
        list.focusOn("choice")
        press(PadAction.Open)
        assertEquals(1, list.shownOption(list.open!!))
    }

    @Test
    fun `a slider only moves while it is held`() {
        list.focusOn("slider")
        assertEquals(PadResult.Ignored, press(PadAction.Left))
        assertEquals(9, volume)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(10, volume)
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertNull(list.held)
        assertEquals(PadResult.Ignored, press(PadAction.Left))
    }

    @Test
    fun `moving on lets go of a held slider`() {
        list.focusOn("slider")
        press(PadAction.Open)
        assertEquals(PadResult.Moved, press(PadAction.Up))
        assertEquals("choice", list.focused?.id)
        assertEquals(false, list.isBusy)
    }

    @Test
    fun `cards are chosen with left and right and run with A`() {
        var size = 0
        var added = 0
        rows = {
            listOf(
                RowItem.Cards("size", text("Size"), options = listOf(text("S"), text("T")), marks = emptyList(), selected = size, onSelect = { size = it }) {
                    added++
                    PadResult.Selected
                },
            )
        }
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(1, size)
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(1, added)
    }

    @Test
    fun `actions run with A and leave other buttons alone`() {
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(PadResult.Ignored, press(PadAction.Left))
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test
    fun `tapping a row moves focus to it, but not when it cannot be used`() {
        assertEquals(PadResult.ToggledOn, list.activate(2))
        assertEquals("toggle", list.focused?.id)
        assertEquals(PadResult.Edge, list.activate(0))
        assertEquals(PadResult.Edge, list.activate(99))
        assertEquals("toggle", list.focused?.id)
    }

    @Test
    fun `focus lands on something usable when the list shrinks`() {
        list.focusOn("slider")
        rows = { all.take(3) }
        assertEquals("toggle", list.focused?.id)
    }

    @Test
    fun `an empty list has no focus and only edges`() {
        rows = { emptyList() }
        assertEquals(-1, list.focus)
        assertNull(list.focused)
        assertEquals(PadResult.Edge, press(PadAction.Down))
        assertEquals(PadResult.Edge, press(PadAction.Open))
    }
}
