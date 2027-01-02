package dev.cordless.loft.ui.components

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MenuReadsTest {
    private var reads = 0
    private var enabled = true
    private val page = RowListState(2) {
        reads++
        listOf(
            RowItem.Header("one", text("Home"), isTab = true),
            RowItem.Toggle("a", text("A"), isOn = false) { PadResult.ToggledOn },
            RowItem.Toggle("b", text("B"), enabled = enabled, isOn = false) { PadResult.ToggledOn },
            RowItem.Header("two", text("Menu"), isTab = true),
            RowItem.Toggle("c", text("C"), isOn = false) { PadResult.ToggledOn },
        )
    }

    @Test fun `one dpad move uses one consistent set of rows but the next read is live`() {
        assertEquals(PadResult.Moved, page.onPad(PadEvent(PadAction.Right)))
        assertEquals(1, reads)
        assertEquals("b", page.focused?.id)
        assertEquals(2, reads)
        enabled = false
        assertEquals("a", page.focused?.id)
        assertEquals(3, reads)
        page.stepTab(1)
        assertEquals("c", page.focused?.id)
    }

    @Test fun `checking for a closed dropdown never builds a page`() {
        assertFalse(page.isBusy)
        assertEquals(0, reads)
    }
}
