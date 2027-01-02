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
    private var previousSelection: String? = null
    private var inGames = false
    private var lastMove: Long? = null
    private var readyAt = 0L

    suspend fun await(id: String, games: Boolean = false) {
        val time = now()
        if (selection == null || games != inGames) {
            // Open and Back aren't repeats. Don't delay either the fold or the first step after it.
            inGames = games
            previousSelection = null
            selection = id
            lastMove = null
            readyAt = time
        } else if (selection != id) {
            val previous = lastMove
            val repeating = id != previousSelection && previous != null && time - previous < Motion.REST
            previousSelection = selection
            lastMove = time
            selection = id
            readyAt = if (repeating) time + Motion.REST else time
        }
        if (readyAt > time) delay(readyAt - time)
    }
}