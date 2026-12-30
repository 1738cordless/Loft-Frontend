package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.browse.GameFilter
import dev.cordless.loft.data.browse.SortBy
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.play.DayPlay
import dev.cordless.loft.data.play.PlayHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

private const val GAME_LIMIT = 12

internal data class TimedGame(val game: LibraryGame, val millis: Long)
internal data class ShelfWeek(val days: List<DayPlay>, val leaders: List<TimedGame>) {
    val total = days.sumOf { it.played }
}

/** Browser order is by scan, then natural title. Its unrecorded tail is not evidence of an addition. */
internal fun recordedAdditions(games: List<LibraryGame>, added: AddedGames) =
    games.asSequence().filter { added.orderOf(it.id) >= 0 }.take(GAME_LIMIT).toList()

internal fun shelfWeek(days: List<DayPlay>, history: PlayHistory, visible: (String) -> LibraryGame?): ShelfWeek {
    val dates = days.map { it.date.toEpochDay() }
    val leaders = mutableListOf<TimedGame>()
    for ((id, play) in history.games) {
        val time = dates.sumOf { play.days[it] ?: 0L }
        if (time <= 0L) continue
        val game = visible(id) ?: continue
        val position = leaders.indexOfFirst { it.millis < time }.let { if (it < 0) leaders.size else it }
        if (position < 3) {
            leaders.add(position, TimedGame(game, time))
            if (leaders.size > 3) leaders.removeAt(3)
        }
    }
    return ShelfWeek(days, leaders)
}

/** One shared snapshot for both panels and the menu. Only collected while Home shows shelves. */
internal class ShelfActivity(val app: AppContainer, val systems: () -> PadResult) {
    private val library get() = app.library
    private val names by lazy { library.systems.associate { it.id to it.shortName } }
    fun platform(game: LibraryGame) = names[game.systemId] ?: game.systemId

    var recent by mutableStateOf<List<LibraryGame>?>(null)
        private set
    var additions by mutableStateOf<List<LibraryGame>?>(null)
        private set
    var week by mutableStateOf<ShelfWeek?>(null)
        private set

    // Sorting the whole library is only worthwhile for a placed tile or its gallery preview.
    suspend fun observeAdditions() {
        library.marks.awaitLoaded()
        library.added.awaitLoaded()
        combine(library.browser.games(GameFilter(), SortBy.RecentlyAdded), library.added.state, ::recordedAdditions)
            .flowOn(Dispatchers.Default).collect { additions = it }
    }

    suspend fun observe() = coroutineScope {
        library.marks.awaitLoaded()
        val browser = library.browser
        // The browser applies the same visibility and order for Continue as for the first recent game.
        launch { browser.recentlyPlayed(GAME_LIMIT).collect { recent = it } }
        launch {
            val settled = library.plays.history.distinctUntilChangedBy { it.games }
            combine(browser.week, settled, library.index, library.marks.state) { days, history, index, marks ->
                shelfWeek(days, history) { id -> if (id in marks.hidden) null else index?.game(id) }
            }.flowOn(Dispatchers.Default).collect { week = it }
        }
    }
}
