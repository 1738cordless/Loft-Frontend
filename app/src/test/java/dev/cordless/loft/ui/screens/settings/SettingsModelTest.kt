package dev.cordless.loft.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.HomeMoves
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.SecondScreen
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.data.scrape.KeyState
import dev.cordless.loft.data.scrape.KeyStatus
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.settings.SettingsModel.Rows
import dev.cordless.loft.ui.shell.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeHost : SettingsHost {
    override var saved by mutableStateOf(LoftSettings())
    override val version = "0.1.0 (3)"
    override val lastChecked: UiText = text("never")
    override var newVersion by mutableStateOf<String?>(null)
    override var showsDebug by mutableStateOf(true)
    override var canVibrate by mutableStateOf(true)
    override var panels by mutableStateOf(Panels(PanelShape(16f / 9, 5f), PanelShape(1.15f, 3f), usesBoth = true, stageOnTop = true))
    override var secondScreenRefused by mutableStateOf(false)
    var visited: Place? = null
    var menu: MenuSpec? = null
    override var keyState by mutableStateOf(KeyState(KeyStatus.Empty))
    var removed = false
    override fun checkKey() = Unit
    override fun removeKey() { removed = true }
    override fun getKey() = PadResult.Opened
    var ticks = 0
    var swaps = 0
    override var homeIsGrid by mutableStateOf<Boolean?>(null)
    override fun switchHome() { homeIsGrid = homeIsGrid?.not() }

    override var offersHome by mutableStateOf(false)
    var hasHomePage = true
    override fun offerHome(on: Boolean): PadResult {
        if (on && !hasHomePage) return PadResult.Failed
        offersHome = on
        return if (on) PadResult.ToggledOn else PadResult.ToggledOff
    }

    override fun change(edit: (LoftSettings) -> LoftSettings) { saved = edit(saved) }
    override fun allowSecondScreen() { secondScreenRefused = false }
    override fun swapScreens(): PadResult { swaps++; return PadResult.Swapped }
    override fun go(place: Place) { visited = place }
    override fun customizeTheme() { visited = Place.Themes }
    override fun openMenu(menu: MenuSpec) { this.menu = menu }
    override fun closeMenu() { menu = null }
    override fun playTicks(onTick: () -> Unit) = repeat(2) { ticks++; onTick() }
}

class SettingsModelTest {
    private val host = FakeHost()
    private val model = SettingsModel(host)

    private fun press(action: PadAction, isRepeat: Boolean = false) = model.onPad(PadEvent(action, isRepeat))
    private fun ids(section: Section) = model.listOf(section).items.map { it.id }

    private fun enter(section: Section, row: String? = null) {
        model.open(section)
        row?.let { model.listOf(section).focusOn(it) }
    }

    /** Opens the focused drop-down, moves by this many choices and takes it. */
    private fun choose(by: Int) {
        press(PadAction.Open)
        repeat(kotlin.math.abs(by)) { press(if (by > 0) PadAction.Right else PadAction.Left) }
        press(PadAction.Open)
    }

