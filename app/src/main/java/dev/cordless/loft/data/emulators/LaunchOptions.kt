package dev.cordless.loft.data.emulators

/** One line in a list of emulators to pick from. */
data class LaunchChoice(
    val option: EmulatorOption,
    /** Null when it was picked and is no longer installed. */
    val build: InstalledPackage?,
    /** False when it can't open this game's file. Always true for a platform, which has many files. */
    val opensFile: Boolean,
) {
    val canUse get() = build != null && opensFile
}

/** What to show on a "Launch with" page, for a platform or for one game. */
data class LaunchOptions(
    /** The player's pick as [EmulatorOption.ref], or null when there is none here. */
    val picked: String?,
    /**
     * What starts without a pick here, for the first line of the list: "Automatic (Eden)" for a platform and
     * "Same as platform (Eden Duo)" for a game. Null when nothing fits or Loft would have to ask.
     */
    val otherwise: EmulatorOption?,
    /** What is installed, in catalog order. A pick that is gone stays in the list, so the player sees what is wrong. */
    val choices: List<LaunchChoice>,
)

fun launchOptionsFor(
    emulators: EmulatorSet,
    saved: EmulatorChoices,
    systemId: String,
    preferred: List<String>,
    installed: Map<String, InstalledPackage>,
): LaunchOptions {
    val all = emulators.optionsFor(systemId, preferred)
    val picked = saved.perSystem[systemId]?.takeIf { ref -> all.any { it.ref == ref } }
    return LaunchOptions(
        picked = picked,
        otherwise = all.firstOrNull { it.isTrusted && it.buildIn(installed) != null },
        choices = all.map { LaunchChoice(it, it.buildIn(installed), opensFile = true) }.filter { it.build != null || it.option.ref == picked },
    )
}

/** The same for one game, whose pick wins over the platform's. */
fun launchOptionsFor(
    emulators: EmulatorSet,
    saved: EmulatorChoices,
    systemId: String,
    gameId: String,
    fileName: String,
    preferred: List<String>,
    installed: Map<String, InstalledPackage>,
): LaunchOptions {
    val all = emulators.optionsFor(systemId, preferred)
    val picked = saved.perGame[gameId]?.takeIf { ref -> all.any { it.ref == ref } }
    val without = chooseEmulator(emulators, saved.withGame(gameId, null), systemId, gameId, fileName, preferred, installed)
    val extension = extensionOf(fileName)
    return LaunchOptions(
        picked = picked,
        otherwise = (without as? ChoiceResult.Chosen)?.option,
        choices = all.map { LaunchChoice(it, it.buildIn(installed), it.opens(extension)) }.filter { it.build != null || it.option.ref == picked },
    )
}
