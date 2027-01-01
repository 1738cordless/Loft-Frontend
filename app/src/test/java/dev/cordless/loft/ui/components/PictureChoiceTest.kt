package dev.cordless.loft.ui.components

import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureChoiceTest {
    private val cover = CachedMedia("game", "sys", MediaKind.Cover, "box", 10L)
    private val title = cover.copy(kind = MediaKind.TitleScreen, path = "title")

    @Test fun `a pending cover owns the tile even after a missing one`() {
        assertEquals(PictureChoice.Face, pictureChoice(emptyList(), 0))
        assertEquals(PictureChoice.Image(cover), pictureChoice(listOf(cover), 0))
    }

    @Test fun `mounting a volume does not mean artwork is missing`() {
        assertEquals(PictureChoice.Waiting, pictureChoice(null, 0))
        assertEquals(PictureChoice.Face, pictureChoice(null, 0, unavailable = true))
    }

    @Test fun `a broken first file goes straight to the next image before the face`() {
        val images = listOf(cover, title)
        assertEquals(PictureChoice.Image(title), pictureChoice(images, 1))
        assertEquals(PictureChoice.Face, pictureChoice(images, 2))
    }
}