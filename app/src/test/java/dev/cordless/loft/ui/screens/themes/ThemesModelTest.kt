package dev.cordless.loft.ui.screens.themes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.core.settings.ThemeCode
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.allThemes
import dev.cordless.loft.core.settings.isChanged
import dev.cordless.loft.core.settings.keeping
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
    @Test fun onlyGlassOffersBlurAndBothClearFinishesOfferTint() {
        for (surface in SurfaceKind.entries) {
            val rows = rowsOf(MakerTab.Shape, ThemeRecipe("test", surface = surface))
            val controls = rows.map { it.id }.filter { it.startsWith("glass") }
            val expected = when (surface) {
                SurfaceKind.Glass -> listOf("glassBlur", "glassTint")
                SurfaceKind.Transparent -> listOf("glassTint")
                else -> emptyList()
            }
            assertEquals(expected, controls)
        }
    }

    private class FakeHost : ThemesHost {
        override var saved by mutableStateOf(LoftSettings())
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
        var pictureTarget: String? = null
        var code = ""
        var codeWorked: Boolean? = null
        override fun pickStart(id: String): PadResult {
            pictureTarget = id
            return PadResult.Opened
        }
        override fun askCode(onDone: (String) -> Boolean): PadResult {
            codeWorked = onDone(code)
            return PadResult.Opened
        }
        override fun showCode(theme: ThemeRecipe) = PadResult.Opened
        override fun takeColours(theme: ThemeRecipe, onDone: (PictureColours?) -> Unit): PadResult {
            onDone(PictureColours(30, 250, 8, isDark = true))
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
        model.focusOn(3)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(ThemeRecipe.KURO, host.saved.theme)
        assertFalse(model.isMaking)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertTrue(model.isMaking)
    }

    @Test
    fun `one of Loft's own themes is changed in place and keeps its name`() {
        startFrom(Slot.Customize)
        assertEquals(ThemeRecipe.SHIRO, now.id)
        press(PadAction.Right)
        assertTrue(now.dark)
        assertTrue("no copy was made", model.themes.none { it.isOwn })
        assertEquals(LoftSettings().allThemes.first().name, model.themes.single { it.id == ThemeRecipe.SHIRO }.name)
        assertTrue(model.isChanged(model.themes.single { it.id == ThemeRecipe.SHIRO }))
        press(PadAction.Left)
        assertFalse("changed back by hand is not changed", model.isChanged(model.themes.single { it.id == ThemeRecipe.SHIRO }))
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
    }

    @Test
    fun `a single row goes back to how it came and leaves the rest`() {
        startFrom(Slot.Customize)
        press(PadAction.Right)
        goTo(MakerTab.Shape, "corners")
        assertEquals("nothing to take back yet", PadResult.Edge, press(PadAction.Options))
        press(PadAction.Right)
        assertTrue(model.canReset)
        assertEquals(PadResult.WentBack, press(PadAction.Options))
        assertEquals(CornerKind.Soft, now.corners)
        assertTrue("the other change stays", now.dark)
    }

    @Test
    fun `reset takes everything back, and undo brings it again`() {
        startFrom(Slot.Customize)
        press(PadAction.Right)
        goTo(MakerTab.Details, "reset")
        assertEquals(PadResult.WentBack, press(PadAction.Open))
        assertFalse(now.dark)
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
        assertTrue("the row is gone with the changes", model.rows.none { it.id == "reset" })
        press(PadAction.PrevPage)
        assertTrue(now.dark)
    }

    @Test
    fun `saved under a new name, Loft's own goes back to how it came`() {
        startFrom(Slot.Customize)
        press(PadAction.Right)
        goTo(MakerTab.Details, "new")
        press(PadAction.Open)
        assertEquals("own-1" to "Harbour", now.id to now.name)
        assertTrue(now.dark)
        assertFalse(model.themes.single { it.id == ThemeRecipe.SHIRO }.dark)
        assertTrue(model.isMaking)
        press(PadAction.Back)
        assertEquals("own-1", model.focused?.id)
    }

    @Test
    fun `outline shortcut selects the active theme's outline without changing the toggle`() {
        for (surface in SurfaceKind.entries) {
            val theme = ThemeRecipe("mine", "Mine", surface = surface)
            host.saved = LoftSettings(theme = theme.id, themes = listOf(theme), dynamicOutline = false)
            val before = host.saved
            model.sendToMaker(outline = true)
            model.arrive()
            assertEquals(MakerTab.Shape, model.tab)
            assertEquals("cursor", model.rows[model.row].id)
            assertEquals(before, host.saved)
            press(PadAction.Open)
            assertTrue(now.cursor != theme.cursor)
            press(PadAction.Down)
            assertEquals("outlineMode", model.rows[model.row].id)
            press(PadAction.Down)
            assertEquals("width", model.rows[model.row].id)
            assertFalse(host.saved.dynamicOutline)
            assertEquals(PadResult.Ignored, press(PadAction.Back))
            model.left()
            model.arrive()
            assertFalse(model.isMaking)
            startFrom(Slot.Customize)
            assertEquals(MakerTab.Colour, model.tab)
            press(PadAction.Back)
        }
    }

    @Test
    fun `saving the outline returns to settings once without showing the gallery on exit`() {
        var returns = 0
        model.sendToMaker(outline = true) {
            returns++
            model.left()
        }
        model.arrive()
        assertEquals(PadResult.WentBack, press(PadAction.NextPage))
        assertTrue(model.isMaking)
        assertEquals(1, returns)
        model.arrive()
        assertFalse(model.isMaking)
        startFrom(Slot.Customize)
        press(PadAction.NextPage)
        assertFalse(model.isMaking)
        assertEquals(1, returns)
    }

    @Test
    fun `sent to the maker it opens on the theme in use, and back is not the gallery`() {
        host.saved = LoftSettings(theme = ThemeRecipe.KURO)
        model.sendToMaker()
        model.arrive()
        assertTrue(model.isMaking)
        assertEquals(ThemeRecipe.KURO, now.id)
        assertEquals(PadResult.Ignored, press(PadAction.Back))
        model.left()
        model.arrive()
        assertFalse("only that one time", model.isMaking)
    }

    @Test
    fun `a new theme nobody changed is not kept`() {
        startFrom(Slot.New)
        assertEquals("own-1", now.id)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
        assertEquals(ThemeRecipe.SHIRO, host.saved.theme)
        startFrom(Slot.New)
        press(PadAction.Right)
        press(PadAction.Back)
        assertEquals(1, host.saved.themes.size)
        assertEquals(host.saved.themes.single().id, host.saved.theme)
    }

    @Test
    fun `undo goes back to how it was and forward again`() {
        startFrom(Slot.Customize)
        assertFalse(model.isChanged)
        assertEquals(PadResult.Edge, press(PadAction.PrevPage))
        goTo(MakerTab.Shape, "corners")
        press(PadAction.Right)
        assertEquals(CornerKind.Round, now.corners)
        assertTrue(model.isChanged)
        press(PadAction.PrevPage)
        assertEquals(CornerKind.Soft, now.corners)
        press(PadAction.PrevPage)
        assertEquals(CornerKind.Round, now.corners)
    }

    @Test
    fun `left and right stop at the ends, a press starts over`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "pattern")
        assertEquals(PadResult.Edge, press(PadAction.Left))
        repeat(GroundPattern.entries.lastIndex) { assertEquals(PadResult.Moved, press(PadAction.Right)) }
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(GroundPattern.entries.first(), now.pattern)
    }

    @Test
    fun `the colour wheel goes round, and faster while the button is held`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "near")
        host.change { it.keeping(now.copy(near = 2)) }
        press(PadAction.Left)
        assertEquals(356, now.near)
        press(PadAction.Right, isRepeat = true)
        assertEquals(8, now.near)
    }

    @Test
    fun `an accent that matches none of the pairs is the player's own`() {
        startFrom(Slot.Customize)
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
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "top")
        assertNull(model.rows.firstOrNull { it.id == "dim" })
        assertEquals(PadResult.Edge, press(PadAction.Options))
        press(PadAction.Open)
        assertEquals(ThemeRecipe.SHIRO to true, host.asked)
        model.setPicture(ThemeRecipe.SHIRO, isTop = true, "a.webp")
        assertEquals("a.webp", now.topPicture)
        assertTrue(model.canReset)
        assertTrue(model.rows.any { it.id == "dim" })
        assertEquals(PadResult.WentBack, press(PadAction.Options))
        assertNull(now.topPicture)
    }

    @Test
    fun `names are kept to what fits and undo leaves them alone`() {
        host.typed = "  A very long name for one small theme  "
        startFrom(Slot.New)
        goTo(MakerTab.Details, "name")
        press(PadAction.Open)
        assertTrue(now.name.length <= ThemeRecipe.LONGEST_NAME)
        assertFalse(model.isChanged)
    }

    @Test
    fun `deleting the theme in use leaves the closest one of Loft's`() {
        host.saved = LoftSettings(theme = "x", themes = listOf(ThemeRecipe("x", "Night", dark = true), ThemeRecipe("y", "Day")))
        model.arrive()
        model.focusOn(model.slots.indexOfFirst { it.id == "x" })
        assertEquals("x", model.focused?.id)
        model.delete(model.focused!!)
        assertEquals(ThemeRecipe.KURO, host.saved.theme)
        assertEquals(listOf("y"), host.saved.themes.map { it.id })
        model.delete(model.themes.single { it.id == ThemeRecipe.SHIRO })
        model.delete(MoreThemes.first())
        assertEquals("Loft's own themes cannot be deleted", 7, model.themes.size)
    }

    @Test
    fun `the first place makes a new theme from the one in use`() {
        host.saved = LoftSettings(theme = "x", themes = listOf(ThemeRecipe("x", "Night", dark = true)))
        model.arrive()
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
    fun `gallery keeps saved edits and can customize a hidden legacy theme`() {
        assertEquals(listOf(Slot.New, Slot.Code, Slot.Customize), model.slots.take(3))
        assertEquals(listOf(ThemeRecipe.KURO, ThemeRecipe.SHIRO, "sumi"), model.themes.take(3).map { it.id })
        assertEquals(6, model.themes.size)
        assertEquals(CursorKind.entries.toSet(), model.themes.map { it.cursor }.toSet())
        val sora = MoreThemes.first()
        host.saved = LoftSettings(theme = sora.id)
        model.arrive()
        assertEquals(sora, model.inUse)
        startFrom(Slot.Customize)
        assertTrue(model.isMaking)
        press(PadAction.Open)
        press(PadAction.Back)
        assertEquals(sora.id, model.focused?.id)
        model.reset(now)
        assertEquals(sora, now)
        assertEquals(sora, model.focused)
        assertEquals(7, model.themes.size)
    }

    @Test fun `each outline keeps the saved pair through single colour styles and automatic mode`() {
        host.saved = LoftSettings(dynamicOutline = true)
        model.sendToMaker(outline = true)
        model.arrive()
        val original = now
        press(PadAction.Down)
        assertEquals("outlineMode", model.rows[model.row].id)
        press(PadAction.Right)
        assertTrue(now.customOutline)
        goTo(MakerTab.Shape, "outlineNear")
        press(PadAction.Left)
        goTo(MakerTab.Shape, "outlineFar")
        press(PadAction.Right)
        val pair = now.outlineNear to now.outlineFar
        assertTrue(pair.first != original.outlineNear && pair.second != original.outlineFar)
        assertEquals(original.near to original.far, now.near to now.far)
        while (model.rows[model.row].id != "cursor") assertEquals(PadResult.Moved, press(PadAction.Up))
        for (kind in CursorKind.entries) {
            assertEquals(kind, now.cursor)
            assertEquals(kind == CursorKind.Ring || kind == CursorKind.Corners, model.rows.any { it.id == "outlineFar" })
            press(PadAction.Open)
        }
        press(PadAction.Down)
        press(PadAction.Left)
        assertFalse(now.customOutline)
        assertTrue(host.saved.dynamicOutline)
        assertFalse(model.rows.any { it.id == "outlineNear" })
        press(PadAction.Right)
        assertEquals(pair, now.outlineNear to now.outlineFar)
        press(PadAction.PrevPage)
        assertEquals(original, now)
        press(PadAction.PrevPage)
        assertEquals(pair, now.outlineNear to now.outlineFar)
    }

    @Test fun `gallery keeps shipped identities and pairs each tinted surface with its accent family`() {
        assertEquals(listOf("Kuro", "Shiro", "sumi", "loft-asagi", "loft-kohaku", "loft-fuji"), model.themes.map { it.id })
        assertEquals(listOf("Vellum", "Atrium", "Desk Lamp", "Blue Hour"), model.themes.drop(2).map { it.name })
        val colours = model.themes.filterNot { it.isGrey }
        assertEquals(3, colours.size)
        for (recipe in colours) {
            assertTrue(recipe.name, recipe.tintHue in minOf(recipe.near, recipe.far)..maxOf(recipe.near, recipe.far))
            assertTrue(recipe.name, recipe.vivid in 5..8)
            assertEquals(recipe.copy(id = "", name = ""), ThemeCode.read(ThemeCode.of(recipe)))
        }
    }

    @Test fun `saved outline sources use the current starter name without renaming player copies`() {
        val edit = ThemeRecipe("loft-kohaku", "Kohaku", customOutline = true, outlineNear = 18)
        val own = edit.copy(id = "own-1", outlineNear = 89)
        host.saved = LoftSettings(themes = listOf(edit, own))
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "outlineMode")
        press(PadAction.Right)
        val saved = model.rows.single { it.id == "savedColours" }.control as Control.Pick
        assertEquals(listOf(edit.copy(name = "Desk Lamp"), own), saved.options)
    }

    @Test fun `using and editing the last card still returns up to the same column`() {
        model.columns = 5
        model.focusOn(GalleryActions.size + 3)
        val start = model.slot.id
        press(PadAction.Down)
        assertEquals("loft-fuji", model.slot.id)
        press(PadAction.Open)
        press(PadAction.Open)
        press(PadAction.Back)
        assertEquals("loft-fuji", model.slot.id)
        press(PadAction.Up)
        assertEquals(start, model.slot.id)
    }

    @Test fun `only move the clipped part of a theme card or control into view`() {
        assertEquals(0, revealDistance(40, 80, 120))
        assertEquals(6, revealDistance(46, 80, 120))
        assertEquals(-7, revealDistance(-7, 80, 120))
        assertEquals(120, revealDistance(160, 80, 120))
        assertEquals(10, revealDistance(10, 180, 120))
        assertEquals(0, revealDistance(0, 180, 120))
    }

    @Test fun `action shelf and grid keep the same column through short rows`() {
        model.columns = 5
        model.focusOn(6)
        val id = model.focused!!.id
        press(PadAction.Up)
        assertEquals(Slot.Customize, model.slot)
        press(PadAction.Down)
        assertEquals(id, model.focused?.id)
        press(PadAction.Down)
        assertEquals(model.slots.lastIndex, model.focus)
        press(PadAction.Up)
        assertEquals(id, model.focused?.id)
        press(PadAction.Options)
        press(PadAction.Back)
        assertEquals(id, model.focused?.id)
    }

    @Test fun `a saved colour pair can be reused without changing its source or the theme accent`() {
        val source = ThemeRecipe("own-5", "Lagoon", customOutline = true, outlineNear = 17, outlineFar = 183)
        host.saved = LoftSettings(themes = listOf(source))
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "outlineMode")
        press(PadAction.Right)
        goTo(MakerTab.Shape, "savedColours")
        press(PadAction.Open)
        assertEquals(17 to 183, now.outlineNear to now.outlineFar)
        assertTrue(now.isGrey)
        assertEquals(source, host.saved.themes.first { it.id == source.id })
        press(PadAction.Options)
        assertEquals(ThemeRecipe.NEAR to ThemeRecipe.FAR, now.outlineNear to now.outlineFar)
        assertTrue(now.customOutline)
    }

    @Test fun `plain preset leaves the second colour alone and undo returns to colour mode`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "cursor")
        press(PadAction.Right)
        assertEquals(CursorKind.Plain, now.cursor)
        press(PadAction.Down)
        press(PadAction.Right)
        press(PadAction.Down)
        assertEquals("outlinePalette", model.rows[model.row].id)
        press(PadAction.Right)
        assertEquals(AccentPairs[2].near, now.outlineNear)
        assertEquals(ThemeRecipe.FAR, now.outlineFar)
        assertTrue(now.isGrey)
        press(PadAction.PrevPage)
        assertEquals("outlineMode", model.rows[model.row].id)
        assertFalse(now.customOutline)
    }

    @Test
    fun `picture and save work on the new theme without making a second copy`() {
        startFrom(Slot.New)
        val id = now.id
        goTo(MakerTab.Colour, "picture")
        press(PadAction.Open)
        assertEquals(id, host.pictureTarget)
        model.setBackground(id, "p.webp", PictureColours(30, 250, 8, isDark = true))
        assertTrue(now.dark)
        assertEquals(30 to 250, now.near to now.far)
        assertEquals("p.webp", now.topPicture)
        assertEquals("p.webp", now.bottomPicture)
        goTo(MakerTab.Details, "name")
        press(PadAction.Open)
        goTo(MakerTab.Details, "save")
        press(PadAction.Open)
        assertFalse(model.isMaking)
        assertEquals(id, host.saved.themes.single().id)
        assertEquals("Harbour", now.name)
        assertEquals(id, model.focused?.id)
    }

    @Test
    fun `late picture result cannot replace the next theme`() {
        startFrom(Slot.New)
        goTo(MakerTab.Colour, "picture")
        press(PadAction.Open)
        press(PadAction.Back)
        startFrom(Slot.New)
        model.setBackground(host.pictureTarget!!, "late.webp", null)
        assertNull(now.topPicture)
        assertEquals(1, host.saved.themes.size)
    }

    @Test
    fun `save shortcut keeps an untouched copy from any category`() {
        for (tab in MakerTab.entries) {
            startFrom(Slot.New)
            val id = now.id
            repeat(tab.ordinal) { press(PadAction.NextTab) }
            assertEquals(PadResult.WentBack, press(PadAction.NextPage))
            assertFalse(model.isMaking)
            assertEquals(id, model.focused?.id)
        }
    }

    @Test
    fun `category focus changes pages without editing and down enters the first row`() {
        startFrom(Slot.Customize)
        val before = now
        assertEquals(PadResult.Moved, press(PadAction.Up))
        assertEquals(PadResult.TabChanged, press(PadAction.Right))
        assertEquals(MakerTab.Ground, model.tab)
        assertEquals(before, now)
        assertEquals(PadResult.Moved, press(PadAction.Down))
        assertEquals(0, model.row)
        assertEquals(PadResult.Moved, press(PadAction.Down))
        assertEquals(1, model.row)
    }

    @Test
    fun `save keeps even an unchanged copy`() {
        startFrom(Slot.New)
        goTo(MakerTab.Details, "save")
        press(PadAction.Open)
        assertEquals("own-1", host.saved.themes.single().id)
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
        model.focusOn(4)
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
        startFrom(Slot.Customize)
        for (tab in MakerTab.entries) {
            assertEquals(tab, model.tab)
            assertEquals(PadResult.Moved, press(PadAction.Up))
            assertEquals(PadResult.Edge, press(PadAction.Up))
            assertEquals(PadResult.Moved, press(PadAction.Open))
            repeat(model.rows.lastIndex) { assertEquals(PadResult.Moved, press(PadAction.Down)) }
            assertEquals(PadResult.Edge, press(PadAction.Down))
            press(PadAction.NextTab)
        }
        assertEquals(PadResult.Edge, press(PadAction.NextTab))
    }
}
