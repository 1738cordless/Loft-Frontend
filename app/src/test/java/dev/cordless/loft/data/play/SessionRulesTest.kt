package dev.cordless.loft.data.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SessionRulesTest {
    private val clock = FakeClock()
    private val rules = PlayRules()

    private fun play(afterRestart: Boolean = false, meanwhile: () -> Unit): Pair<PlayHistory, PlaySession?> {
        val open = PlayHistory().started("a", "psx", clock.now())
        meanwhile()
        return open.settled(clock.now(), clock.zone, rules, afterRestart)
    }

    @Test
    fun `a session is as long as the game was away from Loft`() {
        val began = clock.wall
        val (history, session) = play { clock.pass(40 * MINUTE) }
        assertEquals(PlaySession(1, "a", "psx", began, began + 40 * MINUTE, 40 * MINUTE, SessionEnd.Returned), session)
        assertEquals(40 * MINUTE, history.of("a").played)
        assertEquals(1, history.of("a").times)
        assertEquals(began + 40 * MINUTE, history.of("a").lastPlayed)
        assertNull(history.open)
    }

    @Test
    fun `setting the device's clock changes nothing about the length`() {
        val (forward, _) = play { clock.pass(10 * MINUTE); clock.wall += 300 * DAY }
        assertEquals(10 * MINUTE, forward.of("a").played)
        val (back, session) = play { clock.pass(10 * MINUTE); clock.wall -= 900 * DAY }
        assertEquals(10 * MINUTE, back.of("a").played)
        assertEquals(session!!.startedAt + 10 * MINUTE, session.endedAt)
    }

    @Test
    fun `time asleep is not play time`() {
        val (history, session) = play { clock.pass(20 * MINUTE); clock.sleep(9 * HOUR); clock.pass(5 * MINUTE) }
        assertEquals(25 * MINUTE, history.of("a").played)
        assertEquals(SessionEnd.Returned, session?.end)
        assertEquals(session!!.startedAt + 9 * HOUR + 25 * MINUTE, history.of("a").lastPlayed)
    }

    @Test
    fun `a game that closed at once is reported but never counted`() {
        val (history, session) = play { clock.pass(9 * SECOND) }
        assertEquals(SessionEnd.ClosedAtOnce, session?.end)
        assertEquals(GamePlay(), history.of("a"))
        assertEquals(listOf(session), history.sessions)
        assertEquals(SessionEnd.Returned, play { clock.pass(10 * SECOND) }.second?.end)
    }

    @Test
    fun `a very long session is cut to the limit`() {
        val (history, session) = play { clock.pass(30 * HOUR) }
        assertEquals(SessionEnd.CutShort, session?.end)
        assertEquals(12 * HOUR, history.of("a").played)
    }

    @Test
    fun `after a reboot the play counts but its length is unknown`() {
        val (history, session) = play { clock.pass(2 * HOUR); clock.reboot() }
        assertEquals(SessionEnd.UnknownLength, session?.end)
        assertEquals(1, history.of("a").times)
        assertEquals(0, history.of("a").played)
        assertEquals(session!!.startedAt, history.of("a").lastPlayed)
    }

    @Test
    fun `a reboot is noticed even when the new run is already longer than the old one`() {
        val (_, session) = play { clock.reboot(); clock.pass(40 * HOUR) }
        assertEquals(SessionEnd.UnknownLength, session?.end)
    }

    @Test
    fun `without a boot count a clock going back still means a reboot`() {
        clock.boot = Moment.NO_BOOT_COUNT
        val (_, session) = play { clock.reboot(); clock.boot = Moment.NO_BOOT_COUNT }
        assertEquals(SessionEnd.UnknownLength, session?.end)
    }

    @Test
    fun `when Loft was closed meanwhile only a believable length is counted`() {
        assertEquals(2 * HOUR, play(afterRestart = true) { clock.pass(2 * HOUR) }.second?.length)
        val (history, session) = play(afterRestart = true) { clock.pass(7 * HOUR) }
        assertEquals(SessionEnd.UnknownLength, session?.end)
        assertEquals(0, history.of("a").played)
        assertEquals(1, history.of("a").times)
    }

    @Test
    fun `settling with nothing open changes nothing`() {
        val history = played(Triple("a", clock.wall, HOUR))
        val (same, session) = history.settled(clock.now(), clock.zone, rules, false)
        assertSame(history, same)
        assertNull(session)
    }

    @Test
    fun `a session over midnight is shared between both days`() {
        val days = splitByDay(at("2026-03-10T23:30"), 75 * MINUTE, BERLIN)
        assertEquals(
            mapOf(day("2026-03-10") to 30 * MINUTE, day("2026-03-11") to 45 * MINUTE),
            days,
        )
    }

    @Test
    fun `days are 23 and 25 hours long when the clocks change`() {
        assertEquals(
            mapOf(day("2026-03-28") to HOUR, day("2026-03-29") to 23 * HOUR, day("2026-03-30") to HOUR),
            splitByDay(at("2026-03-28T23:00"), 25 * HOUR, BERLIN),
        )
        assertEquals(
            mapOf(day("2026-10-24") to HOUR, day("2026-10-25") to 25 * HOUR, day("2026-10-26") to HOUR),
            splitByDay(at("2026-10-24T23:00"), 27 * HOUR, BERLIN),
        )
    }

    @Test
    fun `places where the clocks change at midnight still split into whole parts`() {
        // Saturday's last hour happened twice in Sao Paulo, and just after midnight in old St John's.
        listOf("America/Sao_Paulo" to "2018-02-17T22:30", "America/Sao_Paulo" to "2018-11-03T22:30", "America/St_Johns" to "2006-10-28T22:30")
            .forEach { (name, start) ->
                val zone = ZoneId.of(name)
                val days = splitByDay(at(start, zone), 5 * HOUR, zone)
                assertEquals(name, 5 * HOUR, days.values.sum())
                assertEquals(name, 2, days.size)
            }
    }

    @Test
    fun `old sessions and days are dropped but the totals keep them`() {
        val small = PlayRules(keptSessions = 3, keptDays = 2)
        var history = PlayHistory()
        repeat(10) {
            history = history.started("a", "psx", clock.now())
            clock.pass(HOUR)
            history = history.settled(clock.now(), clock.zone, small, false).first
            clock.pass(DAY)
        }
        assertEquals(3, history.sessions.size)
        assertEquals(2, history.of("a").days.size)
        assertEquals(10 * HOUR, history.of("a").played)
        assertEquals(10, history.of("a").times)
    }

    private fun day(text: String) = LocalDate.parse(text).toEpochDay()
}
