package dev.cordless.loft.ui.screens.themes

import androidx.compose.ui.semantics.selected
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.PictureColours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesModelTest {
    private class FakeHost : ThemesHost {
        override var saved = LoftSettings()
        var asked: Pair<String, Boolean>? = null
        var typed = "Harbour"
        private var made = 0
        override fun change(edit: (LoftSettings) -> LoftSettings) { saved = edit(saved) }
        override fun freshId() = "own-${++made}"
        override fun freshName(taken: Set<String>, base: String?) =
            base?.takeIf { it !in taken && MoreThemes.none { more -> more.name == it } } ?: generateSequence(1) { it + 1 }.map { "${base ?: "Theme"} $it" }.first { it !in taken }
        override fun pickPicture(id: String, isTop: Boolean): PadResult {
            asked = id to isTop
            return PadResult.Opened
        }
        override fun askName(theme: ThemeRecipe, onDone: (String) -> Unit): PadResult {
            onDone(typed)
            return PadResult.Opened
        }
        var picked: Pair<String, PictureColours?>? = "p.webp" to PictureColours(30, 250, 8, isDark = true)
        var code = ""
        var codeWorked: Boolean? = null
        override fun pickStart(onDone: (String, PictureColours?) -> Unit): PadResult {
            picked?.let { onDone(it.first, it.second) }
            return PadResult.Opened
        }
        override fun askCode(onDone: (String) -> Boolean): PadResult {
            codeWorked = onDone(code)
            return PadResult.Opened
        }
        override fun showCode(theme: ThemeRecipe) = PadResult.Opened
        override fun takeColours(theme: ThemeRecipe, onDone: (PictureColours?) -> Unit): PadResult {
            onDone(picked?.second)
            return PadResult.Selected
        }
    }

    private val host = FakeHost()
    private val model = ThemesModel(host).apply { arrive() }
    private fun press(action: PadAction, isRepeat: Boolean = false) = model.onPad(PadEvent(action, isRepeat))
    private val now get() = host.saved.recipe

    private fun goTo(tab: MakerTab, row: String) {
        while (model.tab != tab) press(if (model.tab < tab) PadAction.NextTab else PadAction.PrevTab)
        while (model.rows[model.row].id != row) assertEquals(PadResult.Moved, press(PadAction.Down))
    }

    @Test
    fun `a press wears the focused theme, and another one opens the maker`() {
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(ThemeRecipe.KURO, host.saved.theme)
        assertFalse(model.isMaking)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertTrue(model.isMaking)
    }

    @Test
    fun `changing one of Loft's own themes works on a copy`() {
        press(PadAction.Open)
        assertEquals("own-1", now.id)
        assertEquals("Theme 1", now.name)
        press(PadAction.Right)
        assertTrue(now.dark)
        assertEquals("the original is still there", 3 + MoreThemes.size, model.themes.size)
        assertFalse(model.themes.first().dark)
    }

    @Test
    fun `a copy nobody changed is not kept`() {
        press(PadAction.Open)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
        assertEquals(ThemeRecipe.SHIRO, host.saved.theme)
        press(PadAction.Open)
        press(PadAction.Right)
        press(PadAction.Back)
        assertEquals(1, host.saved.themes.size)
        assertEquals(host.saved.themes.single().id, host.saved.theme)
    }

    @Test
    fun `undo goes back to how it was and forward again`() {
        press(PadAction.Open)
        assertFalse(model.isChanged)
        assertEquals(PadResult.Edge, press(PadAction.Favourite))
        goTo(MakerTab.Shape, "corners")
        press(PadAction.Right)
        assertEquals(CornerKind.Round, now.corners)
        assertTrue(model.isChanged)
        press(PadAction.Favourite)
        assertEquals(CornerKind.Soft, now.corners)
        press(PadAction.Favourite)
        assertEquals(CornerKind.Round, now.corners)
    }

    @Test
    fun `left and right stop at the ends, a press starts over`() {
        press(PadAction.Open)
        goTo(MakerTab.Ground, "pattern")
        assertEquals(PadResult.Edge, press(PadAction.Left))
        repeat(GroundPattern.entries.lastIndex) { assertEquals(PadResult.Moved, press(PadAction.Right)) }
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(GroundPattern.entries.first(), now.pattern)
    }

    @Test
    fun `the colour wheel goes round, and faster while the button is held`() {
        press(PadAction.Open)
        goTo(MakerTab.Colour, "near")
        host.change { it.copy(themes = it.themes.map { own -> own.copy(near = 2) }) }
        press(PadAction.Left)
        assertEquals(356, now.near)
        press(PadAction.Right, isRepeat = true)
        assertEquals(8, now.near)
    }

    @Test
    fun `an accent that matches none of the pairs is the player's own`() {
        press(PadAction.Open)
        goTo(MakerTab.Colour, "near")
        press(PadAction.Right)
        assertEquals(-1, (model.rows.first { it.id == "pair" }.control as Control.Pick).selected)
        goTo(MakerTab.Colour, "vivid")
        press(PadAction.Up); press(PadAction.Up); press(PadAction.Up)
        press(PadAction.Right)
        assertEquals(AccentPairs.first().near, now.near)
    }

    @Test
    fun `pictures are asked for, set and taken away again`() {
        press(PadAction.Open)
        goTo(MakerTab.Ground, "top")
        assertNull(model.rows.firstOrNull { it.id == "dim" })
        assertEquals(PadResult.Edge, press(PadAction.Options))
        press(PadAction.Open)
        assertEquals("own-1" to true, host.asked)
        model.setPicture("own-1", isTop = true, "a.webp")
        assertEquals("a.webp", now.topPicture)
        assertTrue(model.canRemove)
        assertTrue(model.rows.any { it.id == "dim" })
        assertEquals(PadResult.ToggledOff, press(PadAction.Options))
        assertNull(now.topPicture)
    }

    @Test
    fun `names are kept to what fits and undo leaves them alone`() {
        host.typed = "  A very long name for one small theme  "
        press(PadAction.Open)
        goTo(MakerTab.Details, "name")
        press(PadAction.Open)
        assertTrue(now.name.length <= ThemeRecipe.LONGEST_NAME)
        assertFalse(model.isChanged)
    }

    @Test
    fun `deleting the theme in use leaves the closest one of Loft's`() {
        host.saved = LoftSettings(theme = "x", themes = listOf(ThemeRecipe("x", "Night", dark = true), ThemeRecipe("y", "Day")))
        model.arrive()
        assertEquals(2, model.focus)
        model.delete(model.focused!!)
        assertEquals(ThemeRecipe.KURO, host.saved.theme)
        assertEquals(listOf("y"), host.saved.themes.map { it.id })
        model.delete(model.themes.first())
        model.delete(MoreThemes.first())
        assertEquals("Loft's own themes cannot be deleted", 3 + MoreThemes.size, model.themes.size)
    }

    @Test
    fun `the last place makes a new theme from the one in use`() {
        host.saved = LoftSettings(theme = "x", themes = listOf(ThemeRecipe("x", "Night", dark = true)))
        model.arrive()
        press(PadAction.Down); press(PadAction.Left); press(PadAction.Left)
        assertNull(model.focused)
        assertEquals(Slot.New, model.slot)
        press(PadAction.Open)
        assertTrue(model.isMaking)
        assertTrue(now.dark)
        assertEquals(2, host.saved.themes.size)
        assertTrue(now.id != "x")
    }

    private fun startFrom(slot: Slot) {
        model.focusOn(model.slots.indexOf(slot))
        press(PadAction.Open)
    }

    @Test
    fun `more themes by Loft are worn with one press and customized as a copy`() {
        val sora = MoreThemes.first()
        startFrom(Slot.Wear(sora))
        assertEquals(sora, now)
        assertFalse(model.isMaking)
        press(PadAction.Open)
        assertTrue(model.isMaking)
        assertEquals("own-1", now.id)
        assertEquals(sora.name + " 1", now.name)
        press(PadAction.Right)
        press(PadAction.Back)
        assertEquals(sora, model.themes.first { it.id == sora.id })
        assertEquals("own-1", model.focused?.id)
    }

    @Test
    fun `a picture brings its colours along`() {
        startFrom(Slot.Picture)
        assertTrue(now.dark)
        assertEquals(30 to 250, now.near to now.far)
        assertEquals("p.webp", now.topPicture)
        press(PadAction.Back)
        host.picked = "grey.webp" to null
        startFrom(Slot.Picture)
        assertEquals("a picture without colour keeps Loft's", ThemeRecipe.NEAR, now.near)
    }

    @Test
    fun `a code makes the theme it stands for, and nonsense makes none`() {
        host.code = "nonsense"
        startFrom(Slot.Code)
        assertEquals(false, host.codeWorked)
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
        val shared = MoreThemes[3]
        host.code = dev.cordless.loft.core.settings.ThemeCode.of(shared).lowercase()
        startFrom(Slot.Code)
        assertEquals(true, host.codeWorked)
        assertEquals(shared.copy(id = now.id, name = now.name), now)
    }

    @Test
    fun `day and night keep a theme each`() {
        host.saved = LoftSettings(theme = ThemeRecipe.SHIRO, nightTheme = ThemeRecipe.KURO, isNight = true)
        model.arrive()
        assertEquals(ThemeRecipe.KURO, model.inUse.id)
        assertEquals(ThemeRecipe.SHIRO, model.waiting)
        press(PadAction.Left)
        press(PadAction.Open)
        assertEquals("only the night changed", ThemeRecipe.SHIRO to ThemeRecipe.SHIRO, host.saved.theme to host.saved.nightTheme)
        host.saved = host.saved.copy(isNight = false, nightTheme = "x", themes = listOf(ThemeRecipe("x", "Mine", dark = true)))
        model.delete(host.saved.themes.single())
        assertEquals(ThemeRecipe.KURO, host.saved.nightTheme)
    }

    @Test
    fun `every starter has its own name and place`() {
        assertEquals(model.slots.size, model.slots.map { it.id }.toSet().size)
        for (theme in MoreThemes) assertEquals(theme, theme.clean())
        assertEquals(MoreThemes.size, MoreThemes.map { it.name }.toSet().size)
    }

    @Test
    fun `every row of every page can be used with the controller alone`() {
        press(PadAction.Open)
        for (tab in MakerTab.entries) {
            assertEquals(tab, model.tab)
            assertEquals(PadResult.Edge, press(PadAction.Up))
            repeat(model.rows.lastIndex) { assertEquals(PadResult.Moved, press(PadAction.Down)) }
            assertEquals(PadResult.Edge, press(PadAction.Down))
            press(PadAction.NextTab)
        }
        assertEquals(PadResult.Edge, press(PadAction.NextTab))
    }
}
