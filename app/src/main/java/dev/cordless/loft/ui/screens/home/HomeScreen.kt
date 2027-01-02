package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppLauncher
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.launch.decideAppLaunch
import dev.cordless.loft.core.settings.HomeMoves
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.startPage
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.picker.PickerActions
import dev.cordless.loft.ui.screens.home.picker.PickerSection
import dev.cordless.loft.ui.screens.home.picker.PickerState
import dev.cordless.loft.ui.screens.home.picker.PickerView
import dev.cordless.loft.ui.screens.home.shelves.ADD_TILE
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeState
import dev.cordless.loft.ui.screens.home.shelves.ShelfActions
import dev.cordless.loft.ui.screens.home.shelves.ShelfName
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.ShelvesView
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.newId
import dev.cordless.loft.ui.screens.home.shelves.repaired
import dev.cordless.loft.ui.screens.home.shelves.withNewTile
import dev.cordless.loft.ui.screens.home.shelves.withTile
import dev.cordless.loft.ui.screens.home.shelves.withoutTile
import dev.cordless.loft.ui.screens.home.widgets.AddedWidget
import dev.cordless.loft.ui.screens.home.widgets.AppWidget
import dev.cordless.loft.ui.screens.home.widgets.ClockWidget
import dev.cordless.loft.ui.screens.home.widgets.ContinueWidget
import dev.cordless.loft.ui.screens.home.widgets.GameWidget
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.PhotoPicker
import dev.cordless.loft.ui.screens.home.widgets.PictureProblem
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureWidget
import dev.cordless.loft.ui.screens.home.widgets.PlayWidget
import dev.cordless.loft.ui.screens.home.widgets.PlaytimeWidget
import dev.cordless.loft.ui.screens.home.widgets.RecentWidget
import dev.cordless.loft.ui.screens.home.widgets.ShelfActivity
import dev.cordless.loft.ui.screens.home.widgets.ShelfWidget
import dev.cordless.loft.ui.screens.home.widgets.SystemsWidget
import dev.cordless.loft.ui.screens.home.widgets.choosePlaying
import dev.cordless.loft.ui.screens.home.widgets.firstLayout
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.home.widgets.screenRow
import dev.cordless.loft.ui.screens.systems.ProvideArt
import dev.cordless.loft.ui.screens.systems.step
import dev.cordless.loft.ui.screens.systems.versionWords
import dev.cordless.loft.ui.shell.LocalBarsHere
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Nameplate
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun gridColumns(roles: ScreenRoles, screens: List<ScreenInfo>): Int {
    val panel = if (roles.isDual) roles.handsId else roles.stageId
    val screen = screens.firstOrNull { it.id == panel } ?: return HomeGrid.SECTION
    // One page fills the squarer screen. After a swap two stand side by side on the wide one.
    if (roles.isDual && screen.widthPx * 2 < screen.heightPx * 3) return HomeGrid.SECTION
    return HomeGrid.columns(screen.widthPx, screen.heightPx)
}

/** Home shares one stage and picker between the free grid and the original shelves. */
class HomeScreen(private val app: AppContainer) : LoftScreen {
    private val store = JsonStore(app.context.filesDir.resolve("home.json"), HomeLayout.serializer(), HomeLayout(), app.io)
    private val apps = app.installedApps
    private val pictures = PictureStore(app.context, app.main)
    private val photoPicker = PhotoPicker(app) { tileId, uri ->
        pictures.bring(uri, tileId) { name -> changeTile(tileId) { it.copy(picture = name) } }
    }
    private val launcher = AppLauncher(app)
    private val moment = LaunchMoment()

