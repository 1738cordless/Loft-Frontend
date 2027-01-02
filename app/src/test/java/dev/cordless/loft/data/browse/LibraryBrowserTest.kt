package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.play.DAY
import dev.cordless.loft.data.play.FakeClock
import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import dev.cordless.loft.data.play.started
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBrowserTest {
    private val clock = FakeClock(at("2026-03-10T22:00"))
    private val index = MutableStateFlow<GameIndex?>(null)
    private val plays = MutableStateFlow(PlayHistory())
    private val marks = MutableStateFlow(LibraryMarks())
    private val added = MutableStateFlow(AddedGames())
    private fun TestScope.browser() = LibraryBrowser(index, plays, marks, added, clock, StandardTestDispatcher(testScheduler))

    private fun <T> TestScope.record(flow: Flow<T>): List<T> {
        val seen = mutableListOf<T>()
        backgroundScope.launch { flow.collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test
    fun `continue and recent follow every return and every scan`() = runTest {
        val next = record(browser().continuePlaying)
        val recent = record(browser().recentlyPlayed(2))
        plays.value = played(Triple("a", at("2026-03-10T20:00"), HOUR), Triple("b", at("2026-03-10T21:00"), HOUR))
        runCurrent()
        assertEquals(listOf(null), next)
        index.value = indexOf(listOf(game("a")))
        runCurrent()
        index.value = indexOf(listOf(game("a"), game("b")))
        runCurrent()
        marks.value = marks.value.withHidden("b", true)
        runCurrent()
        assertEquals(listOf(null, "a", "b", "a"), next.map { it?.id })
        assertEquals(listOf(emptyList(), listOf("a"), listOf("b", "a"), listOf("a")), recent.map { it.ids() })
    }

    @Test
    fun `the week moves on at midnight by itself`() = runTest {
        plays.value = played(Triple("a", at("2026-03-10T20:00"), HOUR))
        val week = record(browser().week)
        assertEquals(HOUR, week.single().last().played)
        repeat(13) {
            clock.pass(10 * 60_000)
            advanceTimeBy(10 * 60_000)
            runCurrent()
        }
        assertEquals(2, week.size)
        assertEquals(listOf(HOUR, 0L), week.last().takeLast(2).map { it.played })
    }

    @Test
    fun `lists and search follow their choices`() = runTest {
        index.value = indexOf(listOf(game("a", "Anvil"), game("b", "Harbor"), game("c", "Anvil Road")))
        marks.value = LibraryMarks().withHidden("c", true)
        val shelf = record(browser().games(GameFilter(), SortBy.NameReversed))
        assertEquals(listOf("b", "a"), shelf.single().ids())
        val query = MutableStateFlow("")
        val found = record(browser().search(query))
        query.value = "anv"
        runCurrent()
        assertEquals(listOf(emptyList(), listOf("a")), found.map { it.ids() })
        val tagged = record(browser().searchWithQuery(query, 10))
        query.value = "anvi"
        runCurrent()
        assertEquals(listOf("anv", "anvi"), tagged.map { it.first })
        assertEquals(listOf("a"), tagged.last().second.ids())
    }

    @Test
    fun `starting a game does not rebuild a list`() = runTest {
        index.value = indexOf(listOf(game("a")))
        val shelf = record(browser().games(GameFilter(), SortBy.RecentlyPlayed))
        plays.value = plays.value.started("a", "psx", clock.now())
        runCurrent()
        assertEquals(1, shelf.size)
    }

    @Test
    fun `been a while is empty until there is something old enough`() = runTest {
        index.value = indexOf(listOf(game("a")))
        val picks = record(browser().beenAWhile(1))
        plays.value = played(Triple("a", clock.wall - 20 * DAY, HOUR))
        runCurrent()
        assertEquals(listOf(emptyList(), listOf("a")), picks.map { it.ids() })
    }
}
