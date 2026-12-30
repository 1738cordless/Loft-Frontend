package dev.cordless.loft.data.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlayQueriesTest {
    private val everything: (String) -> Boolean = { true }
    private val monday = LocalDate.parse("2026-03-09")

    @Test
    fun `nothing played yet`() {
        val history = PlayHistory()
        assertNull(history.continuePlaying(everything))
        assertEquals(emptyList<String>(), history.recentlyPlayed(6, everything))
        assertEquals(List(7) { 0L }, history.lastDays(monday).map { it.played })
        assertEquals(0, history.totalPlayed)
    }

    @Test
    fun `the latest game comes first and each game once`() {
        val history = played(
            Triple("a", at("2026-03-01T10:00"), HOUR),
            Triple("b", at("2026-03-02T10:00"), HOUR),
            Triple("a", at("2026-03-03T10:00"), HOUR),
            Triple("c", at("2026-03-04T10:00"), HOUR),
        )
        assertEquals("c", history.continuePlaying(everything))
        assertEquals(listOf("c", "a"), history.recentlyPlayed(2, everything))
        assertEquals("a", history.continuePlaying { it != "c" })
    }

    @Test
    fun `a clock that was wrong for a day does not pin a game to the front`() {
        val history = played(
            Triple("future", at("2031-01-01T10:00"), HOUR),
            Triple("now", at("2026-03-04T10:00"), HOUR),
        )
        assertEquals(listOf("now", "future"), history.recentlyPlayed(6, everything))
        assertEquals(at("2026-03-04T12:00"), history.of("future").lastPlayedBy(at("2026-03-04T12:00")))
    }

    @Test
    fun `the week is seven days ending today`() {
        val history = played(
            Triple("a", at("2026-03-02T10:00"), 5 * HOUR),
            Triple("a", at("2026-03-03T10:00"), HOUR),
            Triple("b", at("2026-03-08T23:30"), HOUR),
        )
        val week = history.lastDays(monday)
        assertEquals((3L..9L).map { LocalDate.of(2026, 3, it.toInt()) }, week.map { it.date })
        assertEquals(listOf(HOUR, 0, 0, 0, 0, 30 * MINUTE, 30 * MINUTE), week.map { it.played })
        assertEquals(7 * HOUR, history.totalPlayed)
    }

    @Test
    fun `a day stays the day it was where the player played`() {
        val history = played(Triple("a", at("2026-03-08T23:00"), HOUR))
        assertEquals(HOUR, history.lastDays(monday).single { it.date == LocalDate.parse("2026-03-08") }.played)
    }

    @Test
    fun `each system adds up its games`() {
        val history = played(
            Triple("psx1", at("2026-03-01T10:00"), HOUR),
            Triple("psx2", at("2026-03-02T10:00"), HOUR),
            Triple("nes1", at("2026-03-03T10:00"), 30 * MINUTE),
            Triple("psx1", at("2026-03-04T10:00"), HOUR),
            system = { it.dropLast(1) },
        )
        assertEquals(mapOf("psx" to SystemPlay(3 * HOUR, 3, 2), "nes" to SystemPlay(30 * MINUTE, 1, 1)), history.perSystem())
    }

    @Test
    fun `been a while offers games from two to eight weeks ago`() {
        val history = played(
            Triple("recent", at("2026-02-24T10:00"), HOUR),
            Triple("just", at("2026-02-23T10:00"), HOUR),
            Triple("edge", at("2026-01-12T10:00"), HOUR),
            Triple("old", at("2026-01-11T10:00"), HOUR),
        )
        assertEquals(setOf("just", "edge"), history.beenAWhile(monday, BERLIN, 5, everything).toSet())
        assertEquals(listOf("edge"), history.beenAWhile(monday, BERLIN, 5) { it == "edge" })
    }

    @Test
    fun `been a while is steady for a day and changes between days`() {
        val games = (1..40).map { Triple("game$it", at("2026-02-10T10:00") + it * MINUTE, MINUTE) }
        val history = played(*games.toTypedArray())
        val picks = (0L..5L).map { history.beenAWhile(monday.plusDays(it), BERLIN, 1, everything) }
        assertEquals(picks, (0L..5L).map { history.beenAWhile(monday.plusDays(it), BERLIN, 1, everything) })
        assertTrue(picks.distinct().size >= 4)
        // Losing one other game does not change today's pick.
        val pick = picks.first().single()
        val gone = games.first { it.first != pick }.first
        assertEquals(listOf(pick), history.beenAWhile(monday, BERLIN, 1) { it != gone })
    }
}