    private val activity = ShelfActivity(app) { app.session.go(Place.Systems); PadResult.Opened }
    private val widgets: HomeWidgets = run {
        HomeWidgets(
            gallery = listOf(
                ContinueWidget(activity),
                RecentWidget(activity),
                PlaytimeWidget(activity),
                ClockWidget(app.status) { app.session.openDetails() },
                SystemsWidget(activity),
                PictureWidget(pictures, ::choosePicture),
                AddedWidget(activity),
            ),
            gameWidget = GameWidget(app, moment),
            shelfWidget = ShelfWidget(app),
            appWidget = AppWidget(app, apps, moment, ::launch) { tile, screen ->
                changeTile(tile.id) { it.copy(opensOn = screen) }
            },
        )
    }
    // Shelf saves must not overwrite a newer grid.
    private val state = HomeState(widgets::sizesOf) { layout -> store.update { layout.copy(grid = it.grid) } }
    private val grid = HomeGrid(widgets::sizesOf, widgets::isWidget) { next -> store.update { it.copy(grid = next) } }
    private val gridMenus = GridMenus(app, grid, widgets, ::openPicker)
    private val picker = PickerState(widgets.gallery, { app.library.snapshot.value?.entries.orEmpty() }, { app.library.groups.value }) { apps.all }
    private val menus = HomeMenus(app, state, widgets, ::openPicker)

    /** Where the focused tile and the hands are, so the "Add" screen can grow out of the tile. */
    private var focusedCoords: LayoutCoordinates? = null
    private var handsCoords: LayoutCoordinates? = null

    /** The tile being put together on the "Add" page, before it is on any shelf. */
    private var draft by mutableStateOf<Tile?>(null)

    /** The tile falling from the stage onto its shelf. */
    private var arriving by mutableStateOf<Tile?>(null)

    /** True from opening an app until the next press reaches Loft, so nothing animates behind it. */
    private var isBehindApp by mutableStateOf(false)
    private var isScrollingFast = false

    /** What the stage shows. It trails the focus a little while a direction is held. */
    private var subject by mutableStateOf<Subject?>(null)

    init {
        app.extras.homeIsGrid = { if (state.isLoaded) grid.enabled else null }
        app.extras.switchHome = { grid.toggleLayout() }
        app.extras.pinShelf = { id -> if (state.isLoaded) pins.pinShelf(id) else PadResult.Quiet }
        // Posted, because this screen may be created in the middle of drawing the first frame.
        app.main.launch(Dispatchers.Main) {
            store.awaitLoaded()
            val saved = store.state.value
            val loaded = if (saved.shelves.isEmpty()) firstLayout().copy(grid = saved.grid) else saved.repaired(widgets::knows)
            grid.load(loaded.grid)
            launch { app.library.index.filterNotNull().collect { index -> grid.syncGamePins(index) } }
            state.load(loaded)
            if (saved.shelves.isNotEmpty() && saved.version < HomeLayout.CURRENT_VERSION) {
                store.update { loaded }
            }
            val used = (state.layout.shelves.flatMap { it.tiles } + grid.tiles).mapNotNull { it.picture }.toSet()
            app.io.launch { pictures.sweep(used) }
            launch { watchLaunches() }
            if (saved.shelves.isEmpty()) grid.start()
            launch { app.settings.state.map { it.homeMoves }.distinctUntilChanged().collect { grid.flow(it == HomeMoves.Continuous) } }
            launch { fillFirstHome() }
            snapshotFlow { subjectNow() }.collectLatest {
                if (isScrollingFast) delay(Motion.REST)
                subject = it
            }
        }
    }

    /** A tile lies on a shelf or on the grid, and its own page does not care which. */
    private fun changeTile(id: String, to: (Tile) -> Tile) {
        if (state.layout.tile(id) != null) state.change { it.withTile(id, to) } else grid.change(id, to)
    }

    /** The first time there are games, Home is given something to begin with. An empty one says nothing about what it is for. */
    private suspend fun fillFirstHome() {
        if (grid.isSeeded) return
        // An app or two that Android calls games are there before any folder was chosen. Home waits for the real library.
        val entries = app.library.snapshot.filterNotNull().map { it.entries.filter { entry -> entry.games.isNotEmpty() } }
            .first { all -> all.any { it.system.installedApps == null && it.system.appInstallers.isEmpty() } }
        val byGames = entries.sortedByDescending { it.games.size }
        fun pin(game: Game) = GamePin(game.id, game.systemId, game.title)
        grid.seed(
            HomeGrid.firstPins(
                byGames.map { ShelfPin(it.system.id, it.system.name) }, byGames.map { pin(it.games.first()) }, ContinueWidget.ID,
            ),
        )
    }

