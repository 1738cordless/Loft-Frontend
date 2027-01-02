package dev.cordless.loft.ui.screens.systems

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.PhotoPicker
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.hueOf
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Nameplate
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Systems, and the games inside each one, in whichever view the player likes. */
class SystemsScreen(private val app: AppContainer) : LoftScreen {
    private val store = app.library.looks
    private val state = LibraryState(SystemClock::uptimeMillis, store::update, app.library::placeOf) { id, on ->
        app.library.marks.update { it.withFavourite(id, on) }
    }
    private val places = CoverPlaces()
    private val pictures = PictureStore(app.context, app.main, "systems")
    private val photoPicker = PhotoPicker(app) { systemId, uri ->
        pictures.bring(uri, systemId) { name -> state.editSystem(systemId) { it.copy(cover = name) } }
    }
    private val pages = GamePages(app) { system, gameId -> menus.screenRow(system, gameId) }
    private val handoff = GameHandoff(app, state) { system, id, back -> pages.launchWith(system, id, back) }
    private val menus: LibraryMenus = LibraryMenus(app, state, pictures, photoPicker::open, pages)
    private val actions = LibraryActions(app, state, places, menus) { action -> app.focus.press(action) }

    /** What can be done on a game's own page. */
    private val detail = DetailActions(
        listOf(
            DetailAction(R.string.platforms_play, R.drawable.ic_play, R.string.platforms_play) { launchCurrentGame() },
            DetailAction(R.string.systems_favourite, R.drawable.ic_star, R.string.hint_change) { state.toggleFavourite() },
            DetailAction(R.string.platforms_art, R.drawable.ic_art, R.string.hint_open) { openArtwork() },
            DetailAction(R.string.platforms_more, R.drawable.ic_list, R.string.hint_open) { menus.openGame() },
        ),
    )

    /** Held directions knock once at an edge, not on every repeat. */
    private var lastWasEdge = false

    init {
        app.extras.openShelf = ::openShelf
        app.main.launch {
            store.awaitLoaded()
            val used = store.state.value.perSystem.values.mapNotNull { it.cover }.toSet()
            app.io.launch { pictures.sweep(used) }
            launch { app.library.marks.state.collect { state.syncFavourites(it.favourites) } }
            launch { app.library.plays.history.distinctUntilChangedBy { it.games }.collect(state::syncPlays) }
            launch { app.library.added.state.collect(state::syncAdded) }
            launch { app.library.versions.collect(state::syncVersions) }
            launch { app.library.groups.collect(state::loadGroups) }
            app.library.snapshot.filterNotNull().collect { snapshot ->
                if (snapshot.failed) state.catalogFailed()
                else state.load(snapshot.entries, store.state.value, snapshot.moves)
            }
        }
    }

