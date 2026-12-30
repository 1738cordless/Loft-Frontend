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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/**
 * Widgets about what you have played. Until Loft starts games there is truly nothing to show, so
 * each one says what will appear and A leads to where games are.
 */
abstract class PlayWidget(@param:StringRes protected val invitation: Int, private val goToSystems: () -> PadResult) : LoftWidget {
    override fun state(tile: Tile) = WidgetState.Empty(text(invitation))
    override fun verb(tile: Tile) = text(R.string.home_see_systems)
    override fun verbAbout(tile: Tile) = text(R.string.home_see_systems_about)
    override fun open(tile: Tile) = goToSystems()

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) =
        Invitation(icon, hue, stringResource(title), stringResource(invitation), box)

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = IconPoster(icon, stringResource(title), stringResource(invitation), hue)
}

class ContinueWidget(goToSystems: () -> PadResult) : PlayWidget(R.string.home_continue_empty, goToSystems) {
    override val id = "continue_playing"
    override val title = R.string.home_continue
    override val about = R.string.home_continue_about
    override val icon = R.drawable.ic_play
    override val firstSize = TileSize.Large
    override val hue = SystemHues[0]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) = Invitation(
        icon, hue, stringResource(if (box.size == TileSize.Small) R.string.home_continue_short else title),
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
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[5]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        if (box.size != TileSize.Large) return super.Content(tile, box, live)
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.spacedBy(Space.x3)) {
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                repeat(PLACES) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(Loft.colors.surface, Shapes.sm))
                }
            }
            Column {
                LoftText(stringResource(title), Loft.type.label)
                LoftText(stringResource(invitation), Loft.type.caption, color = Loft.colors.textSecondary, maxLines = 2)
            }
        }
    }

    private companion object {
        const val PLACES = 3
    }
}

class PlaytimeWidget(goToSystems: () -> PadResult) : PlayWidget(R.string.home_playtime_empty, goToSystems) {
    override val id = "playtime"
    override val title = R.string.home_playtime
    override val about = R.string.home_playtime_about
    override val icon = R.drawable.ic_gauge
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[2]

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val type = Loft.type
        val colors = Loft.colors
        Column(Modifier.fillMaxSize().padding(if (box.size == TileSize.Small) Space.x1 * 0 else box.padding), Arrangement.SpaceBetween) {
            if (box.size == TileSize.Small) {
                TileIcon(icon, box)
            } else if (box.size.rows == 2) {
                IconPlate(icon, hue, Space.x8)
                Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                    if (box.size != TileSize.Tall) LoftText(stringResource(R.string.home_this_week), type.label, color = colors.textMuted)
                    LoftText(
                        stringResource(invitation), if (box.size == TileSize.Tall) type.caption else type.body,
                        color = colors.textSecondary, maxLines = 4,
                    )
                    RestingWeek(Modifier.fillMaxWidth().padding(top = Space.x2))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x2), verticalAlignment = Alignment.CenterVertically) {
                    IconPlate(icon, hue, Space.x6)
                    LoftText(stringResource(invitation), type.caption, color = colors.textSecondary, maxLines = 2)
                }
                RestingWeek(Modifier.fillMaxWidth())
            }
        }
    }
}
