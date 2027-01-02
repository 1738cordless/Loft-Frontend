package dev.cordless.loft.ui.screens.themes

import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.KuroRecipe
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.ShiroRecipe
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.contrastOf
import dev.cordless.loft.ui.theme.paletteOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineColoursTest {
    @Test fun `custom wins over artwork but never hides a warning`() {
        val colors = paletteOf(ShiroRecipe)
        assertEquals(colors.outlineNear to colors.outlineFar, ShiroRecipe.outlinePair(colors, false))
        for (kind in CursorKind.entries) {
            val theme = ShiroRecipe.copy(cursor = kind, customOutline = true, outlineNear = 32, outlineFar = 215)
            val pair = theme.outlinePair(colors, true, SystemHues.first())
            assertEquals(theme.outlinePair(colors, false), pair)
            assertEquals(kind.hasTwoColours, pair.first != pair.second)
            assertEquals(colors.danger to colors.danger, theme.outlinePair(colors, true, colors.danger))
        }
    }

    @Test fun `both ends stay readable on the actual theme even when the accent is grey`() {
        for (theme in MoreThemes + ShiroRecipe + KuroRecipe) {
            val colors = paletteOf(theme)
            for (hue in 0 until 360 step 12) {
                val sample = theme.copy(cursor = CursorKind.Ring, customOutline = true, outlineNear = hue, outlineFar = hue + 6)
                for (color in sample.outlinePair(colors, false).toList()) {
                    for (surface in listOf(colors.skyNear, colors.skyFar, colors.surface, colors.surfaceFocused)) {
                        assertTrue("${theme.id} at $hue", contrastOf(color, surface) >= 3f)
                    }
                }
            }
        }
    }
}