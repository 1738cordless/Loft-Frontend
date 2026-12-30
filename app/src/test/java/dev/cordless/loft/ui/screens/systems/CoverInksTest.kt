package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.cordless.loft.ui.theme.NightColors
import dev.cordless.loft.ui.theme.NightTheme
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverInksTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `names read on the paper of every hue`() = SystemHues.forEach { hue ->
        val paper = inksFor(hue, NightColors).ground
        assertTrue(contrast(NightColors.textPrimary, paper) >= 4.5f)
        assertTrue(contrast(NightColors.textSecondary, paper) >= 4.5f)
    }

    @Test
    fun `stage words read even where the pattern is strongest`() = SystemHues.forEach { hue ->
        val wash = hue.copy(alpha = NightTheme.artTint).compositeOver(NightColors.bgRaised)
        val inked = hue.copy(alpha = STAGE_PRINT).compositeOver(wash)
        assertTrue("${contrast(NightColors.textSecondary, inked)}", contrast(NightColors.textSecondary, inked) >= 4.5f)
    }

    @Test
    fun `neighbouring systems never share a colour or a pattern`() {
        for (i in 0 until 24) {
            assertTrue(hueAt(i) != hueAt(i + 1))
            assertTrue(Motif.at(i) != Motif.at(i + 1))
        }
        assertEquals(12, (0 until 12).map(Motif::at).distinct().size)
    }
}
