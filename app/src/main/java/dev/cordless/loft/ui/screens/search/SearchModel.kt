package dev.cordless.loft.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game

/** The keys below and the games that were found above them. The outline is on one of the two. */
internal class SearchModel(private val onPlay: (Game) -> PadResult, private val onAbout: (Game) -> PadResult) {
    val pad = KeyPad()
    var found by mutableStateOf(emptyList<Game>())
        private set
    var index by mutableIntStateOf(0)
        private set
    var onGames by mutableStateOf(false)
        private set
    val focused: Game? get() = found.getOrNull(index)

    /** New results start again at the best one. */
    fun show(games: List<Game>) {
        if (games == found) return
        found = games
        index = 0
        if (games.isEmpty()) onGames = false
    }

    fun onPad(event: PadEvent): PadResult = if (onGames) inGames(event) else inKeys(event)

    private fun inKeys(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> when {
            pad.move(event.action) -> PadResult.Moved
            // A held direction stops at the keys, so it never slips off them by accident.
            event.action == PadAction.Up && found.isNotEmpty() && !event.isRepeat -> {
                onGames = true
                PadResult.Moved
            }
            else -> PadResult.Edge
        }
        PadAction.Open -> press(pad.focused)
        PadAction.Options -> press(PadKey.Delete)
        PadAction.Favourite -> press(PadKey.Space(1))
        PadAction.Sort -> PadResult.Quiet
        else -> PadResult.Ignored
    }

    private fun inGames(event: PadEvent): PadResult = when (event.action) {
        PadAction.Left, PadAction.Right -> {
            val next = index + if (event.action == PadAction.Right) 1 else -1
            if (next in found.indices) {
                index = next
                PadResult.Moved
            } else {
                PadResult.Edge
            }
        }
        PadAction.Up -> PadResult.Edge
        PadAction.Down -> {
            onGames = false
            PadResult.Moved
        }
        PadAction.Back -> {
            onGames = false
            PadResult.WentBack
        }
        PadAction.Open -> focused?.let(onPlay) ?: PadResult.Edge
        PadAction.Options, PadAction.Sort -> focused?.let(onAbout) ?: PadResult.Edge
        else -> PadResult.Ignored
    }

    private fun press(key: PadKey) = if (pad.type(key)) PadResult.Selected else PadResult.Edge

    fun tapKey(row: Int, key: Int): PadResult {
        onGames = false
        pad.focus(row, key)
        return press(pad.focused)
    }

    fun tapGame(at: Int): PadResult {
        index = at.coerceIn(0, found.lastIndex.coerceAtLeast(0))
        return focused?.let(onPlay) ?: PadResult.Edge
    }
}
