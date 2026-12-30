package dev.cordless.loft.core.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApkDownloaderTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = MockWebServer()
    private lateinit var part: File
    private lateinit var build: UpdateBuild
    private lateinit var downloader: ApkDownloader

    @Before fun start() {
        server.start()
        part = folder.root.resolve("loft.apk.part")
        build = buildOf(url = server.url("/loft.apk").toString())
        val client = updateClient(AddressRules(server.url("/")))
        downloader = ApkDownloader(UpdateRequests(lazyOf(client), Dispatchers.IO))
    }

    @After fun stop() = server.close()

    private fun reply(code: Int, bytes: ByteArray = ByteArray(0), range: String? = null) = MockResponse.Builder()
        .code(code).body(bytes.buffer()).apply { range?.let { addHeader("Content-Range", it) } }

    private fun download(): Boolean = runBlocking { downloader.download(build, part) {} }

    private fun problem(): UpdateProblem = try {
        download()
        error("It should not have worked")
    } catch (e: IOException) {
        e.toProblem(UpdateProblem.ConnectionLost)
    }

    @Test fun `a whole download reports progress and says nothing about the device`() = runBlocking {
        server.enqueue(reply(200, ApkBytes).build())
        val seen = mutableListOf<Long>()
        assertFalse(downloader.download(build, part) { seen += it })
        assertArrayEquals(ApkBytes, part.readBytes())
        assertEquals(seen.sorted(), seen)
        assertEquals(build.size, seen.last())
        val request = server.takeRequest()
        assertEquals("Loft", request.headers["User-Agent"])
        assertEquals("application/octet-stream", request.headers["Accept"])
        assertNull(request.headers["Range"])
        assertEquals(setOf("user-agent", "accept", "accept-encoding", "host", "connection"), request.headers.names().map { it.lowercase() }.toSet())
    }

    @Test fun `a partial download carries on where it stopped`() {
        part.writeBytes(ApkBytes.copyOf(100_000))
        server.enqueue(reply(206, ApkBytes.copyOfRange(100_000, 300_000), "bytes 100000-299999/300000").build())
        assertTrue(download())
        assertArrayEquals(ApkBytes, part.readBytes())
        assertEquals("bytes=100000-", server.takeRequest().headers["Range"])
    }

    @Test fun `a server that ignores the range sends the whole file`() {
        part.writeBytes(ByteArray(100_000))
        server.enqueue(reply(200, ApkBytes).build())
        download()
        assertArrayEquals(ApkBytes, part.readBytes())
    }

    @Test fun `a refused range starts again from nothing`() {
        part.writeBytes(ByteArray(100_000))
        server.enqueue(reply(416).build())
        server.enqueue(reply(200, ApkBytes).build())
        assertFalse(download())
        assertArrayEquals(ApkBytes, part.readBytes())
        server.takeRequest()
        assertNull(server.takeRequest().headers["Range"])
    }

    @Test fun `a part that is too long is thrown away`() {
        part.writeBytes(ByteArray(300_001))
        server.enqueue(reply(200, ApkBytes).build())
        download()
        assertArrayEquals(ApkBytes, part.readBytes())
    }

    @Test fun `a finished part needs no network`() {
        part.writeBytes(ApkBytes)
        assertTrue(download())
        assertEquals(0, server.requestCount)
    }

    @Test fun `a lost connection keeps what arrived`() {
        server.enqueue(reply(200, ApkBytes).onResponseBody(SocketEffect.CloseSocket()).build())
        assertEquals(UpdateProblem.ConnectionLost, problem())
        assertTrue(part.length() in 0 until build.size)
    }

    @Test fun `short and long files are the wrong size`() {
        server.enqueue(reply(200, ApkBytes.copyOf(1000)).build())
        assertEquals(UpdateProblem.WrongSize, problem())
        part.delete()
        server.enqueue(reply(200, ApkBytes + 1).build())
        assertEquals(UpdateProblem.WrongSize, problem())
    }

    @Test fun `each refusal has its reason`() {
        for ((code, expected) in listOf(
            404 to UpdateProblem.FileMissing, 403 to UpdateProblem.Busy, 429 to UpdateProblem.Busy,
            500 to UpdateProblem.ServerTrouble, 416 to UpdateProblem.ServerTrouble,
        )) {
            server.enqueue(reply(code).build())
            assertEquals("$code", expected, problem())
        }
    }

    @Test fun `a redirect away from GitHub is not followed`() {
        server.enqueue(reply(302).addHeader("Location", "http://192.0.2.1/loft.apk").build())
        assertEquals(UpdateProblem.WrongAddress, problem())
    }

    @Test fun `a redirect to an allowed address is followed with its range`() {
        part.writeBytes(ApkBytes.copyOf(100_000))
        server.enqueue(reply(302).addHeader("Location", "/elsewhere").build())
        server.enqueue(reply(206, ApkBytes.copyOfRange(100_000, 300_000), "bytes 100000-299999/300000").build())
        assertTrue(download())
        server.takeRequest()
        assertEquals("bytes=100000-", server.takeRequest().headers["Range"])
    }

    @Test fun `endless redirects end`() {
        repeat(10) { server.enqueue(reply(302).addHeader("Location", "/again").build()) }
        assertEquals(UpdateProblem.ServerTrouble, problem())
    }

    @Test fun `cancelling ends the request and lets go of the file`() = runBlocking {
        server.enqueue(reply(200, ApkBytes).throttleBody(10_000, 200, TimeUnit.MILLISECONDS).build())
        val job = launch { downloader.download(build, part) {} }
        withTimeout(5_000) { while (part.length() == 0L) delay(10) }
        withTimeout(1_000) {
            job.cancel()
            job.join()
        }
        val size = part.length()
        delay(300)
        assertEquals(size, part.length())
        assertTrue(part.delete())
    }

    @Test fun `resume answers`() {
        assertEquals(ResumeAnswer.Append, resumeAnswer(206, "bytes 5-9/10", 5))
        assertEquals(ResumeAnswer.AskAgain, resumeAnswer(206, "bytes 4-9/10", 5))
        assertEquals(ResumeAnswer.AskAgain, resumeAnswer(206, null, 5))
        assertEquals(ResumeAnswer.StartOver, resumeAnswer(200, null, 5))
        assertEquals(ResumeAnswer.AskAgain, resumeAnswer(416, null, 5))
        assertEquals(ResumeAnswer.Refused, resumeAnswer(416, null, 0))
        assertEquals(ResumeAnswer.Refused, resumeAnswer(404, null, 5))
    }
}
