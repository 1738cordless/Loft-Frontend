package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.shell.Place

/** Puts games and apps on the grid. Placement from Home uses exactly the selected slot. Elsewhere an existing pin is revealed, never duplicated. */
internal class PinChooser(
    private val app: AppContainer,
    private val widgets: HomeWidgets,
    private val grid: HomeGrid,
) {
    private val session get() = app.session

    fun pinGame(id: String, here: Boolean): PadResult {
        val index = app.library.index.value ?: return PadResult.Edge
        val game = index.game(index.currentId(id)) ?: return PadResult.Edge
        if (game.id in app.library.marks.state.value.hidden) return PadResult.Edge
        val pin = widgets.newTile(GamePin(game.id, game.systemId, game.title))
        if (!here) return pinFromLibrary(pin)
        if (!grid.enabled || grid.moving || grid.focused != null) return PadResult.Edge
        grid.pin(pin)
        session.dismissPages()
        return PadResult.Selected
    }

    fun pinShelf(id: String): PadResult {
        val entry = shelfOf(id) ?: return PadResult.Edge
        return pinFromLibrary(widgets.newTile(ShelfPin(id, entry.system.name)))
    }

    private fun shelfOf(id: String) =
        (if (isGroup(id)) app.library.groups.value else app.library.snapshot.value?.entries.orEmpty()).firstOrNull { it.system.id == id }

    fun pinFromLibrary(tile: Tile): PadResult {
        if (!grid.pinAvailable(tile)) {
            session.openMenu(MenuSpec(text(R.string.pin_full)) {
                listOf(RowItem.Action("back", text(R.string.hint_back), text(R.string.pin_full_help)) {
                    session.closeMenu()
                    PadResult.WentBack
                })
            })
            return PadResult.Failed
        }
        session.dismissPages()
        session.go(Place.Home)
        session.focusContent()
        return PadResult.Selected
    }
}
