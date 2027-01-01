package dev.cordless.loft.ui.screens.settings

import android.os.Debug
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.R
import dev.cordless.loft.core.display.Screens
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
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Motion

enum class Section(@param:StringRes val label: Int, @param:StringRes val about: Int, @param:DrawableRes val icon: Int, val hue: Color) {
    Look(R.string.settings_look, R.string.settings_look_about, R.drawable.ic_palette, BoxHues.Look),
    Feel(R.string.settings_feel, R.string.settings_feel_about, R.drawable.ic_haptics, BoxHues.Love),
    Screens(R.string.settings_screens, R.string.settings_screens_about, R.drawable.ic_monitor, BoxHues.Screen),
    Library(R.string.more_library, R.string.more_library_about, R.drawable.ic_folder, BoxHues.Files),
    Art(R.string.settings_art, R.string.art_about, R.drawable.ic_art, BoxHues.Art),
    About(R.string.settings_about, R.string.settings_about_about, R.drawable.ic_info, BoxHues.Quiet),
}

/** What the stage draws beside the words. */
enum class Preview { Themes, Buttons, Motion, Rest, Level, Pulse, Panels, Folders, Pictures, Home, Hidden, Art, Version, Wordmark, Privacy, Debug, Reset }

/** Where the player is: on the sections at the side, among one section's rows, or in a page of text. */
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

    /** Down the side of the page, always in sight. */
    val sections = RowListState(1) {
        Section.entries.map { section ->
            RowItem.Action(
                section.name, text(section.label), text(section.about), section.icon, hue = section.hue,
                value = if (section == Section.About && host.updateReady) text(R.string.settings_update_ready) else null,
            ) { open(section) }
        }
    }

    /** True where the sections stand in a line above the page, because the screen is too low for them beside it. */
    var isAcross by mutableStateOf(false)

    private val lists = Section.entries.associateWith { section -> RowListState(COLUMNS) { rowsOf(section) } }
    private val pages = ReaderPage.entries.associateWith { ReadingState() }

    fun listOf(section: Section): RowListState = lists.getValue(section)
    fun readingOf(page: ReaderPage): ReadingState = pages.getValue(page)

    /** The section on show: the focused one while choosing, the open one afterwards. */
    val shown: Section
        get() = if (level == Level.Sections) Section.entries[sections.focus.coerceAtLeast(0)] else section

    val focused: RowItem? get() = if (level == Level.Sections) sections.focused else listOf(section).focused

    /** The colour the stage takes on: that of the part of the settings in focus. */
    val hue: Color get() = focused?.hue ?: BoxHues.Look

    fun rowById(id: String?): RowItem? =
        sections.items.firstOrNull { it.id == id } ?: lists.values.firstNotNullOfOrNull { list -> list.items.firstOrNull { it.id == id } }

    val preview: Preview
        get() = when (focused?.id.takeIf { level != Level.Sections }) {
            Rows.THEME -> Preview.Themes
            Rows.MOTION, Rows.OUTLINE -> Preview.Motion
            Rows.INTRO -> Preview.Wordmark
            Rows.REST -> Preview.Rest
            Rows.BUTTONS -> Preview.Buttons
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

    /** The verb for A on the focused row, or null when A does nothing there. */
    @get:StringRes
    val verb: Int?
        get() {
            if (level == Level.Reading) return null
            if (listOf(section).open != null && level == Level.Rows) return R.string.hint_choose
            return when (val row = focused) {
                is RowItem.Toggle, is RowItem.Choice, is RowItem.Slider -> R.string.hint_change
                is RowItem.Action -> when (row.id) {
                    Rows.TEST -> R.string.settings_verb_test
                    Rows.SWAP -> R.string.settings_verb_swap
                    Rows.RETRY -> R.string.settings_verb_retry
                    Rows.RESET -> R.string.settings_verb_reset
                    Rows.NO_MOTOR, Rows.ONE_SCREEN -> null
                    else -> R.string.hint_open
                }
                else -> null
            }
        }

    var editingKey by mutableStateOf(false)
        private set

    var editorCommand: ((PadAction) -> Unit)? = null

    fun closeKey() {
        editingKey = false
        editorCommand = null
    }

    // A controller on the other display must not operate the list behind the secure window.
    override fun onPad(event: PadEvent): PadResult {
        if (!editingKey) return navigate(event)
        if (event.action != PadAction.Back) {
            if (!event.isRepeat) editorCommand?.invoke(event.action)
            return PadResult.Quiet
        }
        closeKey()
        return PadResult.Closed
    }

    /** L and R turn the sections from anywhere. */
    private fun step(by: Int): PadResult {
        val next = Section.entries.getOrNull(shown.ordinal + by) ?: return PadResult.Ignored
        listOf(section).settle()
        sections.focusOn(next.name)
        section = next
        return PadResult.TabChanged
    }

    /** One finger on a section is enough: it opens, and the cursor stays where the player is. */
    fun show(section: Section): PadResult {
        if (level == Level.Reading) closePage()
        return if (section == shown) PadResult.Quiet else step(section.ordinal - shown.ordinal)
    }

    private fun navigate(event: PadEvent): PadResult = when {
        level != Level.Reading && !event.isRepeat && event.action == PadAction.PrevTab -> step(-1)
        level != Level.Reading && !event.isRepeat && event.action == PadAction.NextTab -> step(1)
        else -> walk(event)
    }

    /** Into the page from the sections, and back out of it to them. */
    private val inwards get() = if (isAcross) PadAction.Down else PadAction.Right
    private val outwards get() = if (isAcross) PadAction.Up else PadAction.Left

    private fun walkSections(event: PadEvent): PadResult = when {
        event.action == inwards -> if (event.isRepeat) PadResult.Quiet else open(shown)
        !isAcross -> sections.onPad(event)
        event.action == PadAction.Left -> step(-1).orEdge()
        event.action == PadAction.Right -> step(1).orEdge()
        event.action == PadAction.Up -> PadResult.Edge
        else -> sections.onPad(event)
    }

    private fun PadResult.orEdge() = if (this == PadResult.Ignored) PadResult.Edge else this

    private fun walk(event: PadEvent): PadResult = when (level) {
        Level.Sections -> walkSections(event)
        Level.Rows -> {
            val list = listOf(section)
            val wasBusy = list.isBusy
            if (event.action == PadAction.Back && !wasBusy) {
                leaveRows()
            } else {
                val result = list.onPad(event)
                // Past the first box there are the sections, but not out of open choices or a held slider.
                if (result == PadResult.Edge && event.action == outwards && !wasBusy) {
                    if (event.isRepeat) PadResult.Quiet else leaveRows()
                } else {
                    result
                }
            }
        }
        Level.Reading ->
            if (event.action == PadAction.Back || (event.action == PadAction.Left && !event.isRepeat)) closePage() else readingOf(page).onPad(event)
    }

    fun open(section: Section): PadResult {
        sections.focusOn(section.name)
        this.section = section
        level = Level.Rows
        return PadResult.Opened
    }

    fun goBack(): PadResult = if (level == Level.Reading) closePage() else leaveRows()

    /** Called when the player leaves Settings: the next visit starts with the diagram already at rest. */
    fun onLeave() {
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
        Section.Screens -> screenRows()
        Section.Library -> libraryRows()
        Section.Art -> artRows()
        Section.About -> updateRows() + aboutRows()
    }

    private fun lookRows() = listOfNotNull(
        RowItem.Action(
            Rows.THEME, host.saved.recipe.title, text(R.string.settings_theme_about), R.drawable.ic_palette,
            span = if (isAcross) BoxSpan.Wide else BoxSpan.Big, goesDeeper = true,
            // A low box has no room for a picture, and with one screen the theme is shown right above it.
            art = if (isAcross) null else ({ ThemeInBox(host.saved.recipe) }),
        ) { visit(Place.Themes) },
        RowItem.Toggle(
            "ui hints", text(R.string.ui_hints), text(R.string.ui_hints_about), R.drawable.ic_controller,
            isOn = host.saved.uiHints, span = if (isAcross) BoxSpan.One else BoxSpan.Wide,
        ) { on -> host.change { it.copy(uiHints = on) } },
        if (host.saved.uiHints) null else RowItem.Toggle(
            "face hints", text(R.string.face_hints), text(R.string.face_hints_about), R.drawable.ic_controller,
            isOn = host.saved.faceHints,
        ) { on -> host.change { it.copy(faceHints = on) } },
        RowItem.Choice(
            Rows.BUTTONS, text(R.string.settings_buttons), text(R.string.settings_buttons_about), R.drawable.ic_controller,
            options = listOf(text(R.string.settings_buttons_nintendo), text(R.string.settings_buttons_xbox)),
            selected = host.saved.glyphs.ordinal,
        ) { index -> host.change { it.copy(glyphs = GlyphStyle.entries[index]) } },
        RowItem.Choice(
            Rows.REST, text(R.string.settings_rest), text(R.string.settings_rest_about), R.drawable.ic_clock,
            options = RestMinutes.map { if (it == 0) text(R.string.value_off) else text(R.string.settings_rest_minutes, it) },
            selected = RestMinutes.indexOf(host.saved.restAfter),
        ) { index -> host.change { it.copy(restAfter = RestMinutes[index]) } },
        host.homeIsGrid?.let { isGrid ->
            RowItem.Choice(
                Rows.HOME, text(R.string.settings_home), text(R.string.settings_home_about), R.drawable.ic_home,
                options = listOf(text(R.string.settings_home_grid), text(R.string.settings_home_continuous), text(R.string.settings_home_shelves)),
                marks = listOf(OptionMark.Icon(R.drawable.ic_grid), OptionMark.Icon(R.drawable.ic_motion), OptionMark.Icon(R.drawable.ic_shelf)),
                selected = if (isGrid) host.saved.homeMoves.ordinal else 2, span = BoxSpan.Wide,
            ) { index ->
                HomeMoves.entries.getOrNull(index)?.let { moves -> host.change { it.copy(homeMoves = moves) } }
                if ((index < 2) != isGrid) host.switchHome()
            }
        },
        RowItem.Toggle(
            Rows.OUTLINE, text(R.string.settings_outline), text(R.string.settings_outline_about), R.drawable.ic_palette,
            isOn = host.saved.dynamicOutline,
        ) { on -> host.change { it.copy(dynamicOutline = on) } },
        RowItem.Choice(
            "outline weight", text(R.string.ring_weight), text(R.string.ring_about), R.drawable.ic_palette,
            options = listOf(text(R.string.ring_fine), text(R.string.ring_normal), text(R.string.ring_bold)),
            selected = host.saved.outlineWeight.coerceIn(0, 2),
        ) { index -> host.change { it.copy(outlineWeight = index) } },
        RowItem.Toggle(
            "empty cells", text(R.string.empty_cells), text(R.string.empty_cells_about), R.drawable.ic_grid,
            isOn = host.saved.showEmptyCells,
        ) { on -> host.change { it.copy(showEmptyCells = on) } },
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
            span = BoxSpan.Wide,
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
                selected = current.ordinal, span = BoxSpan.Wide,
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
                    R.drawable.ic_monitor, value = text(R.string.settings_not_available), span = BoxSpan.Wide,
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
                    selected = host.saved.secondScreen.ordinal, span = BoxSpan.Wide,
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
                    selected = host.saved.launchScreen.ordinal, span = BoxSpan.Wide,
                ) { index -> host.change { it.copy(launchScreen = LaunchPreference.entries[index]) } },
            )
            add(homeButtonRow())
        }
    }

    private fun chooseSecondScreen(choice: SecondScreen) {
        // Choosing Auto or Always is also how the player asks Loft to try a screen Android once refused.
        if (choice != SecondScreen.Off) host.allowSecondScreen()
        host.change { it.copy(secondScreen = choice) }
    }

    internal fun editKey(): PadResult {
        editingKey = true
        return PadResult.Opened
    }

    private fun libraryRows() = listOf(
        RowItem.Action(
            Rows.FOLDERS, text(R.string.folders_title), text(R.string.folders_about), R.drawable.ic_folder,
            value = host.library.folders, span = BoxSpan.Wide, goesDeeper = true,
        ) { host.openFolders() },
        RowItem.Action(
            Rows.SCAN, text(R.string.setup_again), text(R.string.menu_scan_about), R.drawable.ic_reset,
        ) { host.scanAgain() },
        RowItem.Action(
            Rows.PICTURES, text(R.string.pictures_title), text(R.string.pictures_about), R.drawable.ic_image,
            value = host.library.pictures, span = BoxSpan.Wide, goesDeeper = true,
        ) { host.openPictures() },
        RowItem.Action(
            Rows.HIDDEN, text(R.string.menu_hidden_short), text(R.string.menu_hidden_about), R.drawable.ic_eye_off, goesDeeper = true,
        ) { host.openHidden() },
    )

    private fun updateRows() = listOf(
        RowItem.Action(
            Rows.UPDATE, text(if (host.updateReady) R.string.settings_update_ready else R.string.settings_update),
            text(R.string.settings_update_about), R.drawable.ic_download,
            value = text(host.newVersion ?: host.version), span = BoxSpan.Wide,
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
                    Rows.DEBUG, text(R.string.place_debug), text(R.string.quick_debug_about), R.drawable.ic_bug, goesDeeper = true, span = BoxSpan(3, 1),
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
                    // The safe answer comes first, so a stray A changes nothing.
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
        const val MOTION = "motion"
        const val OUTLINE = "outline"
        const val INTRO = "intro"
        const val REST = "rest"
        const val HOME = "home"
        const val HOME_BUTTON = "home_button"
        const val SCAN = "scan"
        const val HIDDEN = "hidden"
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
        const val FOLDERS = "folders"
        const val PICTURES = "pictures"
        const val KEY = "art_key"
        const val REMOVE_KEY = "art_remove"
        const val CHECK_KEY = "art_check"
        const val GET_KEY = "art_get"
        const val UPDATE = "update"
        const val AUTO_CHECK = "auto_check"
        const val CREDITS = "credits"
        const val PRIVACY = "privacy"
        const val DEBUG = "debug"
        const val RESET = "reset"
        const val KEEP = "keep"
    }

    companion object {
        /** Every section is composed for this many columns. */
        const val COLUMNS = 3
        private const val VOLUME_STEPS = 10
        private const val CLICK_STRENGTH = 1f
        private const val TICK_STRENGTH = 0.5f
    }
}

/** Every box of a section wears the section's colour. */
private fun RowItem.dressed(hue: Color): RowItem = when (this) {
    is RowItem.Action -> copy(hue = hue)
    is RowItem.Toggle -> copy(hue = hue)
    is RowItem.Choice -> copy(hue = hue)
    is RowItem.Slider -> copy(hue = hue)
    is RowItem.Cards, is RowItem.Header, is RowItem.Gap -> this
}
private val RestMinutes = listOf(0, 2, 5, 10)
