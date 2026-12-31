package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.play.GamePlay
import java.text.Normalizer

/** What an order or a selection may ask about a game. Only what is asked is looked up, so nothing else can shuffle a shelf. */
internal interface ShelfFacts {
    fun isFavourite(game: Game): Boolean
    fun playOf(gameId: String): GamePlay

    /** Higher is newer. */
    fun addedOrder(gameId: String): Int
    fun hasSeveralVersions(gameId: String): Boolean
}

/** The games of a shelf as the player wants them. A null [sort] keeps the order they came in. Equal ones follow by name. */
internal fun ordered(games: List<Game>, sort: GameSort?, show: GameShow, facts: ShelfFacts): List<Game> {
    val shown = when (show) {
        GameShow.All -> games
        GameShow.Favourites -> games.filter(facts::isFavourite)
        GameShow.NeverPlayed -> games.filter { facts.playOf(it.id).times == 0 }
        GameShow.Versions -> games.filter { facts.hasSeveralVersions(it.id) }
    }
    if (sort == null) return shown
    val byName = shown.sortedWith(compareBy(NaturalOrder) { it.title })
    return when (sort) {
        GameSort.Name -> byName
        GameSort.NameReversed -> byName.asReversed()
        GameSort.FavouritesFirst -> byName.sortedByDescending(facts::isFavourite)
        GameSort.RecentlyPlayed -> byName.sortedByDescending { facts.playOf(it.id).lastOrder }
        GameSort.MostPlayed -> byName.map { it to facts.playOf(it.id) }
            .sortedWith(compareByDescending<Pair<Game, GamePlay>> { it.second.played }.thenByDescending { it.second.times }).map { it.first }
        GameSort.RecentlyAdded -> byName.sortedByDescending { facts.addedOrder(it.id) }
    }
}

internal val GameSort?.isByName get() = this == GameSort.Name || this == GameSort.NameReversed

/** The letter a name is filed under. Accents do not make a letter of their own, and everything else shares one sign. */
internal fun initialOf(name: String): String {
    val letter = name.trimStart().firstOrNull() ?: return NO_LETTER
    if (!letter.isLetter()) return NO_LETTER
    if (letter.code < 128) return letter.uppercaseChar().toString()
    return Normalizer.normalize(letter.toString(), Normalizer.Form.NFD).first().uppercaseChar().toString()
}

private const val NO_LETTER = "#"

/**
 * Where a jump of one letter leads in a list ordered by name: on to the first game of the next one, or back to the
 * first of this one and then of the one before. Past the last letter it goes to the very end. Null when there is no way on.
 */
internal fun letterJump(count: Int, at: Int, by: Int, initial: (Int) -> String): Int? {
    if (at !in 0 until count) return null
    val here = initial(at)
    if (by > 0) return (at + 1 until count).firstOrNull { initial(it) != here } ?: (count - 1).takeIf { it > at }
    if (at == 0) return null
    val end = if (initial(at - 1) == here) at else at - 1
    val letter = initial(end)
    return (end downTo 0).takeWhile { initial(it) == letter }.last()
}

/** The same button in a list that is in another order: on or back by a fixed number of games. */
internal fun pageJump(count: Int, at: Int, by: Int): Int? = (at + by).coerceIn(0, (count - 1).coerceAtLeast(0)).takeIf { it != at }
