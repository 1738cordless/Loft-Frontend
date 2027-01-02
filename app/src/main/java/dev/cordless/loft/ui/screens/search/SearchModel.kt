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
    private var resultQuery by mutableStateOf<String?>(null)
    private var matches by mutableStateOf(emptyList<Game>())
    val pending: Boolean get() = resultQuery != pad.text
    val found: List<Game> get() = if (pending) emptyList() else matches
    var index by mutableIntStateOf(0)
        private set
    var onGames by mutableStateOf(false)
        private set
    val focused: Game? get() = found.getOrNull(index)

    /** New results start again at the best one. */
    fun show(games: List<Game>, query: String = pad.text) {
        if (query != pad.text || (query == resultQuery && games == matches)) return
        resultQuery = query
        matches = games
        index = 0
        if (games.isEmpty()) onGames = false
    }

    fun onPad(event: PadEvent): PadResult = if (onGames) inGames(event) else inKeys(event)

    private fun inKeys(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> when {
            pad.move(event.action) -> PadResult.Moved
            // A held direction stops at the keys, so it never slips off them by accident.
            event.action == PadAction.Up && !event.isRepeat -> press(PadKey.Done)
            else -> PadResult.Edge
        }
        PadAction.Sort -> PadResult.Quiet
        else -> pad.keyFor(event.action)?.let { if (event.isRepeat) PadResult.Quiet else press(it) } ?: PadResult.Ignored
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

    private fun press(key: PadKey): PadResult {
        if (key != PadKey.Done) return if (pad.type(key)) PadResult.Selected else PadResult.Edge
        if (found.isEmpty()) return PadResult.Edge
        onGames = true
        return PadResult.Moved
    }

    fun tapKey(row: Int, key: Int): PadResult {
        onGames = false
        pad.focus(row, key)
        return press(pad.focused)
    }

    fun tapGame(at: Int, id: String): PadResult {
        val game = found.getOrNull(at)?.takeIf { it.id == id } ?: return PadResult.Edge
        index = at
        return onPlay(game)
    }
}
