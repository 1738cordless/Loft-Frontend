package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.core.storage.replaceFile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/** Which game of a provider a library game is. [candidateId] is null when there is none. */
@Serializable
data class SavedMatch(val source: ArtSource, val candidateId: String?, val title: String?, val certainty: Certainty, val at: Long)

/** What was found out so far. Matches are kept per provider. */
@Serializable
data class ScrapeNotes(
    val schemaVersion: Int = 1,
    val matches: Map<String, List<SavedMatch>> = emptyMap(),
    val facts: Map<String, GameFacts> = emptyMap(),
    /** When a square cover was last asked for and there was none, by game. */
    val noSquare: Map<String, Long> = emptyMap(),
    /** The same for a background that is sharp on a screen. */
    val noSharp: Map<String, Long> = emptyMap(),
) {
    fun match(gameId: String, source: ArtSource): SavedMatch? = matches[gameId]?.firstOrNull { it.source == source }

    /**
     * Games the player should look at: a match that is not certain, or none at any provider that was asked.
     * One sure match, or the player's word, settles it.
     */
    val needsReview: Set<String> by lazy {
        matches.filterValues { found ->
            found.none { it.certainty == Certainty.Player || it.certainty == Certainty.Sure } && found.isNotEmpty()
        }.keys
    }
}

/** A small file of Loft's own that is read once and written as a whole. A damaged one counts as empty. */
internal class SavedFile<T>(private val file: File, private val serializer: KSerializer<T>, private val io: CoroutineContext) {
    suspend fun read(): T? = withContext(io) {
        try {
            LoftJson.decodeFromString(serializer, file.readText())
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** False when it could not be written. The old content is still there then. */
    suspend fun write(value: T): Boolean = withContext(io + NonCancellable) {
        try {
            replaceFile(file) { it.write(LoftJson.encodeToString(serializer, value).encodeToByteArray()) }
            true
        } catch (_: IOException) {
            false
        }
    }

    suspend fun delete() = withContext(io + NonCancellable) { file.delete() }
}

/** Remembers matches and facts. What the player decided is written at once, the rest when [flush] is called. */
class ScrapeMemory(file: File, io: CoroutineContext) {
    private val saved = SavedFile(file, ScrapeNotes.serializer(), io)
    private val writing = Mutex()
    private val current = MutableStateFlow(ScrapeNotes())
    @Volatile private var isChanged = false
    val state: StateFlow<ScrapeNotes> = current.asStateFlow()

    suspend fun load() {
        saved.read()?.takeIf { it.schemaVersion == 1 }?.let { current.value = it }
    }

    /** An automatic match never replaces the player's. */
    fun remember(gameId: String, match: SavedMatch) = change { notes ->
        val known = notes.matches[gameId].orEmpty()
        val before = known.firstOrNull { it.source == match.source }
        if (before?.certainty == Certainty.Player && match.certainty != Certainty.Player) return@change notes
        notes.copy(matches = notes.matches + (gameId to known.filter { it.source != match.source } + match))
    }

    /** There is no square cover of this game, so the one it has will do for a while. */
    fun rememberNoSquare(gameId: String, at: Long) = change { it.copy(noSquare = it.noSquare + (gameId to at)) }

    fun rememberNoSharp(gameId: String, at: Long) = change { it.copy(noSharp = it.noSharp + (gameId to at)) }

    suspend fun rememberPlayers(gameId: String, match: SavedMatch) {
        remember(gameId, match.copy(certainty = Certainty.Player))
        flush()
    }

    /** Lets Loft decide again. */
    suspend fun forget(gameId: String, source: ArtSource) {
        change { it.copy(matches = it.matches + (gameId to it.matches[gameId].orEmpty().filter { match -> match.source != source })) }
        flush()
    }

    /** [first] is for facts that go before what was known, such as those of a match the player picked. */
    fun addFacts(gameId: String, facts: GameFacts, first: Boolean = false) {
        if (facts.isEmpty) return
        change { notes ->
            val known = notes.facts[gameId] ?: GameFacts()
            notes.copy(facts = notes.facts + (gameId to if (first) facts.filledFrom(known) else known.filledFrom(facts)))
        }
    }

    /** Follows files that got another name or place, by [moves] from old id to new id. What the new id has already stays. */
    suspend fun moved(moves: Map<String, String>) {
        if (moves.keys.none { it in current.value.matches || it in current.value.facts }) return
        fun <T> Map<String, T>.followed() = filterKeys(moves::containsKey).entries.associate { (id, value) -> moves.getValue(id) to value } + (this - moves.keys)
        change { it.copy(matches = it.matches.followed(), facts = it.facts.followed(), noSquare = it.noSquare.followed(), noSharp = it.noSharp.followed()) }
        flush()
    }

    suspend fun flush() = writing.withLock {
        if (isChanged) {
            isChanged = false
            if (!saved.write(current.value)) isChanged = true
        }
    }

    private fun change(edit: (ScrapeNotes) -> ScrapeNotes) {
        current.update(edit)
        isChanged = true
    }
}
