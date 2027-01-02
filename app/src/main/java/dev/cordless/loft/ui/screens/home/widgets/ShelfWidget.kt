package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.collectionOf
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** A collection or a platform on Home. The tile opens the shelf; its preview never takes focus. */
internal class ShelfWidget(private val app: AppContainer) : LoftWidget {
    override val id = ShelfPin.WIDGET
    override val title = R.string.group_kind
    override val about = R.string.more_shelf_about
    override val icon = R.drawable.ic_shelf
    override val firstSize = TileSize.Small
    override val hue = SystemHues[1]

    private val library get() = app.library

    /** Read from flows, so whoever draws it follows them, see [Content]. */
    private fun entry(tile: Tile): SystemEntry? = tile.shelf?.id?.let { id ->
        (if (isGroup(id)) library.groups.value else library.snapshot.value?.entries.orEmpty()).firstOrNull { it.system.id == id }
    }

    override fun state(tile: Tile) = state(tile.shelf?.id.orEmpty(), library.snapshot.value != null, entry(tile))

    private fun state(id: String, loaded: Boolean, entry: SystemEntry?): WidgetState = when {
        !loaded -> WidgetState.Loading
        !entry?.games.isNullOrEmpty() -> WidgetState.Ready
        isOnTheWay(id) -> WidgetState.Loading
        else -> WidgetState.Error(text(R.string.more_shelf_gone))
    }

    /** Collections are put together a moment after the games are there. Until then a missing one is not gone. */
    private fun isOnTheWay(id: String): Boolean {
        if (!library.appsReady) return true
        if (!isGroup(id)) return false
        val index = library.index.value ?: return true
        val marks = library.marks.state.value
        val games = when (id) {
            FAVOURITES_GROUP -> marks.favourites
            RECENT_GROUP -> library.plays.history.value.games.keys
            else -> collectionOf(id)?.let(marks::collection)?.games.orEmpty()
        }
        return games.any { it !in marks.hidden && index.game(it) != null }
    }

    private fun look(tile: Tile) = library.lookOf(tile.shelf?.id.orEmpty()).let { look ->
        // The sign of a collection that was deleted, which nothing knows the look of anymore.
        if (entry(tile) == null && isGroup(tile.shelf?.id.orEmpty())) look.copy(icon = R.drawable.ic_shelf) else look
    }

    override fun name(tile: Tile) = text(entry(tile)?.system?.name ?: tile.shelf?.title.orEmpty())
    override fun tint(tile: Tile): Color = library.lookOf(tile.shelf?.id.orEmpty()).hue
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile): PadResult = tile.shelf?.let { app.extras.openShelf(it.id) }?.takeIf { it != PadResult.Edge } ?: PadResult.Failed

    /** A play-history update should not rebuild every platform or replace an unchanged mosaic. */
    @Composable
    private fun follow(tile: Tile): Pair<WidgetState, FolderPreview?> {
        val id = tile.shelf?.id.orEmpty()
        val snapshot = library.snapshot.collectAsState()
        val groups = if (isGroup(id)) library.groups.collectAsState() else null
        return remember(id, snapshot, groups) {
            derivedStateOf {
                val current = snapshot.value
                val entry = (groups?.value ?: current?.entries.orEmpty()).firstOrNull { it.system.id == id }
                state(id, current != null, entry) to entry?.folderPreview()
            }
        }.value
    }

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val (state, preview) = follow(tile)
        when (state) {
            WidgetState.Loading -> Skeleton(blockRadius(minOf(box.width, box.height)), Modifier.fillMaxSize())
            WidgetState.Ready -> Covers(preview, box.size)
            else -> Invitation(look(tile).icon, tint(tile), name(tile).get(), text(R.string.more_shelf_gone).get(), box)
        }
    }

    /** A platform has a picture of its own. A collection shows the games in it. */
    @Composable
    private fun Covers(preview: FolderPreview?, size: TileSize) {
        if (preview == null) return
        val look = library.lookOf(preview.id)
        val console = look.console
        if (console != null) return PlatformCard(console, look.hue, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize()) {
            Mosaic(folderMosaic(size, preview.count)) { index, side -> Covering(preview.games[index], side, library::lookOf) }
            CornerMark(look.icon, Alignment.TopStart, look.hue, Size.iconSm)
        }
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        val (state, preview) = follow(tile)
        FolderArt(tile, size, state, preview)
    }

    @Composable
    private fun FolderArt(tile: Tile, size: Dp, state: WidgetState, preview: FolderPreview?) {
        if (state != WidgetState.Ready) return MarkTile(look(tile).icon, tint(tile), size)
        FramedArt(size) { Covers(preview, TileSize.Small) }
    }

    @Composable
    override fun BoxArt(tile: Tile) {
        val (state, preview) = follow(tile)
        if (state == WidgetState.Ready) Covers(preview, TileSize.Large) else PictureInMark(tile)
    }

    @Composable
    private fun PictureInMark(tile: Tile) = Box(Modifier.fillMaxSize().padding(Size.gap), Alignment.Center) {
        MarkTile(look(tile).icon, tint(tile), Size.feature)
    }

    @Composable
    override fun Ground(tile: Tile) = Scene(tint(tile))

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val (state, preview) = follow(tile)
        val title = preview?.title ?: tile.shelf?.title.orEmpty()
        val count = preview?.count ?: 0
        val line = if (count > 0) counted(R.plurals.systems_games, count) else (state as? WidgetState.Error)?.problem
        if (preview != null && count > 0 && !LocalSingleScreen.current) {
            PreviewShelf(title, line?.get(), preview.games, library::lookOf)
        } else Poster(title, line?.get(), tint(tile), framed = false) { size -> FolderArt(tile, size, state, preview) }
    }
}

