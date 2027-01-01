package dev.cordless.loft.ui.screens.playtime

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.play.PlayStats
import dev.cordless.loft.data.play.PlayWeek
import dev.cordless.loft.data.play.playStats
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.FramedArt
import dev.cordless.loft.ui.screens.home.widgets.GameBlock
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.screens.home.widgets.SquareArt
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.systems.BoxArt
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Space
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** "3h 20m", for any stretch of play. */
internal fun timeText(millis: Long): UiText {
    val minutes = millis / 60_000L
    return when {
        millis in 1L..59_999L -> text(R.string.shelf_under_minute)
        minutes < 60 -> text(R.string.shelf_minutes, minutes)
        minutes % 60 == 0L -> text(R.string.shelf_hours, minutes / 60)
        else -> text(R.string.shelf_duration, minutes / 60, minutes % 60)
    }
}

/** The same for a small box or a large number: from ten hours on, minutes no longer matter. */
internal fun roundTimeText(millis: Long): UiText = if (millis >= 10 * 3_600_000L) text(R.string.time_hours, millis / 3_600_000L) else timeText(millis)

/**
 * Everything Loft knows about how long was played: the week as bars, the games and the platforms. It is read from the
 * play history on this device, and there is no way to send it anywhere.
 */
internal class PlayTimePage(private val app: AppContainer) {
    private val library get() = app.library
    private var stats by mutableStateOf<PlayStats?>(null)
    private var week by mutableIntStateOf(0)
    private var isFollowing = false

    fun open(back: () -> Unit = {}): PadResult {
        week = 0
        app.main.launch {
            follow()
            // It is there a frame later. Opening an empty page first would only make the numbers jump in.
            snapshotFlow { stats }.first { it != null }
            app.session.openMenu(page(back))
        }
        return PadResult.Opened
    }

    /** The history only changes when a game ends, so this costs nothing while the page is closed. */
    private fun follow() {
        if (isFollowing) return
        isFollowing = true
        val weekStart = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val history = library.plays.history.distinctUntilChangedBy { it.games }
        app.main.launch {
            combine(history, library.browser.today) { plays, today -> playStats(plays, today, weekStart) }
                .flowOn(Dispatchers.Default).collect { stats = it }
        }
    }

    private fun page(back: () -> Unit): MenuSpec {
        lateinit var page: MenuSpec
        page = MenuSpec(
            face = { SheetFace(text(R.string.time_title), hue = BoxHues.Play, poster = { row -> Poster(row, page) }, fillsStage = true) },
            onClosed = back,
        ) { stats?.let { rows(it, page) }.orEmpty() }
        return page
    }

    private fun gameOf(id: String): LibraryGame? = library.index.value?.game(id)?.takeIf { id !in library.marks.state.value.hidden }

    private fun leaving(action: () -> PadResult): PadResult {
        app.session.dismissPages()
        return action()
    }

    private fun rows(stats: PlayStats, page: MenuSpec): List<RowItem> {
        if (stats.isEmpty) {
            return listOf(RowItem.Action("none", text(R.string.home_see_systems), text(R.string.time_none_about), R.drawable.ic_controller, isFeature = true, hue = BoxHues.Play) {
                leaving { app.session.go(Place.Systems); PadResult.Selected }
            })
        }
        val games = stats.games.mapNotNull { time -> gameOf(time.gameId)?.let { it to time } }
        return overview(stats, games.firstOrNull()?.first, page) + gameRows(games.take(MOST_GAMES).map { (game, time) -> game to time.played }) + platformRows(stats)
    }

    private fun overview(stats: PlayStats, favourite: LibraryGame?, page: MenuSpec): List<RowItem> = buildList {
        add(RowItem.Header(OVERVIEW, text(R.string.time_overview), R.drawable.ic_gauge, isTab = true))
        val open = week.coerceIn(stats.weeks.indices)
        add(RowItem.Choice(
            WEEK, text(R.string.time_played, timeText(stats.weeks[open].played).resolve(app.context)), text(R.string.time_week_about), R.drawable.ic_gauge,
            options = stats.weeks.mapIndexed { place, week -> weekName(place, week) },
            marks = stats.weeks.map { OptionMark.Drawn { tone, quiet -> weekBars(it, stats.today, tone, quiet) } },
            selected = open, hue = BoxHues.Play, span = BoxSpan.Big,
        ) { week = it })
        add(RowItem.Action(TOTAL, roundTimeText(stats.total), counted(R.plurals.time_times, stats.times), R.drawable.ic_clock, value = text(R.string.time_total), hue = BoxHues.Play, span = BoxSpan.Wide) {
            page.list.openTab(page.list.tabs.indexOfFirst { it.id == GAMES })
        })
        add(RowItem.Action(
            STREAK, counted(R.plurals.time_days, stats.streak), text(R.string.time_streak_about), R.drawable.ic_bolt, value = text(R.string.time_streak), hue = BoxHues.Love,
        ) { page.list.focusOn(WEEK); PadResult.Moved })
        add(RowItem.Action(TODAY, timeText(stats.todayPlayed), text(R.string.time_today_about), R.drawable.ic_controller, value = text(R.string.time_today), hue = BoxHues.Screen) {
            page.list.focusOn(WEEK); PadResult.Moved
        })
        if (favourite != null) {
            add(RowItem.Action(
                BEST, text(favourite.title), text(R.string.time_best_about), value = text(R.string.time_best), hue = BoxHues.Play, span = BoxSpan.Wide,
                mark = { size -> FramedArt(size, lift = Lift.Low) { GameBlock(favourite.id, favourite.title, library.lookOf(favourite.systemId), SquareArt, it, Modifier.fillMaxSize()) } },
            ) { leaving { app.session.showGame(favourite.id) } })
        }
        stats.systems.firstOrNull()?.let { top ->
            library.systems.firstOrNull { it.id == top.systemId }?.let { system ->
                add(platformRow(BEST_PLATFORM, system.id, text(system.shortName), text(R.string.time_best_platform)))
            }
        }
    }

