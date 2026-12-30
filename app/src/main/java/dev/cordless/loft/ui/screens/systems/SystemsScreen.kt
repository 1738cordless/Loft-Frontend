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
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.PhotoPicker
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.shell.LoftScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull

/** Systems, and the games inside each one, in whichever view the player likes. */
class SystemsScreen(private val app: AppContainer) : LoftScreen {
    private val store = JsonStore(
        app.context.filesDir.resolve("systems_look.json"), LibraryPrefs.serializer(), LibraryPrefs(), app.io,
    )
    private val state = LibraryState(SystemClock::uptimeMillis, store::update) { id, on ->
        app.library.marks.update { it.withFavourite(id, on) }
    }
    private val places = CoverPlaces()
    private val pictures = PictureStore(app.context, app.main, "systems")
    private val photoPicker = PhotoPicker(app) { systemId, uri ->
        pictures.bring(uri, systemId) { name -> state.editSystem(systemId) { it.copy(cover = name) } }
    }
    private val pages = GamePages(app)
    private val handoff = GameHandoff(app, state) { system, id, back -> pages.launchWith(system, id, back) }
    private val menus = LibraryMenus(app, state, pictures, photoPicker::open, pages)
    private val actions = LibraryActions(app, state, places, menus) { action ->
        app.session.focusContent()
        app.focus.press(action)
    }

    /** What can be done on a game's own page. */
    private val detailRows = RowListState {
        val system = state.system?.system
        val screenValue = if (app.roles.isDual && system != null) {
            text(effectivePlatformScreen(state.prefs.of(system.id).playOn, system.playOn, app.settings.value.launchScreen).label)
        } else {
            null
        }
        listOf(
            RowItem.Action(
                "play", text(R.string.systems_play), text(R.string.systems_play_about), R.drawable.ic_play,
                value = screenValue,
            ) { launchCurrentGame() },
            RowItem.Toggle(
                "favourite", text(R.string.systems_favourite), icon = R.drawable.ic_star,
                isOn = state.game?.let(state::isFavourite) == true,
            ) { state.toggleFavourite() },
        )
    }

    /** Held directions knock once at an edge, not on every repeat. */
    private var lastWasEdge = false

    init {
        app.main.launch {
            store.awaitLoaded()
            val used = store.state.value.perSystem.values.mapNotNull { it.cover }.toSet()
            app.io.launch { pictures.sweep(used) }
            launch { app.library.marks.state.collect { state.syncFavourites(it.favourites) } }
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
                hint(PadButton.A, R.string.setup_folder, PadAction.Open),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.level == Level.Systems -> listOf(
                hint(PadButton.A, R.string.hint_open, PadAction.Open),
                hint(PadButton.Select, R.string.hint_customize, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.level == Level.Games -> listOf(
                hint(PadButton.A, R.string.systems_play, PadAction.Open),
                hint(PadButton.Select, R.string.systems_about_game, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            else -> listOf(
                hint(
                    PadButton.A,
                    if (detailRows.focused?.id == "play") R.string.systems_play else R.string.hint_change,
                    PadAction.Open,
                ),
                hint(PadButton.Select, R.string.systems_about_game, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
        }

    override val tint: Color? get() = state.system?.let { state.hueOf(it.system.id) }
    override val mayGoFast: Boolean get() = state.hasLongList

    override fun onPad(event: PadEvent): PadResult {
        if (state.loading != Loading.Ready) return if (event.action.isDirection) PadResult.Edge else PadResult.Ignored
        val result = when (event.action) {
            PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> return onDirection(event)
            PadAction.Open -> open(event)
            PadAction.Back -> state.back()
            PadAction.Options -> openOptions()
            PadAction.Favourite -> state.toggleFavourite()
            PadAction.PrevPage -> stepSystem(-1)
            PadAction.NextPage -> stepSystem(1)
            else -> PadResult.Ignored
        }
        return result
    }

    private fun onDirection(event: PadEvent): PadResult {
        val result = if (state.level == Level.Detail) {
            detailRows.onPad(event).let { if (it == PadResult.Ignored) PadResult.Edge else it }
        } else {
            state.move(event.action, event.isRepeat)
        }
        val repeatsEdge = event.isRepeat && lastWasEdge && result == PadResult.Edge
        lastWasEdge = result == PadResult.Edge
        return if (repeatsEdge) PadResult.Quiet else result
    }

    private fun open(event: PadEvent): PadResult = when (state.level) {
        Level.Systems -> {
            if (state.system == null) app.library.setup.open(false) else state.openSystem()
            PadResult.Opened
        }
        Level.Games -> launchCurrentGame()
        Level.Detail -> detailRows.onPad(event)
    }

    private fun launchCurrentGame() = state.game?.let { playGame(it.id) } ?: PadResult.Edge
    internal fun playGame(id: String, screen: LaunchPreference? = null) = handoff.play(id, screen)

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
    override fun Stage(modifier: Modifier) = WithPictures { SystemsStage(state, app.settings.value.launchScreen, modifier) }

    @Composable
    override fun Hands(modifier: Modifier) {
        photoPicker.Register()
        WithPictures { SystemsHands(state, actions, detailRows, null, modifier) }
    }

    @Composable
    private fun WithPictures(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalCoverPictures provides pictures, content = content)
}
