package dev.cordless.loft.data.play

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

/**
 * Everything Loft knows about what was played, by the library's game id. It never leaves the device
 * and holds no titles. A game that is no longer in the library keeps its place here.
 */
@Serializable
data class PlayHistory(
    val schemaVersion: Int = SCHEMA_VERSION,
    /** How many sessions were ever started. Orders them even when the device's clock was wrong. */
    val count: Long = 0,
    val open: OpenSession? = null,
    /** The latest sessions, newest last. Everything in them is already part of [games]. */
    val sessions: List<PlaySession> = emptyList(),
    val games: Map<String, GamePlay> = emptyMap(),
) {
    fun of(gameId: String): GamePlay = games[gameId] ?: GamePlay()

    /** Follows files that got another name or place, by [moves] from old id to new id. */
    fun withMoves(moves: Map<String, String>): PlayHistory {
        val isKnown = moves.keys.any { it in games || it == open?.gameId } || sessions.any { it.gameId in moves }
        if (!isKnown) return this
        val next = LinkedHashMap<String, GamePlay>()
        games.forEach { (id, play) -> next.merge(moves[id] ?: id, play, GamePlay::plus) }
        return copy(
            open = open?.let { it.copy(gameId = moves[it.gameId] ?: it.gameId) },
            sessions = sessions.map { session -> moves[session.gameId]?.let { session.copy(gameId = it) } ?: session },
            games = next,
        )
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/** A game that was started and has not come back yet. */
@Serializable
data class OpenSession(
    val order: Long,
    val gameId: String,
    val systemId: String,
    val started: Moment,
    /** The displays the game took from Loft. Loft is back when it has these again. */
    val screens: Set<Int> = emptySet(),
)

@Serializable
enum class SessionEnd {
    Returned,

    /** So short that the game most likely never ran. Not counted anywhere. */
    ClosedAtOnce,

    /** Longer than anyone plays, so only the limit was counted. */
    CutShort,

    /** The game was played, but nobody can say for how long. Counts as a play without any time. */
    UnknownLength,
}

@Serializable
data class PlaySession(
    val order: Long,
    val gameId: String,
    val systemId: String,
    val startedAt: Long,
    /** The same as [startedAt] when the length is unknown. */
    val endedAt: Long,
    /** Play time in milliseconds, without the time the device was asleep. */
    val length: Long,
    val end: SessionEnd,
)

/** What one game adds up to. */
@Serializable
data class GamePlay(
    val systemId: String = "",
    val times: Int = 0,
    /** Milliseconds, over all sessions ever. */
    val played: Long = 0,
    /** Zero when never played. */
    val lastPlayed: Long = 0,
    /** [PlaySession.order] of the last session. */
    val lastOrder: Long = 0,
    /** Milliseconds by day (days since 1970), in the time zone the player was in that day. */
    val days: Map<Long, Long> = emptyMap(),
) {
    /** Two games that turned out to be one. */
    operator fun plus(other: GamePlay): GamePlay {
        val last = if (other.lastOrder > lastOrder) other else this
        val all = days.toMutableMap()
        other.days.forEach { (day, played) -> all.merge(day, played, Long::plus) }
        return GamePlay(last.systemId, times + other.times, played + other.played, last.lastPlayed, last.lastOrder, all)
    }

    /** [lastPlayed] can lie ahead when the clock was wrong back then. Nobody wants to read "in 5 years". */
    fun lastPlayedBy(now: Long): Long = min(lastPlayed, now)
}

data class PlayRules(
    /** A game that is gone sooner than this did not really start. */
    val closedAtOnce: Long = 10_000,
    /** Nobody plays longer than this without a break. */
    val longest: Long = 12 * HOUR,
    /**
     * The same, when Loft was closed while the game ran. The player may have moved on to other apps long
     * before opening Loft again, so a long time says less.
     */
    val longestAfterRestart: Long = 6 * HOUR,
    /** Loft has to be back for this long. Some emulators show it for a moment between two of their pages. */
    val glimpse: Long = 1_500,
    val keptSessions: Int = 200,
    /** Per game. Older days are only part of the total. */
    val keptDays: Int = 400,
) {
    private companion object {
        const val HOUR = 3_600_000L
    }
}

/** Anything still open has to be settled first. */
internal fun PlayHistory.started(gameId: String, systemId: String, now: Moment): PlayHistory =
    copy(count = count + 1, open = OpenSession(count + 1, gameId, systemId, now))

/** Closes the open session at [at] and adds it to the totals. */
internal fun PlayHistory.settled(
    at: Moment,
    zone: ZoneId,
    rules: PlayRules,
    afterRestart: Boolean,
): Pair<PlayHistory, PlaySession?> {
    val open = open ?: return this to null
    val span = at.elapsed - open.started.elapsed
    val awake = min(at.awake - open.started.awake, span)
    val end = when {
        !open.started.isSameRunAs(at) -> SessionEnd.UnknownLength
        span < rules.closedAtOnce -> SessionEnd.ClosedAtOnce
        afterRestart && awake > rules.longestAfterRestart -> SessionEnd.UnknownLength
        awake > rules.longest -> SessionEnd.CutShort
        else -> SessionEnd.Returned
    }
    val startedAt = open.started.wall
    val session = PlaySession(
        order = open.order,
        gameId = open.gameId,
        systemId = open.systemId,
        startedAt = startedAt,
        endedAt = if (end == SessionEnd.UnknownLength) startedAt else startedAt + span,
        length = when (end) {
            SessionEnd.UnknownLength -> 0
            SessionEnd.CutShort -> rules.longest
            else -> awake
        },
        end = end,
    )
    val settled = copy(open = null, sessions = (sessions + session).takeLast(rules.keptSessions))
    if (end == SessionEnd.ClosedAtOnce) return settled to session
    return settled.copy(games = games + (open.gameId to of(open.gameId).with(session, zone, rules.keptDays))) to session
}

internal fun Moment.isSameRunAs(later: Moment): Boolean =
    boot == later.boot && later.elapsed >= elapsed && later.awake >= awake

private fun GamePlay.with(session: PlaySession, zone: ZoneId, keptDays: Int): GamePlay {
    val all = days.toMutableMap()
    splitByDay(session.startedAt, session.length, zone).forEach { (day, played) -> all[day] = (all[day] ?: 0) + played }
    // Counted rather than compared with today, or one wrong clock could wipe every real day.
    while (all.size > keptDays) all -= all.keys.min()
    return GamePlay(session.systemId, times + 1, played + session.length, session.endedAt, session.order, all)
}

/**
 * Shares [length] between the days it touches. Nobody knows when in a session the device was asleep,
 * so play time is laid down from the start in one piece.
 */
internal fun splitByDay(startedAt: Long, length: Long, zone: ZoneId): Map<Long, Long> = buildMap {
    val end = startedAt + length
    var from = startedAt
    while (from < end) {
        val day = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        // Where the clocks go back at midnight it strikes twelve twice. Only the second one is behind every hour of the day.
        val midnight = day.plusDays(1).atStartOfDay(zone).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
        val until = min(end, midnight)
        merge(day.toEpochDay(), until - from, Long::plus)
        from = until
    }
}
