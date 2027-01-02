package dev.cordless.loft.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.core.settings.HomeMoves
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.SecondScreen
import dev.cordless.loft.core.settings.keeping
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.shell.Place

enum class Section(@param:StringRes val label: Int, @param:StringRes val about: Int, @param:DrawableRes val icon: Int, val hue: Color) {
    Look(R.string.settings_look, R.string.settings_look_about, R.drawable.ic_palette, BoxHues.Look),
    Feel(R.string.settings_feel, R.string.settings_feel_about, R.drawable.ic_haptics, BoxHues.Love),
    Screens(R.string.settings_screens, R.string.settings_screens_about, R.drawable.ic_monitor, BoxHues.Screen),
    Library(R.string.more_library, R.string.more_library_about, R.drawable.ic_folder, BoxHues.Files),
    Art(R.string.settings_art, R.string.settings_art_about, R.drawable.ic_art, BoxHues.Art),
    About(R.string.settings_about, R.string.settings_about_about, R.drawable.ic_info, BoxHues.Quiet),
}

/** What the stage draws beside the words. */
enum class Preview { Themes, Buttons, Motion, Rest, Level, Pulse, Panels, Folders, Pictures, Home, Hidden, Art, Version, Wordmark, Privacy, Debug, Reset }

/** Where the player is: in the category list, among one section's rows, or in a page of text. */
enum class Level { Sections, Rows, Reading }

/** One buzz of the motor, for the stage to draw. [count] rises so equal buzzes still count as new. */
data class Pulse(val count: Int = 0, val strength: Float = 0f)

@Stable
class SettingsModel(val host: SettingsHost) : PadHandler {
    var level by mutableStateOf(Level.Sections)
        private set
    var section by mutableStateOf(Section.Look)
        private set
    var page by mutableStateOf(ReaderPage.Credits)
        private set
    var pulse by mutableStateOf(Pulse())
        private set

    /**
     * Which way round the screens diagram last came to rest. Swapping rebuilds the stage on the
     * other display, and the new one picks the movement up from here.
     */
    var settledSwap: Float? = null

    internal val categories by derivedStateOf {
        Section.entries.map { section ->
            RowItem.Action(
                section.name, text(section.label), text(section.about), section.icon, hue = section.hue,
                value = when (section) {
                    Section.Look -> host.saved.recipe.title
                    Section.Feel -> if (host.saved.soundsOn) {
                        text(R.string.settings_sound_level, host.saved.soundVolume.coerceIn(0, VOLUME_STEPS))
                    } else text(R.string.settings_quiet)
                    Section.Screens -> text(if (host.panels.usesBoth) R.string.settings_dual else R.string.settings_single)
                    Section.Library -> host.library.folders ?: text(R.string.folders_title)
                    Section.Art -> text(R.string.settings_art_sources)
                    Section.About -> if (host.updateReady) text(R.string.settings_update_ready) else text(host.version)
                },
            ) { open(section) }
        }
    }

    val sections = RowListState { categories }

    // The two displays, hints and input all ask for these rows. Reuse them until a host value
    // they actually read changes, independently of cursor movement and scrolling.
    private val lists = Section.entries.associateWith { section ->
        val rows by derivedStateOf { rowsOf(section) }
        RowListState { rows }
    }
    private val pages = ReaderPage.entries.associateWith { ReadingState() }

    // A theme or update page can dispose the entire Settings renderer. Retain only numbers,
    // never the scrolling Compose object that belonged to one physical display.
    private val positions = mutableMapOf<String, Pair<Int, Int>>()

    internal fun rememberPosition(page: SettingsPage, first: Int, offset: Int) {
        if (page.picker == null) positions[page.key] = first to offset
    }

    internal fun positionOf(page: SettingsPage): Pair<Int, Int> =
        positions[page.key] ?: (page.focus.coerceAtLeast(0) to 0)

    fun listOf(section: Section): RowListState = lists.getValue(section)
    fun readingOf(page: ReaderPage): ReadingState = pages.getValue(page)

    /** The section on show: the focused one while choosing, the open one afterwards. */
    val shown: Section
        get() = if (level == Level.Sections) Section.entries[sections.focus.coerceAtLeast(0)] else section

    val focused: RowItem? get() = if (level == Level.Sections) sections.focused else listOf(section).focused

