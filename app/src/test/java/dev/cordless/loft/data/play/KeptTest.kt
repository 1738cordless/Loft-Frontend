package dev.cordless.loft.data.play

import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class KeptTest {
    @get:Rule val folder = TemporaryFolder()

    private val file: File get() = folder.root.resolve("play.json")
    private fun store() = FileDocumentStore(file, PlayHistory.serializer(), PlayHistory.SCHEMA_VERSION)
    private val history = played(Triple("a", at("2026-03-10T23:30"), HOUR)).started("b", "nes", FakeClock().now())
    private fun aside() = folder.root.listFiles().orEmpty().filter { "damaged" in it.name }.sortedBy { it.name }

    @Test
    fun `everything survives being saved and read again`() {
        store().write(history)
        assertEquals(Loaded(history), store().read())
        assertEquals(listOf("play.json"), folder.root.list()?.toList())
    }

    @Test
    fun `no file yet is an empty history and no problem`() {
        assertEquals(Loaded<PlayHistory>(null), store().read())
    }

    @Test
    fun `a damaged file is put aside untouched`() {
        listOf("", "{", "[]", "{\"schemaVersion\":1,\"games\":7}", "{\"games\":{}}").forEachIndexed { i, text ->
            file.writeText(text)
            assertEquals(Loaded<PlayHistory>(null, StoreProblem.Damaged), store().read())
            assertFalse(file.exists())
            assertEquals(text, aside()[i].readText())
        }
        // The first ones are the most likely to hold real history, so they are the ones that stay.
        file.writeText("sixth")
        store().read()
        assertEquals(5, aside().size)
        assertEquals("", aside().first().readText())
        assertEquals("sixth", aside().last().readText())
    }

    @Test
    fun `a file from a newer Loft is put aside, not misread`() {
        file.writeText("""{"schemaVersion":99,"games":{}}""")
        assertEquals(Loaded<PlayHistory>(null, StoreProblem.FromNewerLoft), store().read())
        assertEquals(1, aside().size)
    }

    @Test
    fun `a file that cannot be opened is never written over`() = runTest {
        val memory = MemoryStore(history).apply { problem = StoreProblem.Unreadable; saved = null }
        val problems = mutableListOf<StoreProblem>()
        val kept = Kept(memory, PlayHistory(), backgroundScope, problems::add)
        kept.update { it.started("c", "nes", FakeClock().now()) }
        assertFalse(kept.flush())
        assertEquals("c", kept.state.value.open?.gameId)
        assertEquals(0, memory.writes)
        assertEquals(listOf(StoreProblem.Unreadable), problems)
    }

    @Test
    fun `changes made before the file was read are applied on top of it`() = runTest {
        val kept = Kept(MemoryStore(history), PlayHistory(), backgroundScope)
        kept.update { it.copy(open = null) }
        kept.awaitLoaded()
        assertNull(kept.state.value.open)
        assertEquals(HOUR, kept.state.value.of("a").played)
    }

    @Test
    fun `many quick changes become few writes and the last one wins`() = runTest {
        val store = MemoryStore<PlayHistory>()
        val kept = Kept(store, PlayHistory(), backgroundScope)
        kept.awaitLoaded()
        repeat(100) { n -> kept.update { it.copy(count = n + 1L) } }
        assertTrue(kept.flush())
        assertEquals(100L, store.saved?.count)
        assertTrue(store.writes <= 2)
    }

    @Test
    fun `a full disk is reported and the next change is saved again`() = runTest {
        val store = MemoryStore<PlayHistory>().apply { failWrites = true }
        val problems = mutableListOf<StoreProblem>()
        val kept = Kept(store, PlayHistory(), backgroundScope, problems::add)
        kept.update { it.copy(count = 1) }
        assertFalse(kept.flush())
        assertEquals(listOf(StoreProblem.NotSaved), problems)
        store.failWrites = false
        kept.update { it.copy(count = 2) }
        assertTrue(kept.flush())
        assertEquals(2L, store.saved?.count)
    }

    @Test
    fun `changes from many threads are all made`() = runTest {
        val store = MemoryStore<PlayHistory>()
        val kept = Kept(store, PlayHistory(), backgroundScope)
        List(8) { Thread { repeat(500) { kept.update { it.copy(count = it.count + 1) } } }.apply { start() } }.forEach(Thread::join)
        assertTrue(kept.flush())
        assertEquals(4000L, store.saved?.count)
    }

    @Test
    fun `a change can hand back an answer`() = runTest {
        val kept = Kept(MemoryStore(history), PlayHistory(), backgroundScope)
        assertEquals(1, kept.change { it.copy(count = 9) to it.sessions.size })
        runCurrent()
        assertEquals(9L, kept.state.value.count)
    }

    @Test
    fun `ten years of daily play stay small`() {
        val clock = FakeClock()
        var history = PlayHistory()
        repeat(3650) { day ->
            repeat(3) { game ->
                history = history.started("%032x".format((day / 20) * 3 + game), "psx", clock.now())
                clock.pass(HOUR)
                history = history.settled(clock.now(), BERLIN, PlayRules(), false).first
            }
            clock.pass(DAY - 3 * HOUR)
        }
        store().write(history)
        assertTrue("${file.length()} bytes", file.length() < 600_000)
        assertEquals(3650 * 3 * HOUR, history.totalPlayed)
    }
}
