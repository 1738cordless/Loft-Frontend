package dev.cordless.loft.data.play

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Questions about the play history. `isShown` leaves out games that are hidden or no longer in the
 * library; what is known about them stays. Totals always count everything that was played.
 */

data class DayPlay(val date: LocalDate, /** Milliseconds. */ val played: Long)

data class SystemPlay(/** Milliseconds. */ val played: Long, val times: Int, val games: Int)

/** The game to offer first, or null before anything was played. */
fun PlayHistory.continuePlaying(isShown: (String) -> Boolean): String? = recentlyPlayed(1, isShown).firstOrNull()

/** Newest first, every game once. */
fun PlayHistory.recentlyPlayed(count: Int, isShown: (String) -> Boolean): List<String> =
    games.entries.filter { isShown(it.key) }.sortedByDescending { it.value.lastOrder }.take(count).map { it.key }

val PlayHistory.totalPlayed: Long get() = games.values.sumOf { it.played }

/** One entry per day, also for days without play, with [today] last. */
fun PlayHistory.lastDays(today: LocalDate, count: Int = 7): List<DayPlay> = List(count) { place ->
    val date = today.minusDays(count - 1L - place)
    DayPlay(date, games.values.sumOf { it.days[date.toEpochDay()] ?: 0L })
}

fun PlayHistory.perSystem(): Map<String, SystemPlay> = games.values.groupBy { it.systemId }.mapValues { (_, games) ->
    SystemPlay(games.sumOf { it.played }, games.sumOf { it.times }, games.size)
}

/** Games last played two to eight weeks ago. They look picked at random but stay the same all day. */
fun PlayHistory.beenAWhile(today: LocalDate, zone: ZoneId, count: Int, isShown: (String) -> Boolean): List<String> {
    val span = today.minusDays(AWHILE_LONGEST)..today.minusDays(AWHILE_SHORTEST)
    return games.entries
        .filter { Instant.ofEpochMilli(it.value.lastPlayed).atZone(zone).toLocalDate() in span && isShown(it.key) }
        .sortedBy { shuffled(it.key, today.toEpochDay()) }
        .take(count).map { it.key }
}

private const val AWHILE_SHORTEST = 14L
private const val AWHILE_LONGEST = 56L

/** Every game draws its own number for the day, so one leaving the library does not reshuffle the rest. */
private fun shuffled(gameId: String, day: Long): Long {
    var mix = day
    gameId.forEach { mix = (mix xor it.code.toLong()) * 1_099_511_628_211L }
    mix = (mix xor (mix ushr 33)) * -49064778989728563L
    return mix xor (mix ushr 33)
}
