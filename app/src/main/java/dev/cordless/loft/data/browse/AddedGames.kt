package dev.cordless.loft.data.browse

import kotlinx.serialization.Serializable

/**
 * When each game was first seen, for "recently added". Kept apart from [LibraryMarks] because it
 * lists the whole library: a new favourite should not have to write all of it again.
 */
@Serializable
data class AddedGames(
    val schemaVersion: Int = SCHEMA_VERSION,
    /** Oldest first. A scan that found nothing new is not listed. */
    val scans: List<AddedScan> = emptyList(),
) {
    private val places: Map<String, Int> by lazy {
        buildMap { scans.forEachIndexed { place, scan -> scan.games.forEach { put(it, place) } } }
    }

    fun addedAt(gameId: String): Long? = places[gameId]?.let { scans[it].at }

    /** Higher is newer, -1 is unknown. Unlike the date it stays right when the device's clock was not. */
    fun orderOf(gameId: String): Int = places[gameId] ?: -1

    /**
     * Notes the games of a finished scan. Moved files get new ids and leave the old ones behind, so of
     * the games that are gone only the latest [keepGone] stay.
     */
    fun withScan(gameIds: List<String>, at: Long, keepGone: Int = KEEP_GONE): AddedGames {
        val new = gameIds.filter { it !in places }
        if (new.isEmpty()) return this
        val here = gameIds.toHashSet()
        var tooMany = places.keys.count { it !in here } - keepGone
        val left = if (tooMany <= 0) scans else scans.mapNotNull { scan ->
            val games = scan.games.filter { it in here || tooMany-- <= 0 }
            if (games.isEmpty()) null else scan.copy(games = games)
        }
        return copy(scans = left + AddedScan(at, new))
    }

    /** Call it before [withScan], so a renamed game is not taken for a new one. */
    fun withMoves(moves: Map<String, String>): AddedGames {
        if (moves.keys.none { it in places }) return this
        val seen = mutableSetOf<String>()
        return copy(scans = scans.map { scan -> scan.copy(games = scan.games.map { moves[it] ?: it }.filter(seen::add)) }.filter { it.games.isNotEmpty() })
    }

    companion object {
        const val SCHEMA_VERSION = 1
        private const val KEEP_GONE = 20_000
    }
}

@Serializable
data class AddedScan(val at: Long, val games: List<String>)
