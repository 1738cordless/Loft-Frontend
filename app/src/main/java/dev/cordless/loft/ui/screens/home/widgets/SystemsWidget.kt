package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.SystemHues

/** A way into the platforms, made of the cards of the player's own. */
internal class SystemsWidget(private val activity: ShelfActivity) : LoftWidget {
    override val id = ID
    override val title = R.string.home_systems
    override val about = R.string.home_systems_about
    override val icon = R.drawable.ic_controller
    override val firstSize = TileSize.Small
    override val hue = SystemHues[4]

    private val library get() = activity.app.library

    /** The platforms with the most games that have a card, the largest first. */
    private fun cards(counts: Map<String, Int>) = counts.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        .asSequence().map { library.lookOf(it.key) }.filter { it.console != null }.distinctBy { it.console }.take(MOST).toList()

    override fun state(tile: Tile) = WidgetState.Ready
    override fun isPlain(tile: Tile) = cards(library.index.value?.counts.orEmpty()).isEmpty()
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile) = activity.systems()

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val index by library.index.collectAsState()
        val cards = remember(index) { cards(index?.counts.orEmpty()) }
        if (cards.isEmpty()) return Invitation(icon, hue, stringResource(title), stringResource(R.string.home_systems_short), box)
        Mosaic(mosaic(box.size.cols, box.size.rows, cards.size)) { at, _ ->
            val look = cards[at]
            look.console?.let { PlatformCard(it, look.hue, Modifier.fillMaxSize()) }
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = Poster(stringResource(title), null, hue) { size -> MarkTile(icon, hue, size) }

    companion object {
        const val ID = "systems"
        const val MOST = 4
    }
}
