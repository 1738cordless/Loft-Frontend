package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.ArtSource
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.MediaOption
import dev.cordless.loft.data.scrape.ScrapeProblem
import java.io.File
import kotlinx.coroutines.CancellationException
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

    @Test fun onlyUnfocusedCellsCanUseGridFiles() = runBlocking {
        val file = File("thumbnail.webp")
        val result = CompletableDeferred<ByteArray>()
        val previews = GalleryPreviews(this) { Answer.Found(result.await()) }
        previews.focus(cover) {}
        assertSame(file, galleryModel(null, file))
        assertSame(GalleryPreview.Loading, previews.preview(cover))
        assertNull(galleryModel(previews.preview(cover), file))
        val bytes = byteArrayOf(1)
        result.complete(bytes)
        yield()
        assertSame(bytes, galleryModel(previews.preview(cover), null))
        assertSame(bytes, galleryModel(previews.preview(cover), file))
        assertNull(galleryModel(previews.preview(other), file))
        previews.cancel()
    }

    @Test fun failedOriginalDoesNotPromoteTheThumbnailOrLeaveThePreviewLoading() = runBlocking {
        val previews = GalleryPreviews(this) { Answer.Failed(ScrapeProblem.NotFound) }
        previews.focus(cover) {}
        yield()
        assertSame(GalleryPreview.Unavailable, previews.preview(cover))
        assertNull(galleryModel(previews.preview(cover), File("thumbnail.webp")))
        previews.focus(other) {}
        assertSame(GalleryPreview.Loading, previews.preview(other))
        previews.cancel()
    }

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
        assertSame(bytes, previews.image(cover))
        assertEquals(1, calls)
        previews.cancel()
    }

    @Test fun returningFromSaveResumesTheGridWithoutRestartingThePicture() = runBlocking {
        val bytes = byteArrayOf(1)
        var calls = 0
        val previews = GalleryPreviews(this) { calls++; Answer.Found(bytes) }
        previews.focus(cover) {}
        yield()
        val shown = previews.preview(cover)
        assertSame(bytes, previews.forSave(cover))
        var resumed = false
        previews.focus(cover) { resumed = it === bytes }
        assertSame(shown, previews.preview(cover))
        yield()
        assertTrue(resumed)
        assertEquals(1, calls)
        previews.cancel()
    }

    @Test fun cancellingSaveBeforeDecodeLetsTheSameOriginalFinish() = runBlocking {
        val pending = CompletableDeferred<ByteArray>()
        var calls = 0
        val previews = GalleryPreviews(this) { calls++; Answer.Found(pending.await()) }
        previews.focus(cover) { error("original grid fill was cancelled") }
        val save = async { previews.forSave(cover) }
        yield()
        save.cancel()
        val resumed = CompletableDeferred<ByteArray?>()
        previews.focus(cover) { resumed.complete(it) }
        val bytes = byteArrayOf(5)
        pending.complete(bytes)
        assertSame(bytes, resumed.await())
        assertEquals(1, calls)
        previews.cancel(keepImage = true)
        assertSame(bytes, previews.image(cover))
        assertNull(previews.forSave(cover))
        previews.cancel()
        assertNull(previews.image(cover))
    }

    @Test fun fastReversalRejectsEvenALateSuccessForTheSameAddress() = runBlocking {
        val previous = byteArrayOf(1)
        val current = byteArrayOf(2)
        var calls = 0
        val previews = GalleryPreviews(this) {
            if (++calls == 1) {
                try { awaitCancellation() } catch (_: CancellationException) { Answer.Found(previous) }
            } else Answer.Found(current)
        }
        previews.focus(cover) { error("obsolete fill") }
        yield()
        previews.focus(other) { error("obsolete fill") }
        previews.focus(cover) {}
        yield()
        assertSame(current, previews.image(cover))
        assertNull(previews.image(other))
        previews.cancel()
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