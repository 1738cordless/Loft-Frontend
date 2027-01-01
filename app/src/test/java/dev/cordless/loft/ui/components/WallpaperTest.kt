package dev.cordless.loft.ui.components

import dev.cordless.loft.core.settings.ThemeRecipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperTest {
    @Test
    fun `zero dim shows original colours and the default leaves most of the picture visible`() {
        assertEquals(0f, wallpaperDim(0), 0f)
        assertTrue(wallpaperDim(ThemeRecipe(id = "test").dim) < 0.15f)
        val steps = (0..ThemeRecipe.STEPS).map(::wallpaperDim)
        assertTrue(steps.zipWithNext().all { (a, b) -> a < b })
        assertTrue(steps.last() in 0.8f..1f)
    }
}