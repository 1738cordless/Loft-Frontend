package dev.cordless.loft.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.ADD_TILE
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeState
import dev.cordless.loft.ui.screens.home.shelves.MAX_ROWS
import dev.cordless.loft.ui.screens.home.shelves.Shelf
import dev.cordless.loft.ui.screens.home.shelves.ShelfName
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.shelves.newId
import dev.cordless.loft.ui.screens.home.shelves.withNewShelfAfter
import dev.cordless.loft.ui.screens.home.shelves.withShelf
import dev.cordless.loft.ui.screens.home.shelves.withShelfMoved
import dev.cordless.loft.ui.screens.home.shelves.withoutShelf
import dev.cordless.loft.ui.screens.home.shelves.withoutTile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** The four sizes, side by side, each drawn as the shape it takes on a shelf. */
fun sizeCards(chosen: TileSize, onOpen: (() -> PadResult)? = null, inUse: TileSize? = null, onSelect: (TileSize) -> Unit) = RowItem.Cards(
    "size", text(R.string.home_size), text(if (inUse == null) R.string.home_size_about else R.string.home_size_take),
    options = TileSize.entries.map { text(it.label) },
    marks = TileSize.entries.map { OptionMark.Shape(it.cols, it.rows) },
    selected = chosen.ordinal,
    onSelect = { onSelect(TileSize.entries[it]) },
    onOpen = onOpen,
    current = inUse?.ordinal,
)

/** The size being looked at for one tile. It only becomes the tile's own with A. */
internal class SizeTrial {
    private var tileId by mutableStateOf<String?>(null)
    private var size by mutableStateOf<TileSize?>(null)

    fun sizeOf(tile: Tile, now: TileSize): TileSize = size?.takeIf { tileId == tile.id } ?: now

    fun look(tile: Tile, at: TileSize) {
        tileId = tile.id
        size = at
    }

    fun end() {
        tileId = null
        size = null
    }

    /** Looking somewhere else in the menu is not choosing. */
    @Composable
    fun EndsAway(row: String?) = LaunchedEffect(row) { if (row != "size") end() }
}

