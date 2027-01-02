package dev.cordless.loft.core.settings

import dev.cordless.loft.ui.theme.Loft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRecipeTest {
    private fun read(text: String) = LoftJson.decodeFromString(LoftSettings.serializer(), text)

    @Test fun `legacy outline inherits the global choice until this theme supplies its own colours`() {
        val old = read("""{"theme":"x","dynamicOutline":true,"themes":[{"id":"x","cursor":"Corners"}]}""")
        assertTrue(old.recipe.usesDynamicOutline(old.dynamicOutline))
        assertFalse(old.recipe.usesDynamicOutline(false))
        val saved = old.keeping(old.recipe.copy(customOutline = true, outlineNear = -1, outlineFar = 367))
        val back = read(LoftJson.encodeToString(LoftSettings.serializer(), saved))
        assertEquals(359 to 7, back.recipe.outlineNear to back.recipe.outlineFar)
        assertFalse(back.recipe.usesDynamicOutline(back.dynamicOutline))
        assertTrue(back.dynamicOutline)
        assertEquals(old.recipe.near, back.recipe.near)
        assertEquals(old.recipe.far, back.recipe.far)
    }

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
    fun `own themes survive being saved`() {
        val own = ThemeRecipe(
            "own-1", "Harbour", dark = true, pattern = GroundPattern.Crates, cursor = CursorKind.Glow, cards = CardKind.White, topPicture = "a.webp",
            living = LivingKind.Waves, livingPlace = LivingPlace.Bottom, pace = 9, blur = 3, from = "umi",
        )
        val back = read(LoftJson.encodeToString(LoftSettings.serializer(), LoftSettings(theme = own.id, themes = listOf(own))))
        assertEquals(own, back.recipe)
        assertEquals(listOf(ShiroRecipe, KuroRecipe, own) + MoreThemes, back.allThemes)
    }

    @Test
    fun `a theme saved before anything could move stands still`() {
        val old = """{"theme":"own-1","themes":[{"id":"own-1","name":"Harbour","dark":true,"near":12,"pattern":"Waves","drifts":true,"topPicture":"a.webp","dim":7}]}"""
        val r = read(old).recipe
        assertEquals("Harbour" to 12, r.name to r.near)
        assertEquals(LivingKind.None, r.livingOn(isTop = false))
        assertEquals(7, r.dim)
        assertEquals(0, r.blur)
        assertEquals(PictureFit.Fill, r.pictureFit)
    }

    @Test
    fun `a choice from a newer Loft falls back instead of losing every setting`() {
        val r = read("""{"theme":"own-1","themes":[{"id":"own-1","name":"Later","living":"Fireworks","pace":3}],"restAfter":2}""")
        assertEquals("Later", r.recipe.name)
        assertEquals(LivingKind.None, r.recipe.living)
        assertEquals(2, r.restAfter)
    }

    @Test
    fun `a changed theme by Loft takes the place of the original and keeps its name`() {
        val changed = LoftSettings(theme = "sora").keeping(MoreThemes.first().copy(name = "Fake", near = 10))
        assertEquals(10, changed.recipe.near)
        assertEquals("North Light", changed.recipe.name)
        assertFalse(changed.recipe.isOwn)
        assertTrue(changed.isChanged("sora"))
        assertFalse(changed.isChanged("umi"))
        assertEquals("there is still one of each", BuiltInThemes.size + MoreThemes.size, changed.allThemes.size)
        val back = read(LoftJson.encodeToString(LoftSettings.serializer(), changed))
        assertEquals(10, back.recipe.near)
        assertEquals(MoreThemes.first(), back.asItCame("sora").recipe)
    }

    @Test
    fun `old starter edits keep their exact look and code while player names stay private to their copies`() {
        val edit = ThemeRecipe("loft-asagi", "Asagi", near = 191, far = 245, tint = 4, tintHue = 205,
            fill = GroundFill.Fade, pattern = GroundPattern.Waves, patternSize = PatternSize.Bold,
            surface = SurfaceKind.Glass, corners = CornerKind.Round, icons = IconKind.Accent,
            scene = SceneKind.Wave, shelf = ShelfKind.Arc, customOutline = true, outlineNear = 20,
            outlineFar = 304, bottomPicture = "mine.webp")
        val copy = edit.copy(id = "own-7", from = edit.id)
        val saved = LoftSettings(theme = edit.id, nightTheme = copy.id, themes = listOf(edit, copy))
        val loaded = read(LoftJson.encodeToString(LoftSettings.serializer(), saved))
        assertEquals(edit.copy(name = "Atrium"), loaded.recipe)
        assertEquals(ThemeCode.of(edit), ThemeCode.of(loaded.recipe))
        assertEquals(copy, loaded.copy(isNight = true).recipe)
        assertEquals(originalOf(edit.id), loaded.asItCame(edit.id).recipe)
    }

    @Test
    fun `turning everything back by hand leaves nothing to keep`() {
        val changed = LoftSettings().keeping(ShiroRecipe.copy(tint = 4))
        assertEquals(1, changed.themes.size)
        assertEquals(emptyList<ThemeRecipe>(), changed.keeping(changed.recipe.copy(tint = 0)).themes)
        assertEquals("a theme of the player's own is not touched", "own-1", LoftSettings(themes = listOf(ThemeRecipe("own-1"))).asItCame("own-1").themes.single().id)
    }

    @Test
    fun `a picture takes the place of what lives on its screen`() {
        val r = ThemeRecipe("x", living = LivingKind.Rain, topPicture = "a")
        assertEquals(LivingKind.None, r.livingOn(isTop = true))
        assertEquals(LivingKind.Rain, r.livingOn(isTop = false))
        assertEquals(LivingKind.None, r.copy(livingPlace = LivingPlace.Top).livingOn(isTop = false))
    }
}
