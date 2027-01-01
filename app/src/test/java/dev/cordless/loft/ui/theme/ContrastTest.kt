package dev.cordless.loft.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.theme.SampleThemes
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA in every theme: 4.5 to 1 for body text, 3 to 1 for large text and icons. */
class ContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** Whatever lives on the ground is drawn in between the sky and these two, so passing on both ends is passing on all of it. */
    private fun grounds(theme: LoftThemeSpec) = groundsOf(theme.colors) +
        if (theme.recipe.living == LivingKind.None) emptyMap() else mapOf("livingNear" to theme.colors.livingNear, "livingFar" to theme.colors.livingFar)

    private fun groundsOf(c: LoftColors) = mapOf(
        "bgBase" to c.bgBase, "bgRaised" to c.bgRaised, "surface" to c.surface, "surfaceFocused" to c.surfaceFocused,
        "skyFar" to c.skyFar, "skyNear" to c.skyNear,
        "pieceTop" to c.pieceTop, "pieceLow" to c.pieceLow, "trayTop" to c.trayTop, "trayLow" to c.trayLow,
    )

    private fun check(least: Float, inks: (LoftColors) -> Map<String, Color>) {
        val misses = SampleThemes.flatMap { theme ->
            inks(theme.colors).flatMap { (ink, color) ->
                grounds(theme).mapNotNull { (ground, behind) ->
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
    fun `cut letters stay readable on filled button glyphs`() = SampleThemes.forEach {
        assertTrue(contrast(it.colors.bgRaised, it.colors.textPrimary) >= 4.5f)
        assertTrue("${it.id}", contrast(it.colors.bgRaised, it.colors.focusRing) >= 4.5f)
    }

    @Test
    fun `words can be read on everything that is chosen or switched on`() = SampleThemes.forEach { theme ->
        for (hue in SystemHues + theme.colors.accent + theme.colors.danger) theme.colors.solidOf(hue).toList().forEach {
            val ink = theme.colors.solidInk(hue)
            assertTrue("${theme.id} ${contrast(ink, it)}", contrast(ink, it) >= 4.5f)
        }
    }

    @Test
    fun `a console stands out from its band on the stage`() = SampleThemes.forEach { theme ->
        val colors = theme.colors
        for (hue in SystemHues + colors.accent) {
            val ink = when (colors.icons) {
                IconKind.Mono -> colors.cardInk
                IconKind.Accent -> if (colors.isGrey) colors.cardInk else colors.solidFar
                IconKind.Colour -> hue.asSolid()
            }
            val (near, far) = colors.sceneOf(hue)
            val middle = contrast(if (colors.paleCards) ink else Color.White, lerp(near, far, 0.5f))
            assertTrue("${theme.id} $middle", middle >= 2.4f)
        }
    }

    @Test
    fun `without a colour everything is a grey`() = listOf(ShiroColors, KuroColors).forEach { c ->
        for (color in listOf(c.skyFar, c.skyNear, c.accent, c.solidNear, c.solidFar, c.focusRing, c.outlineNear, c.outlineFar, c.textPrimary, c.pieceTop, c.plateTop, c.cardInk)) {
            val spread = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
            assertTrue("$color", spread <= 0.05f)
        }
    }

    @Test
    fun `names can be read on every block and icons on every chip`() = SampleThemes.forEach { theme ->
        for (hue in SystemHues + theme.colors.accent) {
            theme.colors.plateOf(hue).toList().forEach { assertTrue("${theme.id} plate ${contrast(Color.White, it)}", contrast(Color.White, it) >= 4.5f) }
            val (top, low, ink) = theme.colors.chipOf(hue)
            val behind = listOf(lerp(top, low, ICON_STARTS), low)
            behind.forEach { assertTrue("${theme.id} chip ${contrast(ink, it)}", contrast(ink, it) >= 3f) }
        }
    }

    @Test
    fun `every colour of a theme stays a colour a screen can show`() {
        for (hue in 0 until 360 step 5) for (light in listOf(0.05f, 0.3f, 0.6f, 0.95f)) {
            val c = oklch(light, 0.4f, hue.toFloat())
            listOf(c.red, c.green, c.blue).forEach { assertTrue("$hue $light $it", it in 0f..1f) }
        }
    }

    @Test
    fun `any colour can be made into a tile`() = listOf(Color.White, Color.Yellow, Color.Cyan, Color.Gray, Color.Black).forEach {
        assertTrue(contrast(Color.White, it.asPlate()) >= 3f)
    }
}
