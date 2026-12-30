package dev.cordless.loft.data.catalog

data class Game(val id: String, val systemId: String, val title: String)

data class SystemEntry(val system: SystemDef, val games: List<Game>, val isSample: Boolean)

/**
 * Stands in for the player's games until Loft can scan folders. Every title says that it is a
 * sample, and no real game is ever named.
 */
class SampleLibrary(private val sampleTitle: (Int) -> String) {
    fun entriesFor(systems: List<SystemDef>): List<SystemEntry> = systems.map { entry(it, GAMES_PER_SYSTEM) }

    /** One very long list, for checking that scrolling stays smooth. */
    fun longList(name: String): SystemEntry = entry(
        SystemDef(
            id = LONG_LIST_ID,
            name = name,
            shortName = LONG_LIST_GAMES.toString(),
            folders = listOf(LONG_LIST_ID),
            extensions = listOf("sample"),
            coverAspect = 0.72f,
        ),
        LONG_LIST_GAMES,
    )

    private fun entry(system: SystemDef, games: Int) = SystemEntry(
        system,
        List(games) { Game("${system.id}/sample-${it + 1}", system.id, sampleTitle(it + 1)) },
        isSample = true,
    )

    companion object {
        const val GAMES_PER_SYSTEM = 20
        const val LONG_LIST_GAMES = 500
        const val LONG_LIST_ID = "long-list"
    }
}