    /** Only the stage reads the tentative option. The controls and input keep the confirmed value. */
    internal fun previewOption(id: String): Int? {
        if (level != Level.Rows) return null
        val list = listOf(section)
        val row = list.open?.takeIf { it.id == id } ?: return null
        return list.shownOption(row)
    }

    internal val stageRow: RowItem?
        get() {
            val row = focused
            if (row !is RowItem.Choice) return row
            val index = previewOption(row.id) ?: return row
            return row.copy(selected = index, about = text(R.string.settings_preview, row.options[index]))
        }

    internal val previewRestMinutes get() = previewOption(Rows.REST)?.let { RestMinutes[it] } ?: host.saved.restAfter

    internal val previewPanels: Panels
        get() {
            val panels = host.panels
            val option = previewOption(Rows.SECOND) ?: return panels
            if (option == host.saved.secondScreen.ordinal) return panels
            return panels.copy(usesBoth = panels.bottom != null && option != SecondScreen.Off.ordinal)
        }

    /** The colour the stage takes on: that of the part of the settings in focus. */
    val hue: Color get() = focused?.hue ?: BoxHues.Look

    val preview: Preview
        get() = when (focused?.id.takeIf { level != Level.Sections }) {
            Rows.THEME, Rows.CUSTOMIZE -> Preview.Themes
            Rows.MOTION, Rows.OUTLINE, Rows.WEIGHT -> Preview.Motion
            Rows.INTRO -> Preview.Wordmark
            Rows.REST -> Preview.Rest
            Rows.BUTTONS, Rows.NINTENDO_LETTERS -> Preview.Buttons
            Rows.PRIVACY -> Preview.Privacy
            Rows.DEBUG -> Preview.Debug
            Rows.RESET -> Preview.Reset
            Rows.PICTURES -> Preview.Pictures
            Rows.HOME, Rows.HOME_BUTTON -> Preview.Home
            Rows.HIDDEN -> Preview.Hidden
            Rows.STRENGTH, Rows.TEST, Rows.NO_MOTOR -> Preview.Pulse
            Rows.UPDATE, Rows.AUTO_CHECK -> Preview.Version
            else -> when (shown) {
                Section.Look -> Preview.Themes
                Section.Feel -> Preview.Level
                Section.Screens -> Preview.Panels
                Section.Library -> Preview.Folders
                Section.Art -> Preview.Art
                Section.About -> Preview.Wordmark
            }
        }

    /** The verb for the confirm button on the focused row. */
    @get:StringRes
    val verb: Int?
        get() {
            if (editingKey || level == Level.Reading) return null
            if (level == Level.Sections) return R.string.hint_open
            val list = listOf(section)
            if (list.open != null) return R.string.hint_choose
            if (list.held != null) return R.string.hint_done
            return when (val row = focused) {
                is RowItem.Toggle, is RowItem.Choice, is RowItem.Slider -> R.string.hint_change
                is RowItem.Action -> when (row.id) {
                    Rows.TEST -> R.string.settings_verb_test
                    Rows.SWAP -> R.string.settings_verb_swap
                    Rows.RETRY -> R.string.settings_verb_retry
                    Rows.RESET -> R.string.settings_verb_reset
                    Rows.KEY -> if (host.keyState(KeyProvider.SteamGridDb).editable) R.string.hint_open else null
                    Rows.IIDB_KEY -> if (host.keyState(KeyProvider.IiDb).editable) R.string.hint_open else null
                    Rows.CHECK_KEY, Rows.IIDB_CHECK -> R.string.art_check
                    Rows.REMOVE_KEY, Rows.IIDB_REMOVE -> R.string.art_remove
                    Rows.SCAN -> R.string.setup_again
                    Rows.NO_MOTOR, Rows.ONE_SCREEN -> null
                    else -> R.string.hint_open
                }
                else -> null
            }
        }

    @get:StringRes
    val backVerb: Int
        get() = if (level == Level.Rows && listOf(section).isBusy) R.string.hint_close else R.string.hint_back

    // The session identifies a single dialog, even when the same provider is reopened.
    // Only the secure field holds its draft; a late IME event cannot save it to a new session.
    internal class KeyEdit(val provider: KeyProvider)
    internal var keyEditor by mutableStateOf<KeyEdit?>(null)
        private set
    val editingKey get() = keyEditor != null

