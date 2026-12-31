package dev.cordless.loft.data.library

/** Prism Native keeps one small file like this for each game that is ready to play: "Name [title id].nutshell". */
private const val NUTSHELL = "nutshell"

/** Small files that stores and launchers write, with no more than a number or a command inside. */
private val shortcuts = hashSetOf(NUTSHELL, "steam", "epic", "gog", "amazon", "pcgame", "desktop", "psvita", "ps3")

/** Names an Android app, but only on systems that say so. A 3DS game can have the same ending. */
private const val APP = "app"

internal val titleId = Regex("""\[([0-9A-Fa-f]{16})]""")

/** The numbers stores and consoles give their games: [PCSE00001], (BLUS-30001) or [620]. */
private val storeNumber = Regex("""\[(?:[A-Za-z]{4}-?[0-9]{5}|[0-9]{2,10})]|\([A-Za-z]{4}-?[0-9]{5}\)""")

/** A Windows program that was turned into a shortcut keeps its old ending: "Game.exe.desktop". */
private val programEnding = Regex("""\.(?:exe|lnk|url)$""", RegexOption.IGNORE_CASE)
private val spaces = Regex("""\s+""")

/**
 * True when the file only stands for a game that is kept somewhere else, so its size says nothing.
 * [appFiles] is what the system says about files ending in .app.
 */
fun isShortcut(fileName: String, appFiles: Boolean = false): Boolean =
    endingOf(fileName).let { it in shortcuts || appFiles && it == APP }

/** The Switch title id a file name carries, in capitals. The last one counts, as it does for Prism. */
fun titleIdOf(fileName: String): String? = titleId.findAll(fileName).lastOrNull()?.groupValues?.get(1)?.uppercase()

/**
 * What to call the game in a file. A player's own file name is kept exactly. A shortcut was named by a store
 * or an emulator, and the numbers in it are for the emulator and not for people.
 */
internal fun titleOf(fileName: String, appFiles: Boolean = false): String {
    val stem = fileName.substringBeforeLast('.')
    if (!isShortcut(fileName, appFiles)) return stem
    val isNutshell = endingOf(fileName) == NUTSHELL
    var title = stem.replace(titleId, " ")
    if (!isNutshell) title = title.replace(storeNumber, " ").trim().replace(programEnding, "")
    // Some tools can't write a space.
    if (!isNutshell && ' ' !in title.trim()) title = title.replace('_', ' ')
    return title.replace(spaces, " ").trim().ifEmpty { stem }
}

/** Files that have the same name in every game, so only their folder says which game it is. */
private val sharedNames = hashSetOf("eboot.pbp")

internal fun isSharedName(fileName: String): Boolean = fileName.lowercase() in sharedNames
