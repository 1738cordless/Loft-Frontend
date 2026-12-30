package dev.cordless.loft.ui.components

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowListStateTest {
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
    fun `a toggle changes with A and with the way that means the other state`() {
        list.focusOn("toggle")
        assertEquals(PadResult.ToggledOn, press(PadAction.Open))
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(PadResult.ToggledOff, press(PadAction.Left))
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(false, isOn)
    }

    @Test
    fun `a choice wraps with A but not with left and right`() {
        list.focusOn("choice")
        assertEquals(PadResult.Edge, press(PadAction.Left))
        repeat(2) { assertEquals(PadResult.Selected, press(PadAction.Right)) }
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(2, choice)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(0, choice)
    }

    @Test
    fun `a slider stops at its ends and A wraps it to zero`() {
        list.focusOn("slider")
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(10, volume)
        press(PadAction.Open)
        assertEquals(0, volume)
        assertEquals(PadResult.Edge, press(PadAction.Left))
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
