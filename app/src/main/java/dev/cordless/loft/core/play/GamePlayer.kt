package dev.cordless.loft.core.play

import android.content.Context
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.data.emulators.ChoiceResult
import dev.cordless.loft.data.emulators.EmulatorChoices
import dev.cordless.loft.data.emulators.EmulatorOption
import dev.cordless.loft.data.emulators.EmulatorSet
import dev.cordless.loft.data.emulators.GameToLaunch
import dev.cordless.loft.data.emulators.InstalledPackage
import dev.cordless.loft.data.emulators.LaunchDiagnosis
import dev.cordless.loft.data.emulators.LaunchLog
import dev.cordless.loft.data.emulators.LaunchLogEntry
import dev.cordless.loft.data.emulators.LaunchOptions
import dev.cordless.loft.data.emulators.LaunchPlan
import dev.cordless.loft.data.emulators.LaunchProblem
import dev.cordless.loft.data.emulators.NoPaths
import dev.cordless.loft.data.emulators.PathResolver
import dev.cordless.loft.data.emulators.PlanResult
import dev.cordless.loft.data.emulators.SavedDocument
import dev.cordless.loft.data.emulators.chooseEmulator
import dev.cordless.loft.data.emulators.diagnose
import dev.cordless.loft.data.emulators.extensionOf
import dev.cordless.loft.data.emulators.launchOptionsFor
import dev.cordless.loft.data.emulators.needsGameId
import dev.cordless.loft.data.emulators.planLaunch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

sealed interface PlayResult {
    /** Android opened the emulator. That is not proof that the game loaded. */
    data class Started(val option: EmulatorOption, val packageName: String) : PlayResult

    /** Only emulators whose launch details are a guess are installed. Save the player's pick, then play again. */
    data class AskFirst(val options: List<EmulatorOption>) : PlayResult

    /** [others] are installed and fit, for "Pick another emulator". */
    data class Failed(val diagnosis: LaunchDiagnosis, val others: List<EmulatorOption>) : PlayResult
}

