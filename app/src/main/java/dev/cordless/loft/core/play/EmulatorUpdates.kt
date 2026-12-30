package dev.cordless.loft.core.play

import android.content.Context
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.storage.replaceFile
import dev.cordless.loft.core.update.AddressRules
import dev.cordless.loft.core.update.UpdateException
import dev.cordless.loft.core.update.UpdateProblem
import dev.cordless.loft.core.update.UpdateRequests
import dev.cordless.loft.core.update.toProblem
import dev.cordless.loft.core.update.updateClient
import dev.cordless.loft.core.update.updateRequest
import dev.cordless.loft.data.emulators.EmulatorCatalog
import dev.cordless.loft.data.emulators.EmulatorCatalogParser
import dev.cordless.loft.data.emulators.EmulatorCatalogResult
import dev.cordless.loft.data.emulators.isNewerList
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.CoroutineContext

sealed interface ListUpdate {
    /** [changed] are the names of emulators that are new or different. Call [readEmulators] again to use them. */
    data class Updated(val version: String, val changed: List<String>) : ListUpdate
    data object UpToDate : ListUpdate

    /** There is a newer list, and this version of Loft can't read it. */
    data object NeedsNewerLoft : ListUpdate

    /** What arrived was damaged or broke a rule. The list Loft has stays in use. */
    data object Refused : ListUpdate
    data class Failed(val problem: UpdateProblem) : ListUpdate
}

/**
 * Fetches a newer emulators.json from Loft's own project, so a fix does not need a new version of Loft. It has
 * to match its fingerprint and pass every check the bundled one passes, or nothing changes.
 */
class EmulatorUpdates(
    private val requests: UpdateRequests,
    private val base: HttpUrl,
    private val file: File,
    private val io: CoroutineContext,
    private val appVersion: Long,
    private val bundled: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class Manifest(val schemaVersion: Int, val catalogVersion: String, val minAppVersion: Long, val files: Map<String, String>)

    private val turn = Mutex()
    private val lastTry = file.resolveSibling("last-check")

    /** The list that was fetched last, or null. It is checked again by whoever reads it. */
    suspend fun saved(): String? = withContext(io) { readOwn(file) }

    /** The quiet check: once a day at most, also when it fails. Null when it is not time yet. */
    suspend fun checkIfDue(): ListUpdate? {
        val isDue = withContext(io) {
            val last = try {
                if (lastTry.isFile) lastTry.readText().toLongOrNull() else null
            } catch (_: IOException) {
                null
            }
            last == null || now() - last !in 0 until EVERY
        }
        return if (isDue) check() else null
    }

    suspend fun check(): ListUpdate = turn.withLock {
        withContext(io) { write(lastTry, now().toString()) }
        val result = try {
            look()
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            ListUpdate.Failed(e.toProblem(UpdateProblem.ConnectionLost))
        }
        DebugLog.add("Emulators", "list check: ${if (result is ListUpdate.Updated) "now ${result.version}" else result}")
        result
    }

    private suspend fun look(): ListUpdate {
        val known = withContext(io) { listOfNotNull(parsed(bundled()), readOwn(file)?.let(::parsed)) }
            .reduceOrNull { best, next -> if (isNewerList(next.catalogVersion, best.catalogVersion)) next else best }

        val manifest = readManifest(fetch(MANIFEST)) ?: return ListUpdate.Refused
        if (known != null && !isNewerList(manifest.catalogVersion, known.catalogVersion)) return ListUpdate.UpToDate
        if (manifest.schemaVersion != EmulatorCatalogParser.SCHEMA_VERSION || manifest.minAppVersion > appVersion) return ListUpdate.NeedsNewerLoft

        val content = fetch(LIST)
        val fresh = parsed(content.decodeToString())
        if (!sha256(content).equals(manifest.files[LIST], ignoreCase = true) || fresh?.catalogVersion != manifest.catalogVersion) return ListUpdate.Refused
        if (!withContext(io + NonCancellable) { write(file, content.decodeToString()) }) return ListUpdate.Failed(UpdateProblem.NoSpace)
        val before = known?.emulators.orEmpty().associateBy { it.id }
        return ListUpdate.Updated(fresh.catalogVersion, fresh.emulators.filter { before[it.id] != it }.map { it.name })
    }

    private suspend fun fetch(name: String): ByteArray {
        val address = base.newBuilder().addPathSegment(name).build()
        return requests.run(updateRequest(address.toString(), "application/json").build()) { reply ->
            if (reply.code == 429 || reply.code == 403) throw UpdateException(UpdateProblem.Busy)
            if (!reply.isSuccessful) throw UpdateException(UpdateProblem.ServerTrouble)
            val source = reply.body.source()
            if (source.request(MOST + 1)) throw UpdateException(UpdateProblem.ServerTrouble)
            source.readByteArray()
        }
    }

    private fun readManifest(content: ByteArray): Manifest? = try {
        json.decodeFromString(Manifest.serializer(), content.decodeToString())
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun parsed(text: String): EmulatorCatalog? = (EmulatorCatalogParser.parse(text) as? EmulatorCatalogResult.Valid)?.catalog

    private fun write(target: File, text: String): Boolean = try {
        replaceFile(target) { it.write(text.encodeToByteArray()) }
        true
    } catch (_: IOException) {
        false
    }

    private fun sha256(content: ByteArray) = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MANIFEST = "manifest.json"
        const val LIST = "emulators.json"
        const val EVERY = 24 * 60 * 60 * 1000L
        const val MOST = 1024 * 1024L
        val json = Json { ignoreUnknownKeys = true }
    }
}

internal const val FETCHED = "catalog/emulators.json"

/** [address] is the folder with manifest.json and emulators.json, and has to end in a slash. */
fun emulatorUpdates(context: Context, io: CoroutineContext, address: String): EmulatorUpdates {
    val base = address.toHttpUrl()
    return EmulatorUpdates(
        UpdateRequests(lazy { updateClient(AddressRules(base)) }, io), base, context.filesDir.resolve(FETCHED), io,
        BuildConfig.VERSION_CODE.toLong(), { readBundled(context) },
    )
}
