package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppLauncher
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.picker.PickerActions
import dev.cordless.loft.ui.screens.home.picker.PickerSection
import dev.cordless.loft.ui.screens.home.picker.PickerState
import dev.cordless.loft.ui.screens.home.picker.PickerView
import dev.cordless.loft.ui.screens.home.shelves.ADD_TILE
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeState
import dev.cordless.loft.ui.screens.home.shelves.ShelfActions
import dev.cordless.loft.ui.screens.home.shelves.ShelfName
import dev.cordless.loft.ui.screens.home.shelves.ShelvesView
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.repaired
import dev.cordless.loft.ui.screens.home.shelves.withNewTile
import dev.cordless.loft.ui.screens.home.shelves.withTile
import dev.cordless.loft.ui.screens.home.shelves.withoutTile
import dev.cordless.loft.ui.screens.home.widgets.AppWidget
import dev.cordless.loft.ui.screens.home.widgets.ClockWidget
import dev.cordless.loft.ui.screens.home.widgets.ContinueWidget
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.PhotoPicker
import dev.cordless.loft.ui.screens.home.widgets.PictureProblem
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureWidget
import dev.cordless.loft.ui.screens.home.widgets.PlaytimeWidget
import dev.cordless.loft.ui.screens.home.widgets.RecentWidget
import dev.cordless.loft.ui.screens.home.widgets.SystemsWidget
import dev.cordless.loft.ui.screens.home.widgets.choosePlaying
import dev.cordless.loft.ui.screens.home.widgets.firstLayout
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Home: shelves of widgets and apps on the hands, and a poster of the focused one on the stage. */
class HomeScreen(private val app: AppContainer) : LoftScreen {
    private val store = JsonStore(app.context.filesDir.resolve("home.json"), HomeLayout.serializer(), HomeLayout(), app.io)
    private val apps = InstalledApps(app.context, app.main)
    private val pictures = PictureStore(app.context, app.main)
    private val photoPicker = PhotoPicker(app) { tileId, uri ->
        pictures.bring(uri, tileId) { name -> state.change { it.withTile(tileId) { old -> old.copy(picture = name) } } }
    }
    private val launcher = AppLauncher(app)
    private val moment = LaunchMoment()

    private val widgets: HomeWidgets = run {
        val goToSystems = { app.session.go(Place.Systems); PadResult.Opened }
        HomeWidgets(
            gallery = listOf(
                ContinueWidget(goToSystems),
                RecentWidget(goToSystems),
                PlaytimeWidget(goToSystems),
                ClockWidget(app.status) { openMenuFor(it.id) },
                SystemsWidget(goToSystems),
                PictureWidget(pictures, ::choosePicture),
            ),
            appWidget = AppWidget(app, apps, moment, ::launch) { tile, screen ->
                state.change { it.withTile(tile.id) { old -> old.copy(opensOn = screen) } }
            },
        )
    }
    private val state = HomeState(widgets::sizesOf) { layout -> store.update { layout } }
    private val picker = PickerState(widgets.gallery) { apps.all }
    private val menus = HomeMenus(app, state, widgets, ::anchor)

    private var focusedCoords: LayoutCoordinates? = null

    /** True from opening an app until the next press reaches Loft, so nothing animates behind it. */
    private var isBehindApp by mutableStateOf(false)
    private var isScrollingFast = false

    /** What the stage shows. It trails the focus a little while a direction is held. */
    private var subject by mutableStateOf<Subject?>(null)

    init {
        // Posted, because this screen may be created in the middle of drawing the first frame.
        app.main.launch(Dispatchers.Main) {
            store.awaitLoaded()
            val saved = store.state.value
            state.load(if (saved.shelves.isEmpty()) firstLayout() else saved.repaired(widgets::knows))
            val used = state.layout.shelves.flatMap { it.tiles }.mapNotNull { it.picture }.toSet()
            app.io.launch { pictures.sweep(used) }
            snapshotFlow { subjectNow() }.collectLatest {
                if (isScrollingFast) delay(Motion.REST)
                subject = it
            }
        }
    }

