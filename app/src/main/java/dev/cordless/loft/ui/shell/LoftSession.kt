package dev.cordless.loft.ui.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.HeroFace
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.androidapps.AndroidScreen
import dev.cordless.loft.ui.screens.debug.DebugScreen
import dev.cordless.loft.ui.screens.home.HomeScreen
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.search.SearchPage
import dev.cordless.loft.ui.screens.settings.SettingsScreen
import dev.cordless.loft.ui.screens.setup.SetupScreen
import dev.cordless.loft.ui.screens.systems.ArtworkPages
import dev.cordless.loft.ui.screens.systems.GroupPages
import dev.cordless.loft.ui.screens.systems.SystemsScreen
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.screens.systems.step
import dev.cordless.loft.ui.screens.themes.ThemesScreen
import dev.cordless.loft.ui.screens.update.UpdateScreen
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.SystemHues
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The bar with the places stays for L and R alone. Whatever else is pressed wants the page under it. */
internal fun keepsDock(action: PadAction) = action == PadAction.PrevTab || action == PadAction.NextTab

/**
 * The single source of truth for what Loft is showing. Both activities draw it and neither owns it,
 * so moving between screens is a state change and the two displays always change together.
 */
class LoftSession(private val app: AppContainer) {
    internal val artwork by lazy { ArtworkPages(app) }
    internal val groups by lazy { GroupPages(app) }
    private val search by lazy { SearchPage(app) }
    private val home = HomeScreen(app)
    private val systems = SystemsScreen(app)
    private val themes = ThemesScreen(app)
    private val screens: Map<Place, LoftScreen> = mapOf(
        Place.Home to home,
        Place.Systems to systems,
        Place.Android to AndroidScreen(app),
        Place.Setup to SetupScreen(app),
        Place.Settings to SettingsScreen(app),
        Place.Themes to themes,
        Place.Debug to DebugScreen(app),
        Place.Update to UpdateScreen(app),
    )

    var place by mutableStateOf(Place.Home)
        private set

    /** -1 or 1: which way the last change went, so content slides the same way. */
    var slide by mutableIntStateOf(1)
        private set

    /** The bar with the places. It comes up for L and R and goes away by itself. */
    var dockShown by mutableStateOf(false)
        private set
    private var dockLeaves: Job? = null

    var menu by mutableStateOf<MenuSpec?>(null)
        private set
    var menuClosing by mutableStateOf(false)
        private set
    val menuOpen get() = menu != null && !menuClosing
    val quickOpen get() = menu?.prefersBottom == true
    private val quickApps by lazy { AndroidScreen(app) }

    internal fun openQuickApps(): PadResult {
        if (app.windows.quickDisplay(app.roles, app.settings.value.screensSwapped) == null) return PadResult.Quiet
        openMenu(quickApps.quickMenu())
        return PadResult.Opened
    }

    /** Rises with each press of Open; focused items answer with a small dip. */
    var presses by mutableIntStateOf(0)
        private set

    private var returnPath by mutableStateOf(emptyList<Place>())

    /** The place in the bar: this one, or the one it was opened from. */
    val dockPlace: Place get() = if (place.inDock) place else returnPath.firstOrNull() ?: Place.Home
    private var lastResult = PadResult.Quiet

    val screen: LoftScreen get() = screens.getValue(place)
    fun screenAt(place: Place): LoftScreen = screens.getValue(place)

    /** Straight to the page where the theme in use is changed. */
    fun customizeTheme() {
        themes.customize()
        go(Place.Themes)
    }

    fun onPad(event: PadEvent) {
        if (!app.intro.isOver) return app.intro.skip()
        if (app.attention.touched()) return
        if (event.action == PadAction.Open && !event.isRepeat) presses++
        val result = handle(event)
        // Holding a direction against the end of a list bumps once, not on every repeat.
        val isSameBump = result == PadResult.Edge && event.isRepeat && lastResult == PadResult.Edge
        lastResult = result
        if (!isSameBump) app.feedback.play(result)
    }