    @Test
    fun `A opens a section, B returns to it, and B again is left to the shell`() {
        press(PadAction.Right)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(Section.Feel, model.section)
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals("Feel", model.focused?.id)
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test
    fun `only the outline toggle offers the customize shortcut and Open still toggles`() {
        var opens = 0
        fun shortcut(repeat: Boolean = false) = model.settingsPad(PadEvent(PadAction.Options, repeat)) { opens++ }
        assertFalse(model.outlineFocused)
        enter(Section.Look, Rows.OUTLINE)
        assertTrue(model.outlineFocused)
        val before = host.saved
        assertEquals(PadResult.Opened, shortcut())
        assertEquals(PadResult.Quiet, shortcut(true))
        assertEquals(before, host.saved)
        model.settingsPad(PadEvent(PadAction.Open)) { opens++ }
        assertEquals(!before.dynamicOutline, host.saved.dynamicOutline)
        press(PadAction.Back)
        assertFalse(model.outlineFocused)
        shortcut()
        enter(Section.Look, Rows.THEME)
        assertFalse(model.outlineFocused)
        shortcut()
        assertEquals(1, opens)
    }

    @Test
    fun `minimal prompts never change physical controls`() {
        enter(Section.Look, "ui hints")
        press(PadAction.Open)
        assertFalse(host.saved.uiHints)
        enter(Section.Look, "face hints")
        press(PadAction.Open)
        assertTrue(host.saved.faceHints)
        assertEquals(GlyphStyle.Nintendo, host.saved.glyphs)
    }

    @Test
    fun `each section remembers its own row`() {
        host.homeIsGrid = true
        enter(Section.Look)
        press(PadAction.Right)
        press(PadAction.Down)
        press(PadAction.Back)
        enter(Section.Feel)
        assertEquals(Rows.SOUNDS, model.focused?.id)
        press(PadAction.Back)
        enter(Section.Look)
        assertEquals(Rows.REST, model.focused?.id)
    }

    @Test
    fun `left past the first box leads back to the sections, and changes nothing`() {
        Section.entries.forEach { section ->
            val list = model.listOf(section)
            val atEdge = list.planOf(0, SettingsModel.COLUMNS).cells.filter { it.enabled && it.col == 0 }.map { list.items[it.index] }
            assertTrue(atEdge.isNotEmpty())
            atEdge.forEach { row ->
                val before = host.saved
                enter(section, row.id)
                assertEquals(PadResult.Quiet, press(PadAction.Left, isRepeat = true))
                assertEquals("${row.id}", PadResult.WentBack, press(PadAction.Left))
                assertEquals(Level.Sections, model.level)
                assertEquals("${row.id}", before, host.saved)
            }
        }
    }

    @Test
    fun `left stays among open choices, and B closes them first and the section after that`() {
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
    }

    @Test
    fun `two shelves of three categories have spatial edges and only Open enters`() {
        assertEquals(PadResult.Edge, press(PadAction.Up))
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(Section.Feel, model.shown)
        assertEquals(PadResult.Moved, press(PadAction.Right, isRepeat = true))
        assertEquals(Section.Screens, model.shown)
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(PadResult.Moved, press(PadAction.Down))
        assertEquals(Section.About, model.shown)
        assertEquals(PadResult.Edge, press(PadAction.Down))
        assertEquals(PadResult.Moved, press(PadAction.Left))
        assertEquals(Section.Art, model.shown)
        assertEquals(PadResult.Moved, press(PadAction.Left))
        assertEquals(Section.Library, model.shown)
        assertEquals(Level.Sections, model.level)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(Section.Library, model.section)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(Section.Library, model.shown)
        assertEquals(PadResult.Moved, press(PadAction.Up))
        assertEquals(Section.Look, model.shown)
    }

    @Test
    fun `tapping a category and switching shelves restores the exact control`() {
        assertEquals(PadResult.Opened, model.sections.activate(Section.Feel.ordinal))
        assertEquals(PadResult.Moved, press(PadAction.Right))
        assertEquals(Rows.VOLUME, model.focused?.id)
        press(PadAction.Open)
        assertEquals(R.string.hint_done, model.verb)
        assertEquals(R.string.hint_close, model.backVerb)
        assertEquals(PadResult.TabChanged, press(PadAction.NextTab))
        assertFalse(model.listOf(Section.Feel).isBusy)
        assertEquals(PadResult.TabChanged, press(PadAction.PrevTab))
        assertEquals(Rows.VOLUME, model.focused?.id)
        assertEquals(R.string.hint_change, model.verb)
        assertEquals(R.string.hint_back, model.backVerb)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(Section.Feel, model.shown)
    }

    @Test
    fun `redrawing does not reconstruct unchanged rows and a changed preference is live`() {
        val list = model.listOf(Section.Feel)
        val initial = list.focused
        press(PadAction.Right)
        press(PadAction.Open)
        assertTrue(initial === model.focused)
        press(PadAction.Open)
        assertFalse(initial === list.focused)
        assertFalse(list.items.first { it.id == Rows.VOLUME }.enabled)
    }

    @Test
    fun `artwork never advertises an unavailable editor and key checking says what it does`() {
        host.keyState = KeyState(KeyStatus.Checking, true)
        enter(Section.Art, Rows.KEY)
        assertNull(model.verb)
        assertEquals(PadResult.Quiet, press(PadAction.Open))
        host.keyState = KeyState(KeyStatus.Saved, true)
        assertEquals(R.string.hint_open, model.verb)
        enter(Section.Art, Rows.CHECK_KEY)
        assertEquals(R.string.art_check, model.verb)
    }

    @Test
    fun `touch Back dismisses choices before returning to the grid`() {
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        assertEquals(R.string.hint_choose, model.verb)
        assertEquals(R.string.hint_close, model.backVerb)
        assertEquals(PadResult.Closed, model.goBack())
        assertEquals(Rows.BUTTONS, model.focused?.id)
        assertEquals(PadResult.WentBack, model.goBack())
        assertEquals(Section.Look, model.shown)
    }

    @Test
    fun `live category summaries follow host changes without moving focus`() {
        press(PadAction.Down)
        host.panels = host.panels.copy(usesBoth = false)
        host.newVersion = "0.9"
        fun summary(section: Section) = model.categories[section.ordinal].value
        assertEquals(text(R.string.settings_single), summary(Section.Screens))
        assertEquals(text(R.string.settings_update_ready), summary(Section.About))
        host.newVersion = null
        assertEquals(text(host.version), summary(Section.About))
        assertEquals(Section.Library, model.shown)
    }

    @Test
    fun `L and R turn the sections from anywhere and are left to the shell at the ends`() {
        assertEquals(PadResult.Ignored, press(PadAction.PrevTab))
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        assertEquals(PadResult.TabChanged, press(PadAction.NextTab))
        assertEquals(Level.Rows, model.level)
        assertEquals(Rows.SOUNDS, model.focused?.id)
        assertNull("nothing stays open behind", model.listOf(Section.Look).open)
        repeat(Section.entries.lastIndex - 1) { press(PadAction.NextTab) }
        assertEquals(Section.About, model.shown)
        assertEquals(PadResult.Ignored, press(PadAction.NextTab))
    }

    @Test
    fun `Home turns pages, slides along or shows shelves, and is only switched when it has to be`() {
        assertFalse("not offered while it is not known", Rows.HOME in ids(Section.Look))
        host.homeIsGrid = true
        enter(Section.Look, Rows.HOME)
        choose(0)
        assertEquals(true, host.homeIsGrid)
        assertEquals(HomeMoves.Pages, host.saved.homeMoves)
        choose(1)
        assertEquals("sliding along is still the grid", true, host.homeIsGrid)
        assertEquals(HomeMoves.Continuous, host.saved.homeMoves)
        choose(1)
        assertEquals(false, host.homeIsGrid)
        choose(-1)
        assertEquals(true, host.homeIsGrid)
        choose(-1)
        assertEquals(HomeMoves.Pages, host.saved.homeMoves)
    }

    @Test
    fun `changes apply at once`() {
        enter(Section.Look, Rows.BUTTONS)
        choose(1)
        assertEquals(GlyphStyle.Xbox, host.saved.glyphs)
        enter(Section.Look, Rows.MOTION)
        press(PadAction.Open)
        assertTrue(host.saved.reduceMotion)
        enter(Section.Feel, Rows.VOLUME)
        press(PadAction.Open)
        press(PadAction.Left)
        assertEquals(6, host.saved.soundVolume)
        enter(Section.About, Rows.AUTO_CHECK)
        press(PadAction.Open)
        assertFalse(host.saved.checkForUpdates)
    }

    @Test
    fun `volume cannot be used while sounds are off`() {
        host.saved = LoftSettings(soundsOn = false)
        enter(Section.Feel)
        assertEquals(PadResult.Edge, press(PadAction.Right))
        assertEquals(Rows.SOUNDS, model.focused?.id)
    }

    @Test
    fun `a volume outside the scale can still be turned down`() {
        host.saved = LoftSettings(soundVolume = 99)
        enter(Section.Feel, Rows.VOLUME)
        press(PadAction.Open)
        press(PadAction.Left)
        assertEquals(9, host.saved.soundVolume)
    }

    @Test
    fun `choosing a strength is felt, and Full adds the ticks`() {
        enter(Section.Feel, Rows.STRENGTH)
        choose(1)
        assertEquals(HapticLevel.Full, host.saved.haptics)
        assertEquals(2, host.ticks)
        assertEquals(3, model.pulse.count)
        choose(-1)
        assertEquals(4, model.pulse.count)
        choose(-1)
        assertEquals(HapticLevel.Off, host.saved.haptics)
        assertEquals(4, model.pulse.count)
        assertEquals(PadResult.Edge, press(PadAction.Right))
    }

    @Test
    fun `a device without a motor says so instead of offering a choice`() {
        host.canVibrate = false
        enter(Section.Feel, Rows.NO_MOTOR)
        assertEquals(listOf(Rows.SOUNDS, Rows.VOLUME, Rows.NO_MOTOR), ids(Section.Feel))
        assertEquals(PadResult.Edge, press(PadAction.Open))
        assertNull(model.verb)
    }

    @Test
    fun `turning the second screen back on forgets that it was refused`() {
        host.saved = LoftSettings(secondScreen = SecondScreen.Off)
        host.secondScreenRefused = true
        host.panels = host.panels.copy(usesBoth = false)
        assertEquals(listOf(Rows.SECOND, Rows.SWAP, Rows.LAUNCH_SCREEN, Rows.HOME_BUTTON), ids(Section.Screens))
        enter(Section.Screens)
        assertEquals(PadResult.Edge, press(PadAction.Right))
        choose(-1)
        assertEquals(SecondScreen.Always, host.saved.secondScreen)
        assertFalse(host.secondScreenRefused)
        host.secondScreenRefused = true
        choose(-1)
        assertEquals(SecondScreen.Auto, host.saved.secondScreen)
        assertFalse(host.secondScreenRefused)
    }

    @Test
    fun `launch screen preference cycles between Ask, Top and Bottom on dual-screen devices`() {
        enter(Section.Screens, Rows.LAUNCH_SCREEN)
        assertEquals(LaunchPreference.Ask, host.saved.launchScreen)
        choose(1)
        assertEquals(LaunchPreference.Top, host.saved.launchScreen)
        choose(1)
        assertEquals(LaunchPreference.Bottom, host.saved.launchScreen)
        choose(-2)
        assertEquals(LaunchPreference.Ask, host.saved.launchScreen)
    }

    @Test
    fun `a refused second screen can be tried again`() {
        host.secondScreenRefused = true
        enter(Section.Screens, Rows.RETRY)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertFalse(host.secondScreenRefused)
        assertEquals(Rows.SWAP, model.focused?.id)
    }

    @Test
    fun `one screen is explained, two can be swapped`() {
        enter(Section.Screens, Rows.SWAP)
        assertEquals(PadResult.Swapped, press(PadAction.Open))
        assertEquals(1, host.swaps)
        host.panels = host.panels.copy(bottom = null, usesBoth = false)
        assertEquals(listOf(Rows.HOME_BUTTON, Rows.ONE_SCREEN), ids(Section.Screens))
    }

    @Test
    fun `the Home button is Loft's only once the player asks for it`() {
        enter(Section.Screens, Rows.HOME_BUTTON)
        assertFalse(host.offersHome)
        assertEquals(PadResult.ToggledOn, press(PadAction.Open))
        assertTrue(host.offersHome)
        assertEquals(PadResult.ToggledOff, press(PadAction.Open))
        assertFalse(host.offersHome)
        host.hasHomePage = false
        assertEquals(PadResult.Failed, press(PadAction.Open))
        assertFalse(host.offersHome)
    }

    @Test
    fun `updates and debug open their own places`() {
        enter(Section.About)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(Place.Update, host.visited)
        enter(Section.About, Rows.DEBUG)
        press(PadAction.Open)
        assertEquals(Place.Debug, host.visited)
        host.showsDebug = false
        assertFalse(Rows.DEBUG in ids(Section.About))
    }

    @Test
    fun `reset asks first and preserves completed setup, storage and update time`() {
        val own = ThemeRecipe("own-1", "Harbour", near = 20)
        val kept = LoftSettings(themes = listOf(own), lastUpdateCheck = 42, setupDone = true, mediaVolume = "card", mediaLimitMb = 2048)
        host.saved = kept.copy(theme = own.id, soundsOn = false, glyphs = GlyphStyle.Xbox)
        enter(Section.About, Rows.RESET)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        val menu = host.menu
        assertNotNull(menu)
        assertEquals(Rows.KEEP, menu!!.list.focused?.id)
        assertEquals(PadResult.Closed, menu.list.onPad(PadEvent(PadAction.Open)))
        assertEquals(GlyphStyle.Xbox, host.saved.glyphs)
        menu.list.focusOn(Rows.RESET)
        assertEquals(PadResult.Selected, menu.list.onPad(PadEvent(PadAction.Open)))
        assertEquals(kept, host.saved)
        assertNull(host.menu)
    }

    @Test
    fun `a page opens over its row and B closes it`() {
        enter(Section.About, Rows.PRIVACY)
        press(PadAction.Open)
        assertEquals(Level.Reading, model.level)
        assertEquals(ReaderPage.Privacy, model.page)
        assertNull(model.verb)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals(Rows.PRIVACY, model.focused?.id)
    }

    @Test
    fun `every row has words for the stage and a unique id`() {
        val rows = Section.entries.flatMap { model.listOf(it).items } + model.sections.items
        assertTrue(rows.all { it.about != null })
        assertEquals(rows.size, rows.map { it.id }.toSet().size)
    }

    @Test fun `the editor never opens on a display that blacks out secure windows`() {
        assertEquals(2, keyPanel(0, 2, setOf(0, 2)))
        assertEquals(0, keyPanel(0, 2, setOf(0)))
        assertEquals(0, keyPanel(2, 0, setOf(0)))
        assertEquals(0, keyPanel(0, null, setOf(0)))
        assertNull(keyPanel(2, null, setOf(0)))
    }

    @Test fun `an unreadable stored key still offers retry and confirmed removal`() {
        host.keyState = KeyState(KeyStatus.StorageUnavailable, true)
        enter(Section.Art, Rows.CHECK_KEY)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        enter(Section.Art, Rows.REMOVE_KEY)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        host.menu!!.list.onPad(PadEvent(PadAction.Right))
        host.menu!!.list.onPad(PadEvent(PadAction.Open))
        assertTrue(host.removed)
    }

    @Test fun `a key needs a deliberate save and removal defaults to keeping it`() {
        enter(Section.Art)
        assertEquals(Rows.KEY, model.focused?.id)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertTrue(model.editingKey)
        press(PadAction.Back)
        assertFalse(model.editingKey)
        assertEquals(Section.Art, model.section)
        assertFalse(Rows.REMOVE_KEY in ids(Section.Art))
        host.keyState = KeyState(KeyStatus.Saved, true)
        enter(Section.Art, Rows.REMOVE_KEY)
        press(PadAction.Open)
        host.menu!!.list.onPad(PadEvent(PadAction.Open))
        assertFalse(host.removed)
        press(PadAction.Open)
        host.menu!!.list.onPad(PadEvent(PadAction.Right))
        host.menu!!.list.onPad(PadEvent(PadAction.Open))
        assertTrue(host.removed)
    }

    @Test
    fun `the verb matches what A does`() {
        assertEquals(R.string.hint_open, model.verb)
        enter(Section.Look, Rows.THEME)
        assertEquals(R.string.hint_open, model.verb)
        enter(Section.Look, Rows.BUTTONS)
        assertEquals(R.string.hint_change, model.verb)
        enter(Section.Screens, Rows.SWAP)
        assertEquals(R.string.settings_verb_swap, model.verb)
    }
}
