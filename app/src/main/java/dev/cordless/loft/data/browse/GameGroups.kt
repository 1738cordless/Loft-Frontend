package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.LibraryGame

/** Starts the id of every shelf that gathers games from several platforms. No platform folder can have a colon in it. */
private const val GROUP = "collection:"
const val FAVOURITES_GROUP = GROUP + "favourites"
const val RECENT_GROUP = GROUP + "recent"

fun isGroup(shelfId: String): Boolean = shelfId.startsWith(GROUP)

fun groupOf(collectionId: String): String = GROUP + collectionId

/** The player's own collection behind a shelf, or null for a platform and for the ones Loft keeps. */
fun collectionOf(shelfId: String): String? =
    if (!isGroup(shelfId) || shelfId == FAVOURITES_GROUP || shelfId == RECENT_GROUP) null else shelfId.removePrefix(GROUP)

/** The place in the row of colours a shelf starts with: orange for favourites, teal for recent, and its own number for the others. */
fun groupHue(shelfId: String): Int = when (shelfId) {
    FAVOURITES_GROUP -> 4
    RECENT_GROUP -> 5
    else -> shelfId.takeLastWhile(Char::isDigit).toIntOrNull() ?: 0
}

/** Games from any platform on one shelf, in the order they are shown. [name] is null for the ones Loft names itself. */
data class GameGroup(val id: String, val name: String?, val games: List<LibraryGame>)

/** The shelves that stand in front of the platforms. One without games is left out. */
fun groupsOf(games: List<LibraryGame>, facts: GameFacts, recent: Int = RECENT): List<GameGroup> = buildList {
    add(GameGroup(FAVOURITES_GROUP, null, autoCollection(AutoCollection.Favourites, games, facts)))
    add(GameGroup(RECENT_GROUP, null, autoCollection(AutoCollection.RecentlyPlayed, games, facts).take(recent)))
    facts.marks.collections.forEach { add(GameGroup(groupOf(it.id), it.name, playerCollection(it.id, games, facts))) }
}.filter { it.games.isNotEmpty() }

private const val RECENT = 24
