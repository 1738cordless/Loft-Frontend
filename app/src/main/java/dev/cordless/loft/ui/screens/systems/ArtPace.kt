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
    private var lastMove: Long? = null
    private var readyAt = 0L

    suspend fun await(id: String) {
        val time = now()
        if (selection != id) {
            val previous = lastMove
            // Mounting the screen isn't a move. The first real press should always be immediate.
            if (selection != null) lastMove = time
            selection = id
            readyAt = if (previous != null && time - previous < Motion.REST) time + Motion.REST else time
        }
        if (readyAt > time) delay(readyAt - time)
    }
}