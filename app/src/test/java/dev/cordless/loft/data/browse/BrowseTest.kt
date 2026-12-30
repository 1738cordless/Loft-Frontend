package dev.cordless.loft.data.browse

import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.MINUTE
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseTest {
    private val games = listOf(
        game("a", "Harbor 10"), game("b", "harbor 2"), game("c", "Anvil", system = "nes"),
        game("d", "Zephyr", missingParts = 1), game("e", "Meadow", system = "nes"),
    )
    private val facts = GameFacts(
        plays = played(
            Triple("d", at("2026-03-01T10:00"), 3 * HOUR),
            Triple("b", at("2026-03-02T10:00"), HOUR),
            Triple("gone", at("2026-03-03T10:00"), 9 * HOUR),
            Triple("a", at("2026-03-04T10:00"), 30 * MINUTE),
        ),
        marks = LibraryMarks().withFavourite("e", true).withFavourite("a", true).withFavourite("gone", true).withHidden("c", true),
        added = AddedGames().withScan(listOf("a", "b", "c", "e"), 100).withScan(listOf("d"), 200),
    )

    private fun ids(filter: GameFilter = GameFilter(), sort: SortBy = SortBy.Name) = browse(games, facts, filter, sort).ids()

    @Test
    fun `every order ends with the games it has nothing to say about, by name`() {
        assertEquals(listOf("b", "a", "e", "d"), ids())
        assertEquals(listOf("d", "e", "a", "b"), ids(sort = SortBy.NameReversed))
        assertEquals(listOf("a", "b", "d", "e"), ids(sort = SortBy.RecentlyPlayed))
        assertEquals(listOf("d", "b", "a", "e"), ids(sort = SortBy.MostPlayed))
        assertEquals(listOf("d", "b", "a", "e"), ids(sort = SortBy.RecentlyAdded))
        assertEquals(listOf("a", "e", "b", "d"), ids(sort = SortBy.FavouritesFirst))
    }

    @Test
    fun `filters can be combined`() {
        assertEquals(listOf("e"), ids(GameFilter(systems = setOf("nes"))))
        assertEquals(listOf("a", "e"), ids(GameFilter(favourites = true)))
        assertEquals(listOf("e"), ids(GameFilter(favourites = true, unplayed = true)))
        assertEquals(listOf("b", "a", "e"), ids(GameFilter(complete = true)))
        assertEquals(listOf("c"), ids(GameFilter(hidden = true)))
    }

    @Test
    fun `automatic collections follow what was played and marked`() {
        fun auto(kind: AutoCollection) = autoCollection(kind, games, facts).ids()
        assertEquals(listOf("a", "e"), auto(AutoCollection.Favourites))
        assertEquals(listOf("a", "b", "d"), auto(AutoCollection.RecentlyPlayed))
        assertEquals(listOf("d", "b", "a"), auto(AutoCollection.MostPlayed))
        assertEquals(listOf("e"), auto(AutoCollection.NeverPlayed))
    }

    @Test
    fun `a game that is away keeps its place in a collection and comes back with it`() {
        val (made, result) = facts.marks.create("Mix")
        val id = (result as CollectionResult.Done).id
        val withGames = facts.copy(marks = made.withGames(id, listOf("b", "gone", "c", "a")))
        assertEquals(listOf("b", "a"), playerCollection(id, games, withGames).ids())
        assertEquals(listOf("b", "gone", "a"), playerCollection(id, games + game("gone"), withGames).ids())
        assertEquals(emptyList<String>(), playerCollection("nope", games, withGames).ids())
    }

    @Test
    fun `games with the same name always come in the same order`() {
        val twins = listOf(game("2", "Same"), game("1", "Same"), game("3", "same"))
        assertEquals(listOf("1", "2", "3"), browse(twins, GameFacts(), GameFilter(), SortBy.Name).ids())
        assertEquals(listOf("1", "2", "3"), browse(twins.reversed(), GameFacts(), GameFilter(), SortBy.Name).ids())
    }
}