    /** For touch: runs the same feedback a button press would. */
    fun finish(result: PadResult) = app.feedback.play(result)

    fun showDock() {
        dockShown = true
        dockLeaves?.cancel()
        dockLeaves = app.main.launch {
            delay(Motion.DOCK_STAYS)
            dockShown = false
        }
    }

    fun hideDock() {
        dockLeaves?.cancel()
        dockShown = false
    }

    private fun handle(event: PadEvent): PadResult {
        if (routed(event.action, menuOpen, app.roles.isDual) == PadAction.Swap) return if (event.isRepeat) PadResult.Quiet else swap()
        menu?.takeIf { menuOpen }?.let { return handleMenu(it, event) }
        if (!keepsDock(event.action)) hideDock()

        val result = screen.onPad(event)
        if (place == Place.Setup && result == PadResult.Ignored && event.action != PadAction.Menu) return PadResult.Quiet
        if (result != PadResult.Ignored) return result
        return when (event.action) {
            PadAction.Menu -> { openStartMenu(); PadResult.Opened }
            PadAction.Sort -> openDetails()
            PadAction.PrevTab -> stepPlace(-1)
            PadAction.NextTab -> stepPlace(1)
            PadAction.Back -> back()
            else -> PadResult.Quiet
        }
    }

    private fun handleMenu(spec: MenuSpec, event: PadEvent): PadResult {
        if (offersSettings && spec.onInput == null) spec.railAction(event, ::settingsFromMenu)?.let { return it }
        val result = spec.onInput?.invoke(event) ?: spec.list.onPad(event)
        if (result != PadResult.Ignored) return result
        return when (event.action) {
            PadAction.Back, PadAction.Menu, PadAction.Sort -> { closeMenu(); PadResult.Closed }
            PadAction.PrevTab -> spec.turn(-1)
            PadAction.NextTab -> spec.turn(1)
            PadAction.PrevPage -> spec.skip(-1)
            PadAction.NextPage -> spec.skip(1)
            PadAction.Favourite -> if (offersSettings && !spec.list.isBusy && !event.isRepeat) settingsFromMenu() else PadResult.Quiet
            else -> PadResult.Quiet
        }
    }

    /** Every page that opens over a place leads to Settings in one press, except where that is where the player is. */
    val offersSettings: Boolean get() = place != Place.Settings && place != Place.Setup

    /** Straight there, whatever pages lie under the one on show. */
    fun settingsFromMenu(): PadResult {
        dismissPages()
        go(Place.Settings)
        return PadResult.Opened
    }

    /** The way into Loft's own settings, glazed so nobody has to look for it. After [before] other boxes it ends their line. */
    private fun settingsRow(before: Int): List<RowItem> = if (!offersSettings) emptyList() else listOf(
        RowItem.Action(
            "settings", text(R.string.place_settings), text(R.string.quick_settings_about), R.drawable.ic_settings, isFeature = true, hue = BoxHues.Files,
            span = if (before % BOXES_IN_LINE == 0) BoxSpan.Wide else BoxSpan.One,
        ) { settingsFromMenu() },
    )

    private fun stepPlace(by: Int): PadResult {
        if (!place.inDock) return PadResult.Edge
        showDock()
        show(place.beside(by) ?: return PadResult.Edge)
        return PadResult.TabChanged
    }

    private fun back(): PadResult {
        val target = returnPath.lastOrNull() ?: Place.Home
        if (place == Place.Home) return PadResult.Edge
        show(target)
        return PadResult.WentBack
    }

    /** Opens a place. Ones outside the dock remember where they were opened from. */
    internal fun playGame(id: String, screen: LaunchPreference? = null) = systems.playGame(id, screen)
    internal fun showGame(id: String) = systems.showGame(id)
    internal fun pinGame(id: String) = home.pinGame(id)
    internal fun pinApp(ref: AppRef, screen: LaunchPreference?) = home.pinApp(ref, screen)

    internal fun openArtSettings() {
        dismissPages()
        go(Place.Settings)
        (screens.getValue(Place.Settings) as SettingsScreen).openArt()
    }

