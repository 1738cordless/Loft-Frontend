package dev.cordless.loft.ui.screens.home.widgets

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.Shelf
import dev.cordless.loft.ui.screens.home.shelves.ShelfName
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.shelves.newId

/** Every kind of thing a shelf can hold. [gallery] is what the "Add" screen offers, in order. */
class HomeWidgets(val gallery: List<LoftWidget>, private val appWidget: LoftWidget, gameWidget: LoftWidget, private val shelfWidget: LoftWidget) {
    private val byId = (gallery + appWidget + gameWidget + shelfWidget).associateBy { it.id }

    fun of(tile: Tile): LoftWidget = byId.getValue(tile.widget)
    fun knows(tile: Tile): Boolean = tile.widget in byId && (tile.widget != appWidget.id || tile.app != null) && (tile.widget != shelfWidget.id || tile.shelf != null)
    /** True for what is neither an app nor a game nor a shelf, but something of Loft's own. */
    fun isWidget(id: String): Boolean = gallery.any { it.id == id }
    fun sizesOf(tile: Tile): List<TileSize> = of(tile).sizes

    fun newTile(widget: LoftWidget) = Tile(newId(), widget.id, widget.firstSize)
    fun newTile(game: GamePin) = Tile(newId(), GamePin.WIDGET, TileSize.Small, game = game)
    fun newTile(shelf: ShelfPin, id: String = newId()) = Tile(id, shelfWidget.id, shelfWidget.firstSize, shelf = shelf)
    fun newTile(app: AppRef) = Tile(newId(), appWidget.id, appWidget.firstSize, app = app)
}

/** What Home looks like before anyone has touched it. */
fun firstLayout() = HomeLayout(
    shelves = listOf(
        Shelf(
            newId(), ShelfName.RightNow, rows = 2,
            tiles = listOf(
                Tile(newId(), "continue_playing", TileSize.Wide),
                Tile(newId(), "playtime", TileSize.Wide),
                Tile(newId(), "clock", TileSize.Small),
                Tile(newId(), "systems", TileSize.Small),
                Tile(newId(), "picture", TileSize.Large),
                Tile(newId(), "recently_played", TileSize.Wide),
            ),
        ),
        Shelf(newId(), ShelfName.MyApps),
    ),
)