    private fun subjectNow(): Subject? = when {
        !state.isLoaded -> null
        picker.isOpen && picker.section == PickerSection.Apps -> picker.focusedApp?.let {
            Subject.OnShelf(Tile("app ${it.key}", AppWidget.ID, app = it.ref))
        } ?: Subject.NoApps
        picker.isOpen && picker.section == PickerSection.Games -> picker.focusedGame?.let(::newGame)
        picker.isOpen && picker.section == PickerSection.Shelves -> picker.focusedShelf?.let { Subject.OnShelf(newShelf(it, "new ${it.system.id}")) }
        picker.isOpen -> picker.focusedWidget?.let { widget ->
            val tile = Tile("preview ${widget.id}", widget.id, widget.firstSize)
            Subject.NewWidget(widget, if (grid.enabled) tile.copy(size = grid.previewSize(tile)) else tile)
        }
        grid.enabled -> grid.focused?.let { Subject.OnShelf(it, moveDetail(it)) } ?: Subject.EmptySpace
        else -> state.focusedTile?.let { Subject.OnShelf(it) }
            ?: state.focusedShelf?.let { Subject.AddTo(it.id, it.name.label) }
    }

    private fun newShelf(entry: SystemEntry, id: String = newId()) = widgets.newTile(ShelfPin(entry.system.id, entry.system.name), id)

    /** Two files can carry the same title. Then what differs tells them apart, or else the name of the file. */
    private fun newGame(game: Game): Subject {
        val list = picker.games(picker.tab)
        val at = picker.focus
        val isTwin = list.getOrNull(at - 1)?.title == game.title || list.getOrNull(at + 1)?.title == game.title
        val file = app.library.versionWords(game.id, app.context) ?: if (isTwin) app.library.index.value?.game(game.id)?.file?.name else null
        return Subject.NewGame(game, app.library.lookOf(game.systemId), file)
    }

    // The grid is a page of its own, with one display too. Only choosing something new needs a stage beside it.
    override val singleStageShare get() = if (grid.enabled) 0f else super.singleStageShare

    override val handsPlate: Nameplate? get() = null

    override val nameplate: Nameplate?
        get() = if (grid.enabled && !picker.isOpen) grid.focused?.let { Nameplate(widgets.of(it).name(it), moveDetail(it)) } else null

    /** The same placement feedback on a single screen's nameplate and the second screen's stage. */
    private fun moveDetail(tile: Tile) = when {
        !grid.moving -> null
        grid.directSwap -> grid.displaced.single().let { text(R.string.home_grid_swap_with, widgets.of(it).name(it)) }
        grid.swapping -> counted(R.plurals.home_grid_shift, grid.displaced.size)
        else -> text(R.string.home_grid_dimensions, tile.size.cols, tile.size.rows)
    }

    override val tint: Color?
        get() = when (val now = subject) {
            is Subject.OnShelf -> widgets.of(now.tile).tint(now.tile)
            is Subject.NewWidget -> now.widget.hue
            is Subject.NewGame -> now.look.hue
            else -> null
        }

    override val appLight: Color? get() = (subject as? Subject.OnShelf)?.tile?.app?.let { apps.tintOf(it) }

    override val mayGoFast get() = picker.isOpen && picker.section != PickerSection.Widgets

    override val openHoldTarget: String?
        get() = when {
            picker.isOpen -> null
            grid.enabled -> if (grid.moving) null else grid.focused?.id
            else -> if (state.heldId == null) state.focusedTile?.id else null
        }

    override val hints: List<Hint>
        get() = when {
            picker.isOpen -> pickerHints()
            grid.enabled -> gridHints()
            state.heldId != null -> listOf(
                Hint(PadButton.A, text(R.string.home_place_here)) { press(PadAction.Open) },
                Hint(PadButton.R1, text(R.string.home_size)) { press(PadAction.NextTab) },
                Hint(PadButton.B, text(R.string.home_cancel)) { press(PadAction.Back) },
            )
            else -> shelfHints()
        }

