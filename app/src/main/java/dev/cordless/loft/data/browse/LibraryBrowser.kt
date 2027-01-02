package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.play.DayPlay
import dev.cordless.loft.data.play.PlayClock
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.beenAWhile
import dev.cordless.loft.data.play.continuePlaying
import dev.cordless.loft.data.play.lastDays
import dev.cordless.loft.data.play.recentlyPlayed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/**
 * The library as the screens want it: live lists that change by themselves after a scan, a return
 * from a game or a new favourite. All work happens on [work], and only while somebody is watching.
 */
class LibraryBrowser(
    index: Flow<GameIndex?>,
    plays: Flow<PlayHistory>,
    marks: Flow<LibraryMarks>,
    added: Flow<AddedGames>,
    private val clock: PlayClock,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val index = index.distinctUntilChanged()

    // A game being started changes the history but no list, so it is not passed on.
    private val plays = plays.distinctUntilChangedBy { it.games }
    private val marks = marks.distinctUntilChanged()
    private val facts = combine(this.plays, this.marks, added.distinctUntilChanged(), ::GameFacts)

    val today: Flow<LocalDate> = flow {
        while (true) {
            emit(Instant.ofEpochMilli(clock.now().wall).atZone(clock.zone()).toLocalDate())
            // Looks again now and then rather than waiting for midnight: the clock can be set, and waits stop in sleep.
            delay(LOOK_AT_DATE)
        }
    }.distinctUntilChanged()

    val continuePlaying: Flow<LibraryGame?> = shown { index, plays, marks ->
        plays.continuePlaying(marks.isShownIn(index))?.let(index::game)
    }

    /** One entry per day for the last seven days, today last. Counts every game, also those not shown. */
    val week: Flow<List<DayPlay>> = combine(this.plays, today) { plays, today -> plays.lastDays(today) }.ready()

    fun recentlyPlayed(count: Int): Flow<List<LibraryGame>> = shown { index, plays, marks ->
        plays.recentlyPlayed(count, marks.isShownIn(index)).mapNotNull(index::game)
    }.orEmpty()

    fun beenAWhile(count: Int): Flow<List<LibraryGame>> = combine(index, plays, marks, today) { index, plays, marks, today ->
        index ?: return@combine emptyList()
        plays.beenAWhile(today, clock.zone(), count, marks.isShownIn(index)).mapNotNull(index::game)
    }.ready()

    fun games(filter: GameFilter, sort: SortBy): Flow<List<LibraryGame>> = listed { games, facts -> browse(games, facts, filter, sort) }

    fun collection(kind: AutoCollection): Flow<List<LibraryGame>> = listed { games, facts -> autoCollection(kind, games, facts) }

    fun collection(id: String): Flow<List<LibraryGame>> = listed { games, facts -> playerCollection(id, games, facts) }

    /** Results for whatever is typed. When typing is faster than searching, the letters in between are skipped. */
    fun search(query: Flow<String>, limit: Int = 50): Flow<List<LibraryGame>> =
        searchWithQuery(query, limit).map { it.second }.distinctUntilChanged()

    internal fun searchWithQuery(query: Flow<String>, limit: Int): Flow<Pair<String, List<LibraryGame>>> {
        val titles = index.map { TitleIndex(it?.games.orEmpty(), LibraryGame::title) }.conflate()
        return combine(titles, marks, query) { all, marks, text -> text to all.find(text, limit) { it.id !in marks.hidden } }.ready()
    }

    private fun listed(list: (List<LibraryGame>, GameFacts) -> List<LibraryGame>) =
        combine(index, facts) { index, facts -> list(index?.games.orEmpty(), facts) }.ready()

    private fun <T> shown(pick: (GameIndex, PlayHistory, LibraryMarks) -> T): Flow<T?> =
        combine(index, plays, marks) { index, plays, marks -> index?.let { pick(it, plays, marks) } }.ready()

    private fun Flow<List<LibraryGame>?>.orEmpty(): Flow<List<LibraryGame>> = map { it.orEmpty() }.distinctUntilChanged()

    private fun <T> Flow<T>.ready(): Flow<T> = distinctUntilChanged().flowOn(work).conflate()

    private companion object {
        const val LOOK_AT_DATE = 60_000L
    }
}

private fun LibraryMarks.isShownIn(index: GameIndex): (String) -> Boolean = { it !in hidden && index.game(it) != null }