    var editorCommand: ((PadAction) -> Unit)? = null

    internal fun saveKey(editor: KeyEdit, input: String) {
        if (keyEditor !== editor || input.isBlank()) return
        closeKey()
        host.saveKey(editor.provider, input)
    }

    fun closeKey() {
        keyEditor = null
        editorCommand = null
    }

    // A controller on the other display must not operate the list behind the secure window.
    override fun onPad(event: PadEvent): PadResult {
        // Holding the button that opened a picker must not also confirm the highlighted option.
        if (event.action == PadAction.Open && (event.isRepeat || event.isHold)) return PadResult.Quiet
        if (!editingKey) return navigate(event)
        if (event.action != PadAction.Back) {
            if (!event.isRepeat) editorCommand?.invoke(event.action)
            return PadResult.Quiet
        }
        closeKey()
        return PadResult.Closed
    }

    /** L and R turn the sections from anywhere. */
    internal fun step(by: Int): PadResult {
        val next = Section.entries.getOrNull(shown.ordinal + by) ?: return PadResult.Ignored
        listOf(section).settle()
        sections.focusOn(next.name)
        section = next
        return PadResult.TabChanged
    }

    private fun navigate(event: PadEvent): PadResult = when {
        // The shell owns Start. Its temporary overlay must not settle a picker behind it.
        event.action == PadAction.Menu -> PadResult.Ignored
        level != Level.Reading && !event.isRepeat && event.action == PadAction.PrevTab -> step(-1)
        level != Level.Reading && !event.isRepeat && event.action == PadAction.NextTab -> step(1)
        else -> walk(event)
    }

    private fun walk(event: PadEvent): PadResult = when (level) {
        Level.Sections -> when (event.action) {
            PadAction.Left, PadAction.Right -> PadResult.Edge
            else -> sections.onPad(event)
        }
        Level.Rows -> {
            val list = listOf(section)
            when {
                // Keep the familiar horizontal shortcuts inside a picker. Like Up/Down, they
                // move only its preview; the checked value changes on a fresh Open or a tap.
                list.open != null && event.action == PadAction.Left -> list.onPad(event.copy(action = PadAction.Up))
                list.open != null && event.action == PadAction.Right -> list.onPad(event.copy(action = PadAction.Down))
                list.isBusy -> list.onPad(event)
                event.action == PadAction.Back -> leaveRows()
                event.action == PadAction.Left -> if (event.isRepeat) PadResult.Quiet else leaveRows()
                event.action == PadAction.Right -> PadResult.Edge
                else -> list.onPad(event)
            }
        }
        Level.Reading ->
            if (event.action == PadAction.Back || (event.action == PadAction.Left && !event.isRepeat)) closePage() else readingOf(page).onPad(event)
    }

    fun open(section: Section): PadResult {
        if (level == Level.Rows) listOf(this.section).settle()
        sections.focusOn(section.name)
        this.section = section
        level = Level.Rows
        return PadResult.Opened
    }

    fun goBack(): PadResult = onPad(PadEvent(PadAction.Back))

    /** Called when the player leaves Settings: the next visit starts with the diagram already at rest. */
    fun onLeave() {
        listOf(section).settle()
        closeKey()
        settledSwap = null
    }

    private fun leaveRows(): PadResult {
        listOf(section).settle()
        sections.focusOn(section.name)
        level = Level.Sections
        return PadResult.WentBack
    }

    private fun closePage(): PadResult {
        level = Level.Rows
        return PadResult.WentBack
    }

    private fun read(page: ReaderPage): PadResult {
        this.page = page
        level = Level.Reading
        return PadResult.Opened
    }

    private fun rowsOf(section: Section): List<RowItem> = plainRowsOf(section).map { it.dressed(section.hue) }

    private fun plainRowsOf(section: Section): List<RowItem> = when (section) {
        Section.Look -> lookRows()
        Section.Feel -> soundRows() + vibrationRows()
        Section.Screens -> screenRows() + statusRows()
        Section.Library -> libraryRows()
        Section.Art -> artRows()
        Section.About -> updateRows() + aboutRows()
    }

