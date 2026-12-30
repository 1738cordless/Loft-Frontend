package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

private val covers = listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.TitleScreen)

@Composable
private fun Cover(game: LibraryGame, modifier: Modifier) = key(game.id) {
    Box(modifier, Alignment.Center) {
        LibraryPicture(game.id, covers, Modifier.fillMaxSize()) {
            LoftText(game.title, Loft.type.label, maxLines = 2, align = TextAlign.Center)
        }
    }
}

@Composable
private fun duration(millis: Long): String {
    val minutes = millis / 60_000L
    return when {
        millis in 1L..59_999L -> stringResource(R.string.shelf_under_minute)
        minutes < 60 -> stringResource(R.string.shelf_minutes, minutes)
        minutes % 60 == 0L -> stringResource(R.string.shelf_hours, minutes / 60)
        else -> stringResource(R.string.shelf_duration, minutes / 60, minutes % 60)
    }
}

internal abstract class PlayWidget(
    protected val activity: ShelfActivity,
    @param:StringRes private val invitation: Int,
) : LoftWidget {
    protected abstract val games: List<LibraryGame>?
    protected open val ready get() = !games.isNullOrEmpty()
    protected open val direct = false

    override fun state(tile: Tile): WidgetState = when {
        games == null -> WidgetState.Loading
        ready -> WidgetState.Ready
        else -> WidgetState.Empty(text(invitation))
    }

    override fun face(tile: Tile) = if (ready) null else super.face(tile)
    override fun verb(tile: Tile) = text(when {
        games.isNullOrEmpty() -> R.string.home_see_systems
        direct -> R.string.shelf_play
        else -> R.string.shelf_choose
    })

    override fun verbAbout(tile: Tile) = games?.firstOrNull()?.let {
        if (direct) text(it.title) else text(about)
    } ?: text(R.string.home_see_systems_about)

    override fun open(tile: Tile): PadResult {
        val first = games?.firstOrNull() ?: return activity.systems()
        val session = activity.app.session
        if (direct) return session.playGame(first.id)
        // The shelf keeps its one focus target. The normal sheet handles D-pad, touch and Back.
        session.openMenu(MenuSpec({
            SheetFace(text(title), hue = hue, poster = { row ->
                val game = games?.firstOrNull { it.id == row }
                if (game == null) Poster(tile, false) else GamePoster(game)
            })
        }) {
            val current = games.orEmpty()
            if (current.isEmpty()) {
                listOf(RowItem.Action("systems", text(R.string.home_see_systems)) {
                    session.closeMenu()
                    activity.systems()
                })
            } else current.map { game ->
                RowItem.Action(game.id, text(game.title), text(activity.platform(game)), R.drawable.ic_play) {
                    session.closeMenu()
                    session.playGame(game.id)
                }
            }
        })
        return PadResult.Opened
    }

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        when (state(tile)) {
            WidgetState.Loading -> Skeleton(Radius.lg, Modifier.fillMaxSize())
            WidgetState.Ready -> Filled(box)
            else -> Invitation(icon, hue, stringResource(title), stringResource(invitation), box)
        }
    }

    @Composable
    protected open fun Filled(box: TileBox) {
        val list = games.orEmpty()
        val first = list.firstOrNull() ?: return
        if (box.size == TileSize.Small) return Cover(first, Modifier.fillMaxSize().padding(Space.x1))
        if (direct && box.size == TileSize.Wide) {
            Row(Modifier.fillMaxSize().padding(box.padding), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
                Cover(first, Modifier.width(box.innerHeight).fillMaxHeight())
                LoftText(first.title, Loft.type.label, Modifier.weight(1f), maxLines = 2)
            }
            return
        }
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.spacedBy(Space.x1)) {
            val count = if (direct || box.size == TileSize.Tall) 1 else 3
            Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(Space.x2)) {
                list.take(count).forEach { Cover(it, Modifier.weight(1f).fillMaxHeight()) }
            }
            if (box.size != TileSize.Wide) {
                LoftText(if (direct || box.size == TileSize.Tall) first.title else stringResource(title), Loft.type.label)
                if (box.size == TileSize.Large) {
                    LoftText(if (direct) activity.platform(first) else first.title, Loft.type.label, color = Loft.colors.textSecondary)
                }
            }
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        when (state(tile)) {
            WidgetState.Ready -> ReadyPoster()
            WidgetState.Loading -> IconPoster(icon, stringResource(title), stringResource(R.string.shelf_activity_loading), hue)
            else -> IconPoster(icon, stringResource(title), stringResource(invitation), hue)
        }
    }

    @Composable
    protected open fun ReadyPoster() {
        games?.firstOrNull()?.let { GamePoster(it) }
    }

    @Composable
    private fun GamePoster(game: LibraryGame) {
        val history by activity.app.library.plays.history.collectAsState()
        val time = history.of(game.id).played
        val line = stringResource(R.string.home_two_facts, stringResource(title), activity.platform(game))
        Poster(game.title, if (time > 0) stringResource(R.string.home_two_facts, line, duration(time)) else line) { size ->
            Cover(game, Modifier.size(size))
        }
    }
}

