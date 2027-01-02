package dev.cordless.loft.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpticsTest {
    @Test fun `transparent surfaces stay visibly clearer than even filtered glass across the tint range`() {
        for (step in 0..10) {
            assertTrue(Optics.clearBar(step, true) < Optics.bar(step, true) - 0.15f)
            assertTrue(Optics.clearBar(step, false) < Optics.bar(step, false) - 0.15f)
            assertTrue(Optics.clearTray(step) < Optics.tray(step) - 0.15f)
            assertTrue(Optics.clearMenu(step) < Optics.menu(step, true) - 0.15f)
            assertTrue(Optics.clearMenu(step) > Optics.clearBar(step, false))
        }
    }

    @Test fun `the marquee shade fades out within the fading image layer`() {
        for ((width, height) in listOf(420f to 80f, 88f to 170f, 200f to 200f)) {
            val radii = Optics.marqueeRadii(width, height)
            assertTrue(radii.x > 0f && radii.x <= width / 2)
            assertTrue(radii.y > 0f && radii.y <= height / 2)
        }
    }

    @Test fun `a clear setting visibly opens up the bars and fallback sheet`() {
        assertTrue(Optics.bar(0, true) <= 0.22f)
        assertTrue(Optics.bar(10, false) - Optics.bar(0, false) >= 0.48f)
        assertTrue(Optics.menu(10, false) - Optics.menu(0, false) >= 0.26f)
        assertTrue(Optics.tray(10) - Optics.tray(0) >= 0.6f)
    }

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
