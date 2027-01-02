package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IiDbTransportTest {
    private val api = "https://iidb-api.iisu.network/api/v1/games?q=fixture".toHttpUrl()
    private val asset = "https://assets.iisu.network/cover.png".toHttpUrl()
    private val secret = Secret("iidb-fixture")
    private val sent = mutableListOf<Request>()

    // End the interceptor chain before DNS. Keep the actual URL, host checks, headers and redirect policy.
    private fun http(code: Int = 200, location: String? = null) = ScrapeHttp(
        HostRules("iisu.network"), Dispatchers.IO, Pace(0, wait = { error("Unexpected retry") }),
        isUnmetered = { true },
        exchange = Interceptor { chain ->
            sent += chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("fixture").body("{}".toResponseBody())
                .apply { if (location != null) header("Location", location) }
                .build()
        },
    )

    @Test fun `only the API request has the key and never in its URL`() = runBlocking {
        val http = http()
        assertTrue(http.get(api, "application/json", 100, iidbKey = secret) is Answer.Found)
        assertTrue(http.get(asset, "image/png", 100) is Answer.Found)
        assertEquals("iidb-fixture", sent.first().header("X-API-Key"))
        assertNull(sent.last().header("X-API-Key"))
        for (request in sent) {
            assertNull(request.header("Authorization"))
            assertFalse(request.url.toString().contains(secret.reveal()))
        }
    }

    @Test fun `wrong origin or path and mixed credentials never reach the wire`() = runBlocking {
        val http = http()
        val wrong = Answer.Failed(ScrapeProblem.WrongAddress)
        for (url in listOf(
            asset, asset.newBuilder().encodedPath("/api/v1/games").build(),
            api.newBuilder().scheme("http").build(), api.newBuilder().port(8443).build(),
            api.newBuilder().username("user").build(), api.newBuilder().host("sub.iidb-api.iisu.network").build(),
            api.newBuilder().encodedPath("/api/v10/games").build(), api.newBuilder().encodedPath("/api/v1/../public").build(),
            api.newBuilder().encodedPath("/api/v1/..%2Fpublic").build(),
        )) assertEquals(url.toString(), wrong, http.get(url, "application/json", 100, iidbKey = secret))
        assertEquals(wrong, http.get(api, "application/json", 100, key = Secret("other"), iidbKey = secret))
        assertEquals(wrong, http.get(asset, "image/png", 100, key = Secret("steam-fixture")))
        assertEquals(Answer.Failed(ScrapeProblem.AccountRefused), http.get(api, "application/json", 100, iidbKey = Secret("bad\nkey")))
        assertTrue(sent.isEmpty())
    }

    @Test fun `even same API redirects stop on the first keyed hop`() = runBlocking {
        for (location in listOf("/api/v1/other", asset.toString(), "https://example.invalid/")) {
            sent.clear()
            val reply = http(307, location).get(api, "application/json", 100, iidbKey = secret)
            assertEquals(Answer.Failed(ScrapeProblem.WrongAddress), reply)
            assertEquals(1, sent.size)
        }
    }

    @Test fun `rate limiting stops without replaying a key or refusing it`() = runBlocking {
        val http = http(429)
        val reply = http.get(api, "application/json", 100, iidbKey = secret)
        assertEquals(Answer.Failed(ScrapeProblem.Busy), reply)
        assertEquals(1, sent.size)
        assertEquals(Answer.Failed(ScrapeProblem.Busy), http.get(asset, "image/png", 100))
        assertEquals(2, sent.size)
    }
}