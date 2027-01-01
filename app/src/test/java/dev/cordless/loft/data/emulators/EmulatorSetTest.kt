package dev.cordless.loft.data.emulators

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorSetTest {
    private fun own(vararg names: Pair<String, String>) = """{"schemaVersion":1,"catalogVersion":"mine","emulators":[${
        names.joinToString(",") { (id, name) ->
            """{"id":"$id","name":"$name","packages":["my.$id"],"officialSource":"https://example.org","systems":["psx"],
            "profiles":[{"id":"view","activity":"my.app.Play","action":"a.VIEW","data":"{file.uri}","handover":"contentUri","grantReadUri":true}]}"""
        }
    }]}"""

    @Test
    fun `an own entry wins, new ones are added and the rest stays`() {
        val loaded = loadEmulators(bundledText(), own("duckstation" to "Mine", "extra" to "Extra"))
        assertEquals(emptyList<String>(), loaded.problems)
        assertEquals("Mine", loaded.set.option("duckstation")!!.emulator.name)
        assertEquals(listOf("my.duckstation"), loaded.set.option("duckstation")!!.emulator.packages)
        assertEquals("extra", loaded.set.emulators.last().id)
        assertEquals(bundled().emulators.size + 1, loaded.set.emulators.size)
        assertEquals(bundled().catalogVersion, loaded.catalogVersion)
    }

    @Test
    fun `a bad own file is left out as a whole`() {
        listOf("{ not json", "", own("extra" to "Extra", "duckstation" to "")).forEach {
            val loaded = loadEmulators(bundledText(), it)
            assertEquals(bundled().emulators, loaded.set.emulators)
            assertTrue(loaded.problems.isNotEmpty())
        }
        assertEquals(emptyList<String>(), loadEmulators(bundledText(), null).problems)
    }

    @Test
    fun `a fork under a name of its own opens what its model opens`() {
        val set = EmulatorSet(bundled().emulators)
        val door = set.option("melonds")!!.emulator.profiles.first().activity
        assertEquals("melonds", set.doors[door])
        val found = set.withForks(listOf(FoundFork("melonds", "org.someone.Ds", "Someone's DS"), FoundFork("melonds", "me.magnum.melonds", "melonDS")))
        val fork = found.option("melonds-org-someone-ds")!!
        assertEquals("Someone's DS", fork.emulator.name)
        assertEquals(listOf("org.someone.Ds"), fork.emulator.packages)
        assertTrue(fork.isTrusted)
        val order = found.optionsFor("nds", listOf("watermelonds", "melonds", "retroarch:melondsds")).map { it.ref }
        assertEquals(listOf("watermelonds", "melonds", "melonds-org-someone-ds", "retroarch:melondsds"), order.take(4))
        assertEquals("a name the list knows is no fork", set.emulators.size + 1, found.emulators.size)
        val installed = mapOf("org.someone.Ds" to InstalledPackage("org.someone.Ds", "1", 1))
        val chosen = chooseEmulator(found, EmulatorChoices(), "nds", "g", "Game.nds", listOf("watermelonds", "melonds"), installed)
        assertEquals("melonds-org-someone-ds", (chosen as ChoiceResult.Chosen).option.ref)
        assertEquals("it is gone again with the app", set.emulators, found.withForks(emptyList()).emulators)
    }

    @Test
    fun `an own entry counts as checked`() {
        assertFalse(loadEmulators(bundledText(), null).set.option("duckstation")!!.isTrusted)
        assertTrue(loadEmulators(bundledText(), own("duckstation" to "Mine")).set.option("duckstation")!!.isTrusted)
    }

    @Test
    fun `cores are options of their own and the asked order comes first`() {
        val home = emulator("home", emptyList(), emptyList(), cores = listOf(
            CoreDef("c1", "C1", listOf("alpha"), listOf("rom")), CoreDef("c2", "C2", listOf("beta"), listOf("bin")),
        ))
        val set = EmulatorSet(listOf(emulator("one"), home, emulator("two")))
        assertNotNull(set.option("home:c1"))
        assertNull(set.option("home"))
        assertEquals(listOf("one", "home:c1", "two"), set.optionsFor("alpha").map { it.ref })
        assertEquals(
            listOf("two", "home:c1", "one"),
            set.optionsFor("alpha", listOf("gone", "two", "home:c2", "home:c1", "two")).map { it.ref },
        )
    }
}