    private fun gridHints(): List<Hint> = buildList {
        val verb = when {
            grid.directSwap -> R.string.home_grid_swap
            grid.swapping -> R.string.home_grid_make_room
            grid.moving -> R.string.home_place_here
            grid.focused == null -> R.string.home_add
            else -> R.string.home_grid_open
        }
        add(Hint(PadButton.A, text(verb)) { press(PadAction.Open) })
        if (grid.moving) {
            val tile = grid.focused
            if (tile != null && tile.size == widgets.sizesOf(tile).last()) {
                add(Hint(PadButton.L1, text(R.string.home_size)) { press(PadAction.PrevTab) })
            } else add(Hint(PadButton.R1, text(R.string.home_size)) { press(PadAction.NextTab) })
            add(Hint(PadButton.B, text(R.string.home_cancel)) { press(PadAction.Back) })
        } else {
            addNavigationHints()
        }
    }

    private fun MutableList<Hint>.addNavigationHints() {
        add(Hint(PadButton.Select, text(R.string.hint_customize)) { press(PadAction.Sort) })
        add(Hint(PadButton.Start, text(R.string.hint_menu)) { press(PadAction.Menu) })
    }

    private fun shelfHints(): List<Hint> = buildList {
        val tile = state.focusedTile
        val verb = if (tile == null) text(R.string.home_add) else widgets.of(tile).verb(tile)
        val said = if (tile == null) verb else verb?.let { text(R.string.home_hold_hint, it) } ?: text(R.string.home_hold)
        said?.let { add(Hint(PadButton.A, it) { press(PadAction.Open) }) }
        addNavigationHints()
    }

    private fun pickerHints(): List<Hint> = buildList {
        add(Hint(PadButton.B, text(if (grid.enabled) R.string.home_cancel else R.string.hint_done)) { press(PadAction.Back) })
        if (picker.count > 0 && !picker.onTabs) {
            val isAdded = picker.focusedApp?.let(::isOnShelf) == true || picker.focusedGame?.let(::isOnGrid) == true || picker.focusedShelf?.let(::isShelfAdded) == true
            if (grid.enabled) {
                add(Hint(PadButton.A, text(if (isAdded) R.string.home_grid_here else R.string.home_add)) { press(PadAction.Open) })
                return@buildList
            }
            add(Hint(PadButton.A, text(if (isAdded) R.string.home_show else R.string.home_add)) { press(PadAction.Open) })
            if (picker.focusedApp != null) {
                add(Hint(PadButton.Y, text(if (isAdded) R.string.home_remove else R.string.home_add_quickly)) { press(PadAction.Options) })
            }
        }
    }

    private fun press(action: PadAction) = app.focus.press(action)

    override fun onPad(event: PadEvent): PadResult {
        isBehindApp = false
        isScrollingFast = event.isRepeat
        if (!state.isLoaded) return if (event.action.isDirection) PadResult.Quiet else PadResult.Ignored
        return when {
            picker.isOpen -> onPicker(event)
            grid.enabled -> onGrid(event)
            state.heldId != null -> onMoving(event)
            else -> onShelves(event)
        }
    }

    override fun onLeave() {
        grid.cancel()
        state.cancel()
        picker.close()
    }

    private val gridColumns: Int get() = gridColumns(app.roles, app.screens.all)

    private val isContinuous get() = grid.isOneStrip

    private fun onGrid(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right, PadAction.PrevPage, PadAction.NextPage -> {
            if (grid.step(event.action, gridColumns)) {
                moment.refused = null
                PadResult.Moved
            } else if (grid.moving) edgeInside(event) else PadResult.Edge
        }
        PadAction.Open -> when {
            grid.moving -> { grid.drop(); PadResult.EditOff }
            event.isHold -> { grid.lift(); PadResult.EditOn }
            else -> grid.focused?.let { tile -> widgets.of(tile).open(tile) } ?: openPicker()
        }
        PadAction.Options -> app.session.openDetails()
        PadAction.Back -> if (grid.moving) { grid.cancel(); PadResult.EditOff } else PadResult.Ignored
        PadAction.Menu -> PadResult.Ignored
        PadAction.PrevTab, PadAction.NextTab -> when {
            !grid.moving -> PadResult.Ignored
            grid.stepSize(if (event.action == PadAction.NextTab) 1 else -1) -> PadResult.Moved
            else -> PadResult.Edge
        }
        else -> if (grid.moving) PadResult.Quiet else PadResult.Ignored
    }

