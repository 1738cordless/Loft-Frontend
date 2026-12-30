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
    val action: String,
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

/** [allowIncomplete] is for a player who wants to try a game with a missing disc anyway. */
fun planLaunch(
    option: EmulatorOption,
    build: InstalledPackage,
    game: GameToLaunch,
    displayId: Int?,
    paths: PathResolver = NoPaths,
    allowIncomplete: Boolean = false,
): PlanResult {
    if (!option.opens(extensionOf(game.fileName))) return PlanResult.Blocked(LaunchProblem.FileTypeUnsupported)
    if (!game.isComplete && !allowIncomplete) return PlanResult.Blocked(LaunchProblem.IncompleteSet)

    val profiles = option.emulator.profiles
    val path = if (profiles.any { it.handover == Handover.FilePath }) {
        paths.pathOf(game.uri)?.takeIf { it.startsWith("/") }
    } else {
        null
    }
    val values = buildMap {
        put(Placeholder.FileUri, game.uri)
        path?.let { put(Placeholder.FilePath, it) }
        put(Placeholder.FileName, game.fileName)
        put(Placeholder.FileBasename, game.fileName.substringBeforeLast('.'))
        put(Placeholder.Package, build.packageName)
        option.core?.let { put(Placeholder.Core, it.id) }
    }
    val attempts = profiles
        .filter { it.handover == Handover.ContentUri || path != null }
        .mapNotNull { attempt(it, build.packageName, game, values) }
    // The only thing a checked profile can still be missing is the path.
    if (attempts.isEmpty()) return PlanResult.Blocked(LaunchProblem.NeedsFilePath)
    return PlanResult.Ready(LaunchPlan(option, build.packageName, displayId, attempts))
}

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
        action = fill(profile.action) ?: return null,
        data = profile.data?.let { fill(it) ?: return null },
        mimeType = profile.mimeType,
        categories = profile.categories.map { fill(it) ?: return null },
        extras = profile.extras.mapValues { (_, extra) -> valueOf(extra.type, fill(extra.value) ?: return null) ?: return null },
        flags = profile.flags.map { LaunchFlag.of(it) ?: return null }.toSet(),
        readableUris = if (profile.grantReadUri) readable(profile.clip, game) else emptyList(),
    )
}

private fun readable(clip: ClipContent, game: GameToLaunch): List<String> = when (clip) {
    ClipContent.Game -> (listOf(game.uri) + game.partUris).distinct()
    ClipContent.Discs -> game.partUris.distinct().ifEmpty { listOf(game.uri) }
}

private fun valueOf(type: ExtraType, value: String): ExtraValue? = when (type) {
    ExtraType.Text -> ExtraValue.Text(value)
    ExtraType.YesNo -> value.toBooleanStrictOrNull()?.let(ExtraValue::YesNo)
    ExtraType.Whole -> value.toIntOrNull()?.let(ExtraValue::Whole)
    ExtraType.BigWhole -> value.toLongOrNull()?.let(ExtraValue::BigWhole)
    ExtraType.Address -> ExtraValue.Address(value)
}
