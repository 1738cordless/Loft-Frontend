package dev.cordless.loft.ui.screens.home.widgets

import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.lastDays
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ShelfActivityTest {
    private fun game(id: String) = LibraryGame(id, "sys", id, GameFile(id, id, 0, -1, -1))

    @Test fun additionsNeedRecordedScanAndKeepBrowserOrder() {
        val added = AddedGames().withScan(listOf("old"), 500).withScan(listOf("old", "new"), 100)
        val games = listOf(game("new"), game("old"), game("unknown"))
        assertEquals(games.take(2), recordedAdditions(games, added))
        assertEquals(emptyList<LibraryGame>(), recordedAdditions(games, AddedGames()))
    }

    @Test fun weekIncludesHiddenTimeButOnlyRanksVisibleTitlesWithinSevenDays() {
        val today = LocalDate.ofEpochDay(20)
        val history = PlayHistory(games = mapOf(
            "gone" to GamePlay(days = mapOf(20L to 90000L)),
            "a" to GamePlay(days = mapOf(13L to 80000L, 14L to 20000L)),
            "b" to GamePlay(days = mapOf(19L to 30000L, 20L to 10000L)),
        ))
        val week = shelfWeek(history.lastDays(today), history) { if (it == "gone") null else game(it) }
        assertEquals(150000L, week.total)
        assertEquals(listOf("b", "a"), week.leaders.map { it.game.id })
        assertEquals(listOf(40000L, 20000L), week.leaders.map { it.millis })
    }
}
