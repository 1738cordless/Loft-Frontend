package dev.cordless.loft.data.browse

import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.play.PlayHistory

enum class SortBy { Name, NameReversed, FavouritesFirst, RecentlyPlayed, MostPlayed, RecentlyAdded }

/** Every condition that is set has to hold. */
data class GameFilter(
    /** Empty means all of them. */
    val systems: Set<String> = emptySet(),
    val favourites: Boolean = false,
    val unplayed: Boolean = false,
    /** Leaves out games with missing discs or tracks. */
    val complete: Boolean = false,
    /** Lists only hidden games, for bringing them back. They are never listed otherwise. */
    val hidden: Boolean = false,
)

enum class AutoCollection { Favourites, RecentlyPlayed, MostPlayed, NeverPlayed }

/** All that Loft knows about games besides their files. */
data class GameFacts(
    val plays: PlayHistory = PlayHistory(),
    val marks: LibraryMarks = LibraryMarks(),
    val added: AddedGames = AddedGames(),
) {
    fun isFavourite(game: LibraryGame) = game.id in marks.favourites
    fun isHidden(game: LibraryGame) = game.id in marks.hidden
    fun isPlayed(game: LibraryGame) = game.id in plays.games
}

/** Games that are equal in the chosen order follow by name. */
fun browse(games: List<LibraryGame>, facts: GameFacts, filter: GameFilter, sort: SortBy): List<LibraryGame> {
    val byName = games.filter { it.passes(filter, facts) }.sortedWith(byName)
    return when (sort) {
        SortBy.Name -> byName
        SortBy.NameReversed -> byName.asReversed()
        SortBy.FavouritesFirst -> byName.sortedByDescending { facts.isFavourite(it) }
        SortBy.RecentlyPlayed -> byName.sortedByDescending { facts.plays.of(it.id).lastOrder }
        SortBy.MostPlayed -> byName.sortedWith(
            compareByDescending<LibraryGame> { facts.plays.of(it.id).played }.thenByDescending { facts.plays.of(it.id).times },
        )
        SortBy.RecentlyAdded -> byName.sortedByDescending { facts.added.orderOf(it.id) }
    }
}

fun autoCollection(kind: AutoCollection, games: List<LibraryGame>, facts: GameFacts): List<LibraryGame> = when (kind) {
    AutoCollection.Favourites -> browse(games, facts, GameFilter(favourites = true), SortBy.Name)
    AutoCollection.RecentlyPlayed -> browse(games.filter(facts::isPlayed), facts, GameFilter(), SortBy.RecentlyPlayed)
    AutoCollection.MostPlayed -> browse(games.filter(facts::isPlayed), facts, GameFilter(), SortBy.MostPlayed)
    AutoCollection.NeverPlayed -> browse(games, facts, GameFilter(unplayed = true), SortBy.Name)
}

/** The games of one of the player's collections, in the player's order. */
fun playerCollection(id: String, games: List<LibraryGame>, facts: GameFacts): List<LibraryGame> {
    val wanted = facts.marks.collection(id)?.games.orEmpty()
    val byId = games.associateBy { it.id }
    return wanted.mapNotNull(byId::get).filterNot(facts::isHidden)
}

private val byName = compareBy(NaturalOrder, LibraryGame::title).thenBy { it.id }

private fun LibraryGame.passes(filter: GameFilter, facts: GameFacts) =
    facts.isHidden(this) == filter.hidden &&
        (filter.systems.isEmpty() || systemId in filter.systems) &&
        (!filter.favourites || facts.isFavourite(this)) &&
        (!filter.unplayed || !facts.isPlayed(this)) &&
        (!filter.complete || isComplete)
