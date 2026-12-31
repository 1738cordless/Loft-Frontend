package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.CollectionResult
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GamePaper
import dev.cordless.loft.ui.screens.search.KeyPad
import dev.cordless.loft.ui.screens.search.KeyPadView
import dev.cordless.loft.ui.screens.search.PadKey
import dev.cordless.loft.ui.screens.search.TypedLine
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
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
        val pad = KeyPad(hasDone = true, initial = initial, longest = LONGEST_NAME)
        var refused by mutableStateOf(false)
        fun save(): PadResult {
            // Tried here first, so a name that is taken can be said at once. Saving follows by itself.
            fun LibraryMarks.named() = if (id == null) create(pad.text) else rename(id, pad.text)
            val made = marks.named().second as? CollectionResult.Done
            if (made == null) {
                refused = true
                return PadResult.Failed
            }
            store.update { before ->
                val (after, result) = before.named()
                if (adding != null && result is CollectionResult.Done) after.withGames(result.id, listOf(adding)) else after
            }
            session.closeMenu()
            return PadResult.Selected
        }
        fun press(key: PadKey): PadResult {
            if (key == PadKey.Done) return save()
            refused = false
            return if (pad.type(key)) PadResult.Selected else PadResult.Edge
        }
        session.openMenu(MenuSpec(
            face = {
                SheetFace(text(if (id == null) R.string.group_new else R.string.group_rename), hue = BoxHues.Look, fillsStage = true, poster = { NamePoster(pad.text) })
            },
            onClosed = back,
            custom = { modifier, finish ->
                Column(modifier.fillMaxSize(), Arrangement.spacedBy(Space.x4)) {
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                        Box(Modifier.fillMaxHeight().aspectRatio(1f).lifted(Radius.md).clip(RoundedCornerShape(Radius.md))) {
                            GamePaper(pad.text, GameLook(BoxHues.Look, R.drawable.ic_shelf), Size.feature, Radius.md)
                        }
                    }
                    TypedLine(
                        pad.text, stringResource(R.string.group_name), R.drawable.ic_rename,
                        aside = if (refused && pad.text.isNotBlank()) stringResource(R.string.group_name_taken) else null,
                    )
                    KeyPadView(pad, active = true, onTap = { row, key ->
                        pad.focus(row, key)
                        finish(press(pad.focused))
                    })
                }
            },
            onInput = { event ->
                when {
                    event.action.isDirection -> if (pad.move(event.action)) PadResult.Moved else PadResult.Edge
                    event.action == PadAction.Open -> press(pad.focused)
                    event.action == PadAction.Options -> press(PadKey.Delete)
                    event.action == PadAction.Favourite -> press(PadKey.Space(1))
                    event.action == PadAction.Menu -> save()
                    else -> PadResult.Ignored
                }
            },
            hints = {
                listOf(
                    Hint(PadButton.A, text(R.string.hint_type)) { app.focus.press(PadAction.Open) },
                    Hint(PadButton.X, text(R.string.key_delete)) { app.focus.press(PadAction.Options) },
                    Hint(PadButton.Start, text(R.string.key_done)) { app.focus.press(PadAction.Menu) },
                )
            },
        ) { emptyList() })
        return PadResult.Opened
    }

    private companion object {
        /** What still fits on a tile. */
        const val LONGEST_NAME = 24
    }
}

@Composable
private fun NamePoster(name: String) = LoftText(
    name.ifBlank { stringResource(R.string.group_new) }, Loft.type.display,
    color = if (name.isBlank()) Loft.colors.textMuted else Loft.colors.textPrimary, align = TextAlign.Center,
)
