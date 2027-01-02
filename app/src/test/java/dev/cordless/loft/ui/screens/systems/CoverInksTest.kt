package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.shell.Pane
import dev.cordless.loft.ui.shell.PaneHere
import dev.cordless.loft.ui.theme.LoftThemeSpec
import dev.cordless.loft.ui.theme.SampleThemes
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.asPlate
import dev.cordless.loft.ui.theme.glaze
import dev.cordless.loft.ui.theme.wordGlaze
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverInksTest {
    @Test
    fun `title backing follows the physical wallpaper on single and swapped screens`() {
        val top = ThemeRecipe("top", topPicture = "sky.webp")
        val bottom = ThemeRecipe("bottom", bottomPicture = "sea.webp")
        val single = PaneHere(Pane.Both, isSwapped = false)
        val hands = PaneHere(Pane.Hands, isSwapped = false)
        val swapped = PaneHere(Pane.Hands, isSwapped = true)
        for (panel in listOf(single, swapped)) {
            assertTrue(top.libraryOnPicture(panel.isUpper, hasArt = false, isWords = false))
            assertFalse(bottom.libraryOnPicture(panel.isUpper, hasArt = false, isWords = false))
        }
        assertTrue(bottom.libraryOnPicture(hands.isUpper, hasArt = false, isWords = false))
        assertFalse(top.libraryOnPicture(hands.isUpper, hasArt = false, isWords = false))
    }

    @Test
    fun `library art still backs titles but plain ground and reading pages do not`() {
        val plain = ThemeRecipe("plain")
        val wallpaper = plain.copy(topPicture = "sky.webp")
        assertFalse(plain.libraryOnPicture(isUpper = true, hasArt = false, isWords = false))
        assertTrue(plain.libraryOnPicture(isUpper = true, hasArt = true, isWords = false))
        assertFalse(plain.libraryOnPicture(isUpper = true, hasArt = true, isWords = true))
        assertFalse(wallpaper.libraryOnPicture(isUpper = true, hasArt = false, isWords = true))
    }

    @Test
    fun `fallback names read across the whole panel without a centre shadow`() {
        for (theme in SampleThemes) {
            val colors = theme.colors
            val ink = colors.textPrimary
            for (ground in listOf(colors.skyNear, colors.skyFar, colors.bgBase)) {
                assertTrue(theme.id, contrast(ink, ground) >= WORD_CONTRAST)
            }
            for (picture in listOf(Color.Black, Color.White)) {
                val plate = colors.bgRaised.copy(alpha = TITLE_PLATE_ALPHA).compositeOver(picture)
                assertTrue(theme.id, contrast(ink, plate) >= WORD_CONTRAST)
            }
        }
    }

    @Test
    fun `words read on the paper of an open system`() = everyThemeAndHue { theme, hue ->
        contrast(theme.colors.textMuted, paperFor(hue, theme.colors))
    }

    @Test
    fun `stage words read on a sky washed with any hue`() = everyThemeAndHue { theme, hue ->
        listOf(theme.colors.skyNear, theme.colors.skyFar).minOf {
            contrast(theme.colors.textMuted, hue.copy(alpha = theme.artTint).compositeOver(it))
        }
    }

    @Test
    fun `white marks and words read on the glaze of every platform, light and dark`() {
        for (hue in SystemHues) for (dim in listOf(true, false)) {
            val (top, low) = hue.wordGlaze(dim)
            for (ground in listOf(top, low)) assertTrue("$hue $dim ${contrast(Color.White, ground)}", contrast(Color.White, ground) >= WORD_CONTRAST)
            // A console brings its own shade, so there only the lower end has to hold a white shape.
            assertTrue(contrast(Color.White, hue.asPlate().glaze(dim).second) >= MARK_CONTRAST)
        }
    }

    @Test
    fun `a white name reads on the brightest background`() {
        for (theme in SampleThemes) {
            val behind = theme.colors.scrim.copy(alpha = NAME_SCRIM).compositeOver(Color.White)
            assertTrue("${theme.id}", contrast(Color.White, behind) >= MARK_CONTRAST)
        }
    }

    @Test
    fun `a background is dimmed most when the marquee would get lost in it`() {
        assertTrue("white on dark barely needs any", scrimFor(0.2f, true, 0.95f) in 0.01f..0.12f)
        assertTrue("dark on pale neither", scrimFor(0.9f, true, 0.1f) in -0.12f..-0.01f)
        assertTrue("white on pale gets darker", scrimFor(0.8f, true, 0.95f) > 0.25f)
        assertTrue("dark on dark gets paler", scrimFor(0.2f, true, 0.1f) < -0.25f)
        assertTrue("a name always gets its shade", scrimFor(null, false, null) == NAME_SCRIM)
    }

    private fun everyThemeAndHue(contrastOf: (LoftThemeSpec, Color) -> Float) {
        val misses = SampleThemes.flatMap { theme ->
            SystemHues.map { contrastOf(theme, it) }.withIndex().filter { it.value < 4.5f }.map { "${theme.id} hue ${it.index}: ${it.value}" }
        }
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun `neighbouring systems never share a colour`() {
        for (i in 0 until 24) assertTrue(hueAt(i) != hueAt(i + 1))
    }
}
