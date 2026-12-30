package dev.cordless.loft.ui.screens.debug

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugModelTest {
    private val ran = mutableListOf<DebugItem>()
    private val model = DebugModel { ran += it; PadResult.Quiet }

    private fun press(action: PadAction) = model.onPad(PadEvent(action))

    @Test
    fun `A enters an item that opens and B always leaves it`() {
        DebugItem.entries.filter { it.opens }.forEach { item ->
            model.list.focusOn(item.name)
            assertEquals(PadResult.Opened, press(PadAction.Open))
            assertTrue(model.entered)
            assertEquals(PadResult.WentBack, press(PadAction.Back))
            assertFalse(model.entered)
        }
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test
    fun `the controller test keeps every button except B`() {
        model.list.focusOn(DebugItem.Controllers.name)
        press(PadAction.Open)
        PadAction.entries.filter { it != PadAction.Back }.forEach { assertEquals(PadResult.Quiet, press(it)) }
        assertTrue(model.entered)
        press(PadAction.Back)
        assertFalse(model.entered)
    }

    @Test
    fun `elsewhere the menu and tab buttons still reach the shell`() {
        press(PadAction.Open)
        assertEquals(PadResult.Ignored, press(PadAction.Menu))
        assertEquals(PadResult.Ignored, press(PadAction.NextTab))
    }

    @Test
    fun `items that do not open run where they are`() {
        model.list.focusOn(DebugItem.Timing.name)
        assertEquals(PadResult.Quiet, press(PadAction.Open))
        assertEquals(listOf(DebugItem.Timing), ran)
        assertFalse(model.entered)
        assertEquals(PadResult.Ignored, press(PadAction.Right))
    }

    @Test
    fun `the last twelve presses are kept, newest first, with the time between them`() {
        repeat(15) { model.record(PadEvent(PadAction.Down, isRepeat = it > 0), 1000L + it * 90, "t$it") }
        assertEquals(DebugModel.PRESSES, model.presses.size)
        assertEquals("t14", model.presses.first().time)
        assertEquals(90L, model.presses.first().sinceLast)
        assertTrue(model.presses.first().isRepeat)
    }

    @Test
    fun `leaving the screen leaves the detail too`() {
        press(PadAction.Open)
        model.onLeave()
        assertFalse(model.entered)
        model.record(PadEvent(PadAction.Up), 9000, "later")
        assertNull(model.presses.first().sinceLast)
    }
}
