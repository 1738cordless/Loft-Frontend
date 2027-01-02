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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.pinArtwork
import dev.cordless.loft.ui.screens.systems.ArtPicture
import dev.cordless.loft.ui.screens.systems.ArtScene
import dev.cordless.loft.ui.screens.systems.rememberArt
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchMoment
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.asAccent

private val PinKinds = listOf(MediaKind.Icon, MediaKind.Cover)
private val WideKinds = listOf(MediaKind.Hero) + PinKinds
private val TallKinds = listOf(MediaKind.Cover, MediaKind.Icon)
private val StageKinds = listOf(MediaKind.Hero, MediaKind.Logo)

internal fun appTileArt(size: TileSize) = when (size) {
    TileSize.Wide -> WideKinds
    TileSize.Tall -> TallKinds
    else -> PinKinds
}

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

    /** A chosen banner or cover can fill its matching tile. Otherwise keep the labelled app icon. */
    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val state = state(tile)
        if (box.size.cols == box.size.rows) return Art(tile, state, minOf(box.width, box.height), 0.dp)
        val ref = tile.app
        if (state == WidgetState.Ready && ref != null) {
            val id = remember(ref) { ref.pinArtwork().id }
            val kinds = appTileArt(box.size)
            val art = rememberArt(id, kinds)
            if (art.firstOrNull()?.kind == kinds.first()) {
                return ArtPicture(art.take(1), Loft.colors.bgRaised, Modifier.fillMaxSize(), card = box.width / box.height) {
                    LabelledIcon(tile, box, state)
                }
            }
        }
        LabelledIcon(tile, box, state)
    }

    @Composable
    private fun LabelledIcon(tile: Tile, box: TileBox, state: WidgetState) {
        val square = minOf(box.width, box.height)
        val hue = tint(tile) ?: SystemHues.last()
        val side = (square - Space.x2 * 2).coerceAtLeast(0.dp)
        val radius = blockRadius(side)
        val picture = tile.app?.takeIf(::isHere)?.let { rememberAppIcon(apps, it, side) }
        val mark = @Composable {
            Box(Modifier.size(square), Alignment.Center) {
                Box(Modifier.size(side).clip(RoundedCornerShape(radius))) {
                    Art(tile, state, side) { AppIconBlock(picture, hue, side, radius) }
                }
            }
        }
        val words = @Composable { modifier: Modifier, align: TextAlign ->
            Column(modifier, Arrangement.Center, if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start) {
                LoftText(labelOf(tile), Loft.type.label, maxLines = 2, align = align)
                if (state != WidgetState.Ready) {
                    LoftText(stringResource(R.string.home_app_missing_word), Loft.type.label, color = Loft.colors.textSecondary)
                }
            }
        }
        OnFace {
            val face = Modifier.fillMaxSize().appWash(picture, hue)
            if (box.size == TileSize.Wide) {
                Row(face) {
                    mark()
                    words(Modifier.weight(1f).fillMaxHeight().padding(end = Space.x2), TextAlign.Start)
                }
            } else {
                Column(face) {
                    mark()
                    words(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.x1), TextAlign.Center)
                }
            }
        }
    }

    @Composable
    override fun Ground(tile: Tile) {
        Scene(tint(tile) ?: SystemHues.last())
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val ref = tile.app
        val id = remember(ref) { ref?.pinArtwork()?.id }
        if (id != null && state(tile) == WidgetState.Ready && rememberArt(id, StageKinds).isNotEmpty()) {
            ArtScene(id, labelOf(tile), "")
        } else Poster(
            labelOf(tile), (state(tile) as? WidgetState.Error)?.problem?.get(), tint(tile) ?: SystemHues.last(),
            launching = moment.tileId == tile.id,
        ) { size -> Art(tile, state(tile), size) }
    }

    @Composable
    private fun Art(
        tile: Tile, state: WidgetState, size: Dp, radius: Dp = blockRadius(size),
        appIcon: @Composable (AppRef) -> Unit = { AppIcon(apps, it, size, radius) },
    ) {
        val scale by animateFloatAsState(
            if (moment.tileId == tile.id && !Loft.reduceMotion) LaunchMoment.GROWTH else 1f,
            if (moment.tileId == tile.id) Motion.enter() else Motion.fast(),
            label = "launch",
        )
        Box(Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }, Alignment.Center) {
            val ref = tile.app
            if (ref == null || (state is WidgetState.Error && !isHere(ref))) GlazeBlock(SystemHues.last()) { RaisedMark(icon, size * 0.5f, Modifier.align(Alignment.Center)) }
            else {
                val id = remember(ref) { ref.pinArtwork().id }
                val kinds = appTileArt(TileSize.Small)
                if (rememberArt(id, kinds).isEmpty()) appIcon(ref)
                else LibraryPicture(id, kinds, Modifier.fillMaxSize()) { appIcon(ref) }
            }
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
