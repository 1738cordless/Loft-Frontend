package dev.cordless.loft.data.play

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.core.storage.replaceFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** What can go wrong with something Loft keeps. Safe for the log: it says nothing about any game. */
enum class StoreProblem {
    /** The file made no sense. It was put aside and Loft started a new one. */
    Damaged,
    /** The file was written by a newer Loft. It was put aside as well. */
    FromNewerLoft,
    /** The file is there but could not be opened. Nothing is saved until the next start, so it stays safe. */
    Unreadable,
    /** The last change is only in memory. The next change tries again. */
    NotSaved,
}

/** [value] is null when there was nothing usable to read. */
data class Loaded<T>(val value: T?, val problem: StoreProblem? = null)

/** Where one document lives. Both calls may take a while and are never made on the main thread. */
interface DocumentStore<T> {
    fun read(): Loaded<T>

    @Throws(IOException::class)
    fun write(value: T)
}

/** One JSON file in Loft's own folder. The document has to have a `schemaVersion`. */
class FileDocumentStore<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val schemaVersion: Int,
) : DocumentStore<T> {
    @Serializable
    private data class Header(val schemaVersion: Int = 0)

    override fun read(): Loaded<T> {
        if (!file.exists()) return Loaded(null)
        val text = try {
            file.readText()
        } catch (_: IOException) {
            return Loaded(null, StoreProblem.Unreadable)
        }
        val problem = try {
            val version = LoftJson.decodeFromString(Header.serializer(), text).schemaVersion
            when {
                version > schemaVersion -> StoreProblem.FromNewerLoft
                version < 1 -> StoreProblem.Damaged
                else -> return Loaded(LoftJson.decodeFromString(serializer, text))
            }
        } catch (_: IllegalArgumentException) {
            StoreProblem.Damaged
        }
        return Loaded(null, if (putAside()) problem else StoreProblem.Unreadable)
    }

    override fun write(value: T) {
        val text = LoftJson.encodeToString(serializer, value)
        replaceFile(file) { it.write(text.encodeToByteArray()) }
    }

    /** The first copies are the ones most likely to hold years of history, so only the last place is reused. */
    private fun putAside(): Boolean {
        val places = (1..KEPT_ASIDE).map { file.resolveSibling("${file.name}.damaged-$it") }
        return try {
            val place = places.firstOrNull { !it.exists() } ?: places.last()
            Files.move(file.toPath(), place.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (_: IOException) {
            false
        }
    }

    private companion object {
        const val KEPT_ASIDE = 5
    }
}

/**
 * A document in memory with a copy on the device. Changes show at once and are made one after the
 * other, whatever thread they come from. Many quick changes become one write.
 */
class Kept<T>(
    private val store: DocumentStore<T>,
    empty: T,
    scope: CoroutineScope,
    private val onProblem: (StoreProblem) -> Unit = {},
) {
    private val current = MutableStateFlow(empty)
    val state: StateFlow<T> = current.asStateFlow()

    private val lock = Any()
    private val ready = CompletableDeferred<Unit>()

    /** Changes made before the file was read. They are made on top of it, not lost to it. */
    private var early: MutableList<(T) -> T>? = mutableListOf()

    private val made = MutableStateFlow(0L)
    private val handled = MutableStateFlow(0L)

    @Volatile private var isSaved = true

    init {
        scope.launch {
            val loaded = store.read()
            loaded.problem?.let(onProblem)
            synchronized(lock) {
                loaded.value?.let { current.value = it }
                val waiting = early.orEmpty()
                early = null
                waiting.forEach(::make)
            }
            ready.complete(Unit)
            made.collect { goal ->
                if (goal > 0) save(mayWrite = loaded.problem != StoreProblem.Unreadable)
                handled.value = goal
            }
        }
    }

    private fun save(mayWrite: Boolean) {
        isSaved = mayWrite && try {
            store.write(current.value)
            true
        } catch (_: IOException) {
            onProblem(StoreProblem.NotSaved)
            false
        }
    }

    private fun make(edit: (T) -> T) {
        val next = edit(current.value)
        if (next === current.value) return
        current.value = next
        made.value++
    }

    suspend fun awaitLoaded() = ready.await()

    /** [edit] runs exactly once, under a lock. Returning the value it was given means nothing changed. */
    fun update(edit: (T) -> T) = synchronized(lock) {
        val waiting = early
        if (waiting != null) waiting += edit else make(edit)
    }

    /** Like [update], for a change that has something to say about how it went. */
    suspend fun <R> change(edit: (T) -> Pair<T, R>): R {
        val answer = CompletableDeferred<R>()
        update { value ->
            val (next, result) = edit(value)
            answer.complete(result)
            next
        }
        return answer.await()
    }

    /** Waits until everything changed so far was written. False when that did not work. */
    suspend fun flush(): Boolean {
        awaitLoaded()
        val goal = made.value
        handled.first { it >= goal }
        return isSaved
    }
}