    private fun lookRows() = listOfNotNull(
        RowItem.Action(
            Rows.THEME, text(R.string.place_themes), text(R.string.settings_theme_about), R.drawable.ic_palette,
            value = host.saved.recipe.title, goesDeeper = true,
        ) { visit(Place.Themes) },
        RowItem.Action(
            Rows.CUSTOMIZE, text(R.string.hint_customize), text(R.string.theme_customize_about, host.saved.recipe.title),
            R.drawable.ic_settings, goesDeeper = true,
        ) {
            host.customizeTheme()
            PadResult.Opened
        },
        RowItem.Choice(
            Rows.BUTTONS, text(R.string.settings_buttons), text(R.string.settings_buttons_about), R.drawable.ic_controller,
            options = listOf(text(R.string.settings_buttons_nintendo), text(R.string.settings_buttons_xbox)),
            selected = host.saved.glyphs.ordinal,
        ) { index -> host.change { it.copy(glyphs = GlyphStyle.entries[index]) } },
        if (host.saved.glyphs != GlyphStyle.Nintendo) null else RowItem.Toggle(
            Rows.NINTENDO_LETTERS, text(R.string.settings_nintendo_letters), text(R.string.settings_nintendo_letters_about),
            R.drawable.ic_controller, isOn = host.saved.nintendoLetters,
        ) { on -> host.change { it.copy(nintendoLetters = on) } },
        RowItem.Toggle(
            "ui hints", text(R.string.ui_hints), text(R.string.ui_hints_about), R.drawable.ic_controller,
            isOn = host.saved.uiHints,
        ) { on -> host.change { it.copy(uiHints = on) } },
        if (host.saved.uiHints) null else RowItem.Toggle(
            "face hints", text(R.string.face_hints), text(R.string.face_hints_about), R.drawable.ic_controller,
            isOn = host.saved.faceHints,
        ) { on -> host.change { it.copy(faceHints = on) } },
        host.homeIsGrid?.let { isGrid ->
            RowItem.Choice(
                Rows.HOME, text(R.string.settings_home), text(R.string.settings_home_about), R.drawable.ic_home,
                options = listOf(text(R.string.settings_home_grid), text(R.string.settings_home_continuous), text(R.string.settings_home_shelves)),
                marks = listOf(OptionMark.Icon(R.drawable.ic_grid), OptionMark.Icon(R.drawable.ic_motion), OptionMark.Icon(R.drawable.ic_shelf)),
                selected = if (isGrid) host.saved.homeMoves.ordinal else 2,
            ) { index ->
                HomeMoves.entries.getOrNull(index)?.let { moves -> host.change { it.copy(homeMoves = moves) } }
                if ((index < 2) != isGrid) host.switchHome()
            }
        },
        RowItem.Toggle(
            Rows.EMPTY_CELLS, text(R.string.empty_cells), text(R.string.empty_cells_about), R.drawable.ic_grid,
            isOn = host.saved.showEmptyCells,
        ) { on -> host.change { it.copy(showEmptyCells = on) } },
        RowItem.Choice(
            Rows.REST, text(R.string.settings_rest), text(R.string.settings_rest_about), R.drawable.ic_clock,
            options = RestMinutes.map { if (it == 0) text(R.string.value_off) else text(R.string.settings_rest_minutes, it) },
            selected = RestMinutes.indexOf(host.saved.restAfter),
        ) { index -> host.change { it.copy(restAfter = RestMinutes[index]) } },
        RowItem.Toggle(
            Rows.OUTLINE, text(R.string.settings_outline), text(R.string.settings_outline_about), R.drawable.ic_palette,
            isOn = host.saved.dynamicOutline,
        ) { on -> host.change { it.copy(dynamicOutline = on) } },
        RowItem.Choice(
            Rows.WEIGHT, text(R.string.ring_weight), text(R.string.ring_about), R.drawable.ic_palette,
            options = listOf(text(R.string.ring_fine), text(R.string.ring_normal), text(R.string.ring_bold)),
            selected = host.saved.outlineWeight.coerceIn(0, 2),
        ) { index -> host.change { it.copy(outlineWeight = index) } },
        RowItem.Toggle(
            Rows.MOTION, text(R.string.settings_motion), text(R.string.settings_motion_about), R.drawable.ic_motion,
            isOn = host.saved.reduceMotion,
        ) { on -> host.change { it.copy(reduceMotion = on) } },
        RowItem.Toggle(
            Rows.INTRO, text(R.string.settings_intro), text(R.string.settings_intro_about), R.drawable.ic_play,
            isOn = host.saved.intro,
        ) { on -> host.change { it.copy(intro = on) } },
    )

