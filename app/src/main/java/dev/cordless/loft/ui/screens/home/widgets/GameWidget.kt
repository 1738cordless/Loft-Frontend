package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.library.isInstalledAppId
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchMoment
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.SystemHues

internal class GameWidget(private val app: AppContainer, private val moment: LaunchMoment) : LoftWidget {
    override val id = GamePin.WIDGET
    override val title = R.string.pin_games
    override val about = R.string.systems_play_about
    override val icon = R.drawable.ic_disc
    override val firstSize = TileSize.Small
    override val hue = SystemHues[2]

    private fun lookOf(tile: Tile) = app.library.lookOf(tile.game?.systemId.orEmpty())

    override fun state(tile: Tile): WidgetState {
        val pin = tile.game ?: return WidgetState.Error(text(R.string.library_not_here))
        val index = app.library.index.value ?: return WidgetState.Loading
        return when {
            index.game(index.currentId(pin.id)) != null -> WidgetState.Ready
            !isInstalledAppId(pin.id) -> WidgetState.Error(text(R.string.library_not_here))
            app.library.appsReady -> WidgetState.Error(text(R.string.launch_app_gone))
            else -> WidgetState.Loading
        }
    }

    override fun name(tile: Tile) = tile.game?.let { text(it.title) } ?: text(title)
    override fun tint(tile: Tile) = lookOf(tile).hue
    override fun verb(tile: Tile) = text(R.string.systems_play)
    override fun open(tile: Tile) = tile.game?.let { app.session.playGame(it.id, tile.opensOn) } ?: PadResult.Edge

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        val pin = tile.game ?: return
        val radius = blockRadius(size)
        Box(Modifier.size(size).clip(RoundedCornerShape(radius))) {
            LibraryPicture(pin.id, SquareArt, Modifier.fillMaxSize(), ContentScale.Crop) { GamePaper(pin.title, lookOf(tile), size, radius, titled = false) }
        }
    }

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val pin = tile.game ?: return
        val kinds = when {
            box.size.cols == box.size.rows -> SquareArt
            box.size.cols > box.size.rows -> WideArt
            else -> TallArt
        }
        GameBlock(pin.id, pin.title, lookOf(tile), kinds, minOf(box.width, box.height), Radius.md, Modifier.fillMaxSize().artEdge(Radius.md))
    }

    @Composable
    override fun Ground(tile: Tile) {
        GameGround(tile.game?.id ?: return, lookOf(tile), launching = moment.tileId == tile.id)
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val pin = tile.game ?: return
        GamePoster(pin.id, pin.title, launching = moment.tileId == tile.id)
    }
}