internal const val PREVIEW_LIMIT = 4

internal data class FolderPreview(val id: String, val title: String, val count: Int, val games: List<Game>)

internal fun SystemEntry.folderPreview() = FolderPreview(system.id, system.name, games.size, games.take(PREVIEW_LIMIT))

/** Keep two covers side by side on a wide tile and stacked on a tall one. */
internal fun folderMosaic(size: TileSize, count: Int) = when (size) {
    TileSize.Wide -> mosaic(2, 1, count)
    TileSize.Tall -> if (count >= PREVIEW_LIMIT) mosaic(2, 2, count) else mosaic(1, 2, count)
    else -> mosaic(2, 2, count)
}

/** The stage has room for the names that don't fit inside a folder or a recent-games tile. */
@Composable
internal fun PreviewShelf(title: String, detail: String?, games: List<Game>, lookOf: (String) -> GameLook) {
    if (games.isEmpty()) return
    StageArea {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x3, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            LoftText(title, Loft.type.title)
            if (detail != null) LoftText(detail, Loft.type.body, color = Loft.colors.textSecondary)
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                val gap = Size.gap
                val side = minOf(StageMark, (maxWidth - gap * (games.size - 1)) / games.size, maxHeight - Size.touch)
                if (side < Size.iconMd) return@BoxWithConstraints
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    games.forEach { game ->
                        Column(Modifier.width(side), Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally) {
                            FramedArt(side) { inside ->
                                LibraryPicture(game.id, TallArt, Modifier.fillMaxSize()) {
                                    GamePaper(game.title, lookOf(game.systemId), inside, titled = false)
                                }
                            }
                            LoftText(game.title, Loft.type.label, maxLines = 2, align = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/** One collection in the list of things that can go on Home: some of its games, and its name. */
@Composable
internal fun ShelfChoice(entry: SystemEntry, look: GameLook, height: Dp, lookOf: (String) -> GameLook) = PaperBlock(look.icon, look.hue, height * 1.15f) {
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
        Box(Modifier.fillMaxHeight().aspectRatio(1f)) {
            Mosaic(folderMosaic(TileSize.Small, entry.games.size)) { index, side -> Covering(entry.games[index], side, lookOf) }
        }
        LoftText(entry.system.name, Loft.type.body, Modifier.weight(1f).padding(end = Space.x2), maxLines = 2)
    }
}

/** The fallback title appears only when the actual mosaic cell is large enough. */
@Composable
private fun Covering(game: Game, side: Dp, lookOf: (String) -> GameLook) =
    GameBlock(game.id, game.title, lookOf(game.systemId), SquareArt, side, Modifier.fillMaxSize())
