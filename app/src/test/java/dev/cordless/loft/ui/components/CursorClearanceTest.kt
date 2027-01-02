package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorClearanceTest {
    private val dock = Rect(170f, 460f, 469f, 540f)
    private val playtime = Rect(13f, 360f, 318f, 506f)

    @Test fun `a low wide tile yields the entire outline rather than crossing the dock`() {
        assertEquals(0f, cursorClearance(playtime, dock, 10f), 0f)
        assertEquals(1f, cursorClearance(playtime, null, 10f), 0f)
        assertEquals(1f, cursorClearance(playtime.translate(0f, -100f), dock, 10f), 0f)
        assertEquals(1f, cursorClearance(Rect(13f, 360f, 150f, 516f), dock, 10f), 0f)
    }

    @Test fun `the dock returning below the screen releases focus without clipping or a jump`() {
        var last = 0f
        for (y in 0..100) {
            val bar = dock.translate(0f, y.toFloat())
            val alpha = cursorClearance(playtime, bar, 10f)
            if (bar.overlaps(playtime)) assertEquals(0f, alpha, 0f)
            assertTrue(alpha in last..(last + 0.101f))
            last = alpha
        }
        assertEquals(1f, last, 0f)
    }
}
