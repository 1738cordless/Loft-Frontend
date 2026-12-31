package dev.cordless.loft.data.emulators

/** The only words between braces a profile may use. */
enum class Placeholder(val key: String) {
    FileUri("file.uri"),
    FilePath("file.path"),
    FileName("file.name"),
    FileBasename("file.basename"),

    /** What the emulator calls the game. It is read from the file, see [readGameId]. */
    FileId("file.id"),

    /** The real path of the folder a whole game is in, for a game that Loft lists by a file inside it. */
    GameFolder("game.folder"),
    Package("package"),
    Core("core"),
    ;

    val text get() = "{$key}"

    companion object {
        private val braces = Regex("""\{([^{}]*)\}""")

        fun of(key: String): Placeholder? = entries.firstOrNull { it.key == key }

        fun usedIn(template: String): Set<Placeholder> =
            braces.findAll(template).mapNotNull { of(it.groupValues[1]) }.toSet()

        /** What stands between braces but means nothing, and any brace left on its own. */
        fun unknownIn(template: String): List<String> {
            val unknown = braces.findAll(template).filter { of(it.groupValues[1]) == null }.map { it.value }.toList()
            val rest = braces.replace(template, "")
            return if ('{' in rest || '}' in rest) unknown + "a loose brace" else unknown
        }

        /**
         * Every placeholder is filled in one go, so a file called "{package}.iso" keeps its name.
         * Null when a value is missing: a launch with a hole in it is never sent.
         */
        fun fill(template: String, values: Map<Placeholder, String>): String? {
            if (unknownIn(template).isNotEmpty() || !values.keys.containsAll(usedIn(template))) return null
            return braces.replace(template) { values.getValue(of(it.groupValues[1])!!) }
        }
    }
}
