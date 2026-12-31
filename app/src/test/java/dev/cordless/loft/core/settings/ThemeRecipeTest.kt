package dev.cordless.loft.core.settings

import dev.cordless.loft.ui.theme.Loft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRecipeTest {
    private fun read(text: String) = LoftJson.decodeFromString(LoftSettings.serializer(), text)

    @Test
    fun `settings saved before there were own themes still open with the theme that was chosen`() {
        assertEquals(KuroRecipe, read("""{"theme":"Kuro","reduceMotion":true}""").recipe)
        assertEquals(ShiroRecipe, read("""{"theme":"Shiro"}""").recipe)
        assertEquals(ShiroRecipe, read("{}").recipe)
        assertTrue(read("{}").intro)
    }

    @Test
    fun `a theme that is gone or from a newer Loft leaves Shiro`() {
        assertEquals(ShiroRecipe, read("""{"theme":"own-9"}""").recipe)
    }

    @Test
    fun `numbers outside their range are brought back into it`() {
        val wild = LoftSettings(theme = "x", themes = listOf(ThemeRecipe("x", near = -30, far = 900, vivid = 99, tint = -4, dim = 44, cursorWidth = 12)))
        val r = wild.recipe
        assertEquals(330, r.near)
        assertEquals(180, r.far)
        assertEquals(ThemeRecipe.STEPS, r.vivid)
        assertEquals(0, r.tint)
        assertEquals(ThemeRecipe.STEPS, r.dim)
        assertEquals(ThemeRecipe.WIDEST, r.cursorWidth)
    }

    @Test
    fun `cards match the light of the theme until one set is chosen`() {
        assertTrue(ShiroRecipe.hasPaleCards)
        assertFalse(KuroRecipe.hasPaleCards)
        assertTrue(KuroRecipe.copy(cards = CardKind.White).hasPaleCards)
        assertFalse(ShiroRecipe.copy(cards = CardKind.Black).hasPaleCards)
    }

    @Test
    fun `own themes survive being saved, and nobody can replace Loft's`() {
        val own = ThemeRecipe("own-1", "Harbour", dark = true, pattern = GroundPattern.Crates, cursor = CursorKind.Glow, cards = CardKind.White, topPicture = "a.webp")
        val saved = LoftSettings(theme = own.id, themes = listOf(own, ThemeRecipe("Shiro", "Fake", dark = true)))
        val back = read(LoftJson.encodeToString(LoftSettings.serializer(), saved))
        assertEquals(own, back.recipe)
        assertEquals(listOf(ShiroRecipe, KuroRecipe, own) + MoreThemes, back.allThemes)
    }
}
