package dev.cordless.loft.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpticsTest {
    @Test fun `the dock stays clear while menus protect the text`() {
        for (step in 0..10) {
            val dock = Optics.bar(step, dock = true)
            val banner = Optics.bar(step, dock = false)
            val menu = Optics.menu(step, filtered = true)
            val fallback = Optics.menu(step, filtered = false)
            assertTrue(dock < banner && banner < menu && menu < fallback && fallback <= 1f)
            if (step > 0) {
                assertTrue(Optics.radius(step, true) > Optics.radius(step, false))
                assertTrue(dock > Optics.bar(step - 1, true))
                assertTrue(menu > Optics.menu(step - 1, true))
            }
        }
    }

    @Test fun `zero means no filter and out of bounds inputs are clamped`() {
        for (sheet in listOf(true, false)) {
            assertEquals(0f, Optics.radius(0, sheet))
            assertEquals(0f, Optics.radius(-1, sheet))
            assertEquals(Optics.radius(10, sheet), Optics.radius(11, sheet))
        }
    }
}
