package dev.cordless.loft.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusScrollTest {
    @Test fun `Down from an exactly full grid reveals one row at the bottom not a page`() {
        // Three 80px rows with 12px gaps. The viewport ends 8px into the following gap.
        val probe = edgeProbe(forward = true, edge = 264, boundary = 272, spacing = 12)
        assertEquals(5, probe)
        assertEquals(92, probe + edgeDelta(276 - probe, 80, 0, 264))
    }

    @Test fun `Up reveals a shorter unmeasured row without assuming its neighbours height`() {
        val probe = edgeProbe(forward = false, edge = 0, boundary = -8, spacing = 12)
        assertEquals(-5, probe)
        assertEquals(-52, probe + edgeDelta(-52 - probe, 40, 0, 264))
    }

    @Test fun `a partially completed repeat pays only the remaining distance`() {
        assertEquals(25, edgeDelta(209, 80, 0, 264))
        assertEquals(0, edgeDelta(117, 80, 0, 264))
        assertEquals(-3, edgeDelta(-3, 80, 0, 264))
    }

    @Test fun `a visible row stays still including at the padded boundaries`() {
        assertEquals(0, edgeDelta(240, 80, 0, 320))
        assertEquals(0, edgeDelta(12, 80, 12, 280))
        assertEquals(1, edgeDelta(201, 80, 12, 280))
        assertEquals(-1, edgeDelta(11, 80, 12, 280))
    }

    @Test fun `oversized rows settle once at the leading edge`() {
        assertEquals(64, edgeDelta(76, 240, 12, 192))
        assertEquals(0, edgeDelta(12, 240, 12, 192))
    }

    @Test fun `a tab that fits is not clipped to make room for the fade`() {
        val move = focusStep(3, 3, 25, 180, 0, 200, 0, 0, 0, inset = 32)
        assertEquals(FocusStep(15, measured = true), move)
    }

    @Test fun `a dock hidden behind the footer measures at the physical edge but rests above the footer`() {
        val first = focusStep(17, 14, 184, 80, -8, 272, 8, 48, 12)
        assertEquals(FocusStep(5, measured = false), first)
        val rest = focusStep(17, 17, 276 - first.distance, 80, -8, 272, 8, 48, 12)
        assertEquals(FocusStep(127, measured = true), rest)
    }
}
