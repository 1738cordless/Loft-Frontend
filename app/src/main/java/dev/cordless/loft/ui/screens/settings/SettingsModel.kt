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
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.SecondScreen
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Motion

enum class Section(@param:StringRes val label: Int, @param:StringRes val about: Int, @param:DrawableRes val icon: Int, val hue: Color) {
    Look(R.string.settings_look, R.string.settings_look_about, R.drawable.ic_palette, BoxHues.Look),
    Sound(R.string.settings_sound, R.string.settings_sound_about, R.drawable.ic_speaker, BoxHues.Facts),
    Vibration(R.string.settings_vibration, R.string.settings_vibration_about, R.drawable.ic_haptics, BoxHues.Love),
    Screens(R.string.settings_screens, R.string.settings_screens_about, R.drawable.ic_monitor, BoxHues.Screen),
    Library(R.string.more_library, R.string.more_library_about, R.drawable.ic_folder, BoxHues.Files),
    Art(R.string.art_settings, R.string.art_about, R.drawable.ic_art, BoxHues.Art),
    Updates(R.string.settings_updates, R.string.settings_updates_about, R.drawable.ic_update, BoxHues.Play),
    About(R.string.settings_about, R.string.settings_about_about, R.drawable.ic_info, BoxHues.Quiet),
}

/** What the stage draws beside the words. */
enum class Preview { Themes, Buttons, Motion, Rest, Level, Pulse, Panels, Folders, Pictures, Art, Version, Wordmark, Privacy, Debug, Reset }

/** How deep the player is: the list of sections, one section's rows, or a page of text. */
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

    val sections = RowListState(COLUMNS) {
        Section.entries.map { section ->
            RowItem.Action(
                section.name, text(section.label), text(section.about), section.icon, hue = section.hue,
                span = if (section == Section.Look) BoxSpan.Big else BoxSpan.One,
                value = if (section == Section.Updates && host.updateReady) text(R.string.settings_update_ready) else null,
            ) { open(section) }
        }
    }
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
            Rows.MOTION -> Preview.Motion
            Rows.INTRO -> Preview.Wordmark
            Rows.REST -> Preview.Rest
            Rows.BUTTONS -> Preview.Buttons
            Rows.VERSION -> Preview.Version
            Rows.PRIVACY -> Preview.Privacy
            Rows.DEBUG -> Preview.Debug
            Rows.RESET -> Preview.Reset
            Rows.PICTURES -> Preview.Pictures
            else -> when (shown) {
                Section.Look -> Preview.Themes
                Section.Sound -> Preview.Level
                Section.Vibration -> Preview.Pulse
                Section.Screens -> Preview.Panels
                Section.Library -> Preview.Folders
                Section.Art -> Preview.Art
                Section.Updates -> Preview.Version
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

    private fun navigate(event: PadEvent): PadResult = when (level) {
        Level.Sections -> sections.onPad(event)
        Level.Rows -> {
            val list = listOf(section)
            val wasBusy = list.isBusy
            if (event.action == PadAction.Back && !wasBusy) {
                leaveRows()
            } else {
                val result = list.onPad(event)
                // Left past the first box leads back to the sections, but not out of open choices or a held slider.
                if (result == PadResult.Edge && event.action == PadAction.Left && !wasBusy) {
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
        Section.Sound -> soundRows()
        Section.Vibration -> vibrationRows()
        Section.Screens -> screenRows()
        Section.Library -> libraryRows()
        Section.Art -> artRows()
        Section.Updates -> updateRows()
        Section.About -> aboutRows()
    }

    private fun lookRows() = listOf(
        RowItem.Action(
            Rows.THEME, text(R.string.place_themes), text(R.string.settings_theme_about), R.drawable.ic_palette,
            value = host.saved.recipe.title, span = BoxSpan.Big, goesDeeper = true,
        ) { visit(Place.Themes) },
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
            isOn = host.saved.soundsOn, span = BoxSpan.Big,
        ) { on -> host.change { it.copy(soundsOn = on) } },
        RowItem.Slider(
            Rows.VOLUME, text(R.string.settings_volume), text(R.string.settings_volume_about), R.drawable.ic_waveform,
            enabled = host.saved.soundsOn, steps = VOLUME_STEPS, value = host.saved.soundVolume.coerceIn(0, VOLUME_STEPS),
            span = BoxSpan.Big,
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
                selected = current.ordinal, span = BoxSpan.Big,
            ) { index -> chooseStrength(HapticLevel.entries[index]) },
            RowItem.Action(
                Rows.TEST, text(R.string.settings_test), text(R.string.settings_test_about), R.drawable.ic_play,
                enabled = current != HapticLevel.Off, span = BoxSpan.Big,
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

    private fun screenRows(): List<RowItem> {
        val panels = host.panels
        if (panels.bottom == null) {
            return listOf(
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
                    selected = host.saved.secondScreen.ordinal, span = BoxSpan.Big,
                ) { index -> chooseSecondScreen(SecondScreen.entries[index]) },
            )
            add(
                RowItem.Action(
                    Rows.SWAP, text(R.string.settings_swap), text(R.string.settings_swap_about), R.drawable.ic_swap,
                    enabled = panels.usesBoth, span = BoxSpan.Wide,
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
            value = host.library.folders, span = BoxSpan.Big, goesDeeper = true,
        ) { host.openFolders() },
        RowItem.Action(
            Rows.PICTURES, text(R.string.pictures_title), text(R.string.pictures_about), R.drawable.ic_image,
            value = host.library.pictures, span = BoxSpan.Big, goesDeeper = true,
        ) { host.openPictures() },
    )

    private fun updateRows() = listOf(
        RowItem.Action(
            Rows.UPDATE, text(if (host.updateReady) R.string.settings_update_ready else R.string.settings_update),
            text(R.string.settings_update_about), R.drawable.ic_download,
            value = text(host.newVersion ?: host.version), span = BoxSpan.Big,
        ) { visit(Place.Update) },
        RowItem.Toggle(
            Rows.AUTO_CHECK, text(R.string.settings_auto_check), text(R.string.settings_auto_check_about), R.drawable.ic_clock,
            isOn = host.saved.checkForUpdates, span = BoxSpan.Big,
        ) { on -> host.change { it.copy(checkForUpdates = on) } },
    )

    private fun aboutRows() = buildList {
        add(
            RowItem.Action(
                Rows.VERSION, text(R.string.settings_version), text(R.string.settings_version_about), R.drawable.ic_info,
                value = text(host.version), span = BoxSpan.Big,
            ) { visit(Place.Update) },
        )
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
        if (host.showsDebug) {
            add(
                RowItem.Action(
                    Rows.DEBUG, text(R.string.place_debug), text(R.string.quick_debug_about), R.drawable.ic_bug, goesDeeper = true,
                ) { visit(Place.Debug) },
            )
        }
        add(
            RowItem.Action(
                Rows.RESET, text(R.string.settings_reset), text(R.string.settings_reset_about), R.drawable.ic_reset,
                span = if (host.showsDebug) BoxSpan.One else BoxSpan.Wide,
            ) {
                confirmReset()
            },
        )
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
        const val BUTTONS = "buttons"
        const val MOTION = "motion"
        const val INTRO = "intro"
        const val REST = "rest"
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
        const val VERSION = "version"
        const val CREDITS = "credits"
        const val PRIVACY = "privacy"
        const val DEBUG = "debug"
        const val RESET = "reset"
        const val KEEP = "keep"
    }

    companion object {
        /** Settings is composed for this many columns on every screen. */
        const val COLUMNS = 4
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
