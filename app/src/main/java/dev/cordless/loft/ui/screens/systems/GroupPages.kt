package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.CollectionResult
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GamePaper
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.search.typePage
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import kotlinx.coroutines.launch

/** The player's own collections: making one, naming it, and choosing which of them a game is in. */
internal class GroupPages(private val app: AppContainer) {
    private val session get() = app.session
    private val store = app.library.marks
    private var marks by mutableStateOf(store.state.value)

    init {
        app.main.launch { store.state.collect { marks = it } }
    }

    /** Every collection, to change one or to make another. */
    fun open(back: () -> Unit): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec({ SheetFace(text(R.string.group_kinds), hue = BoxHues.Look) }, onClosed = back) {
            marks.collections.map { group ->
                RowItem.Action(
                    group.id, text(group.name), text(if (group.games.isEmpty()) R.string.group_empty_about else R.string.group_edit_about),
                    R.drawable.ic_shelf, value = text(app.context.resources.getQuantityString(R.plurals.search_found, group.games.size, group.games.size)), hue = BoxHues.Look, span = BoxSpan.Wide,
                ) { edit(group.id) { session.openMenu(page) } }
            } + newRow { name { session.openMenu(page) } }
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    /** Which collections [game] is in. */
    fun choose(game: Game, back: () -> Unit): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec({
            SheetFace(text(R.string.group_kinds), text(game.title), BoxHues.Look, poster = { GameScene(game.id, game.title, "") }, fillsStage = true)
        }, onClosed = back) {
            marks.collections.map { group ->
                RowItem.Toggle(
                    group.id, text(group.name), text(R.string.group_add_about), R.drawable.ic_shelf, isOn = game.id in group.games, hue = BoxHues.Look,
                    span = BoxSpan.Wide,
                ) { on -> store.update { if (on) it.withGames(group.id, listOf(game.id)) else it.withoutGames(group.id, listOf(game.id)) } }
            } + newRow { name(adding = game.id) { session.openMenu(page) } }
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun newRow(run: () -> PadResult) = RowItem.Action(
        "new", text(R.string.group_new), text(R.string.group_new_about), R.drawable.ic_plus, hue = BoxHues.Play, span = BoxSpan.Wide,
    ) { run() }

    private fun edit(id: String, back: () -> Unit): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec({ SheetFace(text(marks.collection(id)?.name.orEmpty()), text(R.string.group_kind), BoxHues.Look) }, onClosed = back) {
            rows(id, here = { session.openMenu(page) }, gone = back)
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    /** What can be done with one collection. Its shelf shows the same boxes on its own page. */
    fun rows(id: String, here: () -> Unit, gone: () -> Unit): List<RowItem> = listOf(
        RowItem.Action("rename", text(R.string.group_rename), text(R.string.group_rename_about), R.drawable.ic_rename, hue = BoxHues.Look) {
            name(id, marks.collection(id)?.name.orEmpty(), back = here)
        },
        RowItem.Action("delete", text(R.string.group_delete), text(R.string.group_delete_about), R.drawable.ic_trash, isDanger = true) {
            askDelete(id, here, gone)
        },
    )

    private fun askDelete(id: String, back: () -> Unit, gone: () -> Unit): PadResult {
        session.openMenu(MenuSpec({
            SheetFace(text(R.string.group_delete_ask), text(marks.collection(id)?.name.orEmpty()), BoxHues.Look)
        }, onClosed = back) {
            listOf(
                RowItem.Action("keep", text(R.string.group_delete_no), icon = R.drawable.ic_shelf, hue = BoxHues.Look) {
                    session.closeMenu()
                    PadResult.WentBack
                },
                RowItem.Action("delete", text(R.string.group_delete), text(R.string.group_delete_about), R.drawable.ic_trash, isDanger = true) {
                    session.dismissPages()
                    store.update { it.without(id) }
                    gone()
                    PadResult.ToggledOff
                },
            )
        })
        return PadResult.Opened
    }

    /** Types a name for collection [id], or for a new one that starts with the game [adding]. */
    fun name(id: String? = null, initial: String = "", adding: String? = null, back: () -> Unit): PadResult {
        session.openMenu(typePage(
            app, initial, LONGEST_NAME,
            face = { name -> SheetFace(text(if (id == null) R.string.group_new else R.string.group_rename), hue = BoxHues.Look, fillsStage = true, poster = { NamePoster(name) }) },
            hint = R.string.group_name, icon = R.drawable.ic_rename, refusal = R.string.group_name_taken, back = back,
            sample = { name ->
                Box(Modifier.fillMaxHeight().aspectRatio(1f).piece(Radius.md)) {
                    Well(Radius.md, Size.frame) { GamePaper(name, GameLook(BoxHues.Look, R.drawable.ic_shelf), Size.feature) }
                }
            },
        ) { name ->
            // Tried here first, so a name that is taken can be said at once. Saving follows by itself.
            fun LibraryMarks.named() = if (id == null) create(name) else rename(id, name)
            val isFree = marks.named().second is CollectionResult.Done
            if (isFree) {
                store.update { before ->
                    val (after, result) = before.named()
                    if (adding != null && result is CollectionResult.Done) after.withGames(result.id, listOf(adding)) else after
                }
            }
            isFree
        })
        return PadResult.Opened
    }

    private companion object {
        /** What still fits on a tile. */
        const val LONGEST_NAME = 24
    }
}

@Composable
private fun NamePoster(name: String) = Box(Modifier.fillMaxSize()) {
    ConsoleScene(BoxHues.Look, null, R.drawable.ic_shelf)
    PosterWords(name.ifBlank { stringResource(R.string.group_new) }, null)
}
