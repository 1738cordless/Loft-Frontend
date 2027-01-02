package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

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
                if (game == null) MarkTile(icon, hue, StageMark) else GameCover(game)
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

    private fun lookOf(game: LibraryGame) = activity.app.library.lookOf(game.systemId)

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        when (state(tile)) {
            WidgetState.Loading -> Skeleton(Radius.lg, Modifier.fillMaxSize())
            WidgetState.Ready -> Filled(box)
            else -> Nothing(box)
        }
    }

    @Composable
    protected open fun Nothing(box: TileBox) = Invitation(icon, hue, stringResource(title), stringResource(invitation), box)

    /** Art from edge to edge: one game with a play mark, or as many games as the tile has cells. */
    @Composable
    protected open fun Filled(box: TileBox) {
        val list = games.orEmpty()
        val first = list.firstOrNull() ?: return
        if (direct) return JumpBackIn(first, box)
        Box(Modifier.fillMaxSize()) {
            Mosaic(mosaic(box.size.cols, box.size.rows, list.size)) { index, side ->
                val game = list[index]
                GameBlock(game.id, game.title, lookOf(game), SquareArt, side, Modifier.fillMaxSize())
            }
            CornerMark(icon, Alignment.TopStart, hue, Size.iconSm)
        }
    }

    /** One wide picture, the name of the game on it, and a small solid play block. */
    @Composable
    private fun JumpBackIn(game: LibraryGame, box: TileBox) {
        val kinds = if (box.size == TileSize.Wide) WideArt else if (box.size == TileSize.Large) BigArt else TallArt
        val look = lookOf(game)
        val hasArt = artOf(game.id, kinds) != null
        val hasWords = box.size.cols > 1
        Box(Modifier.fillMaxSize()) {
            GameBlock(
                game.id, game.title, look, kinds, minOf(box.width, box.height),
                Modifier.fillMaxSize().then(if (hasWords && hasArt) Modifier.wordShade() else Modifier),
            )
            Row(
                Modifier.fillMaxSize().padding(box.padding), Arrangement.spacedBy(Space.x2, Alignment.End), Alignment.Bottom,
            ) {
                // Without art the paper of a tall enough tile already carries the name.
                if (hasWords && (hasArt || minOf(box.width, box.height) < Size.feature)) {
                    LoftText(
                        game.title, if (box.size == TileSize.Large) Loft.type.headline else Loft.type.label, Modifier.weight(1f),
                        Color.White, maxLines = 2,
                    )
                }
                PlayMark()
            }
        }
    }

    @Composable
    private fun PlayMark() {
        val face = Loft.colors.accent
        Box(
            Modifier.size(Size.iconMd).drawBehind { drawRoundRect(face, cornerRadius = CornerRadius(Radius.sm.toPx() * 0.8f)) },
            Alignment.Center,
        ) { LoftIcon(R.drawable.ic_play, size = Size.iconXs, tint = Loft.colors.onSolid) }
    }

    @Composable
    override fun Ground(tile: Tile) {
        val first = shownGame()
        if (first == null || !ready || showsShelf()) Scene(hue) else GameGround(first.id, lookOf(first))
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        when (state(tile)) {
            WidgetState.Ready -> ReadyPoster()
            WidgetState.Loading -> IconPoster(icon, stringResource(title), stringResource(R.string.shelf_activity_loading), hue)
            else -> IconPoster(icon, stringResource(title), stringResource(invitation), hue)
        }
    }

    /** The game the stage is about, if it is about one. */
    protected open fun shownGame(): LibraryGame? = games?.firstOrNull()

    @Composable
    private fun showsShelf() = !direct && !LocalSingleScreen.current && games.orEmpty().size > 1

    @Composable
    protected open fun ReadyPoster() {
        if (showsShelf()) {
            val sample = games.orEmpty().take(PREVIEW_LIMIT).map { Game(it.id, it.systemId, it.title) }
            PreviewShelf(stringResource(title), null, sample, activity.app.library::lookOf)
        } else shownGame()?.let { GamePoster(it.id, it.title) }
    }

    /** For the page that lists several games: the page says the name, so this is the picture alone. */
    @Composable
    private fun GameCover(game: LibraryGame) = FramedArt(StageMark) { side ->
        GameBlock(game.id, game.title, lookOf(game), SquareArt, side, Modifier.fillMaxSize())
    }
}

private val BigArt = listOf(MediaKind.Hero, MediaKind.Cover, MediaKind.TitleScreen, MediaKind.Icon)

internal class ContinueWidget(activity: ShelfActivity) : PlayWidget(activity, R.string.shelf_continue_empty) {
    companion object { const val ID = "continue_playing" }
    override val id = ID
    override val title = R.string.home_continue
    override val about = R.string.home_continue_about
    override val icon = R.drawable.ic_play
    override val firstSize = TileSize.Large
    override val hue = SystemHues[0]
    override val games get() = activity.recent
    override val direct = true
    override fun isPlain(tile: Tile) = false

