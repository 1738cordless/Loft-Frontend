package dev.cordless.loft.data.emulators

import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchDoctorTest {
    private fun entry(at: Long, problem: LaunchProblem? = null) = LaunchLogEntry(at, "g$at", "alpha", "rom", problem = problem)

    @Test
    fun `ids are unique, and the saved word is the id`() {
        assertEquals(10, LaunchProblem.entries.map { it.id }.distinct().size)
        assertEquals(LaunchFix.entries.size, LaunchFix.entries.map { it.id }.distinct().size)
        LaunchProblem.entries.forEach { assertEquals("\"${it.id}\"", LoftJson.encodeToString(LaunchProblem.serializer(), it)) }
    }

    @Test
    fun `another emulator is only offered when there is one`() {
        LaunchProblem.entries.forEach { assertFalse(it.id, LaunchFix.PickEmulator in diagnose(it).fixes) }
        assertTrue(LaunchFix.PickEmulator in diagnose(LaunchProblem.NotInstalled, hasOthers = true).fixes)
    }

    @Test
    fun `the diagnosis carries what the player needs to know`() {
        val diagnosis = diagnose(LaunchProblem.NotInstalled, EmulatorOption(emulator("one")))
        assertEquals("Name of one", diagnosis.emulatorName)
        assertEquals("https://example.org/one", diagnosis.officialSource)
        assertEquals(listOf("rom", "zip"), diagnosis.supportedExtensions)
        assertEquals(LaunchFix.GetEmulator, diagnosis.fixes.first())
    }

    @Test
    fun `without a pick the best missing emulator is named, each one once`() {
        val cores = listOf(CoreDef("c1", "Core 1", listOf("alpha")), CoreDef("c2", "Core 2", listOf("alpha")))
        val home = EmulatorSet(listOf(emulator("home", cores = cores))).options
        val diagnosis = diagnose(LaunchProblem.NotInstalled, missing = listOf(EmulatorOption(emulator("one"))) + home)
        assertEquals("Name of one" to "https://example.org/one", diagnosis.emulatorName to diagnosis.officialSource)
        assertEquals(listOf("one", "home"), diagnosis.missing.map { it.id })
        val type = diagnose(LaunchProblem.FileTypeUnsupported, missing = home)
        assertEquals("nothing installed is to blame by name", null, type.emulatorName)
        assertEquals(listOf(LaunchFix.GetEmulator), type.fixes)
        val picked = diagnose(LaunchProblem.NotInstalled, EmulatorOption(emulator("two")), missing = home)
        assertEquals("the pick is what is missing", "Name of two", picked.emulatorName)
    }

    @Test
    fun `a file without an ending is not a file type to show`() {
        val option = EmulatorOption(emulator("one", extensions = listOf("", "iso")))
        assertEquals(listOf("iso"), diagnose(LaunchProblem.FileTypeUnsupported, option).supportedExtensions)
    }

    @Test
    fun `the log keeps the newest fifty`() {
        val log = (1L..60L).fold(LaunchLog()) { log, at -> log.plus(entry(at)) }
        assertEquals((60L downTo 11L).toList(), log.entries.map { it.startedAt })
    }

    @Test
    fun `only a quick return marks a launch, and only the newest`() {
        val log = LaunchLog().plus(entry(100)).plus(entry(10_000))
        val marked = log.returned(10_900)
        assertEquals(LaunchProblem.ClosedAtOnce, marked.entries[0].problem)
        assertNull(marked.entries[1].problem)
        assertEquals(log, log.returned(15_000))
        assertEquals("the clock was set back", log, log.returned(9_000))
        assertEquals(LaunchLog(), LaunchLog().returned(5))
        val refused = LaunchLog().plus(entry(10_000, LaunchProblem.Refused))
        assertEquals(refused, refused.returned(10_100))
    }

    @Test
    fun `the log survives being saved, and an unknown reason from a newer version`() {
        val log = LaunchLog().plus(entry(1, LaunchProblem.NeedsFilePath))
        val json = LoftJson.encodeToString(LaunchLog.serializer(), log)
        assertEquals(log, LoftJson.decodeFromString(LaunchLog.serializer(), json))
        assertNull(LoftJson.decodeFromString(LaunchLog.serializer(), json.replace("needs_file_path", "new_reason")).entries.single().problem)
    }
}