internal class ContinueWidget(activity: ShelfActivity) : PlayWidget(activity, R.string.shelf_continue_empty) {
    override val id = "continue_playing"
    override val title = R.string.home_continue
    override val about = R.string.home_continue_about
    override val icon = R.drawable.ic_play
    override val firstSize = TileSize.Large
    override val hue = SystemHues[0]
    override val games get() = activity.recent
    override val direct = true
}

internal class RecentWidget(activity: ShelfActivity) : PlayWidget(activity, R.string.home_recent_empty) {
    override val id = "recently_played"
    override val title = R.string.home_recent
    override val about = R.string.home_recent_about
    override val icon = R.drawable.ic_carousel
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[5]
    override val games get() = activity.recent
}

internal class AddedWidget(activity: ShelfActivity) : PlayWidget(activity, R.string.shelf_added_empty) {
    companion object { const val ID = "recently_added" }
    override val id = ID
    override val title = R.string.shelf_added
    override val about = R.string.shelf_added_about
    override val icon = R.drawable.ic_plus
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[4]
    override val games get() = activity.additions
}

internal class PlaytimeWidget(activity: ShelfActivity) : PlayWidget(activity, R.string.shelf_week_empty) {
    override val id = "playtime"
    override val title = R.string.home_playtime
    override val about = R.string.shelf_week_about
    override val icon = R.drawable.ic_gauge
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[2]
    override val games get() = activity.week?.leaders?.map { it.game }
    override val ready get() = (activity.week?.total ?: 0L) > 0L

    @Composable
    override fun Filled(box: TileBox) {
        val week = activity.week ?: return
        val narrow = box.size.cols == 1
        Column(Modifier.fillMaxSize().padding(if (narrow) Space.x1 else box.padding), Arrangement.spacedBy(Space.x1)) {
            if (box.size == TileSize.Tall) IconPlate(icon, hue, Space.x8)
            if (narrow) {
                LoftText(duration(week.total), Loft.type.label, maxLines = 2)
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                    LoftText(duration(week.total), Loft.type.label, Modifier.alignByBaseline())
                    LoftText(stringResource(R.string.shelf_week), Loft.type.label, Modifier.weight(1f).alignByBaseline(), Loft.colors.textSecondary)
                }
            }
            WeekBars(week, Modifier.fillMaxWidth().weight(1f))
            if (box.size == TileSize.Large) {
                week.leaders.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
                        Cover(entry.game, Modifier.size(Size.iconSm))
                        LoftText(entry.game.title, Loft.type.label, Modifier.weight(1f))
                        LoftText(duration(entry.millis), Loft.type.label)
                    }
                }
            }
        }
    }

    @Composable
    override fun ReadyPoster() {
        val week = activity.week ?: return
        val today = stringResource(R.string.shelf_today, duration(week.days.last().played))
        val line = stringResource(R.string.home_two_facts, stringResource(R.string.shelf_week), today)
        Poster(duration(week.total), line) { size -> WeekBars(week, Modifier.size(size)) }
    }

    @Composable
    private fun WeekBars(week: ShelfWeek, modifier: Modifier) {
        val peak = week.days.maxOf { it.played }.coerceAtLeast(1L)
        Row(modifier, Arrangement.spacedBy(Space.x1), Alignment.Bottom) {
            week.days.forEachIndexed { index, day ->
                val color = when {
                    day.played == 0L -> Loft.colors.line
                    index == week.days.lastIndex -> Loft.colors.accent
                    else -> Loft.colors.textSecondary
                }
                val height = if (day.played == 0L) Modifier.height(Size.pill)
                    else Modifier.heightIn(min = Space.x1).fillMaxHeight((day.played.toFloat() / peak).coerceIn(0f, 1f))
                Box(Modifier.weight(1f).then(height).background(color, Shapes.sm))
            }
        }
    }
}
