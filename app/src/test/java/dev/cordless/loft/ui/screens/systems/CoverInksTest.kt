package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.cordless.loft.ui.theme.AllThemes
import dev.cordless.loft.ui.theme.LoftThemeSpec
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverInksTest {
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
    fun `marks and names read on the paper of every platform, light and dark`() {
        for (hue in SystemHues) for (dark in listOf(true, false)) {
            val paper = facePaper(hue, dark)
            assertTrue(contrast(inkOn(paper, hue, MARK_CONTRAST), paper) >= MARK_CONTRAST)
            val ink = inkOn(paper, hue, WORD_CONTRAST)
            assertTrue(contrast(ink, paper) >= WORD_CONTRAST)
            assertTrue("large names stay clear of the print behind them", contrast(ink, patternInk(hue, dark)) >= 3.5f)
        }
    }

    @Test
    fun `a white name reads on the brightest background`() {
        for (theme in AllThemes) {
            val behind = theme.colors.scrim.copy(alpha = NAME_SCRIM).compositeOver(Color.White)
            assertTrue("${theme.id}", contrast(Color.White, behind) >= WORD_CONTRAST)
        }
    }

    private fun everyThemeAndHue(contrastOf: (LoftThemeSpec, Color) -> Float) {
        val misses = AllThemes.flatMap { theme ->
            SystemHues.map { contrastOf(theme, it) }.withIndex().filter { it.value < 4.5f }.map { "${theme.id} hue ${it.index}: ${it.value}" }
        }
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun `neighbouring systems never share a colour`() {
        for (i in 0 until 24) assertTrue(hueAt(i) != hueAt(i + 1))
    }
}
