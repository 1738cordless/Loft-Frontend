package dev.cordless.loft.data.emulators

import kotlinx.serialization.Serializable

/** What the player picked, as [EmulatorOption.ref]. Game ids are the library's own, so no file name is saved. */
@Serializable
data class EmulatorChoices(
    val perSystem: Map<String, String> = emptyMap(),
    val perGame: Map<String, String> = emptyMap(),
) {
    /** Null goes back to the automatic choice. */
    fun withSystem(systemId: String, ref: String?) = copy(perSystem = perSystem.with(systemId, ref))

    /** Null goes back to what the system uses. */
    fun withGame(gameId: String, ref: String?) = copy(perGame = perGame.with(gameId, ref))

    /** Which of these games have a pick of their own, for "3 games use something else". */
    fun ownPicks(gameIds: Collection<String>): Set<String> = gameIds.filterTo(mutableSetOf(), perGame::containsKey)

    /** Back to what the system uses for all of these games. */
    fun withoutGames(gameIds: Collection<String>): EmulatorChoices =
        if (gameIds.none(perGame::containsKey)) this else copy(perGame = perGame - gameIds.toSet())

    /** Follows files that got another name or place, by [moves] from old id to new id. */
    fun withMoves(moves: Map<String, String>): EmulatorChoices {
        if (moves.keys.none(perGame::containsKey)) return this
        val followed = perGame.filterKeys(moves::containsKey).entries.associate { (id, ref) -> moves.getValue(id) to ref }
        return copy(perGame = followed + (perGame - moves.keys))
    }

    private fun Map<String, String>.with(key: String, value: String?) = if (value == null) this - key else this + (key to value)
}

/** A build of an emulator that is on this device. */
data class InstalledPackage(val packageName: String, val versionName: String?, val versionCode: Long)

enum class ChosenBy { Game, System, FirstInstalled }

sealed interface ChoiceResult {
    data class Chosen(val option: EmulatorOption, val build: InstalledPackage, val by: ChosenBy) : ChoiceResult

    /** Only emulators whose launch details are a guess are installed. The player has to pick one. */
    data class AskFirst(val options: List<EmulatorOption>) : ChoiceResult

    /**
     * [option] is the one the player picked, or null when nothing fits. [others] would work right now. [missing]
     * would open the file but are not installed, the best one first.
     */
    data class None(
        val problem: LaunchProblem,
        val option: EmulatorOption?,
        val others: List<EmulatorOption>,
        val missing: List<EmulatorOption> = emptyList(),
    ) : ChoiceResult
}

/**
 * The game's own choice, then the system's, then the first one that is installed and fits. A choice that
 * can't be used is reported and never quietly swapped: saves belong to one emulator. A choice the catalog
 * no longer knows counts as no choice. So does a system's choice for a file it could never open, when
 * something else that is installed can.
 */
fun chooseEmulator(
    emulators: EmulatorSet,
    choices: EmulatorChoices,
    systemId: String,
    gameId: String,
    fileName: String,
    preferred: List<String>,
    installed: Map<String, InstalledPackage>,
): ChoiceResult {
    val extension = extensionOf(fileName)
    val known = emulators.optionsFor(systemId, preferred)
    val present = known.filter { it.buildIn(installed) != null }
    val fitting = present.filter { it.opens(extension) }
    val missing = (known - present.toSet()).filter { it.opens(extension) }.sortedByDescending { it.isTrusted }

    fun check(ref: String?, by: ChosenBy): ChoiceResult? {
        val option = ref?.let(emulators::option)?.takeIf { it.supports(systemId) } ?: return null
        val others = fitting.filter { it.ref != option.ref }
        val build = option.buildIn(installed) ?: return ChoiceResult.None(LaunchProblem.NotInstalled, option, others, missing)
        if (!option.opens(extension)) return ChoiceResult.None(LaunchProblem.FileTypeUnsupported, option, others, missing)
        return ChoiceResult.Chosen(option, build, by)
    }

    check(choices.perGame[gameId], ChosenBy.Game)?.let { return it }
    val forSystem = choices.perSystem[systemId]
    if (fitting.isEmpty() || forSystem?.let(emulators::option)?.opens(extension) != false) check(forSystem, ChosenBy.System)?.let { return it }

    val first = fitting.firstOrNull { it.isTrusted }
    return when {
        first != null -> ChoiceResult.Chosen(first, first.buildIn(installed)!!, ChosenBy.FirstInstalled)
        fitting.isNotEmpty() -> ChoiceResult.AskFirst(fitting)
        // Nothing to install would help with an ending that no emulator knows.
        present.isNotEmpty() || missing.isEmpty() -> ChoiceResult.None(LaunchProblem.FileTypeUnsupported, null, emptyList(), missing)
        else -> ChoiceResult.None(LaunchProblem.NotInstalled, null, emptyList(), missing)
    }
}

/** Builds are tried in catalog order. */
fun EmulatorOption.buildIn(installed: Map<String, InstalledPackage>): InstalledPackage? =
    emulator.packages.firstNotNullOfOrNull(installed::get)

/** The ending in small letters, without the dot. Empty when there is none. */
fun extensionOf(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()
