package dev.cordless.loft.ui.screens.home.shelves

import kotlin.random.Random

/** In tests a widget's name is its list of sizes: "SW" comes small or wide. */
fun testSizes(tile: Tile): List<TileSize> = tile.widget.map { letter ->
    when (letter) {
        'S' -> TileSize.Small
        'T' -> TileSize.Tall
        'W' -> TileSize.Wide
        'L' -> TileSize.Large
        else -> TileSize.Huge
    }
}

fun tile(id: String, size: TileSize, sizes: String = "STWLH") = Tile(id, sizes, size)
fun shelf(id: String, rows: Int, vararg tiles: Tile) = Shelf(id, ShelfName.QuickPicks, rows, tiles.toList())
fun small(id: String) = tile(id, TileSize.Small)
fun wide(id: String) = tile(id, TileSize.Wide)
fun tall(id: String) = tile(id, TileSize.Tall)
fun large(id: String) = tile(id, TileSize.Large)

fun pack(shelf: Shelf) = ShelfPacker.pack(shelf, ::testSizes)

fun randomShelf(random: Random, id: String, rows: Int = random.nextInt(1, 3)) =
    Shelf(id, ShelfName.QuickPicks, rows, List(random.nextInt(0, 14)) { tile("$id-$it", TileSize.entries.random(random)) })

fun PackedShelf.isTaken(col: Int, row: Int) = slots.any { col in it.col until it.endCol && row in it.row until it.endRow }
