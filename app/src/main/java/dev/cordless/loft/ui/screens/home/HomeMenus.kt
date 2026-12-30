package dev.cordless.loft.ui.screens.home

import androidx.compose.ui.geometry.Rect
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.ADD_TILE
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeState
import dev.cordless.loft.ui.screens.home.shelves.MAX_ROWS
import dev.cordless.loft.ui.screens.home.shelves.Shelf
import dev.cordless.loft.ui.screens.home.shelves.ShelfName
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.newId
import dev.cordless.loft.ui.screens.home.shelves.withNewShelfAfter
import dev.cordless.loft.ui.screens.home.shelves.withShelf
import dev.cordless.loft.ui.screens.home.shelves.withShelfMoved
import dev.cordless.loft.ui.screens.home.shelves.withTile
import dev.cordless.loft.ui.screens.home.shelves.withoutShelf
import dev.cordless.loft.ui.screens.home.shelves.withoutTile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.WidgetState

/** The menus X opens. Rows are built from the layout as it is now, so every value is current. */
class HomeMenus(
    private val app: AppContainer,
    private val state: HomeState,
    private val widgets: HomeWidgets,
    /** Where the menu grows from: the focused tile. */
    private val anchor: () -> Rect?,
) {
    fun openForTile(tileId: String): PadResult {
        val tile = state.layout.tile(tileId) ?: return PadResult.Edge
        app.session.openMenu(
            MenuSpec(widgets.of(tile).name(tile), anchor()) { state.layout.tile(tileId)?.let(::tileRows).orEmpty() },
        )
        return PadResult.Opened
    }

    fun openForShelf(shelfId: String): PadResult {
        val shelf = shelf(shelfId) ?: return PadResult.Edge
        app.session.openMenu(MenuSpec(text(shelf.name.label), anchor()) { shelf(shelfId)?.let(::shelfRows).orEmpty() })
        return PadResult.Opened
    }

    private fun shelf(id: String) = state.layout.shelves.firstOrNull { it.id == id }

    private fun tileRows(tile: Tile): List<RowItem> = buildList {
        val widget = widgets.of(tile)
        widget.verb(tile)?.let { verb ->
            // A picture that is already chosen has its own, clearer row for changing it.
            if (tile.picture == null) {
                val about = text(widget.about).takeIf { widget.state(tile) == WidgetState.Ready }
                add(RowItem.Action("open", verb, about, R.drawable.ic_external) { closing { widget.open(tile) } })
            }
        }
        add(
            RowItem.Action("move", text(R.string.home_move), text(R.string.home_move_about), R.drawable.ic_move) {
                closing { if (state.pickUp(tile.id)) PadResult.EditOn else PadResult.Edge }
            },
        )
        val sizes = state.sizesFor(tile)
        if (sizes.size > 1) {
            add(
                RowItem.Choice(
                    "size", text(R.string.home_size), text(R.string.home_size_about), R.drawable.ic_resize,
                    options = sizes.map { text(it.label) },
                    selected = sizes.indexOf(state.sizeOf(tile)),
                    onSelect = { index -> state.change { it.withTile(tile.id) { old -> old.copy(size = sizes[index]) } } },
                ),
            )
        }
        addAll(widget.options(tile).map { row -> if (row is RowItem.Action) row.copy(onOpen = { closing(row.onOpen) }) else row })
        state.layout.shelfOf(tile.id)?.let { shelf ->
            add(
                RowItem.Action(
                    "shelf", text(R.string.home_shelf_options), text(R.string.home_shelf_options_about), R.drawable.ic_shelf,
                    value = text(shelf.name.label), goesDeeper = true,
                ) { openForShelf(shelf.id) },
            )
        }
        add(
            RowItem.Action("remove", text(R.string.home_remove), text(R.string.home_remove_about), R.drawable.ic_trash, isDanger = true) {
                closing { change { it.withoutTile(tile.id) } }
            },
        )
    }

    private fun shelfRows(shelf: Shelf): List<RowItem> = buildList {
        val at = state.layout.shelves.indexOf(shelf)
        add(
            RowItem.Choice(
                "name", text(R.string.home_shelf_name), text(R.string.home_shelf_name_about), R.drawable.ic_rename,
                options = ShelfName.entries.map { text(it.label) },
                selected = shelf.name.ordinal,
                onSelect = { index -> state.change { it.withShelf(shelf.id) { old -> old.copy(name = ShelfName.entries[index]) } } },
            ),
        )
        add(
            RowItem.Choice(
                "height", text(R.string.home_shelf_height), text(R.string.home_shelf_height_about), R.drawable.ic_resize,
                options = listOf(text(R.string.home_shelf_short), text(R.string.home_shelf_tall)),
                selected = shelf.rows - 1,
                onSelect = { index -> state.change { it.withShelf(shelf.id) { old -> old.copy(rows = (index + 1).coerceAtMost(MAX_ROWS)) } } },
            ),
        )
        if (at > 0) {
            add(
                RowItem.Action("up", text(R.string.home_shelf_up), text(R.string.home_shelf_up_about), R.drawable.ic_caret_up) {
                    closing { change { it.withShelfMoved(shelf.id, -1) } }
                },
            )
        }
        if (at < state.layout.shelves.lastIndex) {
            add(
                RowItem.Action("down", text(R.string.home_shelf_down), text(R.string.home_shelf_down_about), R.drawable.ic_caret_down) {
                    closing { change { it.withShelfMoved(shelf.id, 1) } }
                },
            )
        }
        add(
            RowItem.Action("new", text(R.string.home_shelf_new), text(R.string.home_shelf_new_about), R.drawable.ic_plus) {
                closing { addShelfAfter(shelf.id) }
            },
        )
        if (state.layout.shelves.size > 1) {
            add(
                RowItem.Action(
                    "remove", text(R.string.home_shelf_remove), text(R.string.home_shelf_remove_about), R.drawable.ic_trash, isDanger = true,
                ) { closing { change { it.withoutShelf(shelf.id) } } },
            )
        }
    }

    /** A new shelf takes the first name nobody is using, and focus goes to it. */
    private fun addShelfAfter(id: String): PadResult {
        val used = state.layout.shelves.map { it.name }.toSet()
        val shelf = Shelf(newId(), ShelfName.entries.firstOrNull { it !in used } ?: ShelfName.QuickPicks)
        state.change { it.withNewShelfAfter(id, shelf) }
        state.focusOn(shelf.id, ADD_TILE)
        return PadResult.Selected
    }

    private fun change(edit: (HomeLayout) -> HomeLayout): PadResult {
        state.change(edit)
        return PadResult.Selected
    }

    private fun closing(action: () -> PadResult): PadResult {
        app.session.closeMenu()
        return action()
    }
}