    private fun soundRows() = listOf(
        RowItem.Toggle(
            Rows.SOUNDS, text(R.string.settings_sounds), text(R.string.settings_sounds_about),
            if (host.saved.soundsOn) R.drawable.ic_speaker else R.drawable.ic_speaker_off,
            isOn = host.saved.soundsOn,
        ) { on -> host.change { it.copy(soundsOn = on) } },
        RowItem.Slider(
            Rows.VOLUME, text(R.string.settings_volume), text(R.string.settings_volume_about), R.drawable.ic_waveform,
            enabled = host.saved.soundsOn, steps = VOLUME_STEPS, value = host.saved.soundVolume.coerceIn(0, VOLUME_STEPS),
        ) { value -> host.change { it.copy(soundVolume = value) } },
    )

    private fun vibrationRows(): List<RowItem> {
        if (!host.canVibrate) {
            return listOf(
                RowItem.Action(
                    Rows.NO_MOTOR, text(R.string.settings_vibration), text(R.string.settings_no_motor_about),
                    R.drawable.ic_haptics, value = text(R.string.settings_not_available),
                ) { PadResult.Edge },
            )
        }
        val current = host.saved.haptics
        return listOf(
            RowItem.Choice(
                Rows.STRENGTH, text(R.string.settings_strength), text(R.string.settings_strength_about), R.drawable.ic_haptics,
                options = listOf(
                    text(R.string.value_off), text(R.string.settings_strength_light), text(R.string.settings_strength_full),
                ),
                selected = current.ordinal,
            ) { index -> chooseStrength(HapticLevel.entries[index]) },
            RowItem.Action(
                Rows.TEST, text(R.string.settings_test), text(R.string.settings_test_about), R.drawable.ic_play,
                enabled = current != HapticLevel.Off,
            ) {
                feel(current)
                PadResult.Selected
            },
        )
    }

    private fun chooseStrength(level: HapticLevel) {
        host.change { it.copy(haptics = level) }
        if (level != HapticLevel.Off) feel(level)
    }

    /** The click itself comes from the Selected result; Full then adds the ticks that moving makes. */
    private fun feel(level: HapticLevel) {
        beat(CLICK_STRENGTH)
        if (level == HapticLevel.Full) host.playTicks { beat(TICK_STRENGTH) }
    }

    private fun beat(strength: Float) {
        pulse = Pulse(pulse.count + 1, strength)
    }

    /** The one switch that lets Loft answer the Home button. Android asks the player before anything changes. */
    private fun homeButtonRow() = RowItem.Toggle(
        Rows.HOME_BUTTON, text(R.string.settings_home_button), text(R.string.settings_home_button_about), R.drawable.ic_home,
        isOn = host.offersHome,
    ) { on -> host.offerHome(on) }

    private fun screenRows(): List<RowItem> {
        val panels = host.panels
        if (panels.bottom == null) {
            return listOf(
                homeButtonRow(),
                RowItem.Action(
                    Rows.ONE_SCREEN, text(R.string.settings_second), text(R.string.settings_one_screen_about),
                    R.drawable.ic_monitor, value = text(R.string.settings_not_available),
                ) { PadResult.Edge },
            )
        }
        val refused = host.secondScreenRefused && host.saved.secondScreen != SecondScreen.Off
        return buildList {
            add(
                RowItem.Choice(
                    Rows.SECOND, text(R.string.settings_second),
                    text(if (refused) R.string.settings_refused_about else R.string.settings_second_about), R.drawable.ic_monitor,
                    options = listOf(
                        text(R.string.settings_second_auto),
                        text(R.string.settings_second_always),
                        text(R.string.value_off),
                    ),
                    selected = host.saved.secondScreen.ordinal,
                ) { index -> chooseSecondScreen(SecondScreen.entries[index]) },
            )
            if (refused) {
                add(
                    RowItem.Action(
                        Rows.RETRY, text(R.string.settings_retry), text(R.string.settings_retry_about), R.drawable.ic_reset,
                    ) {
                        host.allowSecondScreen()
                        PadResult.Selected
                    },
                )
            }
            add(
                RowItem.Action(
                    Rows.SWAP, text(R.string.settings_swap), text(R.string.settings_swap_about), R.drawable.ic_swap,
                    enabled = panels.usesBoth,
                ) { host.swapScreens() },
            )
            add(
                RowItem.Choice(
                    Rows.LAUNCH_SCREEN, text(R.string.settings_launch_screen), text(R.string.settings_launch_screen_about),
                    R.drawable.ic_play, enabled = panels.usesBoth,
                    options = listOf(
                        text(R.string.launch_screen_ask),
                        text(R.string.home_screen_top),
                        text(R.string.home_screen_bottom),
                    ),
                    selected = host.saved.launchScreen.ordinal,
                ) { index -> host.change { it.copy(launchScreen = LaunchPreference.entries[index]) } },
            )
            add(homeButtonRow())
        }
    }

