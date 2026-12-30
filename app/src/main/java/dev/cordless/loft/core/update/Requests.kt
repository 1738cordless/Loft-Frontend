package dev.cordless.loft.core.update

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLHandshakeException
import kotlin.coroutines.CoroutineContext

/** Stops the update for a reason Loft can explain. */
class UpdateException(val problem: UpdateProblem) : IOException(problem.name)

fun updateClient(rules: AddressRules): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .followRedirects(false)
    .addInterceptor { followSafely(it, rules) }
    .build()

/** OkHttp's own redirects connect first and ask later. Here every address is checked before it is contacted. */
private fun followSafely(chain: Interceptor.Chain, rules: AddressRules): Response {
    var request = chain.request()
    repeat(MOST_HOPS) {
        if (!rules.allowsRequest(request.url)) throw UpdateException(UpdateProblem.WrongAddress)
        val response = chain.proceed(request)
        val next = response.header("Location")?.takeIf { response.isRedirect }?.let(request.url::resolve) ?: return response
        response.close()
        request = request.newBuilder().url(next).build()
    }
    throw UpdateException(UpdateProblem.ServerTrouble)
}

private const val MOST_HOPS = 6

fun updateRequest(address: String, accept: String): Request.Builder =
    Request.Builder().url(address).header("User-Agent", "Loft").header("Accept", accept)

class UpdateRequests(private val client: Lazy<OkHttpClient>, private val io: CoroutineContext) {
    /**
     * Runs one request and always closes it. Cancelling the coroutine drops the connection, and this
     * returns only once [read] has really stopped, so nothing is still writing to a file afterwards.
     */
    suspend fun <T> run(request: Request, read: (Response) -> T): T = coroutineScope {
        val call = withContext(io) { client.value.newCall(request) }
        val finished = AtomicBoolean(false)
        val watch = launch(io, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!finished.get()) call.cancel()
            }
        }
        try {
            withContext(io) { call.execute().use(read) }
        } catch (e: IOException) {
            // A connection dropped by our own cancelling is not a network problem.
            ensureActive()
            throw e
        } finally {
            finished.set(isActive)
            watch.cancel()
        }
    }
}

/** Plain network trouble, in terms a player can act on. */
fun IOException.toProblem(otherwise: UpdateProblem): UpdateProblem = when (this) {
    is UpdateException -> problem
    is InterruptedIOException -> UpdateProblem.TimedOut
    is SSLHandshakeException -> UpdateProblem.NotSecure
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> UpdateProblem.Offline
    else -> otherwise
}