/** Finds the emulator for a game and opens it. It never decides which screen, and never changes a file. */
class GamePlayer(
    private val finder: EmulatorFinder,
    private val files: GameFiles,
    private val starter: PlanStarter,
    private val choices: SavedDocument<EmulatorChoices>,
    private val log: SavedDocument<LaunchLog>,
    private val paths: PathResolver = NoPaths,
    private val now: () -> Long = System::currentTimeMillis,
    private val work: CoroutineDispatcher = Dispatchers.IO,
) {
    /** The player's picks, live. Change them here and nowhere else, or two stores write over each other. */
    val picks: StateFlow<EmulatorChoices> get() = choices.state

    /** Null goes back to the automatic choice. */
    suspend fun pickForSystem(systemId: String, ref: String?) = changePicks { it.withSystem(systemId, ref) }

    /** Null goes back to what the system uses. */
    suspend fun pickForGame(gameId: String, ref: String?) = changePicks { it.withGame(gameId, ref) }

    /** Also for [EmulatorChoices.withMoves] after a scan and [EmulatorChoices.withoutGames]. */
    suspend fun changePicks(change: (EmulatorChoices) -> EmulatorChoices) {
        choices.awaitLoaded()
        choices.update(change)
    }

    /** For a platform's "Launch with" page. Ask again when the page opens: emulators come and go. */
    suspend fun launchOptions(emulators: EmulatorSet, systemId: String, preferred: List<String>): LaunchOptions {
        choices.awaitLoaded()
        val installed = withContext(work) { finder.find(emulators.packages) }
        return launchOptionsFor(emulators, choices.state.value, systemId, preferred, installed)
    }

    /** The same for one game. */
    suspend fun launchOptions(emulators: EmulatorSet, game: GameToLaunch, preferred: List<String>): LaunchOptions {
        choices.awaitLoaded()
        val installed = withContext(work) { finder.find(emulators.packages) }
        return launchOptionsFor(emulators, choices.state.value, game.systemId, game.gameId, game.fileName, preferred, installed)
    }

    /** What could open games of a system right now, for a settings page. */
    suspend fun installedOptions(emulators: EmulatorSet, systemId: String, preferred: List<String>): List<EmulatorOption> {
        val installed = withContext(work) { finder.find(emulators.packages) }
        return emulators.optionsFor(systemId, preferred).filter { option -> option.emulator.packages.any(installed::containsKey) }
    }

    /**
     * [preferred] is the emulator list of the system in systems.json. [displayId] is null when Android or the
     * emulator should decide. Call it on the main thread; the slow parts leave it by themselves.
     */
    suspend fun play(
        game: GameToLaunch,
        emulators: EmulatorSet,
        preferred: List<String>,
        displayId: Int?,
        allowIncomplete: Boolean = false,
        beforeStart: suspend () -> Boolean = { true },
    ): PlayResult {
        choices.awaitLoaded()
        log.awaitLoaded()
        val installed = withContext(work) { finder.find(emulators.packages) }
        val picked = chooseEmulator(
            emulators, choices.state.value, game.systemId, game.gameId, game.fileName, preferred, installed,
        )
        val chosen = when (picked) {
            is ChoiceResult.Chosen -> picked
            is ChoiceResult.AskFirst -> return PlayResult.AskFirst(picked.options)
            is ChoiceResult.None -> return failed(game, picked.problem, picked.option, null, null, displayId, picked.others, picked.missing)
        }
        val option = chosen.option
        val others = othersThan(option, game, emulators, preferred, installed)

        val told = if (option.needsGameId(extensionOf(game.fileName))) {
            // First, or a file that is gone would look like one that says nothing.
            files.problemWith(game.uri)?.let { return failed(game, it, option, chosen.build, null, displayId, others) }
            game.copy(id = files.idOf(game.uri, game.fileName))
        } else {
            game
        }
        val planned = withContext(work) { planLaunch(option, chosen.build, told, displayId, paths, allowIncomplete) }
        val plan = when (planned) {
            is PlanResult.Ready -> planned.plan
            is PlanResult.Blocked -> return failed(game, planned.problem, option, chosen.build, null, displayId, others)
        }
        files.problemWith(game.uri)?.let { return failed(game, it, option, chosen.build, null, displayId, others) }

        // Planning can suspend for a slow card. Never start over a different foreground task.
        if (!beforeStart()) return failed(game, LaunchProblem.Refused, option, chosen.build, null, displayId, others)
        val (outcome, profileId) = start(plan)
        val problem = when (outcome) {
            StartOutcome.Started -> null
            StartOutcome.Missing -> LaunchProblem.ActivityMissing
            StartOutcome.Refused -> LaunchProblem.Refused
        }
        if (problem != null) return failed(game, problem, option, chosen.build, profileId, displayId, others)
        record(game, null, option, chosen.build, profileId, displayId)
        return PlayResult.Started(option, plan.packageName)
    }

    /**
     * Call it when the player is back on the screen the game was opened on. Not when Loft only stayed visible
     * on the other one: that would look like a game that closed at once.
     */
    fun returned(): LaunchProblem? {
        val at = now()
        val problem = log.state.value.returned(at).entries.firstOrNull()?.problem
        val isNew = log.state.value.entries.firstOrNull()?.problem != problem
        if (!isNew) return null
        log.update { it.returned(at) }
        DebugLog.add("Launch", "the player was back at once")
        return problem
    }

    /** Only a launch that Android could not match is tried another way, so nothing is ever opened twice. */
    private fun start(plan: LaunchPlan): Pair<StartOutcome, String?> {
        var last: Pair<StartOutcome, String?> = StartOutcome.Missing to null
        for (attempt in plan.attempts) {
            last = starter.start(attempt, plan.displayId) to attempt.profileId
            if (last.first != StartOutcome.Missing) break
        }
        return last
    }

    private fun othersThan(
        option: EmulatorOption,
        game: GameToLaunch,
        emulators: EmulatorSet,
        preferred: List<String>,
        installed: Map<String, InstalledPackage>,
    ) = emulators.optionsFor(game.systemId, preferred).filter { other ->
        other.ref != option.ref && other.opens(extensionOf(game.fileName)) && other.emulator.packages.any(installed::containsKey)
    }

    private fun failed(
        game: GameToLaunch,
        problem: LaunchProblem,
        option: EmulatorOption?,
        build: InstalledPackage?,
        profileId: String?,
        displayId: Int?,
        others: List<EmulatorOption>,
        missing: List<EmulatorOption> = emptyList(),
    ): PlayResult {
        record(game, problem, option, build, profileId, displayId)
        return PlayResult.Failed(diagnose(problem, option, others.isNotEmpty(), missing), others)
    }

    private fun record(
        game: GameToLaunch,
        problem: LaunchProblem?,
        option: EmulatorOption?,
        build: InstalledPackage?,
        profileId: String?,
        displayId: Int?,
    ) {
        val entry = LaunchLogEntry(
            startedAt = now(),
            gameId = game.gameId,
            systemId = game.systemId,
            extension = extensionOf(game.fileName).takeIf(plainEnding::matches).orEmpty(),
            emulator = option?.ref,
            packageName = build?.packageName,
            packageVersion = build?.versionName,
            profileId = profileId,
            displayId = displayId,
            problem = problem,
        )
        log.update { it.plus(entry) }
        DebugLog.add(
            "Launch",
            "${game.systemId} game with ${option?.ref ?: "no emulator"} (${profileId ?: "-"}) " +
                "on display ${displayId ?: "default"}: ${problem?.id ?: "started"}",
        )
    }
}

// Anything longer is a piece of the name and not an ending.
private val plainEnding = Regex("[a-z0-9]{1,8}")

/** Everything wired to this device. [from] is the Loft activity in front, or the app itself. */
fun gamePlayer(
    context: Context,
    io: CoroutineScope,
    from: () -> Context,
    paths: PathResolver = openFilePaths(context.contentResolver),
) = GamePlayer(
    finder = PackageEmulatorFinder(context.packageManager),
    files = ContentGameFiles(context.contentResolver),
    starter = IntentPlanStarter(from),
    choices = savedChoices(context, io),
    log = savedLaunchLog(context, io),
    paths = paths,
)