    private fun gameRows(games: List<Pair<LibraryGame, Long>>): List<RowItem> {
        if (games.isEmpty()) return emptyList()
        return listOf(RowItem.Header(GAMES, text(R.string.time_games), R.drawable.ic_controller, isTab = true)) + games.mapIndexed { place, (game, played) ->
            // The stage says the name, and most covers do as well.
            RowItem.Action(
                GAME + game.id, roundTimeText(played), text(R.string.time_rank, place + 1), isFeature = place == 0, hue = BoxHues.Play,
                art = { BoxArt(game.id, library.lookOf(game.systemId).icon, SquareArt) },
            ) { leaving { app.session.showGame(game.id) } }
        }
    }

    private fun platformRows(stats: PlayStats): List<RowItem> {
        val systems = stats.systems.mapNotNull { time -> library.systems.firstOrNull { it.id == time.systemId }?.let { it to time.play } }
        if (systems.isEmpty()) return emptyList()
        return listOf(RowItem.Header(PLATFORMS, text(R.string.time_platforms), R.drawable.ic_grid, isTab = true)) + systems.map { (system, play) ->
            platformRow(PLATFORM + system.id, system.id, text(system.shortName), timeText(play.played))
        }
    }

    private fun platformRow(id: String, systemId: String, name: UiText, value: UiText) = RowItem.Action(
        id, name, text(R.string.time_platform_about), value = value, span = BoxSpan.Wide,
        mark = { size ->
            val look = library.lookOf(systemId)
            FramedArt(size, lift = Lift.Low) {
                if (look.console != null) PlatformCard(look.console, look.hue, Modifier.fillMaxSize())
                else GlazeBlock(look.hue, words = false) {
                    Box(Modifier.fillMaxSize(), Alignment.Center) { RaisedMark(look.icon, size * 0.5f) }
                }
            }
        },
    ) { leaving { app.extras.openShelf(systemId) } }

    @Composable
    private fun Poster(row: String?, page: MenuSpec) {
        val stats = stats ?: return
        // While the weeks are open, the stage follows the one that is looked at.
        val shown = (page.list.focused as? RowItem.Choice)?.takeIf { it.id == WEEK }?.let(page.list::shownOption) ?: week
        val systemId = if (row == BEST_PLATFORM) stats.systems.firstOrNull()?.systemId else row?.takeIf { it.startsWith(PLATFORM) }?.removePrefix(PLATFORM)
        val gameId = if (row == BEST) stats.games.firstOrNull { gameOf(it.gameId) != null }?.gameId else row?.takeIf { it.startsWith(GAME) }?.removePrefix(GAME)
        PlayTimePoster(
            when {
                stats.isEmpty -> TimeScene.None
                systemId != null -> TimeScene.Platform(systemId, stats.systems.first { it.systemId == systemId }.play)
                gameId != null -> TimeScene.Game(gameId, stats.games.first { it.gameId == gameId })
                row == TOTAL -> TimeScene.Total
                row == STREAK -> TimeScene.Streak
                row == TODAY -> TimeScene.Today
                else -> TimeScene.Week(shown.coerceIn(stats.weeks.indices))
            },
            stats, library,
        )
    }

    private companion object {
        const val OVERVIEW = "tab time"
        const val GAMES = "tab time games"
        const val PLATFORMS = "tab time platforms"
        const val WEEK = "week"
        const val TOTAL = "total"
        const val STREAK = "streak"
        const val TODAY = "today"
        const val BEST = "best"
        const val BEST_PLATFORM = "best platform"
        const val GAME = "game "
        const val PLATFORM = "platform "
        const val MOST_GAMES = 24
    }
}

/** This week and the last one by name, the ones before by their first day. */
internal fun weekName(place: Int, week: PlayWeek): UiText = when (place) {
    0 -> text(R.string.time_this_week)
    1 -> text(R.string.time_last_week)
    else -> text(R.string.time_week_of, shortDate(week.first))
}
