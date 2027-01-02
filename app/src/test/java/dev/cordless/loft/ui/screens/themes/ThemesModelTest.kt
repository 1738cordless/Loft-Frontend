package dev.cordless.loft.ui.screens.themes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.PictureFit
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
        var asked: Pair<Long, PictureTarget>? = null
        val discarded = mutableListOf<String>()
        var typed = "Harbour"
        private var made = 0
        override fun change(edit: (LoftSettings) -> LoftSettings) { saved = edit(saved) }
        override fun freshId() = "own-${++made}"
        override fun freshName(taken: Set<String>, base: String?) =
            base?.takeIf { it !in taken && MoreThemes.none { more -> more.name == it } } ?: generateSequence(1) { it + 1 }.map { "${base ?: "Theme"} $it" }.first { it !in taken }
        override fun pickPicture(requestId: Long, target: PictureTarget): PadResult {
            asked = requestId to target
            return PadResult.Opened
        }
        override fun discardPicture(name: String) { discarded += name }
        override fun askName(theme: ThemeRecipe, onDone: (String) -> Unit): PadResult {
            onDone(typed)
            return PadResult.Opened
        }
        var code = ""
        var codeWorked: Boolean? = null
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

    @Test fun `stepping across surfaces keeps the applied check and Back cancels even on a shortcut`() {
        model.sendToMaker()
        model.arrive()
        goTo(MakerTab.Shape, "surface")
        val before = host.saved
        press(PadAction.Right)
        press(PadAction.Right, isRepeat = true)
        assertEquals(before, host.saved)
        assertEquals(SurfaceKind.Glass, model.preview.surface)
        assertEquals(SurfaceKind.Solid.ordinal, (model.rows[model.row].control as Control.Pick).selected)
        assertFalse(model.rows.any { it.id == "glassBlur" })
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertTrue(model.isMaking)
        assertEquals(before.recipe, model.preview)
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test fun `only confirmation applies the candidate and a fresh row or tab discards it`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "surface")
        press(PadAction.Right)
        press(PadAction.Down)
        assertEquals(now, model.preview)
        press(PadAction.Up)
        repeat(2) { press(PadAction.Right) }
        press(PadAction.Open, isRepeat = true)
        assertEquals(SurfaceKind.Solid, now.surface)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(SurfaceKind.Glass, now.surface)
        assertEquals("surface", model.rows[model.row].id)
        press(PadAction.Down)
        assertEquals("glassBlur", model.rows[model.row].id)
        press(PadAction.Left)
        assertEquals(now.glassBlur - 1, model.preview.glassBlur)
        press(PadAction.NextTab)
        assertEquals(now, model.preview)
        assertEquals(6, now.glassBlur)
    }

    @Test fun `wheels steps switches and picks never write on direction or hold`() {
        startFrom(Slot.Customize)
        val before = host.saved
        for (tab in MakerTab.entries) {
            model.show(tab.ordinal)
            repeat(model.rows.size) {
                val row = model.rows[model.row]
                press(PadAction.Right)
                press(PadAction.Left, isRepeat = true)
                assertEquals(row.id, before, host.saved)
                press(PadAction.Down)
            }
        }
    }

    @Test fun `Save confirms a pending step but leaving or an arriving import cannot replay it`() {
        startFrom(Slot.Customize)
        val shared = request(PictureTarget.Both)
        goTo(MakerTab.Colour, "near")
        val hue = now.near
        press(PadAction.Right)
        model.pictureReady(shared, "new.webp")
        assertEquals(now, model.preview)
        assertEquals(hue, now.near)
        press(PadAction.Right)
        press(PadAction.NextPage)
        assertEquals(hue + 6, now.near)
        assertEquals("new.webp", now.topPicture)
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "near")
        press(PadAction.Right)
        model.left()
        assertEquals(hue + 6, now.near)
        assertEquals(now, model.preview)
    }

    private fun confirm(action: PadAction, isRepeat: Boolean = false) {
        assertEquals(PadResult.Moved, press(action, isRepeat))
        assertTrue(model.isPreviewing)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertFalse(model.isPreviewing)
    }

    private fun request(target: PictureTarget): Long {
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(target, host.asked?.second)
        return host.asked!!.first
    }

    @Test fun `two panels share settings until unlinked then only the selected side changes`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Top, "link")
        assertTrue(now.screensLinked)
        goTo(MakerTab.Top, "top")
        model.pictureReady(request(PictureTarget.Both), "one.webp", PictureColours(30, 250, 8, isDark = true))
        assertTrue(now.isGrey)
        assertEquals("one.webp", now.bottomPicture)
        goTo(MakerTab.Top, "dim")
        confirm(PadAction.Right)
        assertEquals(5, now.dimOn(false))
        goTo(MakerTab.Bottom, "link")
        confirm(PadAction.Left)
        assertFalse(now.screensLinked)
        goTo(MakerTab.Bottom, "bottom")
        model.pictureReady(request(PictureTarget.Bottom), "two.gif")
        goTo(MakerTab.Bottom, "fit")
        confirm(PadAction.Right)
        goTo(MakerTab.Bottom, "dim")
        confirm(PadAction.Left)
        goTo(MakerTab.Bottom, "blur")
        confirm(PadAction.Right)
        assertEquals(PictureFit.Whole, now.pictureFitOn(false))
        assertEquals(PictureFit.Fill, now.pictureFitOn(true))
        assertEquals(5 to 4, now.dimOn(true) to now.dimOn(false))
        assertEquals(0 to 1, now.blurOn(true) to now.blurOn(false))
        assertEquals("one.webp" to "two.gif", now.topPicture to now.bottomPicture)
        goTo(MakerTab.Top, "blur")
        repeat(2) { press(PadAction.Right) }
        press(PadAction.Open)
        assertEquals(2 to 1, now.blurOn(true) to now.blurOn(false))
        val split = now
        goTo(MakerTab.Bottom, "link")
        press(PadAction.Right)
        press(PadAction.Left)
        assertEquals(split, model.preview)
        assertFalse(model.isPreviewing)
        press(PadAction.Right)
        assertTrue(model.preview.screensLinked)
        press(PadAction.Back)
        assertEquals(split, now)
        confirm(PadAction.Right)
        assertTrue(now.screensLinked)
        assertEquals("two.gif", now.topPicture)
        assertEquals(1, now.blurOn(true))
        assertEquals(4, now.dimOn(true))
        assertEquals(PictureFit.Whole, now.pictureFitOn(true))
    }

    @Test fun `tapping an option confirms that option and never an earlier controller preview`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "surface")
        press(PadAction.Right)
        val pick = model.rows[model.row].control as Control.Pick
        assertEquals(PadResult.Selected, model.set(model.row, pick.set(SurfaceKind.Glass.ordinal)))
        assertFalse(model.isPreviewing)
        assertEquals(SurfaceKind.Glass, now.surface)
        assertEquals("surface", model.rows[model.row].id)
    }

    @Test fun `focus on link does not cancel either of two independent imports`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "top")
        val top = request(PictureTarget.Top)
        goTo(MakerTab.Ground, "bottom")
        val bottom = request(PictureTarget.Bottom)
        goTo(MakerTab.Top, "link")
        model.pictureReady(top, "day.webp")
        model.pictureReady(bottom, "night.webp")
        assertEquals("day.webp" to "night.webp", now.topPicture to now.bottomPicture)
        assertTrue(host.discarded.isEmpty())
    }

    @Test fun `a panel change supersedes late linked imports and does not disturb shared layout`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Bottom, "bottom")
        val linked = request(PictureTarget.Both)
        press(PadAction.Up)
        confirm(PadAction.Left)
        model.pictureReady(linked, "late.gif")
        assertTrue(now.pictures.isEmpty())
        assertEquals(listOf("late.gif"), host.discarded)
        assertTrue(model.rows.any { it.id == "dock" })
        assertFalse(model.rows.any { it.id == "marquee" })
        goTo(MakerTab.Top, "marquee")
        confirm(PadAction.Right)
        goTo(MakerTab.Layout, "marquee")
        assertEquals(1, (model.rows[model.row].control as Control.Pick).selected)
    }

    private fun goTo(tab: MakerTab, row: String) {
        while (model.tab != tab) press(if (model.tab < tab) PadAction.NextTab else PadAction.PrevTab)
        while (model.rows[model.row].id != row) assertEquals(PadResult.Moved, press(PadAction.Down))
    }

    @Test
    fun `a press wears the focused theme, and another one opens the maker`() {
        model.focusOn(3)
        val before = host.saved
        assertEquals(PadResult.Quiet, press(PadAction.Open, isRepeat = true))
        assertEquals(PadResult.Quiet, press(PadAction.Options, isRepeat = true))
        assertEquals(before, host.saved)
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
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Right)
        assertTrue(now.dark)
        assertTrue("no copy was made", model.themes.none { it.isOwn })
        assertEquals(LoftSettings().allThemes.first().name, model.themes.single { it.id == ThemeRecipe.SHIRO }.name)
        assertTrue(model.isChanged(model.themes.single { it.id == ThemeRecipe.SHIRO }))
        confirm(PadAction.Left)
        assertFalse("changed back by hand is not changed", model.isChanged(model.themes.single { it.id == ThemeRecipe.SHIRO }))
        assertEquals(emptyList<ThemeRecipe>(), host.saved.themes)
    }

    @Test
    fun `a single row goes back to how it came and leaves the rest`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Right)
        goTo(MakerTab.Shape, "corners")
        assertEquals("nothing to take back yet", PadResult.Edge, press(PadAction.Options))
        confirm(PadAction.Right)
        assertTrue(model.canReset)
        assertEquals(PadResult.WentBack, press(PadAction.Options))
        assertEquals(CornerKind.Soft, now.corners)
        assertTrue("the other change stays", now.dark)
    }

    @Test
    fun `reset takes everything back, and undo brings it again`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Right)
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
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Right)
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
            confirm(PadAction.Open)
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
            assertEquals(MakerTab.Ground, model.tab)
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
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Right)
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
        confirm(PadAction.Right)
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
        assertEquals(GroundPattern.None, now.pattern)
        confirm(PadAction.Open)
        assertEquals(GroundPattern.entries.first(), now.pattern)
    }

    @Test
    fun `the colour wheel goes round, and faster while the button is held`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "near")
        host.change { it.keeping(now.copy(near = 2)) }
        confirm(PadAction.Left)
        assertEquals(356, now.near)
        confirm(PadAction.Right, isRepeat = true)
        assertEquals(8, now.near)
    }

    @Test
    fun `an accent that matches none of the pairs is the player's own`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Colour, "near")
        confirm(PadAction.Right)
        assertEquals(-1, (model.rows.first { it.id == "pair" }.control as Control.Pick).selected)
        goTo(MakerTab.Colour, "vivid")
        press(PadAction.Up); press(PadAction.Up); press(PadAction.Up)
        confirm(PadAction.Right)
        assertEquals(AccentPairs.first().near, now.near)
    }

    @Test
    fun `new and current start with media and browsing never applies a preview`() {
        val before = host.saved
        model.slots.indices.forEach { model.focusOn(it) }
        assertEquals(before, host.saved)
        for (slot in listOf(Slot.New, Slot.Customize)) {
            startFrom(slot)
            val opened = host.saved
            assertEquals(MakerTab.Ground, model.tab)
            assertEquals(listOf("picture", "top", "bottom"), model.rows.take(3).map { it.id })
            assertEquals("picture", model.rows[model.row].id)
            goTo(MakerTab.Ground, "living")
            press(PadAction.NextTab)
            assertEquals(MakerTab.Colour, model.tab)
            assertFalse(model.rows.any { it.id == "picture" })
            assertEquals(opened, host.saved)
            assertNull(host.asked)
            press(PadAction.Back)
            assertEquals(before, host.saved)
        }
    }

    @Test
    fun `media on either screen hides stock motion and can be removed from a saved custom theme`() {
        val base = ThemeRecipe("mine", "Rain", living = LivingKind.Rain, pace = 3, presence = 7, drifts = true)
        for (top in listOf(true, false)) {
            val saved = if (top) base.copy(topPicture = "a.mp4") else base.copy(bottomPicture = "b.gif")
            host.saved = LoftSettings(theme = saved.id, themes = listOf(saved))
            startFrom(Slot.Customize)
            val ids = model.rows.map { it.id }
            assertTrue(ids.containsAll(listOf("fit", "blur", "dim", "colours")))
            assertFalse(ids.any { it in listOf("living", "livingPlace", "pace", "presence", "drifts") })
            goTo(MakerTab.Ground, if (top) "top" else "bottom")
            assertTrue(model.canReset)
            assertEquals(PadResult.WentBack, press(PadAction.Options))
            assertEquals(base, now)
            assertTrue(model.rows.any { it.id == "livingPlace" })
            press(PadAction.PrevPage)
            assertEquals(saved, now)
            press(PadAction.Back)
        }
    }

    @Test
    fun `both backgrounds can return to the original print and animation without resetting the theme`() {
        val base = MoreThemes.first().copy(pattern = GroundPattern.Grid, drifts = true, dim = 6)
        host.saved = LoftSettings(theme = base.id, themes = listOf(base))
        startFrom(Slot.Customize)
        model.pictureReady(request(PictureTarget.Both), "shared.webp")
        assertFalse(model.rows.any { it.id == "living" || it.id == "pattern" })
        goTo(MakerTab.Ground, "clearMedia")
        press(PadAction.Open)
        assertEquals(base, now)
        assertEquals("picture", model.rows[model.row].id)
    }

    private fun checkLateReplacement(restore: () -> Unit) {
        startFrom(Slot.Customize)
        val original = now
        model.pictureReady(request(PictureTarget.Both), "old.webp")
        val replacement = request(PictureTarget.Both)
        restore()
        assertEquals(original, model.themes.single { it.id == original.id })
        val restored = host.saved
        model.pictureReady(replacement, "late.webp", PictureColours(30, 250, 8, isDark = true))
        assertEquals(restored, host.saved)
        assertEquals(listOf("late.webp"), host.discarded)
    }

    @Test
    fun `reset rejects a late picture replacement`() = checkLateReplacement {
        assertEquals(PadResult.WentBack, model.reset(now))
    }

    @Test
    fun `save as new rejects a late picture replacement on the restored original`() = checkLateReplacement {
        goTo(MakerTab.Details, "new")
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals("old.webp", now.topPicture)
    }

    @Test
    fun `undo rejects a late picture replacement`() = checkLateReplacement {
        assertEquals(PadResult.WentBack, press(PadAction.PrevPage))
    }

    @Test
    fun `clearing media rejects a late shared replacement and its colours`() {
        val base = ThemeRecipe("mine", "Rain", living = LivingKind.Rain)
        host.saved = LoftSettings(theme = base.id, themes = listOf(base.copy(topPicture = "old.webp")))
        startFrom(Slot.Customize)
        val replacement = request(PictureTarget.Both)
        goTo(MakerTab.Ground, "clearMedia")
        assertEquals(PadResult.WentBack, press(PadAction.Open))
        assertEquals(base, now)

        model.pictureReady(replacement, "late.webp", PictureColours(30, 250, 8, isDark = true))
        assertEquals(base, now)
        assertEquals(listOf("late.webp"), host.discarded)
        assertEquals("picture", model.rows[model.row].id)
    }

    @Test
    fun `clear cancels both screen requests but not a later pick or another theme`() {
        val first = ThemeRecipe("first", "First", topPicture = "keep.webp")
        val second = ThemeRecipe("second", "Second", bottomPicture = "old.webp")
        host.saved = LoftSettings(theme = first.id, themes = listOf(first, second))
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "top")
        val other = request(PictureTarget.Top)
        press(PadAction.Back)
        model.customise(second)
        goTo(MakerTab.Ground, "top")
        val top = request(PictureTarget.Top)
        goTo(MakerTab.Ground, "bottom")
        val bottom = request(PictureTarget.Bottom)
        goTo(MakerTab.Ground, "clearMedia")
        press(PadAction.Open)
        goTo(MakerTab.Ground, "top")
        val fresh = request(PictureTarget.Top)

        model.pictureReady(top, "late-top.webp")
        assertNull(now.topPicture)
        model.pictureReady(fresh, "new.webp")
        model.pictureReady(bottom, "late-bottom.webp")
        model.pictureReady(other, "other.webp")
        assertEquals(second.copy(topPicture = "new.webp", bottomPicture = null), now)
        assertEquals("other.webp", host.saved.themes.single { it.id == first.id }.topPicture)
        assertEquals(listOf("late-top.webp", "late-bottom.webp"), host.discarded)
    }

    @Test
    fun `removing one picture cancels only imports that would restore that screen`() {
        val base = ThemeRecipe("mine", "Rain", topPicture = "old.webp")
        host.saved = LoftSettings(theme = base.id, themes = listOf(base))
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "top")
        val top = request(PictureTarget.Top)
        goTo(MakerTab.Ground, "bottom")
        val bottom = request(PictureTarget.Bottom)
        press(PadAction.Up)
        assertEquals(PadResult.WentBack, press(PadAction.Options))
        model.pictureReady(top, "late.webp")
        model.pictureReady(bottom, "new.webp")
        assertEquals(base.copy(topPicture = null, bottomPicture = "new.webp"), now)
        assertEquals(listOf("late.webp"), host.discarded)
    }

    @Test
    fun `a completed import never moves animation focus onto the remove action`() {
        startFrom(Slot.New)
        val shared = request(PictureTarget.Both)
        goTo(MakerTab.Ground, "living")
        model.pictureReady(shared, "shared.mp4", PictureColours(210, 250, 6, isDark = true))
        assertEquals("picture", model.rows[model.row].id)
        assertEquals(GroundPattern.Dots, now.pattern)
        assertEquals("shared.mp4", now.topPicture)
        assertEquals("shared.mp4", now.bottomPicture)
    }

    @Test
    fun `settings opens the scheduled edit directly and Save returns once without changing it`() {
        val night = ThemeRecipe("loft-fuji", "Blue Hour", dark = true, topPicture = "still.webp", tint = 9)
        val saved = LoftSettings(nightTheme = night.id, isNight = true, themes = listOf(night))
        host.saved = saved
        var returns = 0
        model.sendToMaker { returns++; model.left() }
        model.arrive()
        assertEquals(night, model.inUse)
        assertEquals("picture", model.rows[model.row].id)
        assertEquals(PadResult.WentBack, press(PadAction.NextPage))
        assertEquals(saved, host.saved)
        assertEquals(1, returns)
        model.arrive()
        assertFalse(model.isMaking)
    }

    @Test
    fun `pictures are asked for, set and taken away again`() {
        startFrom(Slot.Customize)
        goTo(MakerTab.Ground, "top")
        assertNull(model.rows.firstOrNull { it.id == "dim" })
        assertEquals(PadResult.Edge, press(PadAction.Options))
        model.pictureReady(request(PictureTarget.Top), "a.webp")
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
        goTo(MakerTab.Colour, "dark")
        confirm(PadAction.Open)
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
        confirm(PadAction.Right)
        assertTrue(now.customOutline)
        goTo(MakerTab.Shape, "outlineNear")
        confirm(PadAction.Left)
        goTo(MakerTab.Shape, "outlineFar")
        confirm(PadAction.Right)
        val pair = now.outlineNear to now.outlineFar
        assertTrue(pair.first != original.outlineNear && pair.second != original.outlineFar)
        assertEquals(original.near to original.far, now.near to now.far)
        while (model.rows[model.row].id != "cursor") assertEquals(PadResult.Moved, press(PadAction.Up))
        for (kind in CursorKind.entries) {
            assertEquals(kind, now.cursor)
            assertEquals(kind == CursorKind.Ring || kind == CursorKind.Corners, model.rows.any { it.id == "outlineFar" })
            confirm(PadAction.Open)
        }
        press(PadAction.Down)
        confirm(PadAction.Left)
        assertFalse(now.customOutline)
        assertTrue(host.saved.dynamicOutline)
        assertFalse(model.rows.any { it.id == "outlineNear" })
        confirm(PadAction.Right)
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
        val atrium = colours.single { it.id == "loft-asagi" }
        val evening = colours.single { it.id == "loft-fuji" }
        assertFalse(atrium.dark)
        assertTrue(atrium.near in 185..215)
        assertEquals(GroundPattern.Grid, atrium.pattern)
        assertTrue(evening.dark && evening.cursor.hasTwoColours)
        assertTrue(evening.near in 245..265 && evening.far in 285..310)
        for (recipe in listOf(atrium, evening)) {
            assertEquals(SurfaceKind.Glass, recipe.surface)
            assertEquals(GroundFill.Calm, recipe.fill)
            assertTrue(recipe.tint <= 2 && !recipe.drifts && recipe.living == LivingKind.None)
        }
        for (recipe in colours) {
            assertTrue(recipe.name, recipe.tintHue in minOf(recipe.near, recipe.far)..maxOf(recipe.near, recipe.far))
            assertTrue(recipe.name, recipe.vivid in 5..8)
            val palette = rowsOf(MakerTab.Colour, recipe).single { it.id == "pair" }.control as Control.Pick
            assertTrue("${recipe.name} should not be labeled as a custom accent", palette.selected >= 0)
            assertEquals(recipe, palette.set(palette.selected))
            assertEquals(recipe.copy(id = "", name = ""), ThemeCode.read(ThemeCode.of(recipe)))
        }
    }

    @Test fun `saved outline sources use the current starter name without renaming player copies`() {
        val edit = ThemeRecipe("loft-kohaku", "Kohaku", customOutline = true, outlineNear = 18)
        val own = edit.copy(id = "own-1", outlineNear = 89)
        host.saved = LoftSettings(themes = listOf(edit, own))
        startFrom(Slot.Customize)
        goTo(MakerTab.Shape, "outlineMode")
        confirm(PadAction.Right)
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
        confirm(PadAction.Right)
        goTo(MakerTab.Shape, "savedColours")
        confirm(PadAction.Open)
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
        confirm(PadAction.Right)
        assertEquals(CursorKind.Plain, now.cursor)
        press(PadAction.Down)
        confirm(PadAction.Right)
        press(PadAction.Down)
        assertEquals("outlinePalette", model.rows[model.row].id)
        confirm(PadAction.Right)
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
        goTo(MakerTab.Ground, "picture")
        model.pictureReady(request(PictureTarget.Both), "p.webp", PictureColours(30, 250, 8, isDark = true))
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
        goTo(MakerTab.Ground, "picture")
        val shared = request(PictureTarget.Both)
        press(PadAction.Back)
        startFrom(Slot.New)
        model.pictureReady(shared, "late.webp")
        assertNull(now.topPicture)
        assertEquals(listOf("late.webp"), host.discarded)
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
        assertEquals(MakerTab.Colour, model.tab)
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
