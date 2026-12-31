package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** A collection or a platform on Home. It shows the first of its games, and opens its shelf. */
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

    override fun state(tile: Tile): WidgetState = when {
        library.snapshot.value == null -> WidgetState.Loading
        !entry(tile)?.games.isNullOrEmpty() -> WidgetState.Ready
        isOnTheWay(tile.shelf?.id.orEmpty()) -> WidgetState.Loading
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

    /**
     * Has to give something back: only then is it the caller that is drawn again when the library arrives.
     * One without a result would redraw nothing but itself, and the tile would stay empty.
     */
    @Composable
    private fun follow(): Any? = library.groups.collectAsState().value to library.snapshot.collectAsState().value

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        follow()
        when (state(tile)) {
            WidgetState.Loading -> Skeleton(blockRadius(minOf(box.width, box.height)), Modifier.fillMaxSize())
            WidgetState.Ready -> Covers(tile, box.size.cols, box.size.rows)
            else -> Invitation(look(tile).icon, tint(tile), name(tile).get(), text(R.string.more_shelf_gone).get(), box)
        }
    }

    /** A platform has a picture of its own. A collection is what is in it, never fewer than four when it has them. */
    @Composable
    private fun Covers(tile: Tile, cols: Int, rows: Int) {
        val entry = entry(tile) ?: return
        val look = library.lookOf(entry.system.id)
        val console = look.console
        if (console != null) return PlatformCard(console, look.hue, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize()) {
            Mosaic(mosaic(maxOf(cols, 2), if (cols == 1) 2 else rows, entry.games.size)) { index, _ -> Covering(entry.games[index], library::lookOf) }
            CornerMark(look.icon, Alignment.TopStart, look.hue, Size.iconSm)
        }
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        follow()
        if (state(tile) != WidgetState.Ready) return MarkTile(look(tile).icon, tint(tile), size)
        FramedArt(size) { Covers(tile, 1, 1) }
    }

    @Composable
    override fun BoxArt(tile: Tile) {
        follow()
        if (state(tile) == WidgetState.Ready) Covers(tile, 2, 2) else PictureInMark(tile)
    }

    @Composable
    private fun PictureInMark(tile: Tile) = Box(Modifier.fillMaxSize().padding(Size.gap), Alignment.Center) { Art(tile, Size.feature) }

    @Composable
    override fun Ground(tile: Tile) = Scene(tint(tile))

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        follow()
        val games = entry(tile)?.games.orEmpty().size
        val line = if (games > 0) counted(R.plurals.systems_games, games) else (state(tile) as? WidgetState.Error)?.let { text(R.string.more_shelf_gone) }
        Poster(name(tile).get(), line?.get(), tint(tile), framed = false) { size -> Art(tile, size) }
    }
}

/** One collection in the list of things that can go on Home: some of its games, and its name. */
@Composable
internal fun ShelfChoice(entry: SystemEntry, look: GameLook, height: Dp, lookOf: (String) -> GameLook) = PaperBlock(look.icon, look.hue, height * 1.15f) {
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
        Box(Modifier.fillMaxHeight().aspectRatio(1f)) {
            Mosaic(mosaic(2, 2, entry.games.size)) { index, _ -> Covering(entry.games[index], lookOf) }
        }
        LoftText(entry.system.name, Loft.type.body, Modifier.weight(1f).padding(end = Space.x2), maxLines = 2)
    }
}

/** A game as one of several, so small that only its picture says which. */
@Composable
private fun Covering(game: Game, lookOf: (String) -> GameLook) =
    GameBlock(game.id, game.title, lookOf(game.systemId), SquareArt, Size.touch, Modifier.fillMaxSize())
