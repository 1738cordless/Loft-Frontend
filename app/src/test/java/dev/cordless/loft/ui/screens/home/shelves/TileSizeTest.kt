package dev.cordless.loft.ui.screens.home.shelves

import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Test

class TileSizeTest {
    private fun sizeSavedAs(name: String): TileSize =
        LoftJson.decodeFromString(Tile.serializer(), """{"id":"a","widget":"clock","size":"$name"}""").size

    @Test
    fun `there are four sizes`() = assertEquals(
        listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2), TileSize.entries.map { it.cols to it.rows },
    )

    @Test
    fun `a home saved by Loft 0_1 keeps its sizes, and the one that is gone becomes big`() {
        TileSize.entries.forEach { assertEquals(it, sizeSavedAs(it.name)) }
        assertEquals(TileSize.Large, sizeSavedAs("Huge"))
        assertEquals(TileSize.Small, sizeSavedAs("Something else"))
    }

    @Test
    fun `every size can be chosen on a short shelf, which grows only when it must`() {
        val layout = HomeLayout(shelves = listOf(shelf("s", 1, small("a"), small("b"))))
        assertEquals(1, layout.resized("a", TileSize.Wide).shelves[0].rows)
        assertEquals(2, layout.resized("a", TileSize.Tall).shelves[0].rows)
        val big = layout.resized("a", TileSize.Large)
        assertEquals(2, big.shelves[0].rows)
        assertEquals(TileSize.Large, big.tile("a")?.size)
        assertEquals(TileSize.Small, big.tile("b")?.size)
        assertEquals("a shelf never shrinks by itself", 2, big.resized("a", TileSize.Small).shelves[0].rows)
    }
}
