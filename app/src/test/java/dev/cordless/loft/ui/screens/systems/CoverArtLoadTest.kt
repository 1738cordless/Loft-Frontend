package dev.cordless.loft.ui.screens.systems

import coil3.decode.DataSource
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.PictureChoice
import dev.cordless.loft.ui.components.pictureChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtLoadTest {
    @Test fun `only a newly decoded cover needs an entrance`() {
        assertFalse(needsCoverFade(null))
        assertFalse(needsCoverFade(DataSource.MEMORY_CACHE))
        assertTrue(needsCoverFade(DataSource.DISK))
    }

    @Test fun `platform fallback reads the indexed logo then its own icon then the face`() {
        val logo = CachedMedia("platform-one", "one", MediaKind.Logo, "logo", 10L)
        val icon = logo.copy(kind = MediaKind.Icon, path = "icon")
        val other = logo.copy(gameId = "platform-two", path = "another")
        val index = listOf(icon, other, logo).associateBy { MediaKey(it.gameId, it.kind) }
        val images = indexedArt(index, logo.gameId, CardMarks)
        assertEquals(PictureChoice.Image(logo), pictureChoice(images, 0))
        assertEquals(PictureChoice.Image(icon), pictureChoice(images, 1))
        assertEquals(PictureChoice.Face, pictureChoice(images, 2))
        assertTrue(indexedArt(index, "platform-missing", CardMarks).isEmpty())
    }
}