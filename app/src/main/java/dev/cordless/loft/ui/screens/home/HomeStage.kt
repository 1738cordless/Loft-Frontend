package dev.cordless.loft.ui.screens.home

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LocalIsLowest
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PageTurn
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.ClockPoster
import dev.cordless.loft.ui.screens.home.widgets.GameGround
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GamePoster
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget
import dev.cordless.loft.ui.screens.home.widgets.StageArea
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** What the stage is about. [key] decides when it changes: a tile that only changed size does not. */
internal sealed interface Subject {
    val key: String

    data object EmptySpace : Subject {
        override val key = "empty space"
    }

    data class OnShelf(val tile: Tile, val move: UiText? = null) : Subject {
        override val key get() = if (move == null) tile.id else "moving ${tile.id}"
    }

    data class AddTo(val shelfId: String, val shelfName: Int) : Subject {
        override val key get() = "add $shelfId"
    }

    data class NewWidget(val widget: LoftWidget, val tile: Tile) : Subject {
        override val key get() = "widget ${widget.id}"
    }

    /** [note] is the name of the file, for two games with the same title. */
    data class NewGame(val game: Game, val look: GameLook, val note: String?) : Subject {
        override val key get() = "game ${game.id}"
    }

    data object NoApps : Subject {
        override val key get() = "no apps"
    }
}

/**
 * Two layers. The ground covers the whole screen and one flows into the next; what stands on it takes
 * turns, so two names are never on top of each other.
 */
@Composable
internal fun <T : Any> StageLayers(shown: T?, key: (T) -> Any, modifier: Modifier, ground: @Composable (T) -> Unit, poster: @Composable (T) -> Unit) {
    Box(modifier.fillMaxSize()) {
        // The old one stays whole underneath until the new one covers it.
        PageTurn(shown, Modifier.fillMaxSize().clipToBounds(), over = true, contentKey = { it?.let(key) }) {
            it?.let { subject -> CompositionLocalProvider(LocalIsLowest provides true) { ground(subject) } }
        }
        TakeTurns(shown, Modifier.fillMaxSize(), grow = 0.95f, contentKey = { it?.let(key) }) { it?.let { subject -> poster(subject) } }
    }
}

/**
 * Follows [value] at once after a single move, but while moves come quickly it waits until they rest,
 * so the stage never flashes through everything a held direction passes.
 */
@Composable
internal fun <T> rested(value: T): T {
    var shown by remember { mutableStateOf(value) }
    val lastMove = remember { longArrayOf(0) }
    LaunchedEffect(value) {
        val now = SystemClock.uptimeMillis()
        val isFast = now - lastMove[0] < Motion.REST
        lastMove[0] = now
        if (isFast) delay(Motion.REST)
        shown = value
    }
    return shown
}

/**
 * What Home puts on the stage. While a new tile is on its way down to the shelf, [arriving] is the only
 * thing here, and its poster follows once it has landed.
 */
@Composable
internal fun HomeStage(subject: Subject?, arriving: Tile?, widgets: HomeWidgets, status: DeviceStatus, live: Boolean, modifier: Modifier) {
    // On one screen the shelf is right below, so the tile itself is all there is to see.
    arriving?.takeUnless { LocalSingleScreen.current }?.let { tile -> key(tile.id) { FallingArt { size -> widgets.of(tile).Art(tile, size) } } }
    StageLayers(
        if (arriving == null) subject else null, { it.key }, modifier,
        ground = { shown ->
            when (shown) {
                is Subject.OnShelf -> {
                    val widget = widgets.of(shown.tile)
                    if (shown.move == null) widget.Ground(shown.tile) else Scene(widget.tint(shown.tile) ?: widget.hue, band = false)
                }
                is Subject.NewWidget -> Scene(shown.widget.hue, band = false)
                is Subject.NewGame -> GameGround(shown.game.id, shown.look)
                Subject.EmptySpace -> Scene(Loft.colors.accent, band = false)
                is Subject.AddTo, Subject.NoApps -> Scene(Loft.colors.accent)
            }
        },
        poster = { shown ->
            when (shown) {
                Subject.EmptySpace -> ClockPoster(status)
                is Subject.OnShelf -> {
                    val widget = widgets.of(shown.tile)
                    if (shown.move == null) widget.Poster(shown.tile, live) else WidgetPreview(widget, shown.tile, shown.move.get())
                }
                is Subject.AddTo -> IconPoster(
                    R.drawable.ic_shelf, stringResource(R.string.home_add_to, stringResource(shown.shelfName)),
                    stringResource(R.string.home_add_about),
                )
                is Subject.NewWidget -> WidgetPreview(shown.widget, shown.tile, stringResource(shown.widget.about))
                is Subject.NewGame -> GamePoster(shown.game.id, shown.game.title, note = shown.note)
                Subject.NoApps -> IconPoster(R.drawable.ic_app, stringResource(R.string.home_apps), stringResource(R.string.home_apps_about))
            }
        },
    )
}

