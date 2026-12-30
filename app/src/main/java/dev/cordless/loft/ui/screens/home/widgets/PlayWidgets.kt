package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/**
 * Widgets about what you have played. Until Loft starts games there is truly nothing to show, so
 * each one says what will appear and A leads to where games are.
 */
abstract class PlayWidget(@param:StringRes protected val invitation: Int, private val goToSystems: () -> PadResult) : LoftWidget {
    override fun state(tile: Tile) = WidgetState.Empty(text(invitation))
    override fun verb(tile: Tile) = text(R.string.home_see_systems)
    override fun open(tile: Tile) = goToSystems()

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) =
        Invitation(icon, stringResource(title), stringResource(invitation), box)

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = IconPoster(icon, stringResource(title), stringResource(invitation))
}

class ContinueWidget(goToSystems: () -> PadResult) : PlayWidget(R.string.home_continue_empty, goToSystems) {
    override val id = "continue_playing"
    override val title = R.string.home_continue
    override val about = R.string.home_continue_about
    override val icon = R.drawable.ic_play
    override val sizes = listOf(TileSize.Small, TileSize.Wide, TileSize.Large)
    override val firstSize = TileSize.Large
    override val hue = SystemHues[7]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) = Invitation(
        icon, stringResource(if (box.size == TileSize.Small) R.string.home_continue_short else title),
        stringResource(invitation), box,
    )

    /** The first thing anyone sees in Loft, so it carries the name. */
    @Composable
    override fun Poster(tile: Tile, live: Boolean) = WordmarkPoster(stringResource(invitation))
}

class RecentWidget(goToSystems: () -> PadResult) : PlayWidget(R.string.home_recent_empty, goToSystems) {
    override val id = "recently_played"
    override val title = R.string.home_recent
    override val about = R.string.home_recent_about
    override val icon = R.drawable.ic_carousel
    override val sizes = listOf(TileSize.Wide, TileSize.Huge)
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[3]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        if (box.size != TileSize.Huge) return super.Content(tile, box, live)
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.spacedBy(Space.x3)) {
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                repeat(PLACES) {
                    Box(Modifier.weight(1f).fillMaxHeight().border(Size.hairline, Loft.colors.line, Shapes.sm))
                }
            }
            LoftText(stringResource(invitation), Loft.type.label, color = Loft.colors.textSecondary)
        }
    }

    private companion object {
        const val PLACES = 5
    }
}

class PlaytimeWidget(goToSystems: () -> PadResult) : PlayWidget(R.string.home_playtime_empty, goToSystems) {
    override val id = "playtime"
    override val title = R.string.home_playtime
    override val about = R.string.home_playtime_about
    override val icon = R.drawable.ic_gauge
    override val sizes = listOf(TileSize.Wide, TileSize.Large)
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[5]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val type = Loft.type
        val colors = Loft.colors
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
            if (box.size == TileSize.Large) {
                LoftIcon(icon, size = Size.iconMd, tint = colors.textMuted)
                Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                    LoftText(stringResource(R.string.home_this_week), type.label, color = colors.textMuted)
                    LoftText(stringResource(invitation), type.body, color = colors.textSecondary, maxLines = 2)
                    RestingWeek(Modifier.fillMaxWidth().padding(top = Space.x2))
                }
            } else {
                LoftText(stringResource(invitation), type.label, color = colors.textSecondary, maxLines = 2)
                RestingWeek(Modifier.fillMaxWidth())
            }
        }
    }
}
