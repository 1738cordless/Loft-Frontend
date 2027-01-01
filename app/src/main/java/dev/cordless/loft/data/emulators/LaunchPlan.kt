package dev.cordless.loft.data.emulators

/**
 * One game, ready to be handed over. [uri] and [partUris] are addresses from Android's folder access, never paths.
 * [partUris] are the discs and tracks that belong to it.
 */
data class GameToLaunch(
    val gameId: String,
    val systemId: String,
    val fileName: String,
    val uri: String,
    val partUris: List<String> = emptyList(),
    val isComplete: Boolean = true,
    /** What the emulator calls the game, when it is needed and the file says so. */
    val id: String? = null,
)

/**
 * Finds the real path of a file, for emulators that can't open an address. A path must never be put
 * together from the text of an address: providers may name documents however they like.
 */
fun interface PathResolver {
    /** Null when the path is not known for certain. */
    fun pathOf(documentUri: String): String?
}

/** Knows no paths, so emulators that need one are left out. */
val NoPaths = PathResolver { null }

sealed interface ExtraValue {
    data class Text(val value: String) : ExtraValue
    data class Texts(val values: List<String>) : ExtraValue
    data class YesNo(val value: Boolean) : ExtraValue
    data class Whole(val value: Int) : ExtraValue
    data class BigWhole(val value: Long) : ExtraValue
    data class Address(val uri: String) : ExtraValue
}

/** Everything an Intent needs, without being one. */
data class IntentPlan(
    val profileId: String,
    val packageName: String,
    val activity: String,
    val action: String?,
    val data: String?,
    val mimeType: String?,
    val categories: List<String>,
    val extras: Map<String, ExtraValue>,
    val flags: Set<LaunchFlag>,
    /** Addresses the emulator may read, in order. Empty when it is given a path. Writing is never allowed. */
    val readableUris: List<String>,
)

data class LaunchPlan(
    val option: EmulatorOption,
    val packageName: String,
    /** The display the caller chose, or null to leave it to Android. */
    val displayId: Int?,
    /** In order. The next one is only for when Android finds no match for the one before. */
    val attempts: List<IntentPlan>,
)

sealed interface PlanResult {
    data class Ready(val plan: LaunchPlan) : PlanResult
    data class Blocked(val problem: LaunchProblem) : PlanResult
}

/** True when one of the ways to open this file tells the emulator an id, so it has to be read first. */
fun EmulatorOption.needsGameId(extension: String): Boolean =
    emulator.profiles.any { it.handover == Handover.GameId && it.opens(extension) }

/** [allowIncomplete] is for a player who wants to try a game with a missing disc anyway. */
fun planLaunch(
    option: EmulatorOption,
    build: InstalledPackage,
    game: GameToLaunch,
    displayId: Int?,
    paths: PathResolver = NoPaths,
    allowIncomplete: Boolean = false,
): PlanResult {
    val extension = extensionOf(game.fileName)
    val profiles = option.emulator.profiles.filter { it.opens(extension) }
    if (!option.opens(extension) || profiles.isEmpty()) return PlanResult.Blocked(LaunchProblem.FileTypeUnsupported)
    if (!game.isComplete && !allowIncomplete) return PlanResult.Blocked(LaunchProblem.IncompleteSet)

    val path = if (profiles.any { it.handover == Handover.FilePath }) {
        paths.pathOf(game.uri)?.takeIf { it.startsWith("/") }
    } else {
        null
    }
    val values = buildMap {
        put(Placeholder.FileUri, game.uri)
        path?.let { put(Placeholder.FilePath, it) }
        path?.let(::gameFolderOf)?.let { put(Placeholder.GameFolder, it) }
        game.id?.let { put(Placeholder.FileId, it) }
        put(Placeholder.FileName, game.fileName)
        put(Placeholder.FileBasename, game.fileName.substringBeforeLast('.'))
        put(Placeholder.Package, build.packageName)
        option.core?.let { put(Placeholder.Core, it.id) }
    }
    val attempts = profiles
        .filter { it.handover != Handover.FilePath || path != null }
        .mapNotNull { attempt(it, build.packageName, game, values) }
    // The only things a checked profile can still be missing are the id, or one of the right kind, and the path.
    if (attempts.isEmpty()) {
        val wantsId = profiles.any { it.handover == Handover.GameId }
        return PlanResult.Blocked(if (wantsId) LaunchProblem.NoGameId else LaunchProblem.NeedsFilePath)
    }
    return PlanResult.Ready(LaunchPlan(option, build.packageName, displayId, attempts))
}

/**
 * A game that is a whole folder is listed by one file, which is one folder further in: Game/PS3_GAME/PARAM.SFO. Null
 * when there is no folder of its own above that.
 */
private fun gameFolderOf(path: String): String? = path.substringBeforeLast('/').substringBeforeLast('/').takeIf { it.count('/'::equals) > 1 }

private fun attempt(
    profile: LaunchProfile,
    packageName: String,
    game: GameToLaunch,
    values: Map<Placeholder, String>,
): IntentPlan? {
    fun fill(template: String) = Placeholder.fill(template, values)
    return IntentPlan(
        profileId = profile.id,
        packageName = packageName,
        activity = profile.activity,
        action = profile.action?.let { fill(it) ?: return null },
        data = profile.data?.let { fill(it) ?: return null },
        mimeType = profile.mimeType,
        categories = profile.categories.map { fill(it) ?: return null },
        extras = profile.extras.mapValues { (_, extra) -> valueOf(extra, ::fill) ?: return null },
        flags = profile.flags.map { LaunchFlag.of(it) ?: return null }.toSet(),
        readableUris = if (profile.grantReadUri) readable(profile.clip, game) else emptyList(),
    )
}

private fun readable(clip: ClipContent, game: GameToLaunch): List<String> = when (clip) {
    ClipContent.Game -> (listOf(game.uri) + game.partUris).distinct()
    ClipContent.Discs -> game.partUris.distinct().ifEmpty { listOf(game.uri) }
}

private fun valueOf(extra: ExtraDef, fill: (String) -> String?): ExtraValue? = when (extra.type) {
    ExtraType.Text -> fill(extra.value)?.let(ExtraValue::Text)
    // Split before anything is filled in, so a value with a comma stays one text.
    ExtraType.Texts -> ExtraValue.Texts(extra.value.split(',').map { fill(it) ?: return null })
    ExtraType.YesNo -> fill(extra.value)?.toBooleanStrictOrNull()?.let(ExtraValue::YesNo)
    ExtraType.Whole -> fill(extra.value)?.toIntOrNull()?.let(ExtraValue::Whole)
    ExtraType.BigWhole -> fill(extra.value)?.toLongOrNull()?.let(ExtraValue::BigWhole)
    ExtraType.Address -> fill(extra.value)?.let(ExtraValue::Address)
}
