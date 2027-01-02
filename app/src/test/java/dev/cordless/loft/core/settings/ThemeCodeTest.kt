package dev.cordless.loft.core.settings

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCodeTest {
    private val random = Random(4)

    @Test fun `saved outline colours travel even while using automatic colours`() {
        for (kind in CursorKind.entries) for (custom in listOf(false, true)) {
            val recipe = ThemeRecipe("", surface = SurfaceKind.Transparent, cursor = kind, customOutline = custom, outlineNear = 359, outlineFar = 0)
            val code = ThemeCode.of(recipe)
            assertTrue(code, code.length <= 40)
            assertEquals(recipe, ThemeCode.read(code))
        }
        // A v3 transparent theme must not silently switch formats when nothing new is set.
        assertTrue(ThemeCode.of(ThemeRecipe("", surface = SurfaceKind.Transparent)).first() == '8')
    }

    @Test fun `transparent is distinct from glass even with identical settings`() {
        val clear = ThemeRecipe("", surface = SurfaceKind.Transparent)
        assertEquals(clear, ThemeCode.read(ThemeCode.of(clear)))
        assertTrue(ThemeCode.of(clear) != ThemeCode.of(clear.copy(surface = SurfaceKind.Glass)))
    }

    @Test fun `glass steps travel independently of the ground`() {
        for (blur in 0..10) for (tint in 0..10) {
            val recipe = ThemeRecipe("", surface = SurfaceKind.Glass, glassBlur = blur, glassTint = tint, blur = 8)
            assertEquals(recipe, ThemeCode.read(ThemeCode.of(recipe)))
        }
        val bounded = KuroRecipe.copy(glassBlur = -1, glassTint = 99).clean()
        assertEquals(0, bounded.glassBlur)
        assertEquals(10, bounded.glassTint)
    }
    private fun <T> any(all: List<T>) = all[random.nextInt(all.size)]

    private fun anything() = ThemeRecipe(
        "own-x", "Mine", random.nextBoolean(), random.nextInt(360), random.nextInt(360), random.nextInt(11), random.nextInt(360), random.nextInt(11),
        any(GroundFill.entries), any(GroundPattern.entries), any(PatternSize.entries), random.nextBoolean(), "a.webp", null, random.nextInt(11),
        any(SurfaceKind.entries), any(CornerKind.entries), any(FrameKind.entries), any(CursorKind.entries), random.nextInt(5), any(IconKind.entries),
        any(CardKind.entries), any(SceneKind.entries), any(ShelfKind.entries), any(MarqueePlace.entries), any(MarqueeSize.entries), random.nextInt(11),
        random.nextBoolean(), any(BarKind.entries), any(DockKind.entries), random.nextBoolean(), random.nextBoolean(),
        any(LivingKind.entries), any(LivingPlace.entries), random.nextInt(11), random.nextInt(11), any(PictureFit.entries), random.nextInt(11), "sora",
    )

    @Test fun `every theme comes back from its code without its name and pictures`() = repeat(500) {
        val theme = anything()
        assertEquals(theme.copy(id = "", name = "", topPicture = null, from = null), ThemeCode.read(ThemeCode.of(theme)))
    }

    @Test fun `a code is short enough to type`() {
        val code = ThemeCode.of(KuroRecipe)
        assertTrue(code, code.length <= 36 && code.matches(Regex("([2-9A-HJ-NP-Z]{5}-)+[2-9A-HJ-NP-Z]{1,5}")))
    }

    @Test fun `how a code is written makes no difference`() {
        val code = ThemeCode.of(anything())
        assertEquals(ThemeCode.read(code), ThemeCode.read("  " + code.lowercase().replace("-", " ") + "\n"))
    }

    @Test fun `one wrong letter or two swapped ones are noticed`() = repeat(60) {
        val code = ThemeCode.of(anything()).replace("-", "")
        val at = random.nextInt(code.length)
        val other = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".first { it != code[at] }
        assertNull(ThemeCode.read(code.replaceRange(at, at + 1, other.toString())))
        val i = random.nextInt(code.length - 1)
        if (code[i] != code[i + 1]) assertNull(ThemeCode.read(code.replaceRange(i, i + 2, "${code[i + 1]}${code[i]}")))
    }

    @Test fun `anything else is not a code`() {
        for (text in listOf("", "-", "LOFT", "hello there", "0000000000", "2".repeat(25), ThemeCode.of(ShiroRecipe).dropLast(3))) assertNull(text, ThemeCode.read(text))
    }

    /** People keep and share codes, so what one means may never change. */
    @Test fun `a code from this version keeps its meaning`() {
        val theme = ThemeRecipe(
            "", dark = true, near = 12, far = 340, vivid = 7, tintHue = 200, tint = 3, fill = GroundFill.Fade, pattern = GroundPattern.Pads,
            surface = SurfaceKind.Glass, cursor = CursorKind.Glow, shelf = ShelfKind.Turn, scene = SceneKind.Disc, dock = DockKind.Marks,
        )
        assertEquals(PINNED, ThemeCode.of(theme))
        assertEquals(theme, ThemeCode.read(PINNED))
    }

    @Test fun `a code with a living background keeps its meaning`() {
        val theme = ThemeRecipe("", near = 190, living = LivingKind.Bubbles, livingPlace = LivingPlace.Top, pace = 7, presence = 3, blur = 2)
        assertEquals(PINNED_LIVING, ThemeCode.of(theme))
        assertEquals(theme, ThemeCode.read(PINNED_LIVING))
    }

    @Test fun `only what moves needs the newer kind of code`() {
        assertTrue(ThemeCode.of(KuroRecipe).length < ThemeCode.of(KuroRecipe.copy(living = LivingKind.Rain)).length)
    }

    private companion object {
        const val PINNED_LIVING = "6DX7C-N8222-L2B32-224N5-5DM32-PW"
        const val PINNED = "52TCK-V657A-L6BF2-3A4N9-UV"
    }
}
