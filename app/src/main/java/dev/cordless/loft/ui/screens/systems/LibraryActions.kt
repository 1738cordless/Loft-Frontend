package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game

/** What a finger can do on the hands. Each one ends with the same feedback a button would give. */
internal class LibraryActions(
    private val app: AppContainer,
    private val state: LibraryState,
    val places: CoverPlaces,
    private val menus: LibraryMenus,
    private val onPad: (PadEvent) -> PadResult,
) {
    /** For on-screen controls that stand in for a button. */
    fun press(action: PadAction) {
        // A menu covers the hands, but the hints on the other screen can still be touched.
        if (!app.session.menuOpen) finish(onPad(PadEvent(action)))
    }

    fun tapSystem(systemId: String) {
        val opens = state.level == Level.Systems
        state.focusSystem(systemId)
        if (opens) state.openSystem()
        finish(if (opens) PadResult.Opened else PadResult.Moved)
    }

    fun holdSystem(systemId: String) {
        state.focusSystem(systemId)
        finish(menus.openSystemMenu(systemId))
    }

    fun tapGame(game: Game) {
        state.enterGame(game.systemId, game.id)
        state.openDetail()
        finish(PadResult.Opened)
    }

    fun holdGame(game: Game) {
        state.enterGame(game.systemId, game.id)
        finish(menus.openGameMenu(game))
    }

    fun dragToSystem(systemId: String) {
        state.focusSystem(systemId)
        finish(PadResult.Moved)
    }

    fun dragToGame(systemId: String, gameId: String) {
        state.focusGame(systemId, gameId)
        finish(PadResult.Moved)
    }

    fun toggleFavourite() = finish(state.toggleFavourite())

    fun finish(result: PadResult) = app.session.finish(result)
}