    private fun touchGrid(slot: Int, hold: Boolean) {
        if (!gridActive() || (hold && grid.moving)) return
        if (grid.moving) {
            isScrollingFast = false
            app.session.finish(if (grid.dropAt(slot)) PadResult.EditOff else PadResult.Edge)
            return
        }
        if (grid.focus(slot)) moment.refused = null
        app.session.finish(onPad(PadEvent(PadAction.Open, isHold = hold)))
    }

    private fun gridActive() = state.isLoaded && grid.enabled && !picker.isOpen &&
        app.session.screen === this && !app.session.menuOpen

    private fun panGrid(slot: Int) {
        if (!gridActive()) return
        if (grid.focus(slot)) {
            moment.refused = null
            app.session.finish(PadResult.Moved)
        }
    }

    private fun onShelves(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right ->
            if (moveFocus { state.move(event.action) }) PadResult.Moved else PadResult.Edge
        PadAction.Open -> if (event.isHold) lift() else activate()
        PadAction.Options -> menus.open()
        else -> PadResult.Ignored
    }

    /** Holding A takes a tile off its shelf, to be carried anywhere. */
    private fun lift(): PadResult = if (state.focusedTile?.let { state.pickUp(it.id) } == true) PadResult.EditOn else PadResult.Edge

    private fun onMoving(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right ->
            if (state.carry(event.action)) PadResult.Moved else edgeInside(event)
        PadAction.PrevTab -> if (state.cycleSize(-1)) PadResult.Moved else PadResult.Edge
        PadAction.NextTab -> if (state.cycleSize(1)) PadResult.Moved else PadResult.Edge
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
        PadAction.PrevTab -> if (picker.stepTab(-1)) PadResult.TabChanged else PadResult.Edge
        PadAction.NextTab -> if (picker.stepTab(1)) PadResult.TabChanged else PadResult.Edge
        PadAction.Open -> if (picker.onTabs) enterPicker() else chooseFocused()
        PadAction.Options -> if (picker.onTabs) PadResult.Quiet else if (grid.enabled) chooseFocused() else addQuickly()
        PadAction.Back -> { picker.close(); PadResult.WentBack }
        PadAction.Menu -> PadResult.Ignored
        else -> PadResult.Quiet
    }

    private fun enterPicker() = if (picker.step(PadAction.Down)) PadResult.Moved else PadResult.Edge

