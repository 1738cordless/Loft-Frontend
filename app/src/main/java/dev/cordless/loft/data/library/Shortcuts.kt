package dev.cordless.loft.data.library

/** Prism Native keeps one small file like this for each game that is ready to play: "Name [title id].nutshell". */
private const val SHORTCUT = ".nutshell"
private val titleId = Regex("""\[([0-9A-Fa-f]{16})]""")

/** True when the file only stands for a game that an emulator keeps somewhere else, so its size says nothing. */
fun isShortcut(fileName: String): Boolean = fileName.endsWith(SHORTCUT, ignoreCase = true)

/** The Switch title id a file name carries, in capitals. The last one counts, as it does for Prism. */
fun titleIdOf(fileName: String): String? = titleId.findAll(fileName).lastOrNull()?.groupValues?.get(1)?.uppercase()

/**
 * What to call the game in a file. A player's own file name is kept exactly. A shortcut was named by the
 * emulator, and the number in it is for the emulator and not for people.
 */
internal fun titleOf(fileName: String): String {
    val stem = fileName.substringBeforeLast('.')
    if (!isShortcut(fileName)) return stem
    return stem.replace(titleId, " ").replace(Regex("""\s+"""), " ").trim().ifEmpty { stem }
}
