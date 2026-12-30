package dev.cordless.loft.core.display

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AssignRolesTest {
    private fun screen(id: Int, inches: Float, flags: Int = 0, external: Boolean = false) = ScreenInfo(
        id = id, name = "Screen $id", widthPx = (inches * 300).toInt(), heightPx = 900, densityDpi = 300, xDpi = 300f, yDpi = 300f,
        refreshRate = 60f, rotation = 0, flags = flags, state = Display.STATE_ON, isExternal = external,
    )

    private val large = screen(0, 5f)
    private val small = screen(4, 3f)

    @Test
    fun `one screen shows everything`() {
        val roles = assignRoles(listOf(large), 0, allowSecond = true, swapped = false)
        assertEquals(ScreenRoles(0, null), roles)
        assertFalse(roles.isDual)
        assertNull(roles.otherThan(0))
    }

    @Test
    fun `the larger panel is the stage whichever one Loft opened on`() {
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(large, small), 0, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(large, small), 4, true, swapped = false))
    }

    @Test
    fun `swapping trades the roles from either screen`() {
        assertEquals(ScreenRoles(4, 0), assignRoles(listOf(large, small), 0, true, swapped = true))
        assertEquals(ScreenRoles(4, 0), assignRoles(listOf(large, small), 4, true, swapped = true))
    }

    @Test
    fun `equal panels keep their roles whichever one Loft opened on`() {
        val twins = listOf(screen(0, 4f), screen(1, 4f))
        for (main in 0..1) {
            assertEquals(ScreenRoles(0, 1), assignRoles(twins, main, true, swapped = false))
            assertEquals(ScreenRoles(1, 0), assignRoles(twins, main, true, swapped = true))
        }
    }

    @Test
    fun `turning the second screen off leaves the main one`() {
        assertEquals(ScreenRoles(4, null), assignRoles(listOf(large, small), 4, allowSecond = false, swapped = true))
    }

    @Test
    fun `televisions and private displays are never the other half`() {
        val screens = listOf(large, screen(1, 30f, external = true), screen(2, 5f, flags = Display.FLAG_PRIVATE))
        assertEquals(ScreenRoles(0, null), assignRoles(screens, 0, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(screens + small, 0, true, swapped = false))
    }

    @Test
    fun `an unknown main display falls back to one screen`() {
        assertEquals(ScreenRoles(9, null), assignRoles(listOf(large, small), 9, true, swapped = false))
    }

    @Test
    fun `each role knows the other display`() {
        val roles = ScreenRoles(0, 4)
        assertEquals(4, roles.otherThan(0))
        assertEquals(0, roles.otherThan(4))
    }
}
