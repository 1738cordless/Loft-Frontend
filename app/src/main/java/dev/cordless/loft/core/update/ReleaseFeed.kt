package dev.cordless.loft.core.update

import dev.cordless.loft.core.device.DebugLog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okhttp3.Response
import java.io.IOException

/** Looks for the newest version among Loft's releases on GitHub. */
class ReleaseFeed(
    private val feed: HttpUrl,
    private val app: InstalledApp,
    private val rules: AddressRules,
    private val requests: UpdateRequests,
) {
    /** Null when Loft is up to date. Throws an [IOException] when that cannot be known. */
    suspend fun newest(): UpdateBuild? = coroutineScope {
        val address = feed.newBuilder().setQueryParameter("per_page", LISTED.toString()).build()
        val releases = readReleases(text(address.toString(), "application/vnd.github+json", UpdateProblem.ListUnavailable))
            ?: throw UpdateException(UpdateProblem.ListUnavailable)
        val answers = releases.take(READ).map { release -> async { buildsOf(release) } }.awaitAll()
        newestFor(app, answers.flatMap { it.getOrDefault(emptyList()) })
            // A release that could not be reached may hold the update, so "up to date" would be a guess.
            ?: answers.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
    }

    private suspend fun buildsOf(release: Release): Result<List<UpdateBuild>> {
        val address = release.addressOf(MANIFEST_NAME)?.takeIf(rules::allowsFile) ?: return Result.success(emptyList())
        val manifest = try {
            readManifest(text(address, "application/octet-stream", UpdateProblem.FileMissing))
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            return if (e is UpdateException && e.problem == UpdateProblem.FileMissing) Result.success(emptyList()) else Result.failure(e)
        }
        if (manifest == null) DebugLog.add("Update", "skipped a release with an unreadable $MANIFEST_NAME")
        return Result.success(manifest?.let { fittingBuilds(release, it, app, rules) }.orEmpty())
    }

    private suspend fun text(address: String, accept: String, whenMissing: UpdateProblem): String =
        requests.run(updateRequest(address, accept).build()) { it.readText(whenMissing) }

    private fun Response.readText(whenMissing: UpdateProblem): String {
        when (code) {
            403, 429 -> throw UpdateException(UpdateProblem.Busy)
            404 -> throw UpdateException(whenMissing)
        }
        if (!isSuccessful) throw UpdateException(UpdateProblem.ListUnavailable)
        val source = body.source()
        if (source.request(MAX_TEXT + 1)) throw UpdateException(UpdateProblem.ListUnavailable)
        return source.readUtf8()
    }

    private companion object {
        const val LISTED = 20
        const val READ = 10
        const val MAX_TEXT = 4_000_000L
    }
}
