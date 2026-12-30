package dev.cordless.loft.data.play

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Measures how long games are played. Loft cannot see into other apps, so a session lasts from the
 * moment Loft starts a game until Loft is back on the screens the game took.
 *
 * Every call returns at once, may come from any thread, and is worked through in the order it came.
 * All of them do nothing when no game is open, so activities can report every start and stop.
 */
class PlayTracker(
    private val kept: Kept<PlayHistory>,
    private val clock: PlayClock,
    private val scope: CoroutineScope,
    private val rules: PlayRules = PlayRules(),
) {
    val history: StateFlow<PlayHistory> = kept.state

    private val ended = MutableStateFlow<PlaySession?>(null)

    /** The session that ended last, until the next game starts. Look here for [SessionEnd.ClosedAtOnce]. */
    val lastEnded: StateFlow<PlaySession?> = ended.asStateFlow()

    // These belong to the open session and are only touched while a change is being made, so one at a time.
    private var ownOrder = 0L
    private var awayOrder = 0L
    private val away = mutableSetOf<Int>()
    private var backSince: Moment? = null

    /** Call right before the game is opened, so it is on record even if Android closes Loft straight after. */
    fun launched(gameId: String, systemId: String) = withClock { history, now ->
        val open = history.open
        val isSecondPress = open != null && open.order == ownOrder && open.gameId == gameId && backSince == null &&
            now.elapsed - open.started.elapsed < rules.closedAtOnce
        if (isSecondPress) return@withClock history
        // Loft was used to start this game, so whatever ran before is over.
        val next = settle(history, backSince ?: now).started(gameId, systemId, now)
        ended.value = null
        ownOrder = next.count
        next
    }

    /** The game could not be opened after all. Nothing about it is remembered. */
    fun launchFailed() = kept.update { history ->
        if (history.open == null || history.open.order != ownOrder) return@update history
        forgetOpen()
        history.copy(open = null)
    }

    /** One of Loft's activities stopped. [screen] is the display it was on. */
    fun screenCovered(screen: Int) = withClock { history, now ->
        val open = history.open ?: return@withClock history
        followScreensOf(open)
        val isNew = screen !in open.screens
        // Later on it is the device falling asleep, or another app on the screen the game does not use.
        val isLaunch = open.screens.isEmpty() || now.elapsed - open.started.elapsed < rules.closedAtOnce
        if (isNew && !isLaunch) return@withClock history
        away += screen
        backSince = null
        if (isNew) history.copy(open = open.copy(screens = open.screens + screen)) else history
    }

    /** One of Loft's activities started. The session ends once Loft stayed for a moment. */
    fun screenBack(screen: Int) = withClock { history, now ->
        val open = history.open ?: return@withClock history
        followScreensOf(open)
        away -= screen
        val isBack = when {
            !open.started.isSameRunAs(now) -> true
            // Loft is new here, so it does not know both screens yet. Being on one the game had is enough.
            open.order != ownOrder -> open.screens.isEmpty() || screen in open.screens
            else -> screen in open.screens && away.isEmpty()
        }
        if (isBack && backSince == null) {
            backSince = now
            scope.launch {
                delay(rules.glimpse)
                kept.update { if (backSince === now) settle(it, now) else it }
            }
        }
        history
    }

    /** The game is over for certain, for example because the player closed it from Loft. */
    fun returned() = withClock { history, now -> settle(history, backSince ?: now) }

    /** Files got another name or place, so their history follows: [moves] is from old id to new id. */
    fun moved(moves: Map<String, String>) = kept.update { it.withMoves(moves) }

    /** Play time of the open session so far. Null when there is none, or its start is out of reach. */
    fun playingFor(): Long? {
        val now = clock.now()
        val start = history.value.open?.started?.takeIf { it.isSameRunAs(now) } ?: return null
        return minOf(now.awake - start.awake, now.elapsed - start.elapsed)
    }

    /** The clock is read before waiting for anything, so a slow start never makes a session longer. */
    private inline fun withClock(crossinline edit: (PlayHistory, Moment) -> PlayHistory) {
        val now = clock.now()
        kept.update { edit(it, now) }
    }

    private fun settle(history: PlayHistory, at: Moment): PlayHistory {
        val open = history.open ?: return history
        val (next, session) = history.settled(at, clock.zone(), rules, afterRestart = open.order != ownOrder)
        forgetOpen()
        ended.value = session
        return next
    }

    private fun followScreensOf(open: OpenSession) {
        if (awayOrder == open.order) return
        awayOrder = open.order
        away.clear()
        away += open.screens
    }

    private fun forgetOpen() {
        ownOrder = 0
        backSince = null
    }
}
