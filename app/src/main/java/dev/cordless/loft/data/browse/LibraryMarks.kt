package dev.cordless.loft.data.browse

import kotlinx.serialization.Serializable

/**
 * What the player said about games, by the library's game id. Ids of games that are no longer there
 * stay, so a card that is put back in brings its favourites along.
 *
 * Every change returns the same object when there was nothing to change.
 */
@Serializable
data class LibraryMarks(
    val schemaVersion: Int = SCHEMA_VERSION,
    val favourites: Set<String> = emptySet(),
    val hidden: Set<String> = emptySet(),
    /** In the player's order. */
    val collections: List<GameCollection> = emptyList(),
    /** Only goes up, so a removed collection's id is never used again. */
    val collectionsMade: Int = 0,
    /** Display only. The scan, launch reference and scraper keep the file's own name. */
    val displayNames: Map<String, String> = emptyMap(),
) {
    fun collection(id: String): GameCollection? = collections.firstOrNull { it.id == id }

    /** A cleared name follows the scan again, including any later changes to the file. */
    fun withDisplayName(gameId: String, name: String?): LibraryMarks {
        val next = name?.trim()?.takeIf { it.isNotEmpty() }
        if (displayNames[gameId] == next) return this
        return copy(displayNames = if (next == null) displayNames - gameId else displayNames + (gameId to next))
    }

    fun withFavourite(gameId: String, on: Boolean): LibraryMarks {
        val next = favourites.with(gameId, on)
        return if (next === favourites) this else copy(favourites = next)
    }

    fun withHidden(gameId: String, on: Boolean): LibraryMarks {
        val next = hidden.with(gameId, on)
        return if (next === hidden) this else copy(hidden = next)
    }

    fun create(name: String): Pair<LibraryMarks, CollectionResult> {
        val tidy = tidyName(name)
        problemWith(tidy, except = null)?.let { return this to it }
        val made = collectionsMade + 1
        val new = GameCollection("collection-$made", tidy)
        return copy(collections = collections + new, collectionsMade = made) to CollectionResult.Done(new.id)
    }

    fun rename(id: String, name: String): Pair<LibraryMarks, CollectionResult> {
        val tidy = tidyName(name)
        if (collection(id) == null) return this to CollectionResult.Missing
        problemWith(tidy, except = id)?.let { return this to it }
        return edit(id) { it.copy(name = tidy) } to CollectionResult.Done(id)
    }

    /** Removes the collection. The games in it stay where they are. */
    fun without(id: String): LibraryMarks =
        if (collection(id) == null) this else copy(collections = collections.filter { it.id != id })

    /** Puts a collection in front of [before], or last. */
    fun moveCollection(id: String, before: String?): LibraryMarks {
        val next = collections.moved({ it.id }, id, before)
        return if (next === collections) this else copy(collections = next)
    }

    fun withGames(id: String, gameIds: Collection<String>): LibraryMarks = edit(id) {
        val new = gameIds.distinct() - it.games.toSet()
        if (new.isEmpty()) it else it.copy(games = it.games + new)
    }

    fun withoutGames(id: String, gameIds: Collection<String>): LibraryMarks = edit(id) {
        val left = it.games - gameIds.toSet()
        if (left.size == it.games.size) it else it.copy(games = left)
    }

    /**
     * Puts a game in front of another one, or last. Named by game and not by place, because the player
     * may not see every game that is in the collection.
     */
    fun moveGame(id: String, gameId: String, before: String?): LibraryMarks = edit(id) {
        val next = it.games.moved({ game -> game }, gameId, before)
        if (next === it.games) it else it.copy(games = next)
    }

    /** Follows files that got another name or place, by [moves] from old id to new id. */
    fun withMoves(moves: Map<String, String>): LibraryMarks {
        if (moves.keys.none { id -> id in favourites || id in hidden || id in displayNames || collections.any { id in it.games } }) return this
        // A set of discs is only hidden when every disc of it was.
        val nowHidden = moves.entries.groupBy({ it.value }, { it.key }).filterValues(hidden::containsAll).keys
        return copy(
            favourites = favourites.mapTo(linkedSetOf()) { moves[it] ?: it },
            hidden = hidden - moves.keys + nowHidden,
            displayNames = buildMap {
                putAll(displayNames - moves.keys)
                // A playlist can replace several discs. Never overwrite its own name.
                moves.forEach { (from, to) -> displayNames[from]?.let { putIfAbsent(to, it) } }
            },
            collections = collections.map { list -> list.copy(games = list.games.map { moves[it] ?: it }.distinct()) },
        )
    }

    private fun edit(id: String, change: (GameCollection) -> GameCollection): LibraryMarks {
        val old = collection(id) ?: return this
        val new = change(old)
        return if (new === old) this else copy(collections = collections.map { if (it === old) new else it })
    }

    private fun problemWith(name: String, except: String?): CollectionResult? = when {
        name.isEmpty() -> CollectionResult.NameEmpty
        collections.any { it.id != except && it.name.equals(name, ignoreCase = true) } -> CollectionResult.NameTaken
        else -> null
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

@Serializable
data class GameCollection(
    val id: String,
    val name: String,
    /** In the player's order, each once. */
    val games: List<String> = emptyList(),
)

sealed interface CollectionResult {
    data class Done(val id: String) : CollectionResult
    data object NameEmpty : CollectionResult
    data object NameTaken : CollectionResult
    data object Missing : CollectionResult
}

private val gaps = Regex("\\s+")

private fun tidyName(name: String) = name.replace(gaps, " ").trim()

private fun Set<String>.with(id: String, on: Boolean): Set<String> = when {
    (id in this) == on -> this
    on -> this + id
    else -> this - id
}

private fun <T> List<T>.moved(idOf: (T) -> String, id: String, before: String?): List<T> {
    val item = firstOrNull { idOf(it) == id } ?: return this
    if (before == id) return this
    val rest = filter { it !== item }
    val place = if (before == null) rest.size else rest.indexOfFirst { idOf(it) == before }
    return if (place < 0) this else rest.take(place) + item + rest.drop(place)
}