/** Hangs for a breath, then drops off the lower edge, towards the shelf on the other screen. */
@Composable
private fun FallingArt(art: @Composable (Dp) -> Unit) {
    val hang = remember { Animatable(0f) }
    val fall = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        hang.animateTo(1f, tween(Motion.BASE, easing = Motion.Decelerate))
        fall.animateTo(1f, tween(Motion.DROP - Motion.BASE, easing = Motion.Accelerate))
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val rise = Space.x6.toPx() * hang.value
            translationY = -rise + (size.height * 0.75f + rise) * fall.value
            val s = 1f + 0.12f * hang.value - 0.3f * fall.value
            scaleX = s
            scaleY = s
            alpha = if (fall.value == 1f) 0f else hang.value
        },
        Alignment.Center,
    ) { art(PosterMark) }
}

/** The real widget at the size it will arrive in, so what you see is what lands on the shelf. */
@Composable
private fun WidgetPreview(widget: LoftWidget, tile: Tile, about: String) {
    val name = widget.name(tile).get()
    StageArea {
        if (LocalSingleScreen.current) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LoftText(name, Loft.type.headline)
                    LoftText(about, Loft.type.body, color = Loft.colors.textSecondary, maxLines = 2)
                }
                Box(Modifier.weight(1f)) { LiveTile(widget, tile, tile.size) }
            }
            return@StageArea
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f)) { LiveTile(widget, tile, tile.size) }
            LoftText(name, Loft.type.display, Modifier.padding(top = Space.x3))
            LoftText(
                about, Loft.type.body, Modifier.padding(top = Space.x1).widthIn(max = 420.dp),
                Loft.colors.textSecondary, maxLines = 2, align = TextAlign.Center,
            )
        }
    }
}

/** What a tile's page shows on the stage: the tile itself while its size is being chosen, else the same as on Home. It fills the stage. */
@Composable
fun TilePoster(widget: LoftWidget, tile: Tile, size: TileSize, showsTile: Boolean) = StageLayers(
    showsTile, { it }, Modifier,
    ground = { whole -> if (whole) Scene(widget.tint(tile) ?: widget.hue, band = false) else widget.Ground(tile) },
    poster = { whole -> if (whole) StageArea { LiveTile(widget, tile, size) } else widget.Poster(tile, live = true) },
)

/** A working tile, as large as the stage allows. It stretches from one size to the next. */
@Composable
private fun LiveTile(widget: LoftWidget, tile: Tile, size: TileSize) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    // A short, shared stage still gets a working miniature, not an icon or a negative-sized cell.
    val cell = min(LargestCell, (min(maxWidth, maxHeight) - Size.gap - Space.x4) / 2).coerceAtLeast(Size.feature)
    fun span(cells: Int) = cell * cells + Size.gap * (cells - 1)
    val reduced = Loft.reduceMotion
    val width by animateDpAsState(span(size.cols), Motion.settle(reduced), label = "tile width")
    val height by animateDpAsState(span(size.rows), Motion.settle(reduced), label = "tile height")
    val scale = minOf(1f, maxWidth / width, maxHeight / height)
    Box(
        Modifier
            .wrapContentSize(Alignment.Center, unbounded = true)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(width, height)
            .piece(Radius.lg, Lift.Float),
    ) {
        val inside: @Composable BoxScope.() -> Unit = { TakeTurns(size, Modifier.fillMaxSize()) { now ->
            val box = TileBox(now, span(now.cols) - Size.frame * 2, span(now.rows) - Size.frame * 2, isCompact = cell <= Size.feature)
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(box.width, box.height)) {
                widget.Content(tile.copy(size = now), box, live = false)
            }
        } }
        if (widget.isPlain(tile)) Box(Modifier.fillMaxSize().padding(Size.frame), content = inside) else Well(Radius.lg, Size.frame, content = inside)
    }
}

private val LargestCell = 120.dp

/** A mark standing alone on the stage. */
val PosterMark = 128.dp
