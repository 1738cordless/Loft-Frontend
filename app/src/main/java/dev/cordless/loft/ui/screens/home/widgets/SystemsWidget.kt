package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.SystemHues

/** A way into the Systems screen. */
class SystemsWidget(private val goToSystems: () -> PadResult) : LoftWidget {
    override val id = "systems"
    override val title = R.string.home_systems
    override val about = R.string.home_systems_about
    override val icon = R.drawable.ic_controller
    override val firstSize = TileSize.Small
    override val hue = SystemHues[4]

    override fun state(tile: Tile) = WidgetState.Ready
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile) = goToSystems()

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) =
        Invitation(icon, hue, stringResource(title), stringResource(R.string.home_systems_short), box)

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = Poster(stringResource(title), null, hue) { size -> MarkTile(icon, hue, size) }
}
