package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.library.isInstalledAppId
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

internal class GameWidget(private val app: AppContainer) : LoftWidget {
    override val id = GamePin.WIDGET
    override val title = R.string.pin_games
    override val about = R.string.systems_play_about
    override val icon = R.drawable.ic_disc
    override val firstSize = TileSize.Small
    override val hue = SystemHues[2]
    private val icons = listOf(MediaKind.Icon, MediaKind.Cover, MediaKind.Logo)
    private val covers = listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.Logo)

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
    override fun face(tile: Tile) = null
    override fun verb(tile: Tile) = text(R.string.systems_play)
    override fun open(tile: Tile) = tile.game?.let { app.session.playGame(it.id, tile.opensOn) } ?: PadResult.Edge

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        val pin = tile.game ?: return
        LibraryPicture(pin.id, icons, Modifier.size(size).clip(Shapes.md)) {
            super.Art(tile, size)
        }
    }

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val pin = tile.game ?: return
        LibraryPicture(pin.id, icons, Modifier.fillMaxSize().clip(Shapes.lg)) {
            LoftText(pin.title, Loft.type.label, Modifier.padding(Space.x1), maxLines = 3, align = TextAlign.Center)
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val pin = tile.game ?: return
        val platform = app.library.systems.firstOrNull { it.id == pin.systemId }
        Poster(pin.title, platform?.name ?: pin.systemId) { size ->
            LibraryPicture(pin.id, covers, Modifier.size(size)) { super.Art(tile, size) }
        }
    }
}