    override val hints: List<Hint>
        get() = when {
            state.loading != Loading.Ready -> emptyList()
            state.system == null -> listOf(
                hint(PadButton.A, if (state.hiddenPlatforms.isEmpty()) R.string.setup_folder else R.string.hint_menu, PadAction.Open),
                hint(PadButton.B, R.string.android_apps, PadAction.Back),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.level == Level.Systems -> listOf(
                hint(PadButton.A, R.string.hint_open, PadAction.Open),
                hint(PadButton.B, R.string.android_apps, PadAction.Back),
                hint(PadButton.Select, R.string.hint_customize, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.carried != null -> listOf(
                hint(PadButton.A, R.string.home_place_here, PadAction.Open),
                hint(PadButton.B, R.string.home_cancel, PadAction.Back),
            )
            state.level == Level.Games && state.game == null -> listOf(
                hint(PadButton.A, R.string.more_show_everything, PadAction.Open),
                hint(PadButton.B, R.string.hint_back, PadAction.Back),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.level == Level.Games -> listOf(
                hint(PadButton.A, R.string.systems_play, PadAction.Open),
                // The bar holds three. In a long list the way through it is worth more than what the menu says too.
                if (state.hasLongList) hint(PadButton.R2, R.string.more_jump, PadAction.NextPage)
                else hint(PadButton.Select, R.string.systems_about_game, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            else -> listOf(
                hint(PadButton.A, detail.focused.verb, PadAction.Open),
                hint(PadButton.B, R.string.hint_back, PadAction.Back),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
        }

    /** The stage only shows a marquee, so the name and the place in the list stand over the tray. */
    override val nameplate: Nameplate?
        get() {
            val entry = state.system ?: return null
            val id = entry.system.id
            val look = if (state.level == Level.Systems) state.prefs.shelf else state.prefs.of(id).look
            if (state.level != Level.Detail && look.destination != MarqueeScreen.Off) return null
            val game = state.game.takeIf { state.level != Level.Systems }
                ?: return Nameplate(text(entry.system.name.takeIf { it.length <= LONGEST_NAME } ?: entry.system.shortName), counted(R.plurals.systems_games, entry.games.size))
            // While only some of the games are on show, that is what the place is counted in.
            val show = state.prefs.of(id).show
            val shelf = state.marksOf(game).words(app.context)
                ?: if (show == GameShow.All) entry.system.shortName else app.context.getString(show.label)
            val place = text(R.string.platforms_place, shelf, state.gameIndex(id) + 1, state.games(id).size)
            return Nameplate(text(game.title), place) { actions.press(PadAction.Back) }
        }

    // Browsing uses the artwork itself. Only details need the additional title bar.
    override val handsPlate: Nameplate? get() = if (state.level == Level.Detail) nameplate else null
    override val keepsTitleRoom: Boolean get() = true

    override val tint: Color? get() = state.system?.let { state.hueOf(it.system.id) }
    override val mayGoFast: Boolean get() = state.hasLongList

    override fun onPad(event: PadEvent): PadResult {
        if (state.loading != Loading.Ready) return if (event.action.isDirection) PadResult.Edge else PadResult.Ignored
        if (state.carried != null) return onCarrying(event)
        val result = when (event.action) {
            PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> return onDirection(event)
            PadAction.Open -> open(event)
            PadAction.Back -> when {
                event.isRepeat -> PadResult.Quiet
                state.level == Level.Systems -> app.session.openQuickApps()
                else -> state.back()
            }
            PadAction.Options -> openOptions()
            PadAction.Favourite -> state.toggleFavourite()
            PadAction.PrevPage -> if (state.level == Level.Games) state.jump(-1) else stepSystem(-1)
            PadAction.NextPage -> if (state.level == Level.Games) state.jump(1) else stepSystem(1)
            else -> PadResult.Ignored
        }
        return result
    }

    /** While a game is carried, nothing but putting it down gets the player out of here. */
    private fun onCarrying(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> state.carry(event.action).let { if (it == PadResult.Edge && event.isRepeat) PadResult.Quiet else it }
        PadAction.Open -> {
            putDown()
            PadResult.EditOff
        }
        PadAction.Back -> {
            state.cancelCarry()
            PadResult.EditOff
        }
        else -> PadResult.Quiet
    }

    private fun putDown() {
        val placed = state.drop() ?: return
        app.library.marks.update { it.moveGame(placed.collectionId, placed.gameId, placed.before) }
    }

    override fun onLeave() = state.cancelCarry()

    private fun onDirection(event: PadEvent): PadResult {
        val result = if (state.level == Level.Detail) {
            if (detail.move(event.action)) PadResult.Moved else PadResult.Edge
        } else {
            state.move(event.action, event.isRepeat)
        }
        val repeatsEdge = event.isRepeat && lastWasEdge && result == PadResult.Edge
        lastWasEdge = result == PadResult.Edge
        return if (repeatsEdge) PadResult.Quiet else result
    }

    private fun open(event: PadEvent): PadResult = when (state.level) {
        Level.Systems -> {
            when {
                state.system != null -> state.openSystem()
                state.hiddenPlatforms.isNotEmpty() -> actions.press(PadAction.Menu)
                else -> app.library.setup.open(false)
            }
            PadResult.Opened
        }
        Level.Games -> if (state.isFilteredEmpty(state.openSystemId)) showAll() else launchCurrentGame()
        Level.Detail -> detail.focused.onOpen()
    }

    private fun showAll(): PadResult {
        state.showAll(state.openSystemId)
        return PadResult.Selected
    }

    private fun launchCurrentGame() = state.game?.let { playGame(it.id) } ?: PadResult.Edge
    private fun openArtwork(): PadResult {
        val game = state.game ?: return PadResult.Edge
        val searchTitle = app.library.originalGame(game.id)?.title ?: game.title
        app.session.artwork.item(ArtworkTarget(game.systemId, searchTitle, game.id)) { app.session.dismissPages() }
        return PadResult.Opened
    }

    internal fun playGame(id: String, screen: LaunchPreference? = null) = handoff.play(id, screen)

    private fun openShelf(id: String): PadResult {
        if (state.entry(id)?.games.isNullOrEmpty()) return PadResult.Edge
        app.session.go(dev.cordless.loft.ui.shell.Place.Systems)
        state.showShelf(id)
        return PadResult.Opened
    }

    internal fun showGame(id: String): PadResult {
        val game = app.library.index.value?.game(id) ?: return PadResult.Edge
        if (state.entry(game.systemId)?.games?.none { it.id == id } != false) return PadResult.Edge
        app.session.go(dev.cordless.loft.ui.shell.Place.Systems)
        state.enterGame(game.systemId, id)
        return menus.openGame()
    }

    private fun openOptions(): PadResult {
        return if (state.level == Level.Systems) menus.openPlatform() else menus.openGame()
    }

    override fun subject(): SheetFace? = menus.subject()
    override fun subjectRows(): List<RowItem> = menus.subjectRows()
    override fun details(): MenuSpec? = when (state.selectionScope) {
        SelectionScope.Game -> menus.gamePage()
        SelectionScope.Platform -> menus.platformPage()
        SelectionScope.None -> null
    }

    override fun onEnter() = places.arrive()

    private fun stepSystem(by: Int): PadResult = when {
        state.level == Level.Detail -> PadResult.Ignored
        !state.stepSystem(by) -> PadResult.Edge
        state.level == Level.Systems -> PadResult.Moved
        else -> PadResult.TabChanged
    }

    private fun hint(button: PadButton, verb: Int, action: PadAction) = Hint(button, text(verb)) { actions.press(action) }

    @Composable
    override fun Stage(modifier: Modifier) = WithPictures { SystemsStage(state, modifier) }

    @Composable
    override fun Hands(modifier: Modifier) {
        photoPicker.Register()
        WithPictures { SystemsHands(state, actions, detail, modifier) }
    }

    @Composable
    private fun WithPictures(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalCoverPictures provides pictures) { ProvideArt(content) }
}

/** Letters that fit beside the dock. A longer platform goes by its short name there. */
private const val LONGEST_NAME = 18
