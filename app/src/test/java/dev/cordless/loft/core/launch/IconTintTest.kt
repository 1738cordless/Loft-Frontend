package dev.cordless.loft.core.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconTintTest {
    private fun solid(argb: Long, count: Int = 10) = IntArray(count) { argb.toInt() }
    private fun red(argb: Int) = argb shr 16 and 0xFF
    private fun green(argb: Int) = argb shr 8 and 0xFF
    private fun blue(argb: Int) = argb and 0xFF

    @Test
    fun `pictures without colour have no tint`() {
        assertNull(mutedTint(solid(0xFFFFFFFF)))
        assertNull(mutedTint(solid(0xFF202020)))
        assertNull(mutedTint(solid(0x00FF0000)))
        assertNull(mutedTint(IntArray(0)))
    }

    @Test
    fun `a bright colour keeps its hue but is muted`() {
        val tint = mutedTint(solid(0xFFFF0000))!!
        assertEquals(0xFF, tint ushr 24)
        assertEquals(191, red(tint))
        assertEquals(96, green(tint))
        assertEquals(green(tint), blue(tint))
    }

    @Test
    fun `reds either side of the wheel stay red`() {
        val tint = mutedTint(solid(0xFFFF0020) + solid(0xFFFF2000))!!
        assertTrue(red(tint) > green(tint) + 60 && red(tint) > blue(tint) + 60)
    }

    @Test
    fun `colour wins over a white background`() {
        val tint = mutedTint(solid(0xFFFFFFFF, 60) + solid(0xFF1060E0, 40))
        assertNotNull(tint)
        assertTrue(blue(tint!!) > red(tint))
    }
}