    @Composable
    override fun Nothing(box: TileBox) = FeatureBlock(icon, stringResource(title), stringResource(R.string.shelf_continue_empty), box)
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
    companion object { const val ID = "playtime" }
    override val id = ID
    override val title = R.string.home_playtime
    override val about = R.string.shelf_week_about
    override val icon = R.drawable.ic_gauge
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[2]
    override val games get() = activity.week?.leaders?.map { it.game }
    override val ready get() = (activity.week?.total ?: 0L) > 0L

    override fun shownGame(): LibraryGame? = null

    /** A quiet week still has everything before it to look back on. */
    private val hasHistory get() = activity.app.library.plays.history.value.games.isNotEmpty()
    override fun verb(tile: Tile) = if (hasHistory) text(R.string.time_title) else super.verb(tile)
    override fun verbAbout(tile: Tile) = if (hasHistory) text(R.string.time_about) else super.verbAbout(tile)
    override fun open(tile: Tile) = if (hasHistory) activity.app.extras.playTime.open() else activity.systems()
    override fun isPlain(tile: Tile) = state(tile) != WidgetState.Loading

    /** The bars stand on the lower edge of the tile and reach from side to side. */
    @Composable
    override fun Filled(box: TileBox) {
        val week = activity.week ?: return
        val isLarge = box.size == TileSize.Large
        val narrow = box.size.cols == 1
        Box(Modifier.fillMaxSize()) {
            WeekBars(
                week, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = if (narrow) Space.x2 else Space.x3, vertical = Space.x2)
                    .fillMaxHeight(if (box.size == TileSize.Wide) 0.3f else if (isLarge) 0.36f else 0.46f),
            )
            Column(Modifier.fillMaxSize().padding(horizontal = if (narrow) Space.x2 else Space.x3, vertical = Space.x2)) {
                LoftText(duration(week.total), if (narrow) Loft.type.label else Loft.type.title)
                if (box.size != TileSize.Small) LoftText(stringResource(R.string.shelf_week), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 2)
                if (isLarge) {
                    week.leaders.take(2).forEach { entry ->
                        Row(Modifier.fillMaxWidth().padding(top = Space.x1), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
                            LoftText(entry.game.title, Loft.type.label, Modifier.weight(1f))
                            LoftText(duration(entry.millis), Loft.type.label, color = Loft.colors.textSecondary)
                        }
                    }
                }
            }
        }
    }

    /** On the stage the same bars stand on the lower edge of the whole screen. */
    @Composable
    override fun Ground(tile: Tile) {
        val week = activity.week.takeIf { ready } ?: return Scene(hue)
        Scene(hue, band = false)
        Box(Modifier.fillMaxSize()) { WeekBars(week, Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.5f)) }
    }

    @Composable
    override fun ReadyPoster() {
        val week = activity.week ?: return
        val today = stringResource(R.string.shelf_today, duration(week.days.last().played))
        StageArea {
            Column(Modifier.fillMaxSize().padding(top = Space.x6), horizontalAlignment = Alignment.CenterHorizontally) {
                StageName(duration(week.total), Size.sheetWidth, lines = 1)
                LoftText(stringResource(R.string.home_two_facts, stringResource(R.string.shelf_week), today), Loft.type.headline, color = Loft.colors.textSecondary)
            }
        }
    }

    /** One block for each day, today in the strong colour. Every day keeps a foot, so the week stays readable. */
    @Composable
    private fun WeekBars(week: ShelfWeek, modifier: Modifier) {
        val strong = Loft.colors.accent
        val soft = Loft.colors.accent.copy(alpha = 0.28f)
        val shares = remember(week) { barShares(week.days.map { it.played }) }
        Box(
            modifier.drawBehind {
                val seam = Space.x1.toPx()
                val wide = (size.width - seam * (shares.size - 1)) / shares.size
                shares.forEachIndexed { index, share ->
                    val tall = (size.height * share).coerceAtLeast(Size.dot.toPx())
                    drawRoundRect(
                        if (index == shares.lastIndex) strong else soft, Offset(index * (wide + seam), size.height - tall),
                        androidx.compose.ui.geometry.Size(wide, tall), CornerRadius(minOf(Radius.sm.toPx() / 2, tall / 2, wide / 2)),
                    )
                }
            },
        )
    }
}

/** Each day as a share of the longest one. A week without any play is seven zeros, not a division by nothing. */
internal fun barShares(played: List<Long>): List<Float> {
    val peak = (played.maxOrNull() ?: 0L).coerceAtLeast(1L)
    return played.map { (it.toFloat() / peak).coerceIn(0f, 1f) }
}
