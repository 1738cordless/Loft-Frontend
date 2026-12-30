package dev.cordless.loft.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.glass
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget
import dev.cordless.loft.ui.screens.home.widgets.Poster
import dev.cordless.loft.ui.screens.home.widgets.StageArea
import dev.cordless.loft.ui.screens.home.widgets.TileBox
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** What the stage is about. [key] decides when it crossfades: a tile that only changed size does not. */
sealed interface Subject {
    val key: String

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

/** Posters replace each other in place. Large things sliding about is tiring to look at. */
@Composable
fun HomeStage(subject: Subject?, widgets: HomeWidgets, apps: InstalledApps, live: Boolean, modifier: Modifier) {
    AnimatedContent(
        subject, modifier,
        transitionSpec = { fadeIn(tween(Motion.BASE)) togetherWith fadeOut(tween(Motion.FAST)) },
        contentKey = { it?.key },
        label = "poster",
    ) { shown ->
        Box(Modifier.fillMaxSize()) {
            when (shown) {
                null -> Unit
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

/** The real widget at the size it will arrive in, so what you see is what lands on the shelf. */
@Composable
private fun WidgetPreview(widget: LoftWidget) {
    val name = stringResource(widget.title)
    val about = stringResource(widget.about)
    if (LocalSingleScreen.current) return IconPoster(widget.icon, name, about)

    val size = widget.firstSize
    val edge = Loft.colors.textPrimary
    val material = Loft.material
    StageArea {
        BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
            val cell = min(LargestCell, (maxHeight - WordsHeight - Size.gap) / 2)
            fun span(cells: Int) = cell * cells + Size.gap * (cells - 1)
            val box = TileBox(size, span(size.cols), span(size.rows), isCompact = false)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(box.width, box.height)
                        .glass(
                            Loft.colors.surface.copy(alpha = material.tileAlpha),
                            edge.copy(alpha = material.edgeTopAlpha), edge.copy(alpha = material.edgeBottomAlpha), Radius.lg,
                        )
                        .clip(RoundedCornerShape(Radius.lg)),
                ) { widget.Content(previewTile(widget, size), box, live = false) }
                LoftText(name, Loft.type.title, Modifier.padding(top = Space.x6))
                LoftText(
                    about, Loft.type.body, Modifier.padding(top = Space.x1).widthIn(max = 420.dp),
                    Loft.colors.textSecondary, maxLines = 2, align = TextAlign.Center,
                )
            }
        }
    }
}

private val LargestCell = 96.dp

/** The name, two lines about it, and the space above them. */
private val WordsHeight = 104.dp

private fun previewTile(widget: LoftWidget, size: TileSize) = Tile("preview ${widget.id}", widget.id, size)
