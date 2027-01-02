package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.data.library.GameIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.coroutines.CoroutineContext

@Serializable
enum class RunState { Idle, Running, WaitingForNetwork, WaitingForWifi, Paused, Stopped, Finished }

data class RunProgress(
    val state: RunState = RunState.Idle,
    val done: Int = 0,
    val total: Int = 0,
    val needsReview: Int = 0,
    val stored: Int = 0,
    val failed: Int = 0,
    /** Why it is [RunState.Stopped], and at which provider. */
    val problem: ScrapeProblem? = null,
    val source: ArtSource? = null,
    val detailsUpdated: Int = 0,
)

sealed interface RunScope {
    data object Everything : RunScope
    data class System(val id: String) : RunScope
    data class Game(val id: String) : RunScope
}

/** Looks for the art of many games. One run at a time. */
interface ScrapeRuns {
    val progress: StateFlow<RunProgress>

    /** Takes the place of a run that was still there. */
    suspend fun start(scope: RunScope, onlyMissing: Boolean = true)
    suspend fun pause()

    /** Goes on where it stopped, also after a problem. */
    suspend fun resume()
    suspend fun cancel()

    /** Call once when Loft starts. A run that was going when the process ended goes on by itself. */
    suspend fun restore()
}

/** The games of a run never change, so they are written once, and only the small [SavedPlace] often. */
@Serializable
internal data class SavedRun(val id: Long, val games: List<String>, val kinds: Set<MediaKind>, val onlyMissing: Boolean, val isAsked: Boolean)

@Serializable
internal data class SavedPlace(
    val runId: Long,
    val done: Int = 0,
    val stored: Int = 0,
    val failed: Int = 0,
    val state: RunState = RunState.Running,
    val problem: ScrapeProblem? = null,
    val source: ArtSource? = null,
    val detailsUpdated: Int = 0,
)

