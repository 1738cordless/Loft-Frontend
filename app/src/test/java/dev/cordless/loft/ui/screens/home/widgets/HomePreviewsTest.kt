package dev.cordless.loft.ui.screens.home.widgets

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.pinArtwork
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HomePreviewsTest {
    @Test fun `app images belong to a launcher component not the current label or tile`() {
        val ref = AppRef("pkg", "one", "First")
        assertEquals(ref.pinArtwork().id, AppRef("pkg", "one", "Renamed").pinArtwork().id)
        assertNotEquals(ref.pinArtwork().id, AppRef("pkg", "two", "First").pinArtwork().id)
    }

    @Test fun `app pins prefer matching artwork without losing the custom icon fallback`() {
        assertEquals(MediaKind.Hero, appTileArt(TileSize.Wide).first())
        assertEquals(MediaKind.Cover, appTileArt(TileSize.Tall).first())
        assertEquals(MediaKind.Icon, appTileArt(TileSize.Large).first())
        assertEquals(MediaKind.Icon, appTileArt(TileSize.Small).first())
        for (size in TileSize.entries) {
            assertEquals(setOf(MediaKind.Icon, MediaKind.Cover), appTileArt(size).filterNot { it == MediaKind.Hero }.toSet())
        }
    }

    @Test fun `folder pairs follow the long edge and a square shows four different slots`() {
        assertEquals(mosaic(1, 2, 2), folderMosaic(TileSize.Tall, 2))
        assertEquals(mosaic(2, 1, 2), folderMosaic(TileSize.Wide, 2))
        assertEquals(mosaic(2, 2, 4), folderMosaic(TileSize.Small, 20))
        assertEquals(mosaic(2, 2, 4), folderMosaic(TileSize.Tall, 20))
        assertEquals(mosaic(2, 2, 4), folderMosaic(TileSize.Large, 20))
        assertEquals(emptyList<MosaicPart>(), folderMosaic(TileSize.Large, 0))
    }
}