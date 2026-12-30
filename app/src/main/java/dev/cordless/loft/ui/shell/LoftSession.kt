package dev.cordless.loft.ui.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.debug.DebugScreen
import dev.cordless.loft.ui.screens.home.HomeScreen
import dev.cordless.loft.ui.screens.settings.SettingsScreen
import dev.cordless.loft.ui.screens.systems.SystemsScreen
import dev.cordless.loft.ui.screens.update.UpdateScreen

/**
 * The single source of truth for what Loft is showing. Both activities draw it and neither owns it,
 * so moving between screens is a state change and the two displays always change together.
 */
class LoftSession(private val app: AppContainer) {
    private val screens: Map<Place, LoftScreen> = mapOf(
        Place.Home to HomeScreen(app),
        Place.Systems to SystemsScreen(app),
        Place.Settings to SettingsScreen(app),
        Place.Debug to DebugScreen(app),
        Place.Update to UpdateScreen(app),
    )

    var place by mutableStateOf(Place.Home)
        private set

    /** -1 or 1: which way the last change went, so content slides the same way. */
    var slide by mutableIntStateOf(1)
        private set

    var dockFocused by mutableStateOf(false)
        private set

    var menu by mutableStateOf<MenuSpec?>(null)
        private set
    var menuClosing by mutableStateOf(false)
        private set
    val menuOpen get() = menu != null && !menuClosing

    /** Rises with each press of A; focused items answer with a small dip. */
    var presses by mutableIntStateOf(0)
        private set

    private var cameFrom by mutableStateOf<Place?>(null)

    /** The dock item that is lit: this place, or the one it was opened from. */
    val dockPlace: Place get() = if (place.inDock) place else cameFrom ?: Place.Home
    private var lastResult = PadResult.Quiet

    /** Set by the activity host: where the dock sits decides which way leads to it. */
    var dockIsAbove = true

    val screen: LoftScreen get() = screens.getValue(place)
    fun screenAt(place: Place): LoftScreen = screens.getValue(place)

    fun onPad(event: PadEvent) {
        if (event.action == PadAction.Open && !event.isRepeat) presses++
        val result = handle(event)
        // Holding a direction against the end of a list bumps once, not on every repeat.
        val isSameBump = result == PadResult.Edge && event.isRepeat && lastResult == PadResult.Edge
        lastResult = result
        if (!isSameBump) app.feedback.play(result)
    }

    /** For touch: runs the same feedback a button press would. */
    fun finish(result: PadResult) = app.feedback.play(result)

    private fun handle(event: PadEvent): PadResult {
        if (event.action == PadAction.Swap) return if (event.isRepeat) PadResult.Quiet else swap()
        menu?.takeIf { menuOpen }?.let { return handleMenu(it, event) }
        if (dockFocused) return handleDock(event)

        val result = screen.onPad(event)
        if (result == PadResult.Edge && event.action == towardsDock && !event.isRepeat) {
            dockFocused = true
            return PadResult.Moved
        }
        if (result != PadResult.Ignored) return result
        return when (event.action) {
            PadAction.Menu -> { openQuickMenu(); PadResult.Opened }
            PadAction.PrevTab -> stepPlace(-1)
            PadAction.NextTab -> stepPlace(1)
            PadAction.Back -> back()
            else -> PadResult.Quiet
        }
    }

    private val towardsDock get() = if (dockIsAbove) PadAction.Up else PadAction.Down
    private val awayFromDock get() = if (dockIsAbove) PadAction.Down else PadAction.Up

    private fun handleMenu(spec: MenuSpec, event: PadEvent): PadResult {
        val result = spec.list.onPad(event)
        if (result != PadResult.Ignored) return result
        return when (event.action) {
            PadAction.Back, PadAction.Menu -> { closeMenu(); PadResult.Closed }
            else -> PadResult.Quiet
        }
    }

    private fun handleDock(event: PadEvent): PadResult = when (event.action) {
        PadAction.Left, PadAction.PrevTab -> stepPlace(-1)
        PadAction.Right, PadAction.NextTab -> stepPlace(1)
        awayFromDock, PadAction.Open, PadAction.Back -> { dockFocused = false; PadResult.Moved }
        PadAction.Menu -> { openQuickMenu(); PadResult.Opened }
        towardsDock -> PadResult.Edge
        else -> PadResult.Quiet
    }

    private fun stepPlace(by: Int): PadResult {
        val here = Place.dock.indexOf(dockPlace)
        val next = Place.dock.getOrNull(here + by) ?: return PadResult.Edge
        show(next)
        return PadResult.TabChanged
    }

    private fun back(): PadResult {
        val target = cameFrom ?: Place.Home
        if (place == Place.Home) return PadResult.Edge
        show(target)
        return PadResult.WentBack
    }

    /** Opens a place. Ones outside the dock remember where they were opened from. */
    fun go(target: Place) {
        if (target == place) return
        val from = place
        show(target)
        if (!target.inDock) cameFrom = if (from.inDock) from else cameFrom
        dockFocused = false
    }

    fun onDockTap(target: Place) {
        if (target == place) return
        show(target)
        finish(PadResult.TabChanged)
    }

    private fun show(target: Place) {
        slide = if (target.ordinal >= place.ordinal) 1 else -1
        screen.onLeave()
        if (target.inDock) cameFrom = null
        place = target
        screen.onEnter()
    }

    fun openMenu(spec: MenuSpec) {
        menuClosing = false
        menu = spec
    }

    fun closeMenu() {
        val open = menu?.takeIf { menuOpen } ?: return
        menuClosing = true
        open.onClosed()
    }

    fun onMenuGone() {
        if (menuClosing) {
            menu = null
            menuClosing = false
        }
    }

    fun swap(): PadResult {
        if (!app.roles.isDual) return PadResult.Quiet
        app.settings.update { it.copy(screensSwapped = !it.screensSwapped) }
        return PadResult.Swapped
    }

    fun openQuickMenu() = openMenu(
        MenuSpec(text(R.string.quick_menu)) {
            val settings = app.settings.value
            buildList {
                if (app.updater.updateReady) {
                    add(
                        RowItem.Action(
                            "update", text(R.string.update_title), text(R.string.update_about), R.drawable.ic_update,
                            goesDeeper = true,
                        ) { openFromMenu(Place.Update) },
                    )
                }
                add(
                    RowItem.Action(
                        "settings", text(R.string.place_settings), text(R.string.quick_settings_about),
                        R.drawable.ic_settings, goesDeeper = true,
                    ) { openFromMenu(Place.Settings) },
                )
                add(
                    RowItem.Toggle(
                        "sounds", text(R.string.quick_sounds), text(R.string.quick_sounds_about),
                        if (settings.soundsOn) R.drawable.ic_speaker else R.drawable.ic_speaker_off,
                        isOn = settings.soundsOn,
                    ) { on -> app.settings.update { it.copy(soundsOn = on) } },
                )
                if (app.roles.isDual) {
                    add(
                        RowItem.Action("swap", text(R.string.quick_swap), text(R.string.quick_swap_about), R.drawable.ic_swap) {
                            closeMenu()
                            swap()
                        },
                    )
                }
                if (BuildConfig.DEV_TOOLS) {
                    add(
                        RowItem.Action(
                            "debug", text(R.string.place_debug), text(R.string.quick_debug_about), R.drawable.ic_bug,
                            goesDeeper = true,
                        ) { openFromMenu(Place.Debug) },
                    )
                }
            }
        },
    )

    private fun openFromMenu(target: Place): PadResult {
        closeMenu()
        go(target)
        return PadResult.Opened
    }
}
