package dev.cordless.loft.ui.screens.home.picker

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerStateTest {
    private var installed: List<InstalledApp>? = null
    private val picker = PickerState(emptyList()) { installed }.apply {
        open("s", preferApps = true)
        columns = 4
        rowsInView = 2
    }

    private fun apps(count: Int) = List(count) { InstalledApp(AppRef("p$it", "a", "App $it"), null) }

    @Test
    fun `a grid is walked row by row and stops at its sides`() {
        assertEquals(1, gridStep(0, 10, 4, PadAction.Right))
        assertNull(gridStep(3, 10, 4, PadAction.Right))
        assertNull(gridStep(4, 10, 4, PadAction.Left))
        assertNull(gridStep(9, 10, 4, PadAction.Right))
        assertEquals(4, gridStep(0, 10, 4, PadAction.Down))
        assertNull(gridStep(2, 10, 4, PadAction.Up))
    }

    @Test
    fun `a short last row can be reached from any column`() {
        assertEquals(9, gridStep(7, 10, 4, PadAction.Down))
        assertNull(gridStep(8, 10, 4, PadAction.Down))
    }

    @Test
    fun `nothing moves while apps are loading`() {
        assertNull(picker.focusedApp)
        assertFalse(picker.step(PadAction.Down))
        assertFalse(picker.page(1))
    }

    @Test
    fun `pages jump a screenful and stop at the ends`() {
        installed = apps(20)
        assertTrue(picker.page(1))
        assertEquals(8, picker.focus)
        picker.page(1)
        assertTrue(picker.page(1))
        assertEquals(19, picker.focus)
        assertFalse(picker.page(1))
        assertTrue(picker.page(-1))
        assertEquals(11, picker.focus)
    }

    @Test
    fun `focus stays on the list when it gets shorter`() {
        installed = apps(20)
        picker.focusOn(19)
        installed = apps(3)
        assertEquals("p2", picker.focusedApp?.ref?.packageName)
    }

    @Test
    fun `each section remembers its place`() {
        installed = apps(20)
        picker.focusOn(5)
        assertTrue(picker.show(PickerSection.Widgets))
        assertFalse(picker.show(PickerSection.Widgets))
        picker.show(PickerSection.Apps)
        assertEquals(5, picker.focus)
    }
}