    fun go(target: Place) {
        if (target == place) return
        show(target)
        hideDock()
    }

    fun onDockTap(target: Place) {
        showDock()
        if (target == place) return
        show(target)
        finish(PadResult.TabChanged)
    }

    private fun show(target: Place) {
        slide = if (target.ordinal >= place.ordinal) 1 else -1
        screen.onLeave()
        returnPath = returnPath.opening(place, target)
        place = target
        screen.onEnter()
    }

    fun openMenu(spec: MenuSpec) {
        hideDock()
        spec.thaw()
        menuClosing = false
        menu = spec
    }

    fun closeMenu() {
        val open = menu?.takeIf { menuOpen } ?: return
        dismissPages()
        open.onClosed()
    }

    /** Finish a command without following the Back path into an ancestor page. */
    fun dismissPages() {
        val open = menu?.takeIf { menuOpen } ?: return
        open.freeze()
        menuClosing = true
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

    /** What the buttons do now, for whichever layer has them. */
    val hints: List<Hint> get() = menu?.takeIf { menuOpen }?.let(::sheetHints) ?: screen.hints.let { own ->
        if (!app.roles.isDual || own.isEmpty() || own.any { it.button == PadButton.X }) own
        else if (place == Place.Systems && own.size > 3) own
        else own.take(3) + Hint(PadButton.X, text(R.string.quick_swap)) { app.focus.press(PadAction.Swap) }
    }

    private fun sheetHints(spec: MenuSpec): List<Hint> = spec.hints?.invoke() ?: buildList {
        val list = spec.list
        val verb = when {
            list.open != null -> R.string.hint_choose
            list.held != null -> R.string.hint_done
            list.focused == null || list.focused is RowItem.Action || list.focused is RowItem.Cards -> R.string.hint_select
            else -> R.string.hint_change
        }
        // A page that is only read has nothing to press.
        if (list.focused != null || spec.actsOnOpen) add(Hint(PadButton.A, text(verb)) { app.focus.press(PadAction.Open) })
        add(Hint(PadButton.B, text(if (list.isBusy) R.string.hint_back else R.string.hint_close)) { app.focus.press(PadAction.Back) })
        if (offersSettings && !list.isBusy) add(Hint(PadButton.X, text(R.string.place_settings)) { app.focus.press(PadAction.Favourite) })
        if (spec.step != null && !list.isBusy) {
            val next = if (spec.hasTabs) PadButton.R2 to PadAction.NextPage else PadButton.R1 to PadAction.NextTab
            add(Hint(next.first, text(R.string.hint_next)) { app.focus.press(next.second) })
        }
    }

    /** Select: everything that can be changed about what has focus. */
    fun openDetails(): PadResult {
        openMenu(screen.details() ?: return PadResult.Quiet)
        return PadResult.Opened
    }

    /** Start: what has focus and what can be done with it, then Loft itself. */
    fun openStartMenu() = openMenu(MenuSpec(::startFace) {
        val subject = screen.subjectRows()
        // What stands on the card of its own is not in the line.
        val beside = subject.takeWhile { it !is RowItem.Header }.sumOf { if (it is RowItem.Action && it.isFeature) 0 else it.span?.cols ?: 1 }
        val tabbed = subject.any { it is RowItem.Header && it.isTab }
        val shortcuts = tabbed && (place == Place.Home || place == Place.Android)
        startRows(
            subject,
            if (tabbed) emptyList() else settingsRow(beside),
            loftRows(isTight = subject.any { it is RowItem.Header }, shortcuts = shortcuts),
            if (tabbed) null else screen.subject()?.let(::heroOf),
        )
    })

    /** The card on top of the page. Its picture and words are those of the page itself. */
    private fun heroOf(face: SheetFace) = HeroFace(face.title, face.kicker, face.banner) { size ->
        face.art?.invoke(size) ?: IconPlate(place.icon, SystemHues[0], size)
    }

    private fun startFace(): SheetFace = screen.subject() ?: SheetFace(
        text(place.label), text(R.string.app_name), SystemHues[0],
        art = { size -> IconPlate(place.icon, SystemHues[0], size) },
    )

    /** Loft itself: everything that is wanted often, in low pieces under what has focus. With tabs beside the page the rest is on them. */
    private fun loftRows(isTight: Boolean, shortcuts: Boolean): List<RowItem> = buildList {
        val settings = app.settings.value
        val hasGames = app.library.index.value?.games?.isNotEmpty() == true
        val primary = if (shortcuts) BoxSpan.One else BoxSpan.Pill
        fun leadsTo(open: (back: () -> Unit) -> Unit): PadResult {
            val parent = menu
            open { parent?.let(::openMenu) }
            return PadResult.Opened
        }
        if (app.updater.updateReady) {
            add(
                RowItem.Action(
                    "update", text(R.string.update_title), text(R.string.update_about), R.drawable.ic_update, isFeature = true, hue = BoxHues.Play, span = BoxSpan.Pill,
                ) { openFromMenu(Place.Update) },
            )
        }
        if (hasGames) {
            add(RowItem.Action("search", text(R.string.search), text(R.string.search_about), R.drawable.ic_search, hue = BoxHues.Screen, span = primary) {
                leadsTo { back -> search.open { back() } }
            })
        }
        if (place != Place.Themes) {
            add(RowItem.Action("theme", text(R.string.place_themes), text(R.string.settings_theme_about), R.drawable.ic_palette, hue = BoxHues.Look, span = primary) { openFromMenu(Place.Themes) })
        }
        if (shortcuts) {
            if (hasGames) add(app.extras.groupsRow())
            add(app.extras.foldersRow())
        }
        add(
            RowItem.Toggle(
                "sounds", text(R.string.quick_sounds), text(R.string.quick_sounds_about),
                if (settings.soundsOn) R.drawable.ic_speaker else R.drawable.ic_speaker_off,
                isOn = settings.soundsOn, hue = BoxHues.Facts, span = BoxSpan.Pill,
            ) { on -> app.settings.update { it.copy(soundsOn = on) } },
        )
        if (app.roles.isDual) {
            add(
                RowItem.Action("swap", text(R.string.menu_swap), text(R.string.quick_swap_about), R.drawable.ic_swap, hue = BoxHues.Screen, span = BoxSpan.Pill) {
                    closeMenu()
                    swap()
                },
            )
        }
        if (hasGames && (!isTight || shortcuts)) {
            if (!shortcuts) add(app.extras.groupsRow().copy(span = BoxSpan.Pill))
            add(app.extras.playTimeRow().copy(span = BoxSpan.Pill))
        }
        if (hasGames) {
            add(app.extras.surpriseRow().copy(span = BoxSpan.Pill))
        }
    }

    private fun openFromMenu(target: Place): PadResult {
        closeMenu()
        go(target)
        return PadResult.Opened
    }
}

/** Boxes side by side on a page without tabs, on the lower screen of a handheld. */
private const val BOXES_IN_LINE = 4

/**
 * Start in one page: what has focus on a card of its own, what else can be done with it, the way to the
 * [settings], then Loft itself. A screen that has more to offer than fits brings tabs of its own, and they
 * follow the first page. One that starts with a tab has a page of its own there, and Loft comes last.
 */
internal fun startRows(subject: List<RowItem>, settings: List<RowItem>, loft: List<RowItem>, hero: HeroFace? = null): List<RowItem> {
    val main = subject.firstOrNull { it is RowItem.Action && it.isFeature }
    val own = subject.map { row -> if (row !== main || hero == null) row else (row as RowItem.Action).copy(hero = hero, span = BoxSpan.Hero) }
    val tabs = own.indexOfFirst { it is RowItem.Header && it.isTab }
    val name = RowItem.Header("tab loft", text(R.string.menu_tab_loft), R.drawable.ic_home, isTab = true)
    return when {
        tabs < 0 -> own + settings + loft
        tabs == 0 -> subject.take(1) + settings + subject.drop(1) + name + loft
        else -> listOf(name) + own.take(tabs) + settings + loft + own.drop(tabs)
    }
}