    private fun subjectNow(): Subject? = when {
        !state.isLoaded -> null
        picker.isOpen && picker.section == PickerSection.Apps -> picker.focusedApp?.let(Subject::NewApp) ?: Subject.NoApps
        picker.isOpen -> picker.focusedWidget?.let(Subject::NewWidget)
        else -> state.focusedTile?.let(Subject::OnShelf)
            ?: state.focusedShelf?.let { Subject.AddTo(it.id, it.name.label) }
    }

    override val tint: Color?
        get() = when (val now = subject) {
            is Subject.OnShelf -> widgets.of(now.tile).tint(now.tile)
            is Subject.NewWidget -> now.widget.hue
            is Subject.NewApp -> apps.tintOf(now.app.ref)
            else -> null
        }

    override val mayGoFast get() = picker.isOpen && picker.section == PickerSection.Apps

    override val hints: List<Hint>
        get() = when {
            picker.isOpen -> pickerHints()
            state.heldId != null -> listOf(
                Hint(PadButton.A, text(R.string.home_place_here)) { press(PadAction.Open) },
                Hint(PadButton.R1, text(R.string.home_size)) { press(PadAction.NextTab) },
                Hint(PadButton.B, text(R.string.home_cancel)) { press(PadAction.Back) },
            )
            else -> shelfHints()
        }

    private fun shelfHints(): List<Hint> = buildList {
        val tile = state.focusedTile
        val verb = if (tile == null) text(R.string.home_add) else widgets.of(tile).verb(tile)
        if (state.canUndo) add(Hint(PadButton.Y, text(R.string.hint_undo)) { press(PadAction.Favourite) })
        add(Hint(PadButton.X, text(R.string.hint_options)) { press(PadAction.Options) })
        verb?.let { add(Hint(PadButton.A, it) { press(PadAction.Open) }) }
    }

    private fun pickerHints(): List<Hint> = buildList {
        add(Hint(PadButton.B, text(R.string.hint_done)) { press(PadAction.Back) })
        if (picker.count > 0) {
            val isAdded = picker.focusedApp?.let(::isOnShelf) == true
            add(Hint(PadButton.A, text(if (isAdded) R.string.home_remove else R.string.home_add)) { press(PadAction.Open) })
        }
    }

    private fun press(action: PadAction) = app.focus.press(action)

    override fun onPad(event: PadEvent): PadResult {
        isBehindApp = false
        isScrollingFast = event.isRepeat
        if (!state.isLoaded) return if (event.action.isDirection) PadResult.Quiet else PadResult.Ignored
        return when {
            picker.isOpen -> onPicker(event)
            state.heldId != null -> onMoving(event)
            else -> onShelves(event)
        }
    }

    override fun onLeave() {
        state.cancel()
        picker.close()
    }

    private fun onShelves(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right ->
            if (moveFocus { state.move(event.action) }) PadResult.Moved else PadResult.Edge
        PadAction.Open -> activate()
        PadAction.Options -> openOptions()
        PadAction.Favourite -> if (state.undo()) PadResult.Selected else PadResult.Ignored
        else -> PadResult.Ignored
    }

    private fun onMoving(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right ->
            if (state.carry(event.action)) PadResult.Moved else edgeInside(event)
        PadAction.PrevTab -> if (state.cycleSize(-1)) PadResult.Moved else PadResult.Edge
        PadAction.NextTab -> if (state.cycleSize(1)) PadResult.Moved else PadResult.Edge
        PadAction.Favourite -> if (state.stepBack()) PadResult.Moved else PadResult.Quiet
        PadAction.Open -> { state.drop(); PadResult.EditOff }
        PadAction.Back -> { state.cancel(); PadResult.EditOff }
        PadAction.Menu -> PadResult.Ignored
        else -> PadResult.Quiet
    }

