package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SteamKeyTest {
    @get:Rule val temp = TemporaryFolder()
    private val file get() = temp.root.resolve("art/accounts")
    private val keys by lazy { PlayerKeys(file, object : Sealer {
        override fun seal(content: ByteArray) = content.reversedArray()
        override fun open(sealed: ByteArray) = sealed.reversedArray()
    }, Dispatchers.IO) }

    @Test fun `only a successful API reply verifies the key and removing stops requests`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val rules = HostRules("example.invalid", testHost = server.hostName)
            val grid = SteamGridDb(ScrapeHttp(rules, Dispatchers.IO, Pace(0)) { true }, rules, keys, server.url("/"))
            assertEquals(ScrapeProblem.NeedsAccount, grid.checkKey())
            assertEquals(0, server.requestCount)
            assertEquals(KeyResult.Saved, keys.saveSteamGridDb("test-only"))
            server.enqueue(MockResponse(code = 404))
            assertEquals(ScrapeProblem.NotFound, grid.checkKey())
            server.enqueue(MockResponse(code = 401))
            assertEquals(ScrapeProblem.AccountRefused, grid.checkKey())
            val malformed = listOf("""{"success":"true","data":[]}""", """{"success":1,"data":[]}""", """{"success":true}""", """{"success":true,"data":null}""", """{"success":true,"data":{}}""")
            for (body in malformed) {
                server.enqueue(MockResponse(body = body))
                assertEquals(ScrapeProblem.BadAnswer, grid.checkKey())
            }
            server.enqueue(MockResponse(body = """{"success":true,"data":[]}"""))
            assertNull(grid.checkKey())
            repeat(3 + malformed.size) {
                val request = server.takeRequest()
                assertEquals("/search/autocomplete/Tetris", request.target)
                assertEquals("Bearer test-only", request.headers["Authorization"])
            }
            keys.removeSteamGridDb()
            assertEquals(ScrapeProblem.NeedsAccount, grid.checkKey())
            assertEquals(3 + malformed.size, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test fun `switching to metered during backoff stops the retry`() = runBlocking {
        assertEquals(KeyResult.Saved, keys.saveSteamGridDb("test-only"))
        for (code in listOf(429, 503)) {
            MockWebServer().use { server ->
                server.start()
                val rules = HostRules("example.invalid", testHost = server.hostName)
                var connection = Connection.Free
                val pace = Pace(0, wait = { connection = Connection.Metered })
                val http = ScrapeHttp(rules, Dispatchers.IO, pace) { connection == Connection.Free }
                val grid = SteamGridDb(http, rules, keys, server.url("/"))
                server.enqueue(MockResponse(code = code))
                server.enqueue(MockResponse(body = """{"success":true,"data":[]}"""))
                assertEquals(ScrapeProblem.Offline, grid.checkKey())
                assertEquals(1, server.requestCount)
                assertEquals(ScrapeProblem.Offline, grid.checkKey())
                assertEquals(1, server.requestCount)
            }
        }
    }

    @Test fun `an immediate OkHttp retry also needs an unmetered connection`() = runBlocking {
        assertEquals(KeyResult.Saved, keys.saveSteamGridDb("test-only"))
        MockWebServer().use { server ->
            server.start()
            val rules = HostRules("example.invalid", testHost = server.hostName)
            val http = ScrapeHttp(rules, Dispatchers.IO, Pace(0)) { server.requestCount == 0 }
            server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
            server.enqueue(MockResponse(body = """{"success":true,"data":[]}"""))
            assertEquals(ScrapeProblem.Offline, SteamGridDb(http, rules, keys, server.url("/")).checkKey())
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun `a failed deletion cannot pretend the saved key is gone`() = runBlocking {
        assertEquals(KeyResult.Saved, keys.saveSteamGridDb("test-only"))
        check(file.delete() && file.mkdir())
        file.resolve("obstruction").writeText("test")
        keys.removeSteamGridDb()
        assertNotNull(keys.steamGridDbKey())
    }
}
