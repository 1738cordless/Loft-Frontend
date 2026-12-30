package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.components.puffy
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget
import dev.cordless.loft.ui.screens.home.widgets.Poster
import dev.cordless.loft.ui.screens.home.widgets.StageArea
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.screens.home.widgets.WordmarkPoster
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** What the stage is about. [key] decides when it changes: a tile that only changed size does not. */
sealed interface Subject {
    val key: String

    data object EmptySpace : Subject {
        override val key = "empty space"
    }

    data class OnShelf(val tile: Tile) : Subject {
        override val key get() = tile.id
    }

    data class AddTo(val shelfId: String, val shelfName: Int) : Subject {
        override val key get() = "add $shelfId"
    }

    data class NewWidget(val widget: LoftWidget) : Subject {
        override val key get() = "widget ${widget.id}"
    }

    data class NewApp(val app: InstalledApp) : Subject {
        override val key get() = "app ${app.key}"
    }

    data object NoApps : Subject {
        override val key get() = "no apps"
    }
}

/**
 * Posters take turns. While a new tile is on its way down to the shelf, [arriving] is the only thing
 * here, and its poster follows once it has landed.
 */
@Composable
fun HomeStage(subject: Subject?, arriving: Tile?, widgets: HomeWidgets, apps: InstalledApps, live: Boolean, modifier: Modifier) {
    // On one screen the shelf is right below, so the tile itself is all there is to see.
    arriving?.takeUnless { LocalSingleScreen.current }?.let { tile -> key(tile.id) { FallingArt { size -> widgets.of(tile).Art(tile, size) } } }
    TakeTurns(if (arriving == null) subject else null, modifier, grow = 0.95f, contentKey = { it?.key }) { shown ->
        Box(Modifier.fillMaxSize()) {
            when (shown) {
                null -> Unit
                Subject.EmptySpace -> WordmarkPoster(stringResource(R.string.home_grid_line))
                is Subject.OnShelf -> widgets.of(shown.tile).Poster(shown.tile, live)
                is Subject.AddTo -> IconPoster(
                    R.drawable.ic_shelf, stringResource(R.string.home_add_to, stringResource(shown.shelfName)),
                    stringResource(R.string.home_add_about),
                )
                is Subject.NewWidget -> WidgetPreview(shown.widget)
                is Subject.NewApp -> Poster(
                    shown.app.ref.label, shown.app.kind ?: stringResource(R.string.home_app_opens),
                ) { size -> AppIcon(apps, shown.app.ref, size, Radius.lg) }
                is Subject.NoApps -> IconPoster(
                    R.drawable.ic_app, stringResource(R.string.home_apps), stringResource(R.string.home_apps_about),
                )
            }
        }
    }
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
private fun WidgetPreview(widget: LoftWidget) {
    val name = stringResource(widget.title)
    val about = stringResource(widget.about)
    if (LocalSingleScreen.current) return IconPoster(widget.icon, name, about, widget.hue)
    StageArea {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f)) { LiveTile(widget, previewTile(widget, widget.firstSize), widget.firstSize) }
            LoftText(name, Loft.type.title, Modifier.padding(top = Space.x4))
            LoftText(
                about, Loft.type.body, Modifier.padding(top = Space.x1).widthIn(max = 420.dp),
                Loft.colors.textSecondary, maxLines = 2, align = TextAlign.Center,
            )
        }
    }
}

/** What a tile's page shows on the stage: the tile itself while its size is being chosen, else its picture. */
@Composable
fun TilePoster(widget: LoftWidget, tile: Tile, size: TileSize, showsTile: Boolean) {
    TakeTurns(showsTile, Modifier.fillMaxSize(), Alignment.Center, grow = 0.95f) { whole ->
        if (whole) LiveTile(widget, tile, size) else Box(Modifier.fillMaxSize(), Alignment.Center) { widget.Art(tile, PosterMark) }
    }
}

/** A working tile, as large as the stage allows. It stretches from one size to the next. */
@Composable
private fun LiveTile(widget: LoftWidget, tile: Tile, size: TileSize) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val cell = min(LargestCell, (maxHeight - Size.gap - Space.x4) / 2)
    fun span(cells: Int) = cell * cells + Size.gap * (cells - 1)
    val reduced = Loft.reduceMotion
    val width by animateDpAsState(span(size.cols), Motion.settle(reduced), label = "tile width")
    val height by animateDpAsState(span(size.rows), Motion.settle(reduced), label = "tile height")
    val sized = tile.copy(size = size)
    Box(
        Modifier
            .size(width, height)
            .lifted(Radius.lg)
            .puffy(widget.face(sized) ?: if (Loft.colors.isLight) Loft.colors.bgRaised else Loft.colors.surface, Loft.colors, Radius.lg)
            .clip(RoundedCornerShape(Radius.lg)),
    ) {
        TakeTurns(size, Modifier.fillMaxSize()) { now ->
            val box = TileBox(now, span(now.cols), span(now.rows), isCompact = false)
            val content = @Composable { widget.Content(tile.copy(size = now), box, live = false) }
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(box.width, box.height)) {
                if (widget.face(tile.copy(size = now)) == null) content() else OnFace(content)
            }
        }
    }
}

private val LargestCell = 120.dp

/** A mark standing alone on the stage. */
val PosterMark = 128.dp

private fun previewTile(widget: LoftWidget, size: TileSize) = Tile("preview ${widget.id}", widget.id, size)
