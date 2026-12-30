package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.cordless.loft.ui.theme.AllThemes
import dev.cordless.loft.ui.theme.LoftThemeSpec
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverInksTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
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
