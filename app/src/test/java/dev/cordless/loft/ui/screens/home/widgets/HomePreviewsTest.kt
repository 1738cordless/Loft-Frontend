package dev.cordless.loft.ui.screens.home.widgets

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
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

    @Test fun `a folder preview follows its name count and visible games but ignores changes beyond them`() {
        val system = SystemDef("psx", "PlayStation", "PS1", listOf("psx"), listOf("cue"), 1f)
        val games = List(6) { Game("id$it", system.id, "Game $it") }
        val folder = SystemEntry(system, games, isSample = false)
        val preview = folder.folderPreview()
        assertEquals(6, preview.count)
        assertEquals(games.take(4), preview.games)
        assertEquals(preview, folder.copy(games = games.take(4) + games.takeLast(2).reversed()).folderPreview())
        assertNotEquals(preview, folder.copy(games = games.dropLast(1)).folderPreview())
        assertNotEquals(preview, folder.copy(games = games.reversed()).folderPreview())
        assertNotEquals(preview, folder.copy(system = system.copy(name = "PS1")).folderPreview())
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