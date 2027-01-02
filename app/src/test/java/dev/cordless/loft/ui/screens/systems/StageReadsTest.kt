package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class StageReadsTest {
    @Test fun `a marquee turns for another title or logo but not cache bookkeeping`() {
        val logo = CachedMedia("a", "psx", MediaKind.Logo, "logo", 10L)
        val original = marqueeKey("a", logo)
        assertEquals(original, marqueeKey("a", logo.copy(usedAt = 100L, isFine = true)))
        assertNotEquals(original, marqueeKey("a", logo.copy(addedAt = 1L)))
        assertNotEquals(original, marqueeKey("a", logo.copy(path = "replacement")))
        assertNotEquals(original, marqueeKey("a", null))
        assertNotEquals(marqueeKey("a", null), marqueeKey("b", null))
    }

    @Test fun `platform fallback does not bring another game's marquee or survive a crop change`() {
        val a = Subject("psx", "a")
        val b = Subject("psx", "b")
        val platform = CachedMedia(platformArtId("psx"), "psx", MediaKind.Hero, "paper", 10L)
        val logo = platform.copy(gameId = "a", kind = MediaKind.Logo, path = "logo")
        val screenshot = platform.copy(gameId = "b", kind = MediaKind.Screenshot, path = "screen")
        val look = ShelfLook()
        fun target(subject: Subject, vararg files: CachedMedia) =
            wish(subject, look, files.associateBy { MediaKey(it.gameId, it.kind) })
        val first = target(a, platform, logo)
        val second = target(b, platform, logo)
        assertSame(first.hero, second.hero)
        assertSame(logo, first.logo)
        assertNull(second.logo)
        assertNotEquals(first, second)
        assertSame(screenshot, target(b, platform, screenshot).hero)
        assertNotEquals(second, target(b, platform.copy(framing = Framing(zoom = 2f))))
        assertNotEquals(second, target(b, platform.copy(addedAt = 1L)))
    }

    @Test fun `matching panel reads share only the in-flight pixels`() = runTest {
        val reads = StageReads<Any> { true }
        val result = CompletableDeferred<Any>()
        val top = async { reads.read("banner:1:3840x1240") { result.await() } }
        val bottom = async { reads.read("banner:1:3840x1240") { error("second decode") } }
        runCurrent()
        // Different versions and pixel requirements never queue behind this load.
        assertEquals("new", reads.read("banner:2:3840x1240") { "new" })
        assertEquals("small", reads.read("banner:1:1920x1080") { "small" })
        result.complete(Any())
        assertSame(top.await(), bottom.await())
        assertEquals("fresh", reads.read("banner:1:3840x1240") { "fresh" })
    }

    @Test fun `cancelled preload hands off to focus and a departed waiter never loads`() = runTest {
        val reads = StageReads<String> { true }
        val preload = async { reads.read("banner") { awaitCancellation() } }
        val gone = async { reads.read("banner") { error("obsolete") } }
        val focused = async { reads.read("banner") { "focused" } }
        runCurrent()
        gone.cancelAndJoin()
        preload.cancelAndJoin()
        assertEquals("focused", focused.await())
    }

    @Test fun `mutable drawables are never shared by two painters`() = runTest {
        val reads = StageReads<String> { false }
        val result = CompletableDeferred<String>()
        val first = async { reads.read("animated") { result.await() } }
        val second = async { reads.read("animated") { "second" } }
        runCurrent()
        result.complete("first")
        assertEquals("first", first.await())
        assertEquals("second", second.await())
    }
}