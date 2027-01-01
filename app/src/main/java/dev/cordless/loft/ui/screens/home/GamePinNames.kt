package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.data.library.GameIndex

/** Existing pins cache their labels for use when the card is missing. Keep them in step with the library. */
internal fun HomeGrid.syncGamePins(index: GameIndex) {
    migrate(index.moves)
    tiles.forEach { tile ->
        val pin = tile.game ?: return@forEach
        val game = index.game(pin.id) ?: return@forEach
        if (pin.title != game.title || pin.systemId != game.systemId) {
            change(tile.id) { it.copy(game = pin.copy(systemId = game.systemId, title = game.title)) }
        }
    }
}