    private fun onPicker(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right ->
            if (picker.step(event.action)) PadResult.Moved else edgeInside(event)
        PadAction.PrevPage -> if (picker.page(-1)) PadResult.Moved else PadResult.Edge
        PadAction.NextPage -> if (picker.page(1)) PadResult.Moved else PadResult.Edge
        PadAction.PrevTab -> if (picker.show(PickerSection.Widgets)) PadResult.TabChanged else PadResult.Edge
        PadAction.NextTab -> if (picker.show(PickerSection.Apps)) PadResult.TabChanged else PadResult.Edge
        PadAction.Open -> addFocused()
        PadAction.Back -> { picker.close(); PadResult.WentBack }
        PadAction.Menu -> PadResult.Ignored
        else -> PadResult.Quiet
    }

    /** While carrying a tile or choosing one, focus must not slip away to the dock. */
    private fun edgeInside(event: PadEvent): PadResult {
        val towardsDock = if (app.session.dockIsAbove) PadAction.Up else PadAction.Down
        return if (event.action == towardsDock) PadResult.Quiet else PadResult.Edge
    }

    /** Moves focus, and lets go of whatever only mattered while the last tile had it. */
    private fun moveFocus(move: () -> Boolean): Boolean {
        val left = state.focusedTile
        if (!move()) return false
        moment.refused = null
        if (left?.picture != null && left.id != state.focusedTile?.id) pictures.clearProblem(left.id)
        return true
    }

    private fun activate(): PadResult {
        val tile = state.focusedTile ?: return openPicker()
        return widgets.of(tile).open(tile)
    }

    private fun openOptions(): PadResult {
        val tile = state.focusedTile
        return if (tile != null) openMenuFor(tile.id) else state.focusedShelf?.let { menus.openForShelf(it.id) } ?: PadResult.Quiet
    }

    private fun openMenuFor(tileId: String): PadResult = menus.openForTile(tileId)

    private fun anchor(): Rect? = focusedCoords?.takeIf { it.isAttached }?.boundsInRoot()

    // Adding

    private fun openPicker(): PadResult {
        val shelf = state.focusedShelf ?: return PadResult.Quiet
        val holdsApps = if (shelf.tiles.isEmpty()) shelf.name == ShelfName.MyApps else shelf.tiles.all { it.app != null }
        picker.open(shelf.id, preferApps = holdsApps)
        return PadResult.Opened
    }

    /** Apps are often added several at a time, so the list stays open. A widget goes straight to its shelf. */
    private fun addFocused(): PadResult {
        val shelfId = picker.shelfId ?: return PadResult.Quiet
        picker.focusedApp?.let { return toggle(it, shelfId) }
        val widget = picker.focusedWidget ?: return PadResult.Edge
        val tile = widgets.newTile(widget)
        state.change { it.withNewTile(shelfId, tile) }
        state.focusOn(shelfId, tile.id)
        picker.close()
        return PadResult.Selected
    }

    private fun toggle(choice: InstalledApp, shelfId: String): PadResult {
        val there = tileFor(choice)
        if (there != null) {
            state.change { it.withoutTile(there.id) }
            return PadResult.ToggledOff
        }
        val tile = widgets.newTile(choice.ref)
        state.change { it.withNewTile(shelfId, tile) }
        state.focusOn(shelfId, tile.id)
        return PadResult.ToggledOn
    }

    private fun tileFor(choice: InstalledApp): Tile? =
        state.layout.shelves.firstOrNull { it.id == picker.shelfId }?.tiles?.firstOrNull { it.app?.isSameApp(choice.ref) == true }

    private fun isOnShelf(choice: InstalledApp) = tileFor(choice) != null

    // Opening apps

    private fun launch(tile: Tile): PadResult {
        val ref = tile.app
        if (ref == null || apps.isInstalled(ref) == false) return PadResult.Failed
        if (moment.tileId != null) return PadResult.Quiet
        moment.refused = null
        moment.tileId = tile.id
        app.main.launch {
            // Long enough to see the icon rise, short enough never to feel like waiting.
            if (!app.settings.state.value.reduceMotion) delay(Motion.BASE.toLong())
            val outcome = launcher.launch(ref, tile.opensOn)
            if (outcome == LaunchOutcome.Started) {
                // On one screen Android pauses Loft itself.
                isBehindApp = app.roles.isDual
                delay(Motion.SLOW.toLong())
            } else {
                if (outcome == LaunchOutcome.Missing) apps.refresh()
                moment.refused = tile.id
                app.session.finish(PadResult.Failed)
            }
            moment.tileId = null
        }
        return PadResult.Launched
    }