/** Plain coroutines that live as long as [scope]. What it saves lets the next process carry on. */
class ScrapeRunner(
    private val scope: CoroutineScope,
    folder: File,
    io: CoroutineContext,
    private val finder: GameArtFinder,
    private val cache: MediaCache,
    private val memory: ScrapeMemory,
    /** Waits until the library is read. Null when there is none. */
    private val library: suspend () -> GameIndex?,
    private val connection: Flow<Connection>,
    private val settings: StateFlow<ScrapeSettings>,
    private val now: () -> Long = System::currentTimeMillis,
) : ScrapeRuns {
    private val runFile = SavedFile(folder.resolve("run.json"), SavedRun.serializer(), io)
    private val placeFile = SavedFile(folder.resolve("run-place.json"), SavedPlace.serializer(), io)
    private val commands = Mutex()
    private var job: Job? = null
    private var run: SavedRun? = null
    private val place = MutableStateFlow(SavedPlace(0))
    private val current = MutableStateFlow(RunProgress())
    override val progress: StateFlow<RunProgress> = current.asStateFlow()

    override suspend fun start(scope: RunScope, onlyMissing: Boolean) = commands.withLock {
        stopWork()
        val kinds = settings.value.kinds
        val games = library()?.games.orEmpty().filter { game ->
            when (scope) {
                RunScope.Everything -> true
                is RunScope.System -> game.systemId == scope.id
                is RunScope.Game -> game.id == scope.id
            }
        }.filter { !onlyMissing || finder.missing(it, kinds).isNotEmpty() || finder.needsDetails(it, scope is RunScope.Game) }
        val next = SavedRun(now(), games.map { it.id }, kinds, onlyMissing, isAsked = scope is RunScope.Game)
        run = next
        // The place goes first: with the old games it does not fit any run, and no run is better than a wrong one.
        place.value = SavedPlace(next.id)
        placeFile.write(place.value)
        runFile.write(next)
        launchWork(next)
    }

    override suspend fun pause() = commands.withLock {
        stopWork()
        // It may have ended or met a problem just before, and that is worth more than "paused".
        if (run != null && place.value.state == RunState.Running) save { it.copy(state = RunState.Paused) }
    }

    override suspend fun resume() = commands.withLock {
        val next = run ?: return@withLock
        if (place.value.state == RunState.Finished || (place.value.state == RunState.Running && job?.isActive == true)) return@withLock
        // A run that has just stopped may still be writing that down.
        stopWork()
        save { it.copy(state = RunState.Running, problem = null, source = null) }
        launchWork(next)
    }

    override suspend fun cancel() = commands.withLock {
        stopWork()
        run = null
        runFile.delete()
        placeFile.delete()
        cache.flush()
        memory.flush()
        current.value = RunProgress()
    }

    override suspend fun restore() = commands.withLock {
        if (run != null) return@withLock
        val saved = runFile.read() ?: return@withLock
        val known = placeFile.read()?.takeIf { it.runId == saved.id } ?: return@withLock
        run = saved
        place.value = known.copy(done = known.done.coerceIn(0, saved.games.size))
        when {
            place.value.state != RunState.Running -> show(place.value.state)
            settings.value.isOn -> launchWork(saved)
            else -> save { it.copy(state = RunState.Stopped, problem = ScrapeProblem.Off) }
        }
    }

    private suspend fun stopWork() {
        job?.cancelAndJoin()
        job = null
    }

    private fun launchWork(run: SavedRun) {
        show(RunState.Running)
        job = scope.launch { work(run) }
    }

    private suspend fun work(run: SavedRun) {
        val games = library()
        if (games == null) {
            // Going on would skip every game and call it finished.
            save { it.copy(state = RunState.Paused) }
            return
        }
        var troubles = 0
        var sinceSave = 0
        while (place.value.done < run.games.size) {
            // A game that is gone from the library needs no art.
            val game = games.game(games.currentId(run.games[place.value.done]))
            if (game != null) {
                awaitConnection()
                val before = memory.state.value.facts[game.id]
                val outcome = finder.find(game, run.kinds, run.onlyMissing, run.isAsked, startedAt = run.id)
                // A confirmed match can fill facts even when no new picture is available.
                if (before != memory.state.value.facts[game.id]) place.update { it.copy(detailsUpdated = it.detailsUpdated + 1) }
                when {
                    outcome is GameOutcome.Done -> {
                        troubles = 0
                        place.update { it.copy(stored = it.stored + outcome.stored) }
                    }
                    outcome !is GameOutcome.Failed -> Unit
                    // The connection can break between looking and asking, and Android may take a moment to notice.
                    outcome.problem == ScrapeProblem.Offline && troubles < MOST_TROUBLES -> {
                        troubles++
                        show(RunState.WaitingForNetwork)
                        delay(OFFLINE_REST * troubles)
                        continue
                    }
                    outcome.problem.stopsRun -> return stop(outcome.problem, outcome.source)
                    else -> {
                        place.update { it.copy(failed = it.failed + 1) }
                        // One bad answer is about a game. Many in a row are about the provider.
                        if (++troubles >= MOST_TROUBLES) return stop(outcome.problem, outcome.source)
                    }
                }
            }
            place.update { it.copy(done = it.done + 1) }
            show(RunState.Running)
            if (++sinceSave >= SAVE_EVERY) {
                sinceSave = 0
                save { it }
            }
        }
        save { it.copy(state = RunState.Finished) }
        DebugLog.add("Art", "finished: ${place.value.stored} stored, ${place.value.failed} failed")
    }

    /** Also goes on when the player allows mobile data or turns everything off, which the next step then notices. */
    private suspend fun awaitConnection() {
        val obstacle = combine(connection, settings) { now, allowed ->
            when {
                !allowed.isOn || now == Connection.Free -> null
                now == Connection.None -> RunState.WaitingForNetwork
                else -> RunState.WaitingForWifi.takeUnless { allowed.mayUseMobileData }
            }
        }
        val first = obstacle.first() ?: return
        show(first)
        save { it }
        obstacle.first { next -> (next == null).also { if (next != null) show(next) } }
        show(RunState.Running)
    }

    private suspend fun stop(problem: ScrapeProblem, source: ArtSource?) {
        save { it.copy(state = RunState.Stopped, problem = problem, source = source) }
        DebugLog.add("Art", "stopped: $problem at ${source ?: "no provider"}")
    }

    /** What was found goes first. If the process ends in between, a few games are looked at twice and none is missed. */
    private suspend fun save(edit: (SavedPlace) -> SavedPlace) {
        cache.flush()
        memory.flush()
        place.update(edit)
        placeFile.write(place.value)
        if (current.value.state !in Waiting || place.value.state != RunState.Running) show(place.value.state)
    }

    private fun show(state: RunState) {
        val games = run?.games ?: return
        val at = place.value
        val review = memory.state.value.needsReview
        current.value = RunProgress(
            state, at.done, games.size, games.take(at.done).count { it in review }, at.stored, at.failed, at.problem, at.source,
            at.detailsUpdated,
        )
    }

    private companion object {
        const val SAVE_EVERY = 20
        const val MOST_TROUBLES = 5
        const val OFFLINE_REST = 3_000L
        val Waiting = setOf(RunState.WaitingForNetwork, RunState.WaitingForWifi)
    }
}
