package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.StorageException
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Time here is the test's own clock, so these say how often a scan waits and not how fast this computer is. */
class ScanSpeedTest {
    private val wait = 10L

    private fun library() = FakeTree().apply {
        repeat(20) { folder -> repeat(3) { files("nes/$folder/Game $it.nes") } }
        repeat(30) { files("psx/$it/disc.bin").text("psx/$it/Disc $it.cue", "FILE disc.bin BINARY") }
        files("ps2/Alpha.iso", "roms/megacd/Beta.chd")
    }

    /** Makes every folder and list take [wait], and returns the most that were read at the same time. */
    private fun TestScope.slow(tree: FakeTree, time: () -> Long = { wait }): () -> Int {
        var now = 0
        var most = 0
        val pause: suspend (String) -> Unit = {
            most = maxOf(most, ++now)
            delay(time())
            now--
        }
        tree.beforeList = pause
        tree.beforeRead = pause
        return { most }
    }

    @Test fun `folders and lists are read several at a time`() = runTest {
        val tree = library()
        val most = slow(tree)
        val index = LibraryScanner(Systems, ScanLimits(atOnce = 5)).scan(tree, TREE, null, at = 1)
        assertEquals(92, index.games.size)
        assertEquals(5, most())
        val calls = tree.listed.size + tree.read.size
        assertEquals("nothing is read twice", calls, (tree.listed + tree.read).toSet().size)
        assertTrue("$calls calls took ${currentTime / wait} waits", currentTime / wait <= calls / 5 + 5)
    }

    @Test fun `the index does not depend on what answers first`() = runTest {
        val expected = LibraryScanner(Systems, ScanLimits(atOnce = 1)).scan(library().apply { text("psx/Bad.m3u", "x.chd"); text("nes/a.txt", "") }, TREE, null, at = 1)
        repeat(20) { seed ->
            val tree = library().apply { text("psx/Bad.m3u", "x.chd"); text("nes/a.txt", "") }
            val random = Random(seed)
            slow(tree) { random.nextLong(1, 50) }
            assertEquals(expected, LibraryScanner(Systems, ScanLimits(atOnce = 6)).scan(tree, TREE, null, at = 1))
        }
    }

    @Test fun `cancelling stops at once and starts nothing new`() = runTest {
        val tree = library()
        tree.beforeList = { if (it.startsWith("psx/")) awaitCancellation() }
        lateinit var job: Job
        job = launch { LibraryScanner(Systems).scan(tree, TREE, null, at = 1) }
        delay(1)
        val before = tree.listed.size
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(before, tree.listed.size)
    }

    @Test fun `one failure ends every read`() = runTest {
        val tree = library()
        slow(tree)
        try {
            LibraryScanner(Systems, ScanLimits(documents = 40)).scan(tree, TREE, null, at = 1)
            throw AssertionError("should not have finished")
        } catch (_: StorageException) {
            val then = tree.listed.size
            delay(1000)
            assertEquals(then, tree.listed.size)
        }
    }

    @Test fun `the bar starts once all systems are found, moves inside a large one and never goes back`() = runTest {
        val tree = library().files(*Array(60) { "nes/19/more/$it/Deep.nes" }).folders("megacd")
        slow(tree)
        val seen = mutableListOf<ScanProgress>()
        LibraryScanner(Systems, ScanLimits(progressMillis = 0)) { testScheduler.currentTime }.scan(tree, TREE, null, at = 1, seen::add)
        val shares = seen.dropWhile { it.share == null }.map { it.share!! }
        assertTrue(seen.first().share == null)
        assertTrue("never back", shares.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("no big jumps: ${shares.zipWithNext { a, b -> b - a }.max()}", shares.zipWithNext().all { (a, b) -> b - a < 0.25f })
        assertTrue(shares.toSet().size > 30)
        assertEquals(1f, shares.last())
        assertEquals("the total stays, without the empty folder", setOf(4), seen.dropWhile { it.share == null }.map { it.systemsTotal }.toSet())
        assertEquals(4, seen.last().systemsDone)
    }

    @Test fun `progress is passed on about twelve times a second`() = runTest {
        val tree = library()
        slow(tree)
        var count = 0
        LibraryScanner(Systems, ScanLimits(atOnce = 1)) { testScheduler.currentTime }.scan(tree, TREE, null, at = 1) { count++ }
        assertTrue("$count in $currentTime ms", count <= currentTime / 80 + 2)
        assertTrue(count >= currentTime / 80 / 2)
    }
}
