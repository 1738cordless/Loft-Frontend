package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import kotlinx.coroutines.launch

/** Taking a game off the lists, and the place where it waits to be brought back. */
internal class HiddenPages(private val app: AppContainer) {
    private val session get() = app.session
    private var hidden by mutableStateOf(emptySet<String>())

    init {
        app.main.launch { app.library.marks.state.collect { hidden = it.hidden } }
    }

    /** What is hidden on one platform or, with null, everywhere. */
    fun of(systemId: String?): List<LibraryGame> =
        hiddenGames(app.library.index.value, hidden, systemId)

    /** Asks first, with the answer that changes nothing in front. */
    fun ask(game: Game, back: () -> Unit) {
        val line = app.library.systems.firstOrNull { it.id == game.systemId }?.name.orEmpty()
        session.openMenu(MenuSpec(
            {
                SheetFace(
                    text(R.string.menu_hide_ask), text(game.title), BoxHues.Quiet,
                    poster = { GameScene(game.id, game.title, line) }, fillsStage = true,
                )
            },
            onClosed = back,
        ) {
            listOf(
                RowItem.Action("keep", text(R.string.menu_hide_no), icon = R.drawable.ic_eye, hue = BoxHues.Play) {
                    session.closeMenu()
                    PadResult.WentBack
                },
                RowItem.Action("hide", text(R.string.menu_hide_yes), text(R.string.menu_hide_yes_about), R.drawable.ic_eye_off) {
                    session.dismissPages()
                    app.library.marks.update { it.withHidden(game.id, true) }
                    PadResult.ToggledOff
                },
            )
        })
    }

    fun open(systemId: String?, back: () -> Unit) {
        val systems = app.library.systems.associateBy { it.id }
        val where = systemId?.let { systems[it]?.name }?.let(::text) ?: text(R.string.place_systems)
        session.openMenu(MenuSpec(
            {
                SheetFace(
                    text(R.string.menu_hidden), where, BoxHues.Quiet,
                    poster = { row ->
                        val index by app.library.index.collectAsState()
                        index?.game(row.orEmpty())?.let { GameScene(it.id, it.title, systems[it.systemId]?.name.orEmpty()) }
                    },
                    fillsStage = true,
                )
            },
            onClosed = back,
        ) {
            of(systemId).map { game ->
                RowItem.Action(
                    game.id, text(game.title), text(R.string.menu_hidden_restore), hue = BoxHues.Quiet,
                    art = { BoxArt(game.id, systems[game.systemId]?.mark?.icon ?: R.drawable.ic_controller) },
                ) {
                    app.library.marks.update { it.withHidden(game.id, false) }
                    PadResult.ToggledOn
                }
            }.ifEmpty {
                listOf(
                    RowItem.Action("none", text(R.string.menu_hidden_none), text(R.string.menu_hidden_none_about), R.drawable.ic_eye) {
                        session.closeMenu()
                        PadResult.WentBack
                    },
                )
            }
        })
    }
}

/** The hidden games that are still in the library, by name. */
internal fun hiddenGames(index: GameIndex?, hidden: Set<String>, systemId: String?): List<LibraryGame> =
    hidden.mapNotNull { index?.game(it) }.filter { systemId == null || it.systemId == systemId }.sortedBy { it.title.lowercase() }
