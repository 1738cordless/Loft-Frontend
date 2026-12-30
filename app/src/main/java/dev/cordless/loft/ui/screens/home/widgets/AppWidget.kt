package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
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
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchMoment
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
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
    override fun face(tile: Tile): Color? = null
    override fun verb(tile: Tile) = text(R.string.hint_open)
    override fun open(tile: Tile) = launch(tile)

    override fun options(tile: Tile): List<RowItem> {
        if (!app.roles.isDual) return emptyList()
        return listOf(screenRow(tile.opensOn) { chooseScreen(tile, it) })
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) = Art(tile, state(tile), size)

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val type = Loft.type
        val state = state(tile)
        val name = labelOf(tile)
        if (box.size == TileSize.Small && state == WidgetState.Ready && tile.app != null) {
            // Like a sticker: the icon is the whole tile, and the stage says its name.
            Art(tile, state, box.width - Size.rim * 2, Radius.lg - Size.rim, Modifier.padding(Size.rim))
        } else if (box.size == TileSize.Small) {
            val art = minOf(Size.iconLg, box.innerHeight - Space.x1 - NameLine)
            Column(
                Modifier.fillMaxSize().padding(horizontal = Space.x1, vertical = box.padding),
                Arrangement.spacedBy(Space.x1, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Art(tile, state, art)
                LoftText(
                    stringResource(R.string.home_app_missing_word), type.label,
                    color = Loft.colors.textSecondary, align = TextAlign.Center,
                )
            }
        } else if (box.size.rows == 2) {
            // Tall and big show the icon as large as they can, with the name standing under it.
            val art = minOf(box.width - box.padding * 2, box.innerHeight - NamesBelow)
            Column(
                Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween,
                if (box.size == TileSize.Tall) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Art(tile, state, art)
                Column(horizontalAlignment = if (box.size == TileSize.Tall) Alignment.CenterHorizontally else Alignment.Start) {
                    LoftText(name, if (box.size == TileSize.Large) type.headline else type.label, maxLines = if (box.size == TileSize.Tall) 2 else 1)
                    val fact = if (state == WidgetState.Ready) kindOf(tile) else stringResource(R.string.home_app_missing_short)
                    if (fact != null) LoftText(fact, type.caption, color = Loft.colors.textSecondary)
                }
            }
        } else {
            Row(
                Modifier.fillMaxSize().padding(box.padding),
                Arrangement.spacedBy(Space.x3),
                Alignment.CenterVertically,
            ) {
                Art(tile, state, minOf(box.innerHeight, WideArt))
                Column(Modifier.weight(1f)) {
                    LoftText(name, type.label, maxLines = 2)
                    val fact = if (state == WidgetState.Ready) kindOf(tile) else stringResource(R.string.home_app_missing_short)
                    if (fact != null) LoftText(fact, type.label, color = Loft.colors.textSecondary)
                }
            }
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val state = state(tile)
        val line = when {
            state is WidgetState.Error -> state.problem.resolve(app.context)
            !app.roles.isDual -> kindOf(tile) ?: stringResource(R.string.home_app_opens)
            else -> {
                val effective = tile.opensOn ?: app.settings.value.launchScreen
                val where = stringResource(
                    when (effective) {
                        LaunchPreference.Ask -> R.string.home_opens_ask
                        LaunchPreference.Top -> R.string.home_opens_top
                        LaunchPreference.Bottom -> R.string.home_opens_bottom
                    },
                )
                kindOf(tile)?.let { stringResource(R.string.home_two_facts, it, where) } ?: where
            }
        }
        Poster(labelOf(tile), line) { size -> Art(tile, state, size, Radius.lg) }
    }

    @Composable
    private fun Art(tile: Tile, state: WidgetState, size: Dp, radius: Dp = Radius.md, modifier: Modifier = Modifier) {
        val scale by animateFloatAsState(
            if (moment.tileId == tile.id && !Loft.reduceMotion) LaunchMoment.GROWTH else 1f,
            if (moment.tileId == tile.id) Motion.enter() else Motion.fast(),
            label = "launch",
        )
        Box(modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }, Alignment.Center) {
            val ref = tile.app
            if (ref == null || (state is WidgetState.Error && apps.isInstalled(ref) != true)) {
                LoftIcon(R.drawable.ic_app, size = minOf(size, Size.iconLg), tint = Loft.colors.textMuted)
            } else {
                AppIcon(apps, ref, size, radius)
            }
        }
    }

    private fun labelOf(tile: Tile): String = tile.app?.let { apps.find(it)?.ref ?: it }?.label.orEmpty()
    private fun kindOf(tile: Tile): String? = tile.app?.let { apps.find(it)?.kind }

    companion object {
        const val ID = "app"
        private val NameLine = Space.x4 + Space.x1 / 2
        private val NamesBelow = Space.x12 + Space.x2
        private val WideArt = 64.dp
    }
}

fun screenRow(chosen: LaunchPreference?, onChoose: (LaunchPreference?) -> Unit) = RowItem.Choice(
    "screen", text(R.string.home_open_on), text(R.string.home_open_on_about), R.drawable.ic_monitor,
    options = listOf(text(R.string.launch_screen_default)) + LaunchPreference.entries.map { text(it.label) },
    selected = chosen?.let { it.ordinal + 1 } ?: 0,
    onSelect = { index -> onChoose(if (index == 0) null else LaunchPreference.entries[index - 1]) },
)

/** An app's icon with Loft's corners. A quiet block holds its place while it is read. */
@Composable
fun AppIcon(apps: InstalledApps, ref: AppRef, size: Dp, radius: Dp = Radius.md) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    key(ref.packageName, ref.activity, px) {
        val known = apps.cachedIcon(ref, px)
        val icon by produceState(known, apps.changes) { value = apps.icon(ref, px) ?: value }
        val alpha by animateFloatAsState(if (icon == null) 0f else 1f, Motion.fast(), label = "icon")
        Box(Modifier.size(size)) {
            icon?.let {
                Image(it, null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(radius)))
            } ?: Skeleton(radius, Modifier.fillMaxSize())
        }
    }
}