    /** Share the theme editor's values, including a separately scheduled night theme. */
    private fun statusRows(): List<RowItem> {
        val recipe = host.saved.recipe
        return listOfNotNull(
            // The combined screen always uses the short clock without a date.
            if (!host.panels.usesBoth) null else RowItem.Toggle(
                Rows.DATE, text(R.string.settings_date), text(R.string.settings_date_about), R.drawable.ic_clock,
                isOn = recipe.showsDate,
            ) { on -> host.change { it.keeping(it.recipe.copy(showsDate = on)) } },
            RowItem.Toggle(
                Rows.PERCENT, text(R.string.settings_percent), text(R.string.settings_percent_about), R.drawable.ic_bolt,
                isOn = recipe.showsPercent,
            ) { on -> host.change { it.keeping(it.recipe.copy(showsPercent = on)) } },
        )
    }

    private fun chooseSecondScreen(choice: SecondScreen) {
        // Choosing Auto or Always is also how the player asks Loft to try a screen Android once refused.
        if (choice != SecondScreen.Off) host.allowSecondScreen()
        host.change { it.copy(secondScreen = choice) }
    }

    internal fun editKey(provider: KeyProvider): PadResult {
        if (editingKey || !host.keyState(provider).editable) return PadResult.Quiet
        keyEditor = KeyEdit(provider)
        return PadResult.Opened
    }

    private fun libraryRows() = listOf(
        RowItem.Action(
            Rows.FOLDERS, text(R.string.folders_title), text(R.string.folders_about), R.drawable.ic_folder,
            value = host.library.folders, goesDeeper = true,
        ) { host.openFolders() },
        RowItem.Action(
            Rows.SCAN, text(R.string.setup_again), text(R.string.menu_scan_about), R.drawable.ic_reset,
        ) { host.scanAgain() },
        RowItem.Action(
            Rows.PICTURES, text(R.string.pictures_title), text(R.string.pictures_about), R.drawable.ic_image,
            value = host.library.pictures, goesDeeper = true,
        ) { host.openPictures() },
        RowItem.Action(
            Rows.HIDDEN, text(R.string.menu_hidden_short), text(R.string.menu_hidden_about), R.drawable.ic_eye_off, goesDeeper = true,
        ) { host.openHidden() },
    )

    private fun updateRows() = listOf(
        RowItem.Action(
            Rows.UPDATE, text(if (host.updateReady) R.string.settings_update_ready else R.string.settings_update),
            text(R.string.settings_update_about), R.drawable.ic_download,
            value = text(host.newVersion ?: host.version), goesDeeper = true,
        ) { visit(Place.Update) },
        RowItem.Toggle(
            Rows.AUTO_CHECK, text(R.string.settings_auto_check), text(R.string.settings_auto_check_about), R.drawable.ic_clock,
            isOn = host.saved.checkForUpdates,
        ) { on -> host.change { it.copy(checkForUpdates = on) } },
    )

    private fun aboutRows() = buildList {
        add(
            RowItem.Action(
                Rows.CREDITS, text(R.string.settings_credits), text(R.string.settings_credits_about), R.drawable.ic_list,
                goesDeeper = true,
            ) { read(ReaderPage.Credits) },
        )
        add(
            RowItem.Action(
                Rows.PRIVACY, text(R.string.settings_privacy), text(R.string.settings_privacy_about), R.drawable.ic_shield,
                goesDeeper = true,
            ) { read(ReaderPage.Privacy) },
        )
        add(
            RowItem.Action(
                Rows.RESET, text(R.string.settings_reset), text(R.string.settings_reset_about), R.drawable.ic_reset,
            ) {
                confirmReset()
            },
        )
        if (host.showsDebug) {
            add(
                RowItem.Action(
                    Rows.DEBUG, text(R.string.place_debug), text(R.string.quick_debug_about), R.drawable.ic_bug, goesDeeper = true,
                ) { visit(Place.Debug) },
            )
        }
    }

