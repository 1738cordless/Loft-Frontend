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
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.KeyState
import dev.cordless.loft.data.scrape.KeyStatus
import dev.cordless.loft.data.scrape.SteamGridDb
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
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
    var customized = false
    var writes = 0
    var menu: MenuSpec? = null
    var keyState by mutableStateOf(KeyState(KeyStatus.Empty))
    var iiDbState by mutableStateOf(KeyState(KeyStatus.Empty))
    override fun keyState(provider: KeyProvider) = when (provider) {
        KeyProvider.SteamGridDb -> keyState
        KeyProvider.IiDb -> iiDbState
    }
    val saves = mutableListOf<KeyProvider>()
    val checks = mutableListOf<KeyProvider>()
    val links = mutableListOf<String>()
    var removed = false
    var iiDbRemoved = false
    override fun saveKey(provider: KeyProvider, input: String) { saves += provider }
    override fun checkKey(provider: KeyProvider) { checks += provider }
    override fun removeKey(provider: KeyProvider) {
        when (provider) {
            KeyProvider.SteamGridDb -> removed = true
            KeyProvider.IiDb -> iiDbRemoved = true
        }
    }
    override fun openArtLink(link: ArtLink): PadResult {
        links += link.url
        return PadResult.Launched
    }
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

    override fun change(edit: (LoftSettings) -> LoftSettings) { writes++; saved = edit(saved) }
    override fun allowSecondScreen() { secondScreenRefused = false }
    override fun swapScreens(): PadResult { swaps++; return PadResult.Swapped }
    override fun go(place: Place) { visited = place }
    override fun customizeTheme() { customized = true; visited = Place.Themes }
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
        repeat(kotlin.math.abs(by)) { press(if (by > 0) PadAction.Down else PadAction.Up) }
        press(PadAction.Open)
    }

    @Test
    fun `Open enters a section, Back returns to it, and Back again is left to the shell`() {
        press(PadAction.Down)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertEquals(Section.Feel, model.section)
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
        assertEquals("Feel", model.focused?.id)
        assertEquals(PadResult.Ignored, press(PadAction.Back))
    }

    @Test
    fun `Customize below Themes opens the active editor without visiting the gallery first`() {
        enter(Section.Look)
        assertEquals(Rows.THEME, model.focused?.id)
        press(PadAction.Open)
        assertEquals(Place.Themes, host.visited)
        assertFalse(host.customized)
        host.visited = null
        press(PadAction.Down)
        assertEquals(Rows.CUSTOMIZE, model.focused?.id)
        assertNull(host.visited)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        assertTrue(host.customized)
        assertEquals(0, host.writes)
    }

    @Test
    fun `Nintendo letter mapping follows Buttons and reflects only confirmed layouts`() {
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Down)
        assertEquals(Rows.NINTENDO_LETTERS, model.focused?.id)
        assertFalse(host.saved.nintendoLetters)
        press(PadAction.Open)
        assertTrue(host.saved.nintendoLetters)
        press(PadAction.Up)
        press(PadAction.Open)
        press(PadAction.Down)
        assertEquals(GlyphStyle.Xbox.ordinal, model.previewOption(Rows.BUTTONS))
        assertEquals(GlyphStyle.Nintendo, host.saved.glyphs)
        assertTrue(Rows.NINTENDO_LETTERS in ids(Section.Look))
        press(PadAction.Open)
        assertEquals(GlyphStyle.Xbox, host.saved.glyphs)
        assertFalse(Rows.NINTENDO_LETTERS in ids(Section.Look))
        choose(-1)
        assertTrue(Rows.NINTENDO_LETTERS in ids(Section.Look))
        assertTrue(host.saved.nintendoLetters)
    }

    @Test
    fun `browsing each picker only previews and Back leaves no side effects`() {
        host.homeIsGrid = true
        host.secondScreenRefused = true
        val saved = host.saved
        for (section in Section.entries) {
            val list = model.listOf(section)
            for (choice in list.items.filterIsInstance<RowItem.Choice>()) {
                enter(section, choice.id)
                press(PadAction.Open)
                val delta = if (choice.selected == choice.options.lastIndex) -1 else 1
                press(if (delta < 0) PadAction.Up else PadAction.Down)
                assertEquals(choice.id, choice.selected + delta, model.previewOption(choice.id))
                assertEquals(choice.selected + delta, (model.stageRow as RowItem.Choice).selected)
                assertEquals(choice.selected, (model.focused as RowItem.Choice).selected)
                assertEquals(PadResult.Quiet, press(PadAction.Open, isRepeat = true))
                assertEquals(PadResult.Quiet, model.onPad(PadEvent(PadAction.Open, isHold = true)))
                assertEquals(PadResult.Closed, press(PadAction.Back))
                assertNull(model.previewOption(choice.id))
                assertEquals(choice.id, model.focused?.id)
            }
        }
        assertEquals(saved, host.saved)
        assertEquals(0, host.writes)
        assertEquals(0, host.ticks)
        assertEquals(0, model.pulse.count)
        assertTrue(host.secondScreenRefused)
        assertEquals(true, host.homeIsGrid)
    }

    @Test
    fun `opening the quick menu leaves the underlying preview in place`() {
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        press(PadAction.Down)
        assertEquals(PadResult.Ignored, press(PadAction.Menu))
        assertEquals(GlyphStyle.Xbox.ordinal, model.previewOption(Rows.BUTTONS))
        assertEquals(0, host.writes)
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertEquals(Rows.BUTTONS, model.focused?.id)
    }

    @Test
    fun `previewing shelves never switches Home and leaving discards the preview`() {
        host.homeIsGrid = true
        enter(Section.Look, Rows.HOME)
        press(PadAction.Open)
        repeat(2) { press(PadAction.Right) }
        assertEquals(2, model.previewOption(Rows.HOME))
        assertEquals(true, host.homeIsGrid)
        model.onLeave()
        assertFalse(model.listOf(Section.Look).isBusy)
        assertNull(model.previewOption(Rows.HOME))
        assertEquals(0, host.writes)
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
        repeat(3) { press(PadAction.Down) }
        press(PadAction.Back)
        enter(Section.Feel)
        assertEquals(Rows.SOUNDS, model.focused?.id)
        press(PadAction.Back)
        enter(Section.Look)
        assertEquals(Rows.NINTENDO_LETTERS, model.focused?.id)
    }

    @Test
    fun `each category is a single list and browsing every enabled row never acts`() {
        host.homeIsGrid = true
        val before = host.saved
        for (section in Section.entries) {
            val list = model.listOf(section)
            assertEquals(0, list.columns)
            enter(section)
            val available = list.items.filter { it.enabled }
            available.forEachIndexed { index, row ->
                if (index > 0) assertEquals(PadResult.Moved, press(PadAction.Down, isRepeat = true))
                assertEquals(row.id, model.focused?.id)
                assertEquals(PadResult.Edge, press(PadAction.Right))
                assertEquals(PadResult.Quiet, press(PadAction.Left, isRepeat = true))
                assertFalse(list.isBusy)
            }
            assertEquals(PadResult.Edge, press(PadAction.Down))
            assertEquals(PadResult.WentBack, press(PadAction.Left))
            assertEquals(section, model.shown)
            assertEquals(Level.Sections, model.level)
        }
        assertEquals(before, host.saved)
        assertEquals(0, host.writes)
        assertFalse(host.offersHome)
        assertNull(host.menu)
        assertNull(host.visited)
        assertEquals(0, host.swaps)
        assertFalse(model.editingKey)
    }

    @Test
    fun `left stays among open choices, and Back closes them before the section`() {
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        assertEquals(PadResult.Edge, press(PadAction.Left))
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertEquals(Level.Rows, model.level)
        assertEquals(PadResult.WentBack, press(PadAction.Back))
    }

    @Test
    fun `categories form one list and only Open enters the highlighted page`() {
        assertEquals(0, model.sections.columns)
        assertEquals(PadResult.Edge, press(PadAction.Up))
        Section.entries.forEachIndexed { index, section ->
            if (index > 0) assertEquals(PadResult.Moved, press(PadAction.Down, isRepeat = true))
            assertEquals(section, model.shown)
            assertEquals(PadResult.Edge, press(PadAction.Right))
            assertEquals(PadResult.Edge, press(PadAction.Left))
            assertEquals(Level.Sections, model.level)
            assertEquals(PadResult.Opened, press(PadAction.Open))
            assertEquals(section, model.section)
            assertEquals(PadResult.WentBack, press(PadAction.Back))
            assertEquals(section, model.shown)
        }
        assertEquals(PadResult.Edge, press(PadAction.Down))
        assertEquals(0, host.writes)
    }

    @Test
    fun `tapping a category and switching pages restores the exact control`() {
        assertEquals(PadResult.Opened, model.sections.activate(Section.Feel.ordinal))
        assertEquals(PadResult.Moved, press(PadAction.Down))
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
        press(PadAction.Down)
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
    fun `touch Back dismisses choices before returning to the index`() {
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
    fun `touch uses row identity and an outgoing page cannot change a preference`() {
        host.homeIsGrid = true
        val index = model.destination
        assertEquals(PadResult.Opened, model.tap(index, Section.Look.name))
        val look = model.destination
        assertEquals(PadResult.Quiet, model.tap(index, Section.Screens.name))
        assertEquals(PadResult.Opened, model.tap(look, Rows.HOME))
        val picker = model.destination
        model.pointAt(picker, 2)
        assertEquals(2, model.previewOption(Rows.HOME))
        assertEquals(true, host.homeIsGrid)
        assertEquals(PadResult.Quiet, model.tap(look, Rows.MOTION))
        assertEquals(PadResult.Closed, model.goBack())
        assertEquals(PadResult.Quiet, model.tap(picker, Rows.HOME, 2))
        assertEquals(true, host.homeIsGrid)
        assertEquals(0, host.writes)
        assertEquals(Rows.HOME, model.focused?.id)
        model.tap(look, Rows.HOME)
        assertEquals(PadResult.Selected, model.tap(model.destination, Rows.HOME, 2))
        assertEquals(false, host.homeIsGrid)
        assertEquals(Rows.HOME, model.focused?.id)
        model.goBack()
        assertEquals(Section.Look, model.shown)
    }

    @Test
    fun `scrolling a list never activates its controls even when rows change underneath it`() {
        enter(Section.Look)
        val look = model.destination
        val list = model.listOf(Section.Look)
        model.pointAt(look, list.items.indexOfFirst { it.id == Rows.NINTENDO_LETTERS })
        assertEquals(Rows.NINTENDO_LETTERS, model.focused?.id)
        host.saved = host.saved.copy(glyphs = GlyphStyle.Xbox)
        assertEquals(PadResult.Quiet, model.tap(look, Rows.NINTENDO_LETTERS))
        model.pointAt(look, list.items.indexOfFirst { it.id == Rows.CUSTOMIZE })
        assertNull(host.visited)
        assertEquals(0, host.writes)
        assertEquals(PadResult.Opened, model.tap(look, Rows.CUSTOMIZE))
        model.onLeave()
        assertEquals(Rows.CUSTOMIZE, model.focused?.id)
    }

    @Test
    fun `returning from a theme keeps the exact list position without sharing a viewport with a picker`() {
        enter(Section.Look, Rows.CUSTOMIZE)
        val look = model.destination
        model.rememberPosition(look, 0, 17)
        press(PadAction.Open)
        model.onLeave()
        assertEquals(Rows.CUSTOMIZE, model.focused?.id)
        assertEquals(0 to 17, model.positionOf(model.destination))
        enter(Section.Look, Rows.BUTTONS)
        press(PadAction.Open)
        assertEquals(0 to 0, model.positionOf(model.destination))
        press(PadAction.Down)
        press(PadAction.Back)
        assertEquals(0 to 17, model.positionOf(model.destination))
        assertEquals(Rows.BUTTONS, model.focused?.id)
        assertEquals(0, host.writes)
    }

    @Test
    fun `live category summaries follow host changes without moving focus`() {
        repeat(Section.Library.ordinal) { press(PadAction.Down) }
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
        assertEquals(listOf(Rows.SECOND, Rows.SWAP, Rows.LAUNCH_SCREEN, Rows.HOME_BUTTON, Rows.PERCENT), ids(Section.Screens))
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
        assertEquals(listOf(Rows.HOME_BUTTON, Rows.ONE_SCREEN, Rows.PERCENT), ids(Section.Screens))
    }

    @Test
    fun `previewing Off shows a combined panel without switching the actual display`() {
        enter(Section.Screens, Rows.SECOND)
        press(PadAction.Open)
        repeat(2) { press(PadAction.Right) }
        assertFalse(model.previewPanels.usesBoth)
        assertTrue(host.panels.usesBoth)
        assertTrue(Rows.DATE in ids(Section.Screens))
        press(PadAction.Back)
        assertEquals(host.panels, model.previewPanels)
        assertEquals(0, host.writes)
    }

    @Test
    fun `idle screen preview and timer return to the saved value on Back`() {
        enter(Section.Look, Rows.REST)
        press(PadAction.Open)
        repeat(2) { press(PadAction.Left) }
        assertEquals(0, model.previewRestMinutes)
        assertEquals(5, host.saved.restAfter)
        press(PadAction.Back)
        assertEquals(5, model.previewRestMinutes)
    }

    @Test
    fun `screen status changes affect only the theme in use even at night`() {
        val night = ThemeRecipe("own-1", "Night", dark = true)
        host.saved = LoftSettings(themes = listOf(night), nightTheme = night.id, isNight = true)
        val day = host.saved.copy(isNight = false).recipe
        enter(Section.Screens, Rows.DATE)
        assertEquals(PadResult.ToggledOff, press(PadAction.Open))
        press(PadAction.Down)
        assertEquals(Rows.PERCENT, model.focused?.id)
        assertEquals(PadResult.ToggledOff, press(PadAction.Open))
        assertEquals(night.clean().copy(showsDate = false, showsPercent = false), host.saved.recipe)
        assertEquals(day, host.saved.copy(isNight = false).recipe)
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
    fun `a page opens over its row and Back closes it`() {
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

    @Test fun `browsing Artwork is local and source and license links need no account`() {
        enter(Section.Art)
        assertEquals(Rows.KEY, model.focused?.id)
        assertFalse(Rows.IIDB_CHECK in ids(Section.Art))
        assertFalse(Rows.IIDB_REMOVE in ids(Section.Art))
        repeat(ids(Section.Art).size) { press(PadAction.Down) }
        assertTrue(host.links.isEmpty() && host.saves.isEmpty() && host.checks.isEmpty())
        enter(Section.Art, Rows.IIDB_SOURCE)
        assertEquals(PadResult.Launched, press(PadAction.Open))
        assertEquals(PadResult.Launched, model.tap(model.destination, Rows.IIDB_LICENSE))
        assertEquals(listOf("https://iidb.iisu.network", "https://creativecommons.org/licenses/by-sa/4.0/"), host.links)
        assertEquals(PadResult.Launched, model.tap(model.destination, Rows.IIDB_GET))
        assertEquals("https://accounts.iisu.network", host.links.last())
        assertTrue(ReaderPage.Credits.passages.any { it.body == R.string.iidb_credit })
        assertTrue(ReaderPage.Privacy.passages.any { it.body == R.string.iidb_privacy })
    }

    @Test fun `SteamGridDB keeps its key page and never promises to turn off iiDB`() {
        enter(Section.Art)
        assertEquals(text(R.string.art_explain), model.focused?.about)
        host.keyState = KeyState(KeyStatus.Saved, true)
        enter(Section.Art, Rows.REMOVE_KEY)
        assertEquals(text(R.string.art_remove_about), model.focused?.about)
        host.iiDbState = KeyState(KeyStatus.Saved, true)
        assertEquals(text(R.string.settings_steam_remove_about), model.focused?.about)
        assertEquals(PadResult.Launched, model.tap(model.destination, Rows.GET_KEY))
        assertEquals(listOf(SteamGridDb.KEY_PAGE), host.links)
    }

    @Test fun `secure entry saves only to its original provider and ignores late confirmation`() {
        host.keyState = KeyState(KeyStatus.Checking, true)
        enter(Section.Art)
        assertEquals(PadResult.Opened, model.tap(model.destination, Rows.IIDB_KEY))
        val first = requireNotNull(model.keyEditor)
        assertEquals(KeyProvider.IiDb, first.provider)
        assertEquals(PadResult.Quiet, model.tap(model.destination, Rows.KEY))
        assertEquals(PadResult.Closed, press(PadAction.Back))
        assertEquals(Rows.IIDB_KEY, model.focused?.id)
        press(PadAction.Open)
        model.saveKey(first, "cancelled draft")
        assertTrue(host.saves.isEmpty())
        model.saveKey(requireNotNull(model.keyEditor), "draft")
        assertFalse(model.editingKey)
        host.keyState = KeyState(KeyStatus.Saved, true)
        enter(Section.Art, Rows.KEY)
        press(PadAction.Open)
        model.saveKey(requireNotNull(model.keyEditor), "other draft")
        assertEquals(listOf(KeyProvider.IiDb, KeyProvider.SteamGridDb), host.saves)
    }

    @Test fun `iiDB status and verification are independent of SteamGridDB`() {
        host.keyState = KeyState(KeyStatus.Verified, true)
        host.iiDbState = KeyState(KeyStatus.Checking, true)
        enter(Section.Art, Rows.IIDB_KEY)
        assertEquals(text(R.string.art_checking), (model.focused as RowItem.Action).value)
        assertNull(model.verb)
        assertEquals(PadResult.Quiet, press(PadAction.Open))
        assertEquals(PadResult.Quiet, model.tap(model.destination, Rows.IIDB_CHECK))
        host.iiDbState = KeyState(KeyStatus.Refused, true)
        assertEquals(text(R.string.iidb_refused_about), model.focused?.about)
        assertEquals(PadResult.Selected, model.tap(model.destination, Rows.IIDB_CHECK))
        assertEquals(Rows.IIDB_KEY, model.focused?.id)
        enter(Section.Art, Rows.CHECK_KEY)
        assertEquals(PadResult.Selected, press(PadAction.Open))
        assertEquals(Rows.KEY, model.focused?.id)
        assertEquals(text(R.string.art_verified), (model.focused as RowItem.Action).value)
        assertEquals(listOf(KeyProvider.IiDb, KeyProvider.SteamGridDb), host.checks)
    }

    @Test fun `iiDB removal defaults to Keep and never removes the SteamGridDB key`() {
        host.keyState = KeyState(KeyStatus.Saved, true)
        host.iiDbState = KeyState(KeyStatus.StorageUnavailable, true)
        enter(Section.Art, Rows.IIDB_REMOVE)
        assertEquals(PadResult.Opened, press(PadAction.Open))
        host.menu!!.list.onPad(PadEvent(PadAction.Open))
        assertFalse(host.removed || host.iiDbRemoved)
        press(PadAction.Open)
        host.menu!!.list.onPad(PadEvent(PadAction.Right))
        host.menu!!.list.onPad(PadEvent(PadAction.Open))
        assertTrue(host.iiDbRemoved)
        assertFalse(host.removed)
        host.iiDbState = KeyState(KeyStatus.Removed)
        assertEquals(Rows.IIDB_KEY, model.focused?.id)
        assertTrue(Rows.REMOVE_KEY in ids(Section.Art))
        assertFalse(Rows.IIDB_REMOVE in ids(Section.Art))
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
    fun `the verb matches what Open does`() {
        assertEquals(R.string.hint_open, model.verb)
        enter(Section.Look, Rows.THEME)
        assertEquals(R.string.hint_open, model.verb)
        enter(Section.Look, Rows.BUTTONS)
        assertEquals(R.string.hint_change, model.verb)
        enter(Section.Screens, Rows.SWAP)
        assertEquals(R.string.settings_verb_swap, model.verb)
    }
}
