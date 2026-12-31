package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game

/** What a finger can do on the hands. Each one ends with the same feedback a button would give. */
internal class LibraryActions(
    private val app: AppContainer,
    private val state: LibraryState,
    val places: CoverPlaces,
    private val menus: LibraryMenus,
    private val onPad: (PadAction) -> Unit,
) {
    /** For on-screen controls that stand in for a button. */
    fun press(action: PadAction) {
        // A menu covers the hands, but the hints on the other screen can still be touched.
        if (!app.session.menuOpen) onPad(action)
    }

    fun tapSystem(systemId: String) {
        val opens = state.level == Level.Systems
        state.focusSystem(systemId)
        if (opens) state.openSystem()
        finish(if (opens) PadResult.Opened else PadResult.Moved)
    }

    fun holdSystem(systemId: String) {
        state.focusSystem(systemId)
        finish(menus.openPlatform())
    }

    fun tapGame(shelfId: String, game: Game) {
        // A finger puts down what a button picked up.
        if (state.carried != null) return press(PadAction.Open)
        state.enterGame(shelfId, game.id)
        finish(app.session.playGame(game.id))
    }

    fun holdGame(shelfId: String, game: Game) {
        if (state.carried != null) return
        state.enterGame(shelfId, game.id)
        finish(menus.openGame())
    }

    fun dragToSystem(systemId: String) {
        state.focusSystem(systemId)
        finish(PadResult.Moved)
    }

    fun dragToGame(systemId: String, gameId: String) {
        if (state.carried != null) return
        state.focusGame(systemId, gameId)
        finish(PadResult.Moved)
    }

    fun toggleFavourite() = finish(state.toggleFavourite())

    fun finish(result: PadResult) = app.session.finish(result)
}
