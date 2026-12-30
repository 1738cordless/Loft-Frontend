package dev.cordless.loft.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA: 4.5 to 1 for body text, 3 to 1 for large text and icons. */
class ContrastTest {
    private val colors = NightColors
    private val backgrounds = mapOf(
        "bgBase" to colors.bgBase, "bgRaised" to colors.bgRaised, "surface" to colors.surface, "surfaceFocused" to colors.surfaceFocused,
    )

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun check(least: Float, inks: Map<String, Color>) {
        val misses = inks.flatMap { (ink, color) ->
            backgrounds.mapNotNull { (ground, behind) ->
                contrast(color, behind).takeIf { it < least }?.let { "$ink on $ground is $it, needs $least" }
            }
        }
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun `body text can be read on every background`() = check(
        4.5f,
        mapOf("textPrimary" to colors.textPrimary, "textSecondary" to colors.textSecondary, "textMuted" to colors.textMuted),
    )

    @Test
    fun `accent, focus and state colours can be seen on every background`() = check(
        3f,
        mapOf(
            "accentLamp" to colors.accentLamp, "focusRing" to colors.focusRing,
            "success" to colors.success, "warning" to colors.warning, "danger" to colors.danger,
        ),
    )

    @Test
    fun `cut letters stay readable on filled button glyphs`() {
        assertTrue(contrast(colors.bgBase, colors.textPrimary) >= 4.5f)
    }
}