    private fun visit(place: Place): PadResult {
        host.go(place)
        return PadResult.Opened
    }

    private fun confirmReset(): PadResult {
        host.openMenu(
            MenuSpec(text(R.string.settings_reset_ask)) {
                listOf(
                    // The safe answer comes first, so a stray confirm changes nothing.
                    RowItem.Action(Rows.KEEP, text(R.string.settings_keep), text(R.string.settings_keep_about), R.drawable.ic_check) {
                        host.closeMenu()
                        PadResult.Closed
                    },
                    RowItem.Action(
                        Rows.RESET, text(R.string.settings_reset), text(R.string.settings_reset_about), R.drawable.ic_reset,
                        isDanger = true,
                    ) {
                        host.closeMenu()
                        reset()
                        PadResult.Selected
                    },
                )
            },
        )
        return PadResult.Opened
    }

    private fun reset() {
        host.allowSecondScreen()
        host.change {
            LoftSettings(
                lastUpdateCheck = it.lastUpdateCheck, setupDone = it.setupDone,
                mediaVolume = it.mediaVolume, mediaLimitMb = it.mediaLimitMb,
                // What the player has made is never thrown away with the choices around it.
                themes = it.themes,
            )
        }
    }

    /** Row ids. They double as list keys and as the way the stage knows what to draw. */
    object Rows {
        const val THEME = "theme"
        const val CUSTOMIZE = "customize"
        const val BUTTONS = "buttons"
        const val NINTENDO_LETTERS = "nintendo_letters"
        const val MOTION = "motion"
        const val OUTLINE = "outline"
        const val WEIGHT = "outline weight"
        const val INTRO = "intro"
        const val REST = "rest"
        const val HOME = "home"
        const val HOME_BUTTON = "home_button"
        const val SCAN = "scan"
        const val HIDDEN = "hidden"
        const val EMPTY_CELLS = "empty cells"
        const val SOUNDS = "sounds"
        const val VOLUME = "volume"
        const val STRENGTH = "strength"
        const val TEST = "test"
        const val NO_MOTOR = "no_motor"
        const val SECOND = "second"
        const val SWAP = "swap"
        const val LAUNCH_SCREEN = "launch_screen"
        const val RETRY = "retry"
        const val ONE_SCREEN = "one_screen"
        const val DATE = "status_date"
        const val PERCENT = "status_percent"
        const val FOLDERS = "folders"
        const val PICTURES = "pictures"
        const val KEY = "art_key"
        const val REMOVE_KEY = "art_remove"
        const val CHECK_KEY = "art_check"
        const val GET_KEY = "art_get"
        const val IIDB_KEY = "iidb_key"
        const val IIDB_CHECK = "iidb_check"
        const val IIDB_REMOVE = "iidb_remove"
        const val IIDB_SOURCE = "iidb_source"
        const val IIDB_GET = "iidb_get"
        const val IIDB_LICENSE = "iidb_license"
        const val UPDATE = "update"
        const val AUTO_CHECK = "auto_check"
        const val CREDITS = "credits"
        const val PRIVACY = "privacy"
        const val DEBUG = "debug"
        const val RESET = "reset"
        const val KEEP = "keep"
    }

    companion object {
        private const val VOLUME_STEPS = 10
        private const val CLICK_STRENGTH = 1f
        private const val TICK_STRENGTH = 0.5f
    }
}

/** Companion art and the list cursor share the category colour. */
private fun RowItem.dressed(hue: Color): RowItem = when (this) {
    is RowItem.Action -> copy(hue = hue)
    is RowItem.Toggle -> copy(hue = hue)
    is RowItem.Choice -> copy(hue = hue)
    is RowItem.Slider -> copy(hue = hue)
    is RowItem.Cards, is RowItem.Header, is RowItem.Gap -> this
}
private val RestMinutes = listOf(0, 2, 5, 10)
