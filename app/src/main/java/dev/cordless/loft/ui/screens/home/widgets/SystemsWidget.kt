package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** A way into the Systems screen. */
class SystemsWidget(private val goToSystems: () -> PadResult) : LoftWidget {
    override val id = "systems"
    override val title = R.string.home_systems
    override val about = R.string.home_systems_about
    override val icon = R.drawable.ic_controller
    override val sizes = listOf(TileSize.Small, TileSize.Wide)
    override val firstSize = TileSize.Small
    override val hue = SystemHues[0]

    override fun state(tile: Tile) = WidgetState.Ready
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile) = goToSystems()

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        if (box.size == TileSize.Small) return IconAndName(icon, stringResource(title), box, bright = true)
        Row(
            Modifier.fillMaxSize().padding(box.padding),
            Arrangement.spacedBy(Space.x3),
            Alignment.CenterVertically,
        ) {
            LoftIcon(icon, size = Space.x8)
            Column {
                LoftText(stringResource(title), Loft.type.label)
                LoftText(stringResource(R.string.home_systems_short), Loft.type.label, color = Loft.colors.textSecondary)
            }
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = IconPoster(icon, stringResource(title), stringResource(about))
}