/** The pages of Home. Rows are built from the layout as it is now, so every value is current. */
class HomeMenus(
    private val app: AppContainer,
    private val state: HomeState,
    private val widgets: HomeWidgets,
    private val openPicker: () -> PadResult,
) {
    private val trial = SizeTrial()

    // Start: what has focus

    fun subject(): SheetFace? {
        val tile = state.focusedTile ?: return state.focusedShelf?.let { shelfFace(it) }
        return tileFace(tile)
    }

    fun subjectRows(): List<RowItem> {
        val tile = state.focusedTile
        return buildList {
            val verb = if (tile == null) text(R.string.home_add) else widgets.of(tile).verb(tile)
            if (verb != null) {
                add(
                    RowItem.Action(
                        "open", verb, tile?.let { widgets.of(it).verbAbout(it) } ?: text(R.string.home_add_about),
                        if (tile == null) R.drawable.ic_plus else R.drawable.ic_external, isFeature = true,
                        hue = tile?.let { widgets.of(it).tint(it) } ?: BoxHues.Play,
                        art = tile?.let { { widgets.of(it).BoxArt(it) } },
                    ) { closing { if (tile == null) openPicker() else widgets.of(tile).open(tile) } },
                )
            }
            add(
                RowItem.Action(
                    "customize", text(R.string.hint_customize), text(R.string.home_customize_about), R.drawable.ic_rename, hue = BoxHues.Look,
                ) {
                    app.session.openMenu(details(onClosed = app.session::openStartMenu) ?: return@Action PadResult.Edge)
                    PadResult.Opened
                },
            )
            if (tile != null) add(moveRow(tile))
        }
    }

    // Select: everything about it

    fun details(onClosed: () -> Unit = {}): MenuSpec? {
        val tileId = state.focusedTile?.id
        val shelfId = state.focusedShelf?.id ?: return null
        if (tileId == null) return MenuSpec({ shelf(shelfId)?.let(::shelfFace) ?: Gone }, null, onClosed) { shelfRows(shelfId) }
        return MenuSpec({ state.layout.tile(tileId)?.let(::tileFace) ?: Gone }, null, onClosed) {
            state.layout.tile(tileId)?.let { tile ->
                listOf(RowItem.Header("tile", text(R.string.menu_home_tile), R.drawable.ic_app, isTab = true)) + tileRows(tile) + removeRow(tile) +
                    shelfRows(shelfId)
            }.orEmpty()
        }
    }

    fun open(): PadResult {
        app.session.openMenu(details() ?: return PadResult.Edge)
        return PadResult.Opened
    }

    private fun tileFace(tile: Tile): SheetFace {
        val widget = widgets.of(tile)
        return SheetFace(
            widget.name(tile), state.layout.shelfOf(tile.id)?.let { text(it.name.label) }, widget.tint(tile),
            art = { size -> widget.Art(tile, size) },
            poster = { row ->
                val now = state.layout.tile(tile.id) ?: tile
                trial.EndsAway(row)
                TilePoster(widget, now, trial.sizeOf(now, state.sizeOf(now)), showsTile = row == "size")
            },
            fillsStage = true,
        )
    }

    private fun shelfFace(shelf: Shelf) = SheetFace(
        text(shelf.name.label), text(R.string.home_shelf_options), SystemHues[0],
        art = { size -> IconPlate(R.drawable.ic_shelf, SystemHues[0], size) },
        poster = { IconPlate(R.drawable.ic_shelf, SystemHues[0], PosterMark) },
    )

    private fun shelf(id: String) = state.layout.shelves.firstOrNull { it.id == id }

    private fun tileRows(tile: Tile): List<RowItem> = buildList {
        val widget = widgets.of(tile)
        val now = state.sizeOf(tile)
        val wanted = trial.sizeOf(tile, now)
        add(sizeCards(wanted, { take(wanted != now) { state.resize(tile.id, wanted) } }, inUse = now) { size -> trial.look(tile, size) })
        // A photo picker covers Loft, so the page steps aside for it. Anything else stays on the page.
        addAll(widget.options(tile).map { row -> if (row is RowItem.Action) row.copy(onOpen = { closing(row.onOpen) }) else row })
        add(moveRow(tile))
    }

    private fun take(isNew: Boolean, change: () -> Unit): PadResult {
        trial.end()
        if (isNew) change()
        return if (isNew) PadResult.Selected else PadResult.Quiet
    }

    private fun moveRow(tile: Tile) =
        RowItem.Action("move", text(R.string.home_move), text(R.string.home_move_about), R.drawable.ic_move, hue = BoxHues.Screen) {
            closing { if (state.pickUp(tile.id)) PadResult.EditOn else PadResult.Edge }
        }

    private fun removeRow(tile: Tile) =
        RowItem.Action("remove", text(R.string.home_remove), text(R.string.home_remove_about), R.drawable.ic_trash, isDanger = true) {
            closing { change { it.withoutTile(tile.id) } }
        }

    private fun shelfRows(shelfId: String): List<RowItem> = buildList {
        val shelf = shelf(shelfId) ?: return@buildList
        val at = state.layout.shelves.indexOf(shelf)
        add(RowItem.Header("shelf", text(R.string.menu_home_shelf), R.drawable.ic_shelf, isTab = true))
        add(
            RowItem.Choice(
                "name", text(R.string.home_shelf_name), text(R.string.home_shelf_name_about), R.drawable.ic_rename,
                options = ShelfName.entries.map { text(it.label) },
                selected = shelf.name.ordinal, span = BoxSpan.Wide,
                onSelect = { index -> state.change { it.withShelf(shelf.id) { old -> old.copy(name = ShelfName.entries[index]) } } },
            ),
        )
        add(
            RowItem.Choice(
                "height", text(R.string.home_shelf_height), text(R.string.home_shelf_height_about), R.drawable.ic_resize,
                options = listOf(text(R.string.home_shelf_short), text(R.string.home_shelf_tall)),
                selected = shelf.rows - 1, span = BoxSpan.Wide,
                onSelect = { index -> state.change { it.withShelf(shelf.id) { old -> old.copy(rows = (index + 1).coerceAtMost(MAX_ROWS)) } } },
            ),
        )
        if (at > 0) {
            add(
                RowItem.Action("up", text(R.string.home_shelf_up), text(R.string.home_shelf_up_about), R.drawable.ic_caret_up) {
                    change { it.withShelfMoved(shelf.id, -1) }
                },
            )
        }
        if (at < state.layout.shelves.lastIndex) {
            add(
                RowItem.Action("down", text(R.string.home_shelf_down), text(R.string.home_shelf_down_about), R.drawable.ic_caret_down) {
                    change { it.withShelfMoved(shelf.id, 1) }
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
                    "remove shelf", text(R.string.home_shelf_remove), text(R.string.home_shelf_remove_about), R.drawable.ic_trash, isDanger = true,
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

    private companion object {
        /** For the moment between something being removed and its page being gone. */
        val Gone = SheetFace(text(""))
    }
}

/** A picture in the middle of a coloured box, clear of the name on its lower edge. */
@Composable
internal fun PictureInBox(art: @Composable (Dp) -> Unit) = Box(Modifier.fillMaxSize().padding(bottom = Space.x8), Alignment.Center) { art(InBox) }

private val InBox = 104.dp
