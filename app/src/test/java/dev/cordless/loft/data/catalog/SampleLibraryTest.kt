package dev.cordless.loft.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleLibraryTest {
    private val samples = SampleLibrary { "Sample game $it" }
    private val system = SystemDef("nes", "Name", "NES", listOf("nes"), listOf("nes"), 0.72f)

    @Test
    fun `each system gets twenty games that say they are samples`() {
        val entry = samples.entriesFor(listOf(system)).single()
        assertTrue(entry.isSample)
        assertEquals((1..20).map { "Sample game $it" }, entry.games.map { it.title })
        assertEquals(20, entry.games.map { it.id }.distinct().size)
        assertTrue(entry.games.all { it.systemId == "nes" })
    }

    @Test
    fun `the long list has five hundred games of its own`() {
        val entry = samples.longList("Long list test")
        assertEquals(500, entry.games.map { it.id }.distinct().size)
        assertTrue(entry.isSample)
    }

    @Test
    fun `names sort the way people expect`() {
        val sorted = listOf("Sample 10", "sample 2", "Sample 1", "Apple", "Sample 2b").sortedWith(NaturalOrder)
        assertEquals(listOf("Apple", "Sample 1", "sample 2", "Sample 2b", "Sample 10"), sorted)
    }

    @Test
    fun `very long numbers and leading zeros are fine`() {
        val long = "Game 99999999999999999999999"
        assertTrue(NaturalOrder.compare("Game 5", long) < 0)
        assertEquals(0, NaturalOrder.compare("Game 007", "Game 7"))
    }
}
