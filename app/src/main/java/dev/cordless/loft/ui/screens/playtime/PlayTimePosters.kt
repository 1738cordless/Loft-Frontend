package dev.cordless.loft.ui.screens.playtime

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import dev.cordless.loft.LibraryHub
import dev.cordless.loft.R
import dev.cordless.loft.data.play.DayPlay
import dev.cordless.loft.data.play.GameTime
import dev.cordless.loft.data.play.PlayStats
import dev.cordless.loft.data.play.PlayWeek
import dev.cordless.loft.data.play.SystemPlay
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.ConsoleGroup
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.subjectX
import dev.cordless.loft.ui.components.subjectY
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.barShares
import dev.cordless.loft.ui.screens.systems.GameScene
import dev.cordless.loft.ui.screens.systems.ShelfPaper
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.geometry.Size as DrawSize

/** What the stage is about while the page of play time is open. */
internal sealed interface TimeScene {
    data object None : TimeScene
    data class Week(val place: Int) : TimeScene
    data object Total : TimeScene
    data object Streak : TimeScene
    data object Today : TimeScene
    data class Game(val id: String, val time: GameTime) : TimeScene
    data class Platform(val id: String, val play: SystemPlay) : TimeScene
}

@Composable
internal fun PlayTimePoster(scene: TimeScene, stats: PlayStats, library: LibraryHub) {
    TakeTurns(scene, Modifier.fillMaxSize(), Alignment.Center, contentKey = { if (it is TimeScene.Week || it is TimeScene.Today) "week" else it }) { now ->
        when (now) {
            TimeScene.None -> {
                Scene(BoxHues.Play)
                IconPoster(R.drawable.ic_gauge, text(R.string.time_none).get(), text(R.string.time_none_about).get(), BoxHues.Play)
            }
            is TimeScene.Week -> {
                val week = stats.weeks[now.place]
                WeekPoster(week, stats.today, timeText(week.played).get(), weekNote(now.place, stats))
            }
            TimeScene.Today -> WeekPoster(stats.weeks.first(), stats.today, timeText(stats.todayPlayed).get(), text(R.string.time_today).get())
            TimeScene.Total -> {
                ConsoleGroup(BoxHues.Play, remember(stats.systems) { stats.systems.mapNotNull { consoleOf(it.systemId) }.distinct() })
                PosterWords(roundTimeText(stats.total).get(), counted(R.plurals.time_times, stats.times).get())
            }
            TimeScene.Streak -> {
                Scene(BoxHues.Love)
                Board { DayBoard(stats.recent, stats.today) }
                PosterWords(
                    counted(R.plurals.time_days, stats.streak).get(),
                    if (stats.longestStreak > stats.streak) text(R.string.time_longest, counted(R.plurals.time_days, stats.longestStreak).get()).get() else text(R.string.time_streak).get(),
                )
            }
            is TimeScene.Game -> {
                val index by library.index.collectAsState()
                val name = index?.game(now.id)?.title.orEmpty()
                GameScene(now.id, name, text(R.string.home_two_facts, timeText(now.time.played).get(), counted(R.plurals.time_times, now.time.times).get()).get())
            }
            is TimeScene.Platform -> {
                ShelfPaper(now.id)
                val system = library.systems.firstOrNull { it.id == now.id }
                PosterWords(
                    system?.name.orEmpty(),
                    text(R.string.home_two_facts, timeText(now.play.played).get(), counted(R.plurals.systems_games, now.play.games).get()).get(),
                )
            }
        }
    }
}

/** How this week stands beside the one before, in one line. */
@Composable
private fun weekNote(place: Int, stats: PlayStats): String {
    val name = weekName(place, stats.weeks[place]).get()
    val before = stats.weeks.getOrNull(place + 1)?.played ?: return name
    val more = stats.weeks[place].played - before
    // Half a week is always less than a whole one, and nobody needs to hear that.
    if (more <= 0 && place == 0 || more == 0L) return name
    return text(R.string.home_two_facts, name, text(if (more > 0) R.string.time_more else R.string.time_less, timeText(kotlin.math.abs(more)).get()).get()).get()
}

@Composable
private fun WeekPoster(week: PlayWeek, today: LocalDate, title: String, line: String) {
    Scene(BoxHues.Play)
    Board { WeekBoard(week, today) }
    PosterWords(title, line)
}

