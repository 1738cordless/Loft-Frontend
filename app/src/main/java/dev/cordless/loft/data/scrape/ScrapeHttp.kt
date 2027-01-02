package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.update.UpdateRequests
import dev.cordless.loft.core.update.updateRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.CoroutineContext

/** Https on the provider's own domain and nothing else. [testHost] is for a server on the same computer, in tests. */
class HostRules(private val domain: String, private val testHost: String? = null) {
    fun allows(url: HttpUrl): Boolean {
        if (testHost != null && url.host == testHost) return true
        return url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            (url.host == domain || url.host.endsWith(".$domain"))
    }
}

/** Never holds the original error, whose message can hold an address with an account in it. */
private class ScrapeException(val problem: ScrapeProblem) : IOException(problem.name)

private const val IIDB_HEADER = "X-API-Key"

/** The provider's other hosts serve public assets. Even a test host cannot receive an iiDB key. */
private fun HttpUrl.isIiDbApi() = isHttps && port == 443 && username.isEmpty() && password.isEmpty() &&
    host == "iidb-api.iisu.network" && encodedPath.startsWith("/api/v1/") &&
    pathSegments.none { '/' in it || '\\' in it }

private fun scrapeClient(rules: HostRules, exchange: Interceptor?, gate: Interceptor): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .callTimeout(3, TimeUnit.MINUTES)
    .followRedirects(false)
    .cookieJar(CookieJar.NO_COOKIES)
    .addInterceptor { followInside(it, rules) }
    // Before connecting on each hop, then before sending (including OkHttp's own retries).
    .addInterceptor(gate)
    .addNetworkInterceptor(gate)
    .apply { if (exchange != null) addInterceptor(exchange) }
    .build()

/** Checks every address before it is contacted, and never carries a key to another host. */
private fun followInside(chain: Interceptor.Chain, rules: HostRules): Response {
    var request = chain.request()
    repeat(MOST_HOPS) {
        if (!rules.allows(request.url)) throw ScrapeException(ScrapeProblem.WrongAddress)
        val response = chain.proceed(request)
        if (response.code in 300..399 && request.header(IIDB_HEADER) != null) {
            response.close()
            throw ScrapeException(ScrapeProblem.WrongAddress)
        }
        val next = response.header("Location")?.takeIf { response.isRedirect }?.let(request.url::resolve) ?: return response
        response.close()
        request = request.newBuilder().url(next)
            .apply { if (next.host != request.url.host || next.port != request.url.port) removeHeader("Authorization") }
            .build()
    }
    throw ScrapeException(ScrapeProblem.ServerTrouble)
}

private const val MOST_HOPS = 4

