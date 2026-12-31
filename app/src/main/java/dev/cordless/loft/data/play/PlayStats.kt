package dev.cordless.loft.data.play

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/*
 * What the page about play time tells. All of it is counted in days of the calendar, never in hours that went by, so a
 * day with a changed clock is a day like any other. Which day a session belongs to was settled when it ended.
 */

/** Seven days, from the first day of the week the player's region has. */
data class PlayWeek(val days: List<DayPlay>) {
    val first: LocalDate get() = days.first().date
    val last: LocalDate get() = days.last().date
    val played: Long get() = days.sumOf { it.played }
}

data class GameTime(val gameId: String, val played: Long, val times: Int)
data class SystemTime(val systemId: String, val play: SystemPlay)

data class PlayStats(
    val today: LocalDate,
    val total: Long = 0,
    val times: Int = 0,
    /** This week first, then back to the first one with any play in it. Never empty. */
    val weeks: List<PlayWeek>,
    /** The last days with a stretch of whole weeks, oldest first. */
    val recent: List<DayPlay> = emptyList(),
    /** Days in a row up to today, or up to yesterday while nothing was played today yet. */
    val streak: Int = 0,
    val longestStreak: Int = 0,
    /** Most played first. Games without any time are left out. */
    val games: List<GameTime> = emptyList(),
    val systems: List<SystemTime> = emptyList(),
) {
    val todayPlayed: Long get() = weeks.first().days.firstOrNull { it.date == today }?.played ?: 0L
    val isEmpty: Boolean get() = times == 0
}

fun playStats(history: PlayHistory, today: LocalDate, weekStart: DayOfWeek, mostWeeks: Int = 8): PlayStats {
    val byDay = HashMap<Long, Long>()
    history.games.values.forEach { game -> game.days.forEach { (day, played) -> if (played > 0) byDay.merge(day, played, Long::plus) } }
    // A clock that was once set ahead leaves days that have not happened yet. They still count in the total.
    val days = byDay.keys.filter { it <= today.toEpochDay() }.sorted()
    fun day(date: LocalDate) = DayPlay(date, byDay[date.toEpochDay()]?.takeIf { date <= today } ?: 0L)
    val thisWeek = weekOf(today, weekStart)
    val firstWeek = days.firstOrNull()?.let { weekOf(LocalDate.ofEpochDay(it), weekStart) } ?: thisWeek
    val weeks = generateSequence(thisWeek) { it.minusWeeks(1) }.take(mostWeeks).takeWhile { it >= firstWeek }
        .map { start -> PlayWeek(List(7) { day(start.plusDays(it.toLong())) }) }.toList()
    return PlayStats(
        today = today,
        total = history.totalPlayed,
        times = history.games.values.sumOf { it.times },
        weeks = weeks,
        recent = List(RECENT_WEEKS * 7) { day(thisWeek.minusWeeks(RECENT_WEEKS - 1L).plusDays(it.toLong())) },
        streak = streakUpTo(today.toEpochDay(), byDay.keys),
        longestStreak = longestStreak(days),
        games = history.games.filterValues { it.played > 0 }.map { (id, play) -> GameTime(id, play.played, play.times) }
            .sortedWith(compareByDescending<GameTime> { it.played }.thenByDescending { it.times }.thenBy { it.gameId }),
        systems = history.perSystem().filterValues { it.played > 0 }.map { (id, play) -> SystemTime(id, play) }
            .sortedWith(compareByDescending<SystemTime> { it.play.played }.thenBy { it.systemId }),
    )
}

/** The first day of the week [date] is in. */
internal fun weekOf(date: LocalDate, weekStart: DayOfWeek): LocalDate = date.with(TemporalAdjusters.previousOrSame(weekStart))

/** Today only breaks the run once it is over. */
internal fun streakUpTo(today: Long, days: Set<Long>): Int {
    val last = if (today in days) today else today - 1
    return generateSequence(last) { it - 1 }.takeWhile { it in days }.count()
}

/** [days] in order, each once. */
internal fun longestStreak(days: List<Long>): Int {
    var longest = 0
    var run = 0
    days.forEachIndexed { place, day ->
        run = if (place > 0 && day == days[place - 1] + 1) run + 1 else 1
        longest = maxOf(longest, run)
    }
    return longest
}

/** Whole weeks on the calendar of the last days. */
private const val RECENT_WEEKS = 5
