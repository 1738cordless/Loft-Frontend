package dev.cordless.loft.data.browse

import dev.cordless.loft.data.emulators.EmulatorChoices
import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.MINUTE
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** What the player did with a game goes along when its file gets another name or place. */
class MovedGamesTest {
    private val moves = mapOf("old" to "new")

    @Test fun `marks go along and keep their order`() {
        val marks = LibraryMarks(
            favourites = setOf("x", "old"), hidden = setOf("old"),
            collections = listOf(GameCollection("c", "Best", listOf("a", "old", "b")), GameCollection("d", "Both", listOf("new", "old"))),
        ).withMoves(moves)
        assertEquals(setOf("x", "new"), marks.favourites)
        assertEquals(setOf("new"), marks.hidden)
        assertEquals(listOf("a", "new", "b"), marks.collection("c")?.games)
        assertEquals(listOf("new"), marks.collection("d")?.games)
        assertSame(marks, marks.withMoves(moves))
    }

    @Test fun `one hidden disc does not hide the whole set`() {
        val discs = mapOf("d1" to "set", "d2" to "set")
        assertEquals(emptySet<String>(), LibraryMarks(hidden = setOf("d2")).withMoves(discs).hidden)
        assertEquals(setOf("set"), LibraryMarks(hidden = setOf("d1", "d2")).withMoves(discs).hidden)
    }

    @Test fun `play time goes along and adds up`() {
        val history = played(
            Triple("old", at("2026-03-01T20:00"), HOUR), Triple("new", at("2026-03-02T20:00"), 10 * MINUTE), Triple("other", at("2026-03-03T20:00"), HOUR),
        ).withMoves(moves)
        val game = history.of("new")
        assertEquals(setOf("new", "other"), history.games.keys)
        assertEquals(2, game.times)
        assertEquals(HOUR + 10 * MINUTE, game.played)
        assertEquals(at("2026-03-02T20:10"), game.lastPlayed)
        assertEquals(2, game.days.size)
        assertEquals(listOf("new", "new", "other"), history.sessions.map { it.gameId })
        assertSame(history, history.withMoves(moves))
        assertSame(PlayHistory.SCHEMA_VERSION, history.schemaVersion)
    }

    @Test fun `a renamed game is not new`() {
        val added = AddedGames().withScan(listOf("old", "x"), 100).withMoves(moves).withScan(listOf("new", "x", "really new"), 200)
        assertEquals(100L, added.addedAt("new"))
        assertEquals(200L, added.addedAt("really new"))
        assertNull(added.addedAt("old"))
    }

    @Test fun `the emulator goes along unless there is a choice already`() {
        assertEquals(mapOf("new" to "one"), EmulatorChoices(perGame = mapOf("old" to "one")).withMoves(moves).perGame)
        assertEquals(mapOf("new" to "two"), EmulatorChoices(perGame = mapOf("old" to "one", "new" to "two")).withMoves(moves).perGame)
    }
}