/** One request at a time, with [gap] milliseconds between them, as long as the provider wants. */
class Pace(
    gap: Long,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {
    private val turn = Mutex()
    private var next = Long.MIN_VALUE

    /** Providers say how fast an account may go. It only ever gets slower than Loft's own pace. */
    @Volatile var gap = gap
        private set
    private val least = gap

    fun slowTo(perMinute: Int) {
        if (perMinute > 0) gap = maxOf(least, 60_000L / perMinute)
    }

    suspend fun <T> take(request: suspend () -> T): T = turn.withLock {
        val left = if (next == Long.MIN_VALUE) 0 else next - now()
        if (left > 0) wait(left)
        try {
            request()
        } finally {
            next = now() + gap
        }
    }

    suspend fun rest(milliseconds: Long) = turn.withLock { wait(milliseconds) }
}

/** The only way out to the network for art. Nothing passes while [isOn] says no. */
class ScrapeHttp internal constructor(
    rules: HostRules,
    io: CoroutineContext,
    private val pace: Pace,
    private val isOn: () -> Boolean = { true },
    private val isUnmetered: () -> Boolean,
    // Offline tests answer after the normal host and connection checks, without changing the URL.
    exchange: Interceptor?,
) {
    constructor(
        rules: HostRules,
        io: CoroutineContext,
        pace: Pace,
        isOn: () -> Boolean = { true },
        isUnmetered: () -> Boolean,
    ) : this(rules, io, pace, isOn, isUnmetered, null)

    // Building the client reads certificates from disk, so it waits for the first request.
    private val requests = UpdateRequests(lazy {
        scrapeClient(rules, exchange) { chain ->
            if (!isOn()) throw ScrapeException(ScrapeProblem.Off)
            if (!isUnmetered()) throw ScrapeException(ScrapeProblem.Offline)
            chain.proceed(chain.request())
        }
    }, io)

    private class Reply(val code: Int, val retryAfter: Long?, val body: ByteArray)

    /** [problemOf] explains the codes that mean something special to this provider. */
    suspend fun get(
        url: HttpUrl,
        accept: String,
        atMost: Int,
        key: Secret? = null,
        iidbKey: Secret? = null,
        problemOf: (Int) -> ScrapeProblem? = { null },
    ): Answer<ByteArray> {
        val iiDbHost = url.host == "iisu.network" || url.host.endsWith(".iisu.network")
        if (key != null && iiDbHost) return Answer.Failed(ScrapeProblem.WrongAddress)
        if (iidbKey != null) {
            if (!url.isIiDbApi()) return Answer.Failed(ScrapeProblem.WrongAddress)
            if (iidbKey.isBlank || iidbKey.reveal().any { it !in '!'..'~' }) return Answer.Failed(ScrapeProblem.AccountRefused)
        }
        val request = updateRequest(url.toString(), accept).apply {
            key?.let { header("Authorization", "Bearer ${it.reveal()}") }
            iidbKey?.let { header(IIDB_HEADER, it.reveal()) }
        }.build()
        repeat(TRIES) { attempt ->
            // Asked again before every try: it may have been turned off while waiting.
            val reply = try {
                pace.take {
                    if (!isOn()) throw ScrapeException(ScrapeProblem.Off)
                    requests.run(request) { Reply(it.code, retryAfter(it.header("Retry-After")), it.content(atMost)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                return Answer.Failed(problemOf(e))
            }
            if (reply.code == 200) return Answer.Found(reply.body)
            // Pause the run instead of spending more of the player's iiDB allowance on retries.
            if (iiDbHost && reply.code == 429) return Answer.Failed(ScrapeProblem.Busy)
            val problem = problemOf(reply.code) ?: usualProblem(reply.code)
            if (problem != ScrapeProblem.Busy || attempt == TRIES - 1) return Answer.Failed(problem)
            val rest = reply.retryAfter ?: (FIRST_REST shl attempt)
            // Waiting longer than this is up to the player.
            if (rest > LONGEST_REST) return Answer.Failed(problem)
            pace.rest(rest)
        }
        return Answer.Failed(ScrapeProblem.Busy)
    }

    private fun Response.content(atMost: Int): ByteArray {
        if (code != 200) return ByteArray(0)
        if (body.contentLength() > atMost) throw ScrapeException(ScrapeProblem.TooLarge)
        val content = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        val source = body.byteStream()
        while (true) {
            val count = source.read(buffer)
            if (count < 0) return content.toByteArray()
            // The length can be left out or wrong, and a compressed reply can grow.
            if (content.size() + count > atMost) throw ScrapeException(ScrapeProblem.TooLarge)
            content.write(buffer, 0, count)
        }
    }

    private companion object {
        const val TRIES = 4
        const val FIRST_REST = 5_000L
        const val LONGEST_REST = 120_000L

        /** Only the plain number of seconds. A date depends on the device's clock being right. */
        fun retryAfter(value: String?): Long? = value?.trim()?.toLongOrNull()?.takeIf { it >= 0 }?.coerceAtMost(86_400)?.times(1000)

        fun usualProblem(code: Int) = when (code) {
            401, 403 -> ScrapeProblem.AccountRefused
            404, 410 -> ScrapeProblem.NotFound
            429, 503 -> ScrapeProblem.Busy
            else -> ScrapeProblem.ServerTrouble
        }

        fun problemOf(e: IOException): ScrapeProblem = when (e) {
            is ScrapeException -> e.problem
            is InterruptedIOException -> ScrapeProblem.TimedOut
            is SSLException -> ScrapeProblem.NotSecure
            is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> ScrapeProblem.Offline
            else -> ScrapeProblem.ServerTrouble
        }
    }
}