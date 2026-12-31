package dev.cordless.loft.data.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class PlayStatsTest {
    private val tuesday = LocalDate.parse("2026-03-10")
    private fun stats(history: PlayHistory, today: LocalDate = tuesday, start: DayOfWeek = DayOfWeek.MONDAY) = playStats(history, today, start)
    private fun hours(week: PlayWeek) = week.days.map { it.played / HOUR }

    @Test
    fun `nothing played is one empty week and nothing else`() {
        val none = stats(PlayHistory())
        assertTrue(none.isEmpty)
        assertEquals(1, none.weeks.size)
        assertEquals(LocalDate.parse("2026-03-09"), none.weeks[0].first)
        assertEquals(0L, none.weeks[0].played)
        assertEquals(0 to 0, none.streak to none.longestStreak)
        assertEquals(0L, none.todayPlayed)
    }

    @Test
    fun `a week starts where the region starts it`() {
        val history = played(Triple("a", at("2026-03-08T12:00"), HOUR), Triple("a", at("2026-03-10T12:00"), 2 * HOUR))
        val monday = stats(history)
        assertEquals(listOf(0L, 2L, 0L, 0L, 0L, 0L, 0L), hours(monday.weeks[0]))
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 0L, 1L), hours(monday.weeks[1]))
        val sunday = stats(history, start = DayOfWeek.SUNDAY)
        assertEquals(1, sunday.weeks.size)
        assertEquals(listOf(1L, 0L, 2L, 0L, 0L, 0L, 0L), hours(sunday.weeks[0]))
    }

    @Test
    fun `the first day of the week is in the week it starts`() {
        assertEquals(LocalDate.parse("2026-03-09"), weekOf(LocalDate.parse("2026-03-09"), DayOfWeek.MONDAY))
        assertEquals(LocalDate.parse("2026-03-09"), weekOf(LocalDate.parse("2026-03-15"), DayOfWeek.MONDAY))
        assertEquals("over the turn of a year", LocalDate.parse("2026-12-28"), weekOf(LocalDate.parse("2027-01-02"), DayOfWeek.MONDAY))
    }

    @Test
    fun `a session over midnight counts on both days and keeps a streak going`() {
        val history = played(Triple("a", at("2026-03-09T23:00"), 3 * HOUR))
        val stats = stats(history)
        assertEquals(listOf(1L, 2L, 0L, 0L, 0L, 0L, 0L), hours(stats.weeks[0]))
        assertEquals(2, stats.streak)
        assertEquals(2 * HOUR, stats.todayPlayed)
    }

    @Test
    fun `days of 23 and 25 hours are days like any other`() {
        // Clocks go forward on March 29 and back on October 25, 2026.
        val spring = played(Triple("a", at("2026-03-28T23:00"), 24 * HOUR), Triple("a", at("2026-03-30T01:00"), HOUR))
        val march = stats(spring, LocalDate.parse("2026-03-30"))
        assertEquals("one session is cut at twelve hours", 12 * HOUR + HOUR, march.total)
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 1L, 11L), hours(march.weeks[1]))
        assertEquals(3, march.streak)
        val autumn = played(Triple("a", at("2026-10-24T22:00"), 4 * HOUR), Triple("a", at("2026-10-26T00:30"), HOUR))
        val october = stats(autumn, LocalDate.parse("2026-10-26"))
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 2L, 2L), hours(october.weeks[1]))
        assertEquals(3, october.streak)
    }

    @Test
    fun `a player who travels keeps the days they lived`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val there = played(Triple("a", at("2026-03-10T08:00", tokyo), HOUR), zone = tokyo)
        assertEquals("still the 9th at home, but the 10th where it was played", HOUR, stats(there).todayPlayed)
    }

    @Test
    fun `today does not break a streak before it is over`() {
        val history = played(
            Triple("a", at("2026-03-02T12:00"), HOUR), Triple("a", at("2026-03-03T12:00"), HOUR), Triple("b", at("2026-03-04T12:00"), HOUR),
            Triple("a", at("2026-03-08T12:00"), HOUR), Triple("b", at("2026-03-09T12:00"), HOUR),
        )
        assertEquals(2, stats(history).streak)
        assertEquals(0, stats(history, tuesday.plusDays(1)).streak)
        assertEquals(3, stats(history).longestStreak)
    }

    @Test
    fun `days that have not happened yet are not shown but were played`() {
        val stats = stats(played(Triple("a", at("2031-01-01T12:00"), HOUR), Triple("a", at("2026-03-10T12:00"), HOUR)))
        assertEquals(1, stats.streak)
        assertEquals(1, stats.longestStreak)
        assertEquals(HOUR, stats.weeks.sumOf { it.played })
        assertEquals(2 * HOUR, stats.total)
    }

    @Test
    fun `games and platforms come longest first, and a game without time is no most played one`() {
        val history = played(
            Triple("a", at("2026-03-01T12:00"), HOUR), Triple("b", at("2026-03-02T12:00"), 2 * HOUR), Triple("c", at("2026-03-03T12:00"), 2 * HOUR),
            Triple("c", at("2026-03-04T12:00"), HOUR), system = { if (it == "a") "nes" else "psx" },
        ).let { it.copy(games = it.games + ("d" to GamePlay("gb", times = 1))) }
        val stats = stats(history)
        assertEquals(listOf("c", "b", "a"), stats.games.map { it.gameId })
        assertEquals(listOf("psx", "nes"), stats.systems.map { it.systemId })
        assertEquals(SystemPlay(5 * HOUR, 3, 2), stats.systems[0].play)
        assertEquals(5, stats.times)
    }

    @Test
    fun `weeks go back to the first one played, and no further than asked`() {
        val history = played(Triple("a", at("2026-01-01T12:00"), HOUR), Triple("a", at("2026-02-20T12:00"), HOUR))
        assertEquals(8, stats(history).weeks.size)
        assertEquals(11, playStats(history, tuesday, DayOfWeek.MONDAY, mostWeeks = 52).weeks.size)
        assertEquals(35, stats(history).recent.size)
        assertEquals(LocalDate.parse("2026-02-09"), stats(history).recent.first().date)
        assertEquals(HOUR, stats(history).recent.single { it.played > 0 }.played)
    }
}