/** A sheet of porcelain on the side of the stage where a console would stand, so what is drawn on it reads on every ground. */
@Composable
internal fun Board(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth * BOARD_WIDE
    val high = maxHeight * BOARD_HIGH
    Box(
        Modifier.offset(maxWidth * subjectX - wide / 2, maxHeight * subjectY - high / 2).size(wide, high).piece(Radius.lg, Lift.Float).padding(Space.x4),
        Alignment.Center,
    ) { content() }
}

private const val BOARD_WIDE = 0.38f
private const val BOARD_HIGH = 0.54f

@Composable
private fun WeekBoard(week: PlayWeek, today: LocalDate) {
    val reduced = Loft.reduceMotion
    val grown = remember(week.first) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(week.first) { grown.animateTo(1f, Motion.settle(reduced)) }
    val tone = Loft.colors.accent
    val quiet = tone.copy(alpha = QUIET)
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2)) {
        Box(Modifier.weight(1f).fillMaxWidth().drawBehind { weekBars(week, today, tone, quiet) { grown.value } })
        Row(Modifier.fillMaxWidth()) {
            week.days.forEach { day ->
                LoftText(
                    dayLetter(day.date), Loft.type.label, Modifier.weight(1f),
                    if (day.date == today) Loft.colors.textPrimary else Loft.colors.textMuted, align = TextAlign.Center,
                )
            }
        }
    }
}

/** The last weeks as a calendar: the more was played on a day, the deeper its colour. Today has a ring. */
@Composable
private fun DayBoard(days: List<DayPlay>, today: LocalDate) {
    val tone = Loft.colors.accent
    val line = Loft.colors.line
    val ring = Loft.colors.textPrimary
    val shares = remember(days) { barShares(days.map { it.played }) }
    val reduced = Loft.reduceMotion
    val shown = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, Motion.settle(reduced)) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2)) {
        Row(Modifier.fillMaxWidth()) {
            days.take(7).forEach { LoftText(dayLetter(it.date), Loft.type.label, Modifier.weight(1f), Loft.colors.textMuted, align = TextAlign.Center) }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }.drawBehind {
                val rows = days.size / 7
                val cell = DrawSize(size.width / 7, size.height / rows)
                val side = minOf(cell.width, cell.height) - Space.x1.toPx()
                val round = CornerRadius(minOf(Radius.sm.toPx(), side * 0.28f))
                days.forEachIndexed { place, day ->
                    if (day.date > today) return@forEachIndexed
                    val at = Offset(place % 7 * cell.width + (cell.width - side) / 2, place / 7 * cell.height + (cell.height - side) / 2)
                    if (day.played > 0) drawRoundRect(tone, at, DrawSize(side, side), round, alpha = LEAST_DAY + (1 - LEAST_DAY) * shares[place])
                    else drawRoundRect(line, at, DrawSize(side, side), round)
                    if (day.date == today) {
                        val stroke = Size.rim.toPx()
                        drawRoundRect(ring, at - Offset(stroke, stroke), DrawSize(side + stroke * 2, side + stroke * 2), round, Stroke(stroke))
                    }
                }
            },
        )
    }
}

private const val LEAST_DAY = 0.35f
private const val QUIET = 0.3f

/** One block for each day, today in the strong colour or, in a week that is over, the longest day. Every day keeps a foot. */
internal fun DrawScope.weekBars(week: PlayWeek, today: LocalDate, tone: Color, quiet: Color, grown: () -> Float = { 1f }) {
    val shares = barShares(week.days.map { it.played })
    val strong = week.days.indexOfFirst { it.date == today }.takeIf { it >= 0 } ?: shares.indexOf(1f)
    val wide = size.width / (shares.size + (shares.size - 1) * BAR_SEAM)
    val step = wide * (1 + BAR_SEAM)
    shares.forEachIndexed { place, share ->
        val tall = maxOf(size.height * share * grown(), wide * BAR_FOOT)
        drawRoundRect(
            if (place == strong) tone else quiet, Offset(place * step, size.height - tall), DrawSize(wide, tall),
            CornerRadius(minOf(Radius.sm.toPx(), wide * 0.24f, tall / 2)),
        )
    }
}

private const val BAR_SEAM = 0.28f
private const val BAR_FOOT = 0.2f

private fun dayLetter(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())

/** "Dec 8", in the order the player's language has it. */
internal fun shortDate(date: LocalDate): String {
    val locale = Locale.getDefault()
    return date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale))
}