    // Pictures

    private fun choosePicture(tile: Tile): PadResult {
        if (pictures.isBusy(tile.id)) return PadResult.Quiet
        if (photoPicker.open(tile.id)) return PadResult.Opened
        pictures.report(tile.id, PictureProblem.NoPicker)
        return PadResult.Failed
    }

    // Drawing

    private val shelfActions = ShelfActions(
        onTap = { shelfId, tileId ->
            isBehindApp = false
            when {
                state.heldId != null -> { state.drop(); app.session.finish(PadResult.EditOff) }
                else -> {
                    moveFocus { state.focusOn(shelfId, tileId); true }
                    app.session.finish(if (tileId == ADD_TILE) openPicker() else activate())
                }
            }
        },
        onLongPress = { shelfId, tileId ->
            if (state.heldId == null) {
                moveFocus { state.focusOn(shelfId, tileId); true }
                app.session.finish(openOptions())
            }
        },
        onFocusPlaced = { focusedCoords = it },
        playing = ::playingAmong,
        face = { widgets.of(it).face(it) },
        hue = { widgets.of(it).tint(it) },
        content = { tile, box, live -> widgets.of(tile).Content(tile, box, live) },
    )

    private val pickerActions = PickerActions(
        onSection = { section -> if (picker.show(section)) app.session.finish(PadResult.TabChanged) },
        onChoose = { index ->
            picker.focusOn(index)
            app.session.finish(addFocused())
        },
        isAdded = ::isOnShelf,
    )

    /** Two moving pictures per screen. On a single screen the stage already shows one of them. */
    private fun playingAmong(visible: List<Tile>): Set<String> {
        val focused = state.focusedTile
        val moving = visible.filter { tile -> tile.picture?.let(pictures::isAnimated) == true }.map { it.id }
        val stageShowsOne = !app.roles.isDual && focused?.id in moving
        return choosePlaying(moving, focused?.id, if (stageShowsOne) 1 else MOST_PLAYING)
    }

    @Composable
    private fun mayAnimate(): Boolean {
        val window by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        // The covered screen comes back when the app closes, whether or not a button is pressed.
        LaunchedEffect(window) { if (window == Lifecycle.State.RESUMED) isBehindApp = false }
        val isTired = app.status.batteryPercent < LOW_BATTERY && !app.status.isCharging
        return window == Lifecycle.State.RESUMED && !isBehindApp && !isTired && !Loft.reduceMotion
    }

    @Composable
    override fun Stage(modifier: Modifier) = HomeStage(subject, widgets, apps, mayAnimate(), modifier)

    @Composable
    override fun Hands(modifier: Modifier) {
        photoPicker.Register()
        val rise = with(LocalDensity.current) { Motion.SheetRise.roundToPx() }
        val reduced = Loft.reduceMotion
        val live = mayAnimate()
        AnimatedContent(
            picker.isOpen, modifier,
            transitionSpec = {
                val way = if (reduced) 0 else rise
                if (targetState) {
                    (fadeIn(Motion.sheetIn()) + slideInVertically(Motion.sheetIn()) { way }) togetherWith fadeOut(tween(Motion.FAST))
                } else {
                    fadeIn(tween(Motion.BASE)) togetherWith (fadeOut(Motion.exit()) + slideOutVertically(Motion.exit()) { way })
                }
            },
            label = "add",
        ) { adding ->
            if (adding) {
                PickerView(picker, apps, active = picker.isOpen, pickerActions, Modifier.fillMaxSize())
            } else {
                ShelvesView(state, shelfActions, live, Modifier.fillMaxSize())
            }
        }
    }

    private companion object {
        const val MOST_PLAYING = 2
        const val LOW_BATTERY = 15
    }
}
