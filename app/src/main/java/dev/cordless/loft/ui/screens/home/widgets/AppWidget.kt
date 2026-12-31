package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchMoment
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.asAccent

/** An installed app. */
class AppWidget(
    private val app: AppContainer,
    private val apps: InstalledApps,
    private val moment: LaunchMoment,
    private val launch: (Tile) -> PadResult,
    private val chooseScreen: (Tile, LaunchPreference?) -> Unit,
) : LoftWidget {
    override val id = ID
    override val title = R.string.home_app
    override val about = R.string.home_app_about
    override val icon = R.drawable.ic_app
    override val firstSize = TileSize.Small
    override val hue = SystemHues[0]

    override fun state(tile: Tile): WidgetState {
        val ref = tile.app ?: return WidgetState.Error(text(R.string.home_app_missing))
        return when {
            moment.refused == tile.id -> WidgetState.Error(text(R.string.home_app_refused))
            apps.isInstalled(ref) == false -> WidgetState.Error(text(R.string.home_app_missing))
            else -> WidgetState.Ready
        }
    }

    override fun name(tile: Tile): UiText = text(labelOf(tile))
    override fun tint(tile: Tile) = tile.app?.let(apps::tintOf)?.asAccent()
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile) = launch(tile)

    override fun options(tile: Tile): List<RowItem> {
        if (!app.roles.isDual) return emptyList()
        return listOf(screenRow(tile.opensOn) { chooseScreen(tile, it) })
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) = Art(tile, state(tile), size)

    /** Small and big tiles are the icon and nothing else. Long ones put its name on paper beside it. */
    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val state = state(tile)
        val square = minOf(box.width, box.height)
        if (box.size.cols == box.size.rows) return Art(tile, state, square, Radius.lg)
        val hue = tint(tile) ?: SystemHues.last()
        val words = @Composable { modifier: Modifier, align: TextAlign ->
            Column(modifier, Arrangement.Center, if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start) {
                LoftText(labelOf(tile), Loft.type.label, maxLines = 2, align = align)
                if (state != WidgetState.Ready) {
                    LoftText(stringResource(R.string.home_app_missing_word), Loft.type.label, color = Loft.colors.textSecondary)
                }
            }
        }
        Box(Modifier.fillMaxSize().paper(hue, Radius.lg)) {
            if (box.size == TileSize.Wide) {
                Row(Modifier.fillMaxSize()) {
                    Art(tile, state, square, 0.dp)
                    words(Modifier.weight(1f).fillMaxHeight().padding(horizontal = Space.x2), TextAlign.Start)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Art(tile, state, square, 0.dp)
                    words(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.x1), TextAlign.Center)
                }
            }
        }
    }

    @Composable
    override fun Ground(tile: Tile) {
        val ref = tile.app
        val hue = tint(tile) ?: SystemHues.last()
        if (ref == null || !isHere(ref)) MarkWash(hue, icon) else StageWash(hue) { size -> AppIcon(apps, ref, StageMark, Radius.lg, size) }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = Poster(
        labelOf(tile), (state(tile) as? WidgetState.Error)?.problem?.get(), tint(tile) ?: SystemHues.last(),
        launching = moment.tileId == tile.id,
    ) { size -> Art(tile, state(tile), size) }

    @Composable
    private fun Art(tile: Tile, state: WidgetState, size: Dp, radius: Dp = blockRadius(size)) {
        val scale by animateFloatAsState(
            if (moment.tileId == tile.id && !Loft.reduceMotion) LaunchMoment.GROWTH else 1f,
            if (moment.tileId == tile.id) Motion.enter() else Motion.fast(),
            label = "launch",
        )
        Box(Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }, Alignment.Center) {
            val ref = tile.app
            if (ref == null || (state is WidgetState.Error && !isHere(ref))) MarkTile(icon, SystemHues.last(), size)
            else AppIcon(apps, ref, size, radius)
        }
    }

    private fun isHere(ref: AppRef) = apps.isInstalled(ref) != false

    private fun labelOf(tile: Tile): String = tile.app?.let { apps.find(it)?.ref ?: it }?.label.orEmpty()

    companion object {
        const val ID = "app"
    }
}

fun screenRow(chosen: LaunchPreference?, onChoose: (LaunchPreference?) -> Unit) = RowItem.Choice(
    "screen", text(R.string.home_open_on), text(R.string.home_open_on_about), R.drawable.ic_monitor,
    options = listOf(text(R.string.launch_screen_default)) + LaunchPreference.entries.map { text(it.label) },
    selected = chosen?.let { it.ordinal + 1 } ?: 0,
    onSelect = { index -> onChoose(if (index == 0) null else LaunchPreference.entries[index - 1]) },
)
