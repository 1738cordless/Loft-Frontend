package dev.cordless.loft.ui.screens.systems

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.AppContainer
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import dev.cordless.loft.data.catalog.SampleLibrary
import dev.cordless.loft.data.catalog.SystemEntry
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
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Systems, and the games inside each one, in whichever view the player likes. */
class SystemsScreen(private val app: AppContainer) : LoftScreen {
    private val store = JsonStore(
        app.context.filesDir.resolve("systems_look.json"), LibraryPrefs.serializer(), LibraryPrefs(), app.io,
    )
    private val state = LibraryState(SystemClock::uptimeMillis, store::update)
    private val places = CoverPlaces()
    private val pictures = PictureStore(app.context, app.main, "systems")
    private val photoPicker = PhotoPicker(app) { systemId, uri ->
        pictures.bring(uri, systemId) { name -> state.editSystem(systemId) { it.copy(cover = name) } }
    }
    private val menus = LibraryMenus(app, state, pictures, photoPicker::open)
    private val actions = LibraryActions(app, state, places, menus, ::onPad)

    /** What can be done on a game's own page. */
    private val detailRows = RowListState {
        listOf(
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
            val entries = withContext(Dispatchers.IO) { readEntries() }
            store.awaitLoaded()
            state.load(entries, store.state.value)
            val used = store.state.value.perSystem.values.mapNotNull { it.cover }.toSet()
            app.io.launch { pictures.sweep(used) }
        }
    }

    override val hints: List<Hint>
        get() = when {
            state.loading != Loading.Ready -> emptyList()
            state.level == Level.Systems -> listOf(
                hint(PadButton.A, R.string.hint_open, PadAction.Open),
                hint(PadButton.Select, R.string.hint_customize, PadAction.Sort),
                hint(PadButton.Start, R.string.hint_menu, PadAction.Menu),
            )
            state.level == Level.Games -> listOf(
                hint(PadButton.A, R.string.hint_open, PadAction.Open),
                hint(PadButton.Select, R.string.hint_customize, PadAction.Sort),
                hint(PadButton.B, R.string.hint_back, PadAction.Back),
            )
            else -> listOf(
                hint(PadButton.Y, R.string.systems_favourite, PadAction.Favourite),
                hint(PadButton.Select, R.string.hint_customize, PadAction.Sort),
                hint(PadButton.B, R.string.hint_back, PadAction.Back),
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
        Level.Systems -> { state.openSystem(); PadResult.Opened }
        Level.Games -> if (state.game == null) PadResult.Edge else { state.openDetail(); PadResult.Opened }
        Level.Detail -> detailRows.onPad(event)
    }

    private fun openOptions(): PadResult {
        return if (state.level == Level.Systems) menus.openPlatform() else menus.openGame()
    }

    override fun subject(): SheetFace? = menus.subject()
    override fun subjectRows(): List<RowItem> = menus.subjectRows()
    override fun details(): MenuSpec? = menus.platformPage()

    override fun onEnter() = places.arrive()

    private fun stepSystem(by: Int): PadResult = when {
        state.level == Level.Detail -> PadResult.Ignored
        !state.stepSystem(by) -> PadResult.Edge
        state.level == Level.Systems -> PadResult.Moved
        else -> PadResult.TabChanged
    }

    private fun hint(button: PadButton, verb: Int, action: PadAction) = Hint(button, text(verb)) { actions.press(action) }

    private fun readEntries(): List<SystemEntry> {
        val result = try {
            CatalogParser.parse(app.context.assets.open(CATALOG).use { it.readBytes().decodeToString() })
        } catch (e: IOException) {
            CatalogResult.Rejected(listOf("The file is missing: ${e.message}"))
        }
        return when (result) {
            is CatalogResult.Rejected -> {
                result.reasons.forEach { DebugLog.add("Systems", it) }
                emptyList()
            }
            is CatalogResult.Valid -> {
                val samples = SampleLibrary { app.context.getString(R.string.systems_sample_game, it) }
                val entries = samples.entriesFor(result.catalog.systems)
                if (BuildConfig.DEV_TOOLS) entries + samples.longList(app.context.getString(R.string.systems_long_list)) else entries
            }
        }
    }

    @Composable
    override fun Stage(modifier: Modifier) = WithPictures { SystemsStage(state, modifier) }

    @Composable
    override fun Hands(modifier: Modifier) {
        photoPicker.Register()
        WithPictures { SystemsHands(state, actions, detailRows, modifier) }
    }

    @Composable
    private fun WithPictures(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalCoverPictures provides pictures, content = content)

    private companion object {
        const val CATALOG = "catalog/systems.json"
    }
}
