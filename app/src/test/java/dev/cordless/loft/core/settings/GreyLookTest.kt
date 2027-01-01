package dev.cordless.loft.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GreyLookTest {
    private val oldShiro = ShiroRecipe.copy(vivid = ThemeRecipe.STEPS, corners = CornerKind.Round)

    @Test
    fun `a changed Shiro from before turns grey and keeps its other changes`() {
        val now = LoftSettings(themes = listOf(oldShiro)).settled()
        assertEquals(oldShiro.copy(vivid = 0), now.themes.single())
        assertEquals(CornerKind.Round, now.recipe.corners)
    }

    @Test
    fun `colours the player chose stay`() {
        val themes = listOf(KuroRecipe.copy(near = 20, vivid = ThemeRecipe.STEPS), oldShiro.copy(id = "own-1"))
        assertEquals(themes, LoftSettings(themes = themes).settled().themes)
    }

    @Test
    fun `it happens once, so the old colours can be chosen again`() {
        val now = LoftSettings().settled().copy(themes = listOf(oldShiro))
        assertSame(now, now.settled())
    }
}
