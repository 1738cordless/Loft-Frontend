package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.ArtSource
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.data.scrape.KeepingConverter
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.pngOf
import dev.cordless.loft.ui.components.RowListState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecenterControllerTest {
    @get:Rule val folder = TemporaryFolder()
    private val wide = CachedMedia("game", "psx", MediaKind.Hero, "one.webp", 100, 2000, 1000)
    private fun editor() = RecenterController(wide) { 1f }

    @Test fun `only a cover or background with known dimensions can open the editor`() {
        assertEquals(listOf(MediaKind.Cover, MediaKind.Hero), recenterKinds)
        assertTrue(wide.canRecenter)
        assertTrue(wide.copy(kind = MediaKind.Cover).canRecenter)
        assertTrue(!wide.copy(kind = MediaKind.Icon).canRecenter)
        assertTrue(!wide.copy(height = 0).canRecenter)
    }

    @Test fun `the chooser skips missing covers and opens the background directly`() {
        val opened = mutableListOf<MediaKind>()
        val list = RowListState(4) {
            recenterChoices("game", { it == MediaKind.Hero }) { opened.add(it); PadResult.Opened }
        }
        assertEquals(MediaKind.Hero.name, list.focused?.id)
        assertEquals(PadResult.Edge, list.activate(0))
        assertEquals(PadResult.Opened, list.onPad(PadEvent(PadAction.Open)))
        assertEquals(listOf(MediaKind.Hero), opened)
    }

    @Test fun `a finger moves the image not the window and interrupts the held direction`() {
        val edit = editor()
        edit.input(PadEvent(PadAction.Left))
        edit.touch(edit.now.gesture(0.2f, -0.1f, 1.5f, 2f, 1f))
        assertNull(edit.direction)
        assertTrue(edit.now.x < 0f && edit.now.y > 0f)
        assertEquals(1.5f, edit.now.zoom, 0f)
    }

    @Test fun `Back keeps the last draft after reopening without writing intermediate positions`() = runBlocking {
        val root = folder.newFolder()
        var time = 1L
        fun cache() = MediaCache(root, KeepingConverter, Dispatchers.IO, { Long.MAX_VALUE }, { time++ })
        val store = cache()
        val kind = MediaKind.Cover
        store.put("game", "psx", kind, pngOf(), ArtSource.Player)
        val original = requireNotNull(store.find("game", kind))
        val edit = RecenterController(original) { 1f }
        edit.input(PadEvent(PadAction.NextTab))
        edit.input(PadEvent(PadAction.Down))
        assertEquals(original, store.find("game", kind))
        assertEquals(PadResult.Ignored, edit.input(PadEvent(PadAction.Back))) // Shell invokes onClosed.
        edit.save(store)
        val reopened = cache()
        reopened.load()
        assertEquals(edit.now, reopened.find("game", kind)?.framing)
        // A later draft that was opened on the old version cannot overwrite a replacement.
        store.put("game", "psx", kind, pngOf(mark = 1), ArtSource.Player)
        edit.save(store)
        assertEquals(Framing(), store.find("game", kind)?.framing)
    }

    @Test fun `settling artwork quality does not discard an in flight edit`() = runBlocking {
        val store = MediaCache(folder.newFolder(), KeepingConverter, Dispatchers.IO, { Long.MAX_VALUE })
        store.put("game", "psx", MediaKind.Hero, pngOf(1920, 1080), ArtSource.Player)
        val original = requireNotNull(store.find("game", MediaKind.Hero))
        val edit = RecenterController(original) { 1f }
        edit.input(PadEvent(PadAction.NextTab))
        store.settle(original)
        edit.save(store)
        assertEquals(original.copy(checkedHero = true, isFine = true, framing = edit.now), store.find("game", MediaKind.Hero))
    }

    @Test fun `immediate reopen queues behind Back even when another write owns the cache`() = runTest {
        val io = StandardTestDispatcher(testScheduler, name = "cache")
        val store = MediaCache(folder.newFolder(), KeepingConverter, io, { Long.MAX_VALUE })
        val kind = MediaKind.Cover
        store.put("game", "psx", kind, pngOf(), ArtSource.Player)
        val edit = RecenterController(requireNotNull(store.find("game", kind))) { 1f }
        edit.input(PadEvent(PadAction.NextTab))
        launch(start = CoroutineStart.UNDISPATCHED) { store.flush() }
        launch(start = CoroutineStart.UNDISPATCHED) { edit.save(store) }
        val opening = async(start = CoroutineStart.UNDISPATCHED) { store.forEditing("game", kind) }
        assertTrue(!opening.isCompleted)
        val next = RecenterController(requireNotNull(opening.await())) { 1f }
        assertEquals(edit.now, next.now)
        next.input(PadEvent(PadAction.NextTab))
        next.save(store)
        assertEquals(next.now, store.find("game", kind)?.framing)
    }

    @Test fun `motion starts on the press and advances between repeats at the same speed on either panel`() {
        fun afterHold(frames: Int, millis: Long): Float {
            val edit = editor()
            assertEquals(PadResult.Moved, edit.input(PadEvent(PadAction.Right)))
            val tap = edit.now
            assertTrue(tap.x < 0f)
            repeat(frames) { edit.advance(PadAction.Right, millis) }
            val held = edit.now
            assertTrue(held.x < tap.x)
            assertEquals(PadResult.Quiet, edit.input(PadEvent(PadAction.Right, isRepeat = true)))
            edit.advance(null, millis)
            assertEquals(held, edit.now)
            assertNull(edit.direction)
            return held.x
        }
        assertEquals(afterHold(12, 16), afterHold(24, 8), 0.00001f)
    }

    @Test fun `a reversal responds immediately and a blocked axis does not spin the frame clock`() {
        val edit = editor()
        edit.input(PadEvent(PadAction.Right))
        edit.advance(PadAction.Right, 16)
        val right = edit.now.x
        edit.input(PadEvent(PadAction.Left))
        assertTrue(edit.now.x > right)
        assertEquals(PadResult.Edge, edit.input(PadEvent(PadAction.Up)))
        assertNull(edit.direction)
        assertEquals(PadResult.Moved, edit.input(PadEvent(PadAction.NextTab)))
        assertEquals(PadResult.Moved, edit.input(PadEvent(PadAction.Up)))
        assertTrue(edit.now.y > 0f)
        assertEquals(PadResult.Moved, edit.input(PadEvent(PadAction.Favourite)))
        assertEquals(Framing(), edit.now)
        assertNull(edit.direction)
    }
}