package dev.cordless.loft.data.emulators

import dev.cordless.loft.core.play.EmulatorUpdates
import dev.cordless.loft.core.play.ListUpdate
import dev.cordless.loft.core.update.AddressRules
import dev.cordless.loft.core.update.UpdateProblem
import dev.cordless.loft.core.update.UpdateRequests
import dev.cordless.loft.core.update.updateClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

class EmulatorUpdatesTest {
    @get:Rule val temp = TemporaryFolder()
    private val server = MockWebServer()
    private val asked = CopyOnWriteArrayList<String>()
    private val bundled = catalog("2026.12.0", "one", "two")
    private var online = catalog("2027.1.0", "one", "three", activity = "test.app.New")
    private var manifest: (String) -> String = { manifestFor(it) }
    private var code = 200
    private var clock = 1_000_000_000L
    private val file get() = temp.root.resolve("catalog/emulators.json")

    private fun catalog(version: String, vararg ids: String, activity: String = "test.app.Play") =
        """{"schemaVersion":1,"catalogVersion":"$version","emulators":[${ids.joinToString { id ->
            """{"id":"$id","name":"Name $id","packages":["test.$id"],"officialSource":"https://example.org","status":"sourceVerified","systems":["alpha"],
            "extensions":["rom"],"evidence":{"sources":["https://example.org/a"],"revision":"1","checkedOn":"2026-12-30"},"profiles":[{"id":"view",
            "activity":"${if (id == "one") activity else "test.app.Play"}","action":"android.intent.action.VIEW","data":"{file.uri}","flags":["NEW_TASK"],
            "handover":"contentUri","grantReadUri":true}]}"""
        }}]}"""

    private fun shaOf(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun manifestFor(text: String, version: String = "2027.1.0", minApp: Long = 5, sha: String = shaOf(text), schema: Int = 1) =
        """{"schemaVersion":$schema,"catalogVersion":"$version","minAppVersion":$minApp,"files":{"emulators.json":"$sha"},"later":true}"""

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request.target
                return when {
                    code != 200 -> MockResponse(code = code)
                    request.target.endsWith("manifest.json") -> MockResponse(body = manifest(online))
                    request.target.endsWith("emulators.json") -> MockResponse(body = online)
                    else -> MockResponse(code = 404)
                }
            }
        }
        server.start()
    }

    @After fun stop() = server.close()

    private fun updates(appVersion: Long = 5): EmulatorUpdates {
        val base = server.url("/catalog/")
        val requests = UpdateRequests(lazy { updateClient(AddressRules(base)) }, Dispatchers.IO)
        return EmulatorUpdates(requests, base, file, Dispatchers.IO, appVersion, { bundled }, { clock })
    }

    @Test fun `a newer list is checked, kept and says what changed`() = runBlocking {
        val result = updates().check()
        assertEquals(ListUpdate.Updated("2027.1.0", changed = listOf("Name one", "Name three")), result)
        assertEquals(online, updates().saved())
        val loaded = loadEmulators(bundled, null, updates().saved())
        assertEquals("2027.1.0", loaded.catalogVersion)
        assertEquals(listOf("one", "three"), loaded.set.emulators.map { it.id })
        assertEquals(ListUpdate.UpToDate, updates().check())
        assertEquals("the list itself is only fetched when it is newer", 1, asked.count { it.endsWith("emulators.json") })
    }

    @Test fun `what does not fit its fingerprint is thrown away and the old list stays`() = runBlocking {
        updates().check()
        val before = online
        online = catalog("2027.2.0", "one")
        manifest = { manifestFor(it, "2027.2.0", sha = "0".repeat(64)) }
        assertEquals(ListUpdate.Refused, updates().check())
        assertEquals(before, updates().saved())
    }

    @Test fun `a list that breaks a rule is refused as a whole`() = runBlocking {
        online = catalog("2027.1.0", "one", "one")
        assertEquals(ListUpdate.Refused, updates().check())
        online = "{ not json"
        assertEquals(ListUpdate.Refused, updates().check())
        online = catalog("2027.3.0", "one")
        assertEquals("the manifest and the list disagree", ListUpdate.Refused, updates().check())
        manifest = { "<html>" }
        assertEquals(ListUpdate.Refused, updates().check())
        manifest = { manifestFor(it, schema = 2) }
        assertEquals(ListUpdate.NeedsNewerLoft, updates().check())
        assertNull(updates().saved())
    }

    @Test fun `a list for a newer Loft waits for it`() = runBlocking {
        manifest = { manifestFor(it, minApp = 6) }
        assertEquals(ListUpdate.NeedsNewerLoft, updates().check())
        assertTrue(updates(appVersion = 6).check() is ListUpdate.Updated)
    }

    @Test fun `an older or equal list is never taken, and an app update can overtake the saved one`() = runBlocking {
        listOf("2026.12.0", "2026.9.9", "2025.12.9").forEach { version ->
            online = catalog(version, "one")
            manifest = { manifestFor(it, version) }
            assertEquals(version, ListUpdate.UpToDate, updates().check())
        }
        val old = catalog("2026.2.0", "three")
        assertEquals("2026.12.0", loadEmulators(bundled, null, old).catalogVersion)
        assertEquals("a damaged copy does no harm", "2026.12.0", loadEmulators(bundled, null, "{").catalogVersion)
    }

    @Test fun `the player's own file still wins`() {
        val own = """{"schemaVersion":1,"catalogVersion":"own","emulators":[${catalog("1", "one", activity = "test.app.Mine").substringAfter("[").substringBeforeLast("]")}]}"""
        val loaded = loadEmulators(bundled, own, online)
        assertEquals("test.app.Mine", loaded.set.option("one")!!.emulator.profiles.single().activity)
    }

    @Test fun `the quiet check is once a day, also when it failed`() = runBlocking {
        code = 500
        assertEquals(ListUpdate.Failed(UpdateProblem.ServerTrouble), updates().checkIfDue())
        code = 200
        assertNull(updates().checkIfDue())
        assertEquals(1, asked.size)
        clock += 25 * 60 * 60 * 1000L
        assertTrue(updates().checkIfDue() is ListUpdate.Updated)
        clock -= 100 * 60 * 60 * 1000L
        assertTrue("a clock that was set back does not stop it for good", updates().checkIfDue() != null)
    }

    @Test fun `it only asks for the two files and sends nothing along`() = runBlocking {
        updates().check()
        assertEquals(listOf("/catalog/manifest.json", "/catalog/emulators.json"), asked)
        assertFalse(asked.any { '?' in it })
    }

    @Test fun `the bundled list has a version that can be compared`() {
        val version = loadEmulators(java.io.File("src/main/assets/catalog/emulators.json").readText(), null).catalogVersion!!
        assertTrue(isNewerList("2099.1.0", version))
        assertTrue(isNewerList(version, "2020.1.0"))
        assertFalse(isNewerList("not a version", version))
        assertTrue("numbers and not letters", isNewerList("2026.10.0", "2026.9.0"))
    }
}
