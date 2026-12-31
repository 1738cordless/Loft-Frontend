package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailActionsTest {
    private val opened = mutableListOf<Int>()
    private val actions = DetailActions(List(4) { DetailAction(0, 0, 0) { opened += it; PadResult.Opened } })

    @Test
    fun `left and right walk along the boxes and stop at both ends`() {
        assertFalse(actions.move(PadAction.Left))
        repeat(3) { assertTrue(actions.move(PadAction.Right)) }
        assertFalse(actions.move(PadAction.Right))
        assertFalse(actions.move(PadAction.Down))
        assertEquals(3, actions.index)
        actions.reset()
        assertEquals(0, actions.index)
    }

    @Test
    fun `a tap moves the cursor there and does the same as the button`() {
        assertEquals(PadResult.Opened, actions.tap(2))
        assertEquals(2, actions.index)
        assertEquals(listOf(2), opened)
    }

    @Test
    fun `late last night is yesterday, however few hours ago`() {
        val at = LocalDateTime.of(2026, 12, 29, 23, 50).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(1, daysBetween(at, LocalDate.of(2026, 12, 30), ZoneOffset.UTC))
        assertEquals(0, daysBetween(at, LocalDate.of(2026, 12, 29), ZoneOffset.UTC))
    }
}
