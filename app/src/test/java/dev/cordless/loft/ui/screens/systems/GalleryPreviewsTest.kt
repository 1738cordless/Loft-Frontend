package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.ArtSource
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.MediaOption
import dev.cordless.loft.data.scrape.ScrapeProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPreviewsTest {
    private val cover = MediaOption(ArtSource.SteamGridDb, MediaKind.Cover, "first")
    private val other = cover.copy(address = "second")

    @Test fun movingCancelsThePreviousOriginalAndDoesNotPublishIt() = runBlocking {
        val events = mutableListOf<String>()
        val bytes = byteArrayOf(2)
        val previews = GalleryPreviews(this) { option ->
            events += option.address
            if (option == cover) try { awaitCancellation() } finally { events += "cancel" }
            Answer.Found(bytes)
        }
        previews.focus(cover) { events += "stale" }
        yield()
        assertEquals(listOf("first"), events)
        previews.focus(other) { events += "tiles" }
        yield()
        assertNull(previews.image(cover))
        assertSame(bytes, previews.image(other))
        assertTrue("cancel" in events)
        assertEquals(listOf("first", "second", "tiles"), events.filterNot { it == "cancel" })
        previews.cancel()
        assertNull(previews.image(other))
    }

    @Test fun selectingWhileDownloadingReusesTheTransferAndSkipsThumbnails() = runBlocking {
        val result = CompletableDeferred<ByteArray>()
        var calls = 0
        val previews = GalleryPreviews(this) { calls++; Answer.Found(result.await()) }
        previews.focus(cover) { error("Should not start thumbnails") }
        val picked = async { previews.forSave(cover) }
        yield()
        val bytes = byteArrayOf(1)
        result.complete(bytes)
        assertSame(bytes, picked.await())
        assertEquals(1, calls)
    }

    @Test fun movingDuringThumbnailFillDropsTheOldImageAndStopsTheQueue() = runBlocking {
        val bytes = byteArrayOf(3)
        var stopped = false
        val previews = GalleryPreviews(this) { if (it == cover) Answer.Found(bytes) else Answer.Failed(ScrapeProblem.NotFound) }
        previews.focus(cover) { try { awaitCancellation() } finally { stopped = true } }
        yield()
        assertSame(bytes, previews.image(cover))
        previews.focus(other) { assertNull(it) }
        assertNull(previews.image(cover))
        yield()
        assertTrue(stopped)
        assertNull(previews.forSave(other))
    }

    @Test fun touchingAnotherTileCannotReuseTheFocusedOriginal() = runBlocking {
        val previews = GalleryPreviews(this) { Answer.Found(byteArrayOf(4)) }
        previews.focus(cover) {}
        yield()
        assertNull(previews.forSave(other))
    }
}