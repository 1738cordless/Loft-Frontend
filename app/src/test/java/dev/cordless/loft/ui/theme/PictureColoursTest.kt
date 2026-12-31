package dev.cordless.loft.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PictureColoursTest {
    private fun away(a: Int, b: Int) = abs(a - b).let { minOf(it, 360 - it) }
    private fun field(vararg parts: Pair<Int, Int>) = parts.flatMap { (color, count) -> List(count) { color } }.toIntArray()

    @Test fun `every hue of the wheel is found again`() {
        for (hue in 0 until 360 step 15) {
            val found = coloursOf(field(oklch(0.6f, 0.12f, hue.toFloat()).toArgb() to 300))!!
            assertTrue("$hue became ${found.near}", away(hue, found.near) <= 8)
        }
    }

    @Test fun `the strongest colour comes first and a different one second`() {
        val found = coloursOf(field(oklch(0.6f, 0.13f, 30f).toArgb() to 600, oklch(0.6f, 0.13f, 38f).toArgb() to 200, oklch(0.6f, 0.13f, 250f).toArgb() to 300))!!
        assertTrue(away(32, found.near) <= 8)
        assertTrue(away(250, found.far) <= 8)
    }

    @Test fun `a picture without colour has none to give`() {
        assertNull(coloursOf(field(0xFF808080.toInt() to 500, 0xFFFFFFFF.toInt() to 200, 0xFF000000.toInt() to 100)))
        assertNull(coloursOf(IntArray(200)))
        assertNull(coloursOf(IntArray(0)))
    }

    @Test fun `a dark picture makes a dark theme`() {
        assertEquals(true, coloursOf(field(oklch(0.3f, 0.1f, 200f).toArgb() to 100))!!.isDark)
        assertEquals(false, coloursOf(field(oklch(0.85f, 0.1f, 200f).toArgb() to 100))!!.isDark)
    }
}
