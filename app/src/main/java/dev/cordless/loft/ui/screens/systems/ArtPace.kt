package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.snapshotFlow
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** A change that reaches composition cancels the caller. A reversal within a frame must resume it. */
internal suspend fun awaitStageSelection(matches: () -> Boolean) {
    if (!matches()) snapshotFlow(matches).first { it }
}

/** Called inside the selection's effect, so changing focus cancels both the wait and any old read. */
internal class ArtPace(private val now: () -> Long) {
    private var selection: String? = null
    private var settled: String? = null
    private var inGames = false
    private var readyAt = 0L

    suspend fun await(id: String, games: Boolean = false) {
        val time = now()
        if (selection == null || games != inGames) {
            // Entering a shelf is immediate. Only browsing within one needs to settle.
            inGames = games
            selection = id
            readyAt = time
        } else if (selection != id) {
            selection = id
            readyAt = if (id == settled) time else time + Motion.BASE
        }
        if (readyAt > time) delay(readyAt - time)
        settled = id
    }
}