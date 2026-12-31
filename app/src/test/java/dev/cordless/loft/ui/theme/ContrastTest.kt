package dev.cordless.loft.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA in every theme: 4.5 to 1 for body text, 3 to 1 for large text and icons. */
class ContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun grounds(c: LoftColors) = mapOf(
        "bgBase" to c.bgBase, "bgRaised" to c.bgRaised, "surface" to c.surface, "surfaceFocused" to c.surfaceFocused,
        "skyFar" to c.skyFar, "skyNear" to c.skyNear,
    )

    private fun check(least: Float, inks: (LoftColors) -> Map<String, Color>) {
        val misses = AllThemes.flatMap { theme ->
            inks(theme.colors).flatMap { (ink, color) ->
                grounds(theme.colors).mapNotNull { (ground, behind) ->
                    contrast(color, behind).takeIf { it < least }?.let { "${theme.id}: $ink on $ground is $it, needs $least" }
                }
            }
        }
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun `body text can be read on every background`() = check(4.5f) {
        mapOf("textPrimary" to it.textPrimary, "textSecondary" to it.textSecondary, "textMuted" to it.textMuted)
    }

    @Test
    fun `accent, focus and state colours can be seen on every background`() = check(3f) { c ->
        mapOf(
            "accentLamp" to c.accentLamp, "focusRing" to c.focusRing,
            "success" to c.success, "warning" to c.warning, "danger" to c.danger,
        ) + SystemHues.mapIndexed { i, hue -> "ring $i" to c.ringFor(hue) }
    }

    @Test
    fun `both ends of the outline can be seen on every background`() = check(3f) {
        mapOf("near" to it.outlineNear, "far" to it.outlineFar)
    }

    @Test
    fun `cut letters stay readable on filled button glyphs`() = AllThemes.forEach {
        assertTrue(contrast(it.colors.bgRaised, it.colors.textPrimary) >= 4.5f)
        assertTrue("${it.id}", contrast(it.colors.bgRaised, it.colors.focusRing) >= 4.5f)
    }

    @Test
    fun `white icons stand out on every plate`() = (SystemHues + AllThemes.map { it.colors.accent }).forEach { hue ->
        assertTrue("$hue ${contrast(Color.White, hue)}", contrast(Color.White, hue) >= 3f)
    }

    @Test
    fun `any colour can be made into a tile`() = listOf(Color.White, Color.Yellow, Color.Cyan, Color.Gray, Color.Black).forEach {
        assertTrue(contrast(Color.White, it.asPlate()) >= 3f)
    }
}
