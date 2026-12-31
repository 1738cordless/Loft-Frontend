package dev.cordless.loft.ui.screens.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.ui.components.BlockProgress

/** What the scan knows at this moment. */
internal data class ScanGoal(val scan: ScanView, val isFinished: Boolean = false)

/**
 * The scan as the player sees it. The real one may take half a second or a minute and reports in jumps;
 * this one always moves steadily, never backwards, and lasts long enough to be understood.
 */
internal class ScanShow {
    val bar = BlockProgress()

    /** The number of games, counting up. */
    var games by mutableFloatStateOf(0f)
        private set
    var reading by mutableStateOf<String?>(null)
        private set

    /** The platforms that have arrived so far, in the order they were found. */
    var arrived by mutableStateOf(emptyList<FoundSystem>())
        private set
    var slots by mutableStateOf(0)
        private set
    /** Whether the scan has said how many platforms there are to read. */
    var knowsSlots by mutableStateOf(false)
        private set
    var isOver by mutableStateOf(false)
        private set

    private var elapsed = 0f
    private var sinceArrival = ARRIVE_EVERY
    private var sinceName = NAME_STAYS
    private var full = 0f

    /** The list that has arrived completely, so nothing is compared again on every frame. */
    private var settled: List<FoundSystem>? = null

    fun step(seconds: Float, goal: ScanGoal) {
        if (isOver) return
        val scan = goal.scan
        elapsed += seconds
        bar.step(seconds, if (goal.isFinished) 1f else scan.share, scan.reach)
        if (scan.games > games) {
            val left = scan.games - games
            games = minOf(scan.games.toFloat(), games + maxOf(left * COUNT_CATCHES_UP, COUNT_LEAST) * seconds)
        }
        name(seconds, scan.reading)
        arrive(seconds, goal)
        slots = maxOf(slots, scan.slots, scan.arrived.size)
        knowsSlots = scan.slots > 0
        val isFull = goal.isFinished && bar.shown >= 1f && scan.arrived === settled
        full = if (isFull) full + seconds else 0f
        if (isFull && full >= HOLD && elapsed >= SHORTEST) isOver = true
    }

    /** A name stays long enough to be read, even when platforms fly by. */
    private fun name(seconds: Float, next: String?) {
        sinceName += seconds
        if (next == null || next == reading || sinceName < NAME_STAYS) return
        reading = next
        sinceName = 0f
    }

    private fun arrive(seconds: Float, goal: ScanGoal) {
        sinceArrival += seconds
        if (goal.scan.arrived === settled) return
        val here = arrived.mapTo(mutableSetOf()) { it.id }
        val waiting = goal.scan.arrived.filter { it.id !in here }
        if (waiting.isEmpty()) {
            settled = goal.scan.arrived
            return
        }
        // At the end a long line of them hurries up, so nobody has to wait for the show.
        val pause = if (goal.isFinished) minOf(ARRIVE_EVERY, LAST_ARRIVALS / waiting.size) else ARRIVE_EVERY
        val count = (sinceArrival / pause).toInt().coerceAtMost(waiting.size)
        if (count == 0) return
        arrived = arrived + waiting.take(count)
        sinceArrival = 0f
    }

    internal companion object {
        const val SHORTEST = 0.8f
        const val HOLD = 0.28f
        const val ARRIVE_EVERY = 0.11f
        const val LAST_ARRIVALS = 0.3f
        const val NAME_STAYS = 0.45f
        const val COUNT_CATCHES_UP = 7f
        const val COUNT_LEAST = 12f
    }
}

/** [found] in the order the platforms were seen to arrive, so nothing changes places when the scan is over. */
internal fun inOrderOf(arrived: List<FoundSystem>, found: List<FoundSystem>): List<FoundSystem> {
    val places = arrived.withIndex().associate { (place, system) -> system.id to place }
    return found.sortedBy { places[it.id] ?: Int.MAX_VALUE }
}

/**
 * The scanner only says which platform it is reading and how many games there are in all. A platform has
 * arrived once the scan went on to the next one and the number grew in between.
 */
internal class FoundTracker {
    private val ids = mutableListOf<String>()
    private var reading: String? = null
    private var before = 0

    val found: List<String> get() = ids.toList()

    fun onProgress(systemId: String?, games: Int): List<String> {
        if (systemId != reading) {
            reading?.let { if (games > before && it !in ids) ids += it }
            reading = systemId
            before = games
        }
        return found
    }
}