    /** While carrying a tile or choosing one, focus must not slip away to the dock. */
    private fun edgeInside(event: PadEvent): PadResult {
        return if (event.action == PadAction.Down || event.action == PadAction.Up) PadResult.Quiet else PadResult.Edge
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

    private val editing get() = !state.isLoaded || picker.isOpen || grid.moving || state.heldId != null

    override fun subject(): SheetFace = when {
        editing -> null
        grid.enabled -> gridMenus.face()
        else -> menus.subject()
    }.startPage(text(R.string.place_home))

    override fun subjectRows(): List<RowItem> = buildList {
        if (editing) return@buildList
        val icon = if (grid.enabled) R.drawable.ic_grid else R.drawable.ic_shelf
        add(RowItem.Header("tab home", text(R.string.place_home), icon, isTab = true))
        if (grid.enabled) addAll(gridMenus.startRows()) else {
            addAll(menus.subjectRows())
            add(gridMenus.layoutRow())
        }
    }

    override fun details(): MenuSpec? = when {
        editing -> null
        grid.enabled -> MenuSpec(gridMenus::face, rows = gridMenus::rows)
        else -> menus.details()
    }

    /** The middle of the focused tile, as a share of the hands. */
    private fun growsFrom(): TransformOrigin {
        if (grid.enabled) return TransformOrigin.Center
        val hands = handsCoords?.takeIf { it.isAttached } ?: return TransformOrigin.Center
        val tile = focusedCoords?.takeIf { it.isAttached } ?: return TransformOrigin.Center
        val at = hands.localBoundingBoxOf(tile, clipBounds = false).center
        return TransformOrigin((at.x / hands.size.width).coerceIn(0f, 1f), (at.y / hands.size.height).coerceIn(0f, 1f))
    }

    // Adding

    private val pins = PinChooser(app, widgets, grid)

    internal fun pinApp(ref: AppRef, screen: LaunchPreference?) = if (!state.isLoaded) PadResult.Quiet else pins.pinFromLibrary(widgets.newTile(ref).copy(opensOn = screen))
    internal fun pinGame(id: String) = if (!state.isLoaded) PadResult.Quiet else pins.pinGame(id, here = false)

    private fun openPicker(): PadResult {
        if (grid.enabled) {
            picker.open("grid", preferApps = true, forGrid = true)
            return PadResult.Opened
        }
        val shelf = state.focusedShelf ?: return PadResult.Quiet
        val holdsApps = if (shelf.tiles.isEmpty()) shelf.name == ShelfName.MyApps else shelf.tiles.all { it.app != null }
        picker.open(shelf.id, preferApps = holdsApps)
        return PadResult.Opened
    }

    /** A opens the page for putting it on the shelf. Something that is there already is shown instead. */
    private fun chooseFocused(): PadResult {
        val shelfId = picker.shelfId ?: return PadResult.Quiet
        val app = picker.focusedApp
        if (grid.enabled) {
            picker.focusedGame?.let { game ->
                val pinned = pins.pinGame(game.id, here = true)
                if (pinned == PadResult.Selected) landed()
                return pinned
            }
            val tile = app?.let { widgets.newTile(it.ref) } ?: picker.focusedShelf?.let(::newShelf) ?: picker.focusedWidget?.let(widgets::newTile) ?: return PadResult.Edge
            if (!grid.pin(tile)) return PadResult.Edge
            landed()
            return PadResult.Selected
        }
        (app?.let(::tileFor) ?: picker.focusedShelf?.let(::tileFor))?.let { there ->
            state.focusOn(shelfId, there.id)
            picker.close()
            return PadResult.Selected
        }
        val tile = app?.let { widgets.newTile(it.ref) } ?: picker.focusedShelf?.let(::newShelf) ?: picker.focusedWidget?.let(widgets::newTile) ?: return PadResult.Edge
        draft = tile
        this.app.session.openMenu(addPage(tile))
        return PadResult.Opened
    }

    /** What was just put on the grid falls off the stage and onto its place. Something that was there already is only shown. */
    private fun landed() {
        grid.focused?.takeIf { it.id == grid.added }?.let(::letFall)
        picker.close()
    }

    /** X is for adding many: it goes onto the shelf as it is, and the list stays open. */
    private fun addQuickly(): PadResult {
        val shelfId = picker.shelfId ?: return PadResult.Quiet
        return picker.focusedApp?.let { toggle(it, shelfId) } ?: chooseFocused()
    }

    private fun addPage(first: Tile): MenuSpec {
        val widget = widgets.of(first)
        val shelfName = state.layout.shelves.firstOrNull { it.id == picker.shelfId }?.name ?: ShelfName.MyApps
        fun now() = draft ?: first
        return MenuSpec({
            SheetFace(
                widget.name(first), text(shelfName.label), widget.tint(first),
                art = { size -> widget.Art(first, size) },
                poster = { TilePoster(widget, now(), now().size, showsTile = true) }, fillsStage = true,
            )
        }) {
            buildList {
                add(sizeCards(now().size, ::placeDraft) { size -> draft = now().copy(size = size) })
                if (first.app != null && app.roles.isDual) add(screenRow(now().opensOn) { draft = now().copy(opensOn = it) })
                add(
                    RowItem.Action(
                        "place", text(R.string.home_place), text(R.string.home_place_about), R.drawable.ic_plus, isFeature = true, onOpen = ::placeDraft,
                    ),
                )
            }
        }
    }

    /** The tile drops off the stage and lands on the shelf below. */
    private fun placeDraft(): PadResult {
        val shelfId = picker.shelfId ?: return PadResult.Quiet
        val tile = draft ?: return PadResult.Quiet
        app.session.closeMenu()
        letFall(tile)
        state.change { it.withNewTile(shelfId, tile) }
        state.focusOn(shelfId, tile.id)
        picker.close()
        return PadResult.Selected
    }

    private fun letFall(tile: Tile) {
        if (app.settings.state.value.reduceMotion) return
        arriving = tile
        app.main.launch {
            delay(((if (app.roles.isDual) Motion.DROP else Motion.BASE) + Motion.BASE).toLong())
            app.session.finish(PadResult.EditOff)
            delay(Motion.SLOW.toLong())
            if (arriving?.id == tile.id) arriving = null
        }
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

    private fun isOnShelf(choice: InstalledApp) = if (grid.enabled) grid.contains(choice.ref) else tileFor(choice) != null

    private fun tileFor(entry: SystemEntry): Tile? =
        state.layout.shelves.firstOrNull { it.id == picker.shelfId }?.tiles?.firstOrNull { it.shelf?.id == entry.system.id }

    private fun isShelfAdded(entry: SystemEntry) = if (grid.enabled) grid.containsShelf(entry.system.id) else tileFor(entry) != null

    private fun isOnGrid(game: Game) = grid.containsGame(game.id)

    // Opening apps

    private fun launch(tile: Tile): PadResult {
        val ref = tile.app
        if (ref == null || apps.isInstalled(ref) == false) return PadResult.Failed
        if (moment.tileId != null) return PadResult.Quiet
        return when (val decision = decideAppLaunch(app.roles.isDual, app.settings.value.launchScreen, tile.opensOn)) {
            is LaunchDecision.Ask -> {
                val widget = widgets.of(tile)
                val hue = widget.tint(tile)
                val face = SheetFace(
                    title = widget.name(tile),
                    kicker = text(R.string.launch_ask_kicker),
                    hue = hue,
                    art = { size -> widget.Art(tile, size) },
                    poster = { LaunchScreenPoster { size -> widget.Art(tile, size) } },
                )
                app.session.openMenu(
                    LaunchChooser.menu(
                        face = face,
                        defaultScreen = decision.defaultScreen,
                        close = app.session::closeMenu,
                        onPick = { screen -> startApp(tile, ref, screen) },
                    ),
                )
                PadResult.Opened
            }
            is LaunchDecision.Direct -> startApp(tile, ref, decision.screen)
            LaunchDecision.SystemDefault -> startApp(tile, ref, null)
        }
    }

    private fun startApp(tile: Tile, ref: AppRef, screen: LaunchScreen?): PadResult {
        if (moment.tileId != null) return PadResult.Quiet
        moment.refused = null
        moment.tileId = tile.id
        app.main.launch {
            app.focus.buttonsReleased()
            val outcome = launcher.launch(ref, screen)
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

    /** A game is handed over elsewhere, sometimes after a question. Its art fills the stage once it is on its way. */
    private suspend fun watchLaunches() {
        app.library.plays.history.map { it.open?.gameId }.distinctUntilChanged().drop(1).filterNotNull().collect { id ->
            val tile = grid.focused?.takeIf { grid.enabled && it.game?.id == id && moment.tileId == null } ?: return@collect
            moment.tileId = tile.id
            delay((Motion.SLOW + Motion.BASE).toLong())
            if (moment.tileId == tile.id) moment.tileId = null
        }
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
                app.session.finish(lift())
            }
        },
        onFocusPlaced = { focusedCoords = it },
        playing = ::playingAmong,
        hue = { widgets.of(it).tint(it) },
        isPlain = { widgets.of(it).isPlain(it) },
        content = { tile, box, live -> widgets.of(tile).Content(tile, box, live) },
    )

    private val pickerActions = PickerActions(
        onTab = { tab -> if (picker.show(tab)) app.session.finish(PadResult.TabChanged) },
        onChoose = { index ->
            picker.focusOn(index)
            app.session.finish(chooseFocused())
        },
        isAdded = ::isOnShelf,
        isGameAdded = ::isOnGrid,
        isShelfAdded = ::isShelfAdded,
        lookOf = { app.library.lookOf(it) },
        nameOf = { id -> app.library.systems.firstOrNull { it.id == id }?.shortName ?: id },
    )

    private val gridPlaying by derivedStateOf { playingAmong(grid.onPage()) }

    /** Two moving pictures per screen. On a single screen the stage already shows one of them. */
    private fun playingAmong(visible: List<Tile>): Set<String> {
        val moving = visible.mapNotNull { tile -> tile.id.takeIf { tile.picture?.let(pictures::isAnimated) == true } }
        if (moving.isEmpty()) return emptySet()
        val focused = if (grid.enabled) grid.focused else state.focusedTile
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
    override fun Stage(modifier: Modifier) = HomeStage(subject, arriving, widgets, app.status, mayAnimate(), modifier)

    @Composable
    override fun Hands(modifier: Modifier) = ProvideArt { HomeHands(modifier) }

    @Composable
    private fun HomeHands(modifier: Modifier) {
        photoPicker.Register()
        if (state.isLoaded) {
            val tiles = if (grid.enabled) grid.tiles else state.layout.shelves.flatMap { it.tiles }
            if (picker.isOpen || tiles.any { widgets.of(it) is PlayWidget }) LaunchedEffect(activity) { activity.observe() }
            if (picker.isOpen || tiles.any { it.widget == AddedWidget.ID }) {
                LaunchedEffect(activity) { activity.observeAdditions() }
            }
        }
        val reduced = Loft.reduceMotion
        val live = mayAnimate()
        AnimatedContent(
            picker.isOpen, modifier.onGloballyPositioned { handsCoords = it },
            transitionSpec = {
                val origin = growsFrom()
                when {
                    reduced -> takeTurns()
                    // The "Add" screen opens out of the tile that was pressed, and folds back into it.
                    targetState ->
                        (arrive() + scaleIn(Motion.settle(), OPENS_FROM, origin)) togetherWith
                            (leave() + scaleOut(tween(Motion.BASE), PUSHED_TO, origin))
                    else ->
                        (arrive() + scaleIn(Motion.settle(), PUSHED_TO, origin)) togetherWith
                            (leave() + scaleOut(tween(Motion.BASE, easing = Motion.Accelerate), OPENS_FROM, origin))
                }
            },
            label = "add",
        ) { adding ->
            CursorFollows {
                if (adding) {
                    BesideStage { PickerView(picker, apps, active = picker.isOpen, pickerActions, Modifier.fillMaxSize()) }
                } else if (grid.enabled) {
                    FullPage {
                        val arrivingId = arriving?.id
                        val playing = if (live) gridPlaying else emptySet()
                        val look = remember(arrivingId, live, playing) { GridLook(widgets, arrivingId, live, playing) }
                        HomeGridView(grid, look, columnsHere(), isContinuous, ::touchGrid, ::panGrid)
                    }
                } else {
                    ShelvesView(state, shelfActions, live, arriving?.id, Modifier.fillMaxSize())
                }
            }
        }
    }

    /** As many as fit this very display. While the two trade places, the one that leaves keeps what it had. */
    @Composable
    private fun columnsHere(): Int = LocalWindowInfo.current.containerSize.let { HomeGrid.columns(it.width, it.height) }

    /** Under the clock and the hints the page keeps clear of them. */
    @Composable
    private fun FullPage(grid: @Composable () -> Unit) {
        if (!LocalBarsHere.current) return grid()
        // With two screens the room under the clock is already left free.
        val top = if (LocalSingleScreen.current) Size.statusRow else 0.dp
        Box(Modifier.fillMaxSize().padding(top = top, bottom = Size.hintRow)) { grid() }
    }

    /** With one display, what is being chosen is shown above the choice. */
    @Composable
    private fun BesideStage(choice: @Composable () -> Unit) {
        if (!LocalSingleScreen.current || !grid.enabled) return choice()
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Radius.lg)) { Stage(Modifier.weight(PICKER_STAGE)) }
            Box(Modifier.weight(1f - PICKER_STAGE)) { choice() }
        }
    }

    private companion object {
        const val PICKER_STAGE = 0.36f
        const val MOST_PLAYING = 2
        const val LOW_BATTERY = 15
        const val OPENS_FROM = 0.3f
        const val PUSHED_TO = 1.12f
    }
}
