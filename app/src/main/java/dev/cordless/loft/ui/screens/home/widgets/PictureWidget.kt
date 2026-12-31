package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** A picture or a GIF of the player's own. */
class PictureWidget(private val store: PictureStore, private val choose: (Tile) -> PadResult) : LoftWidget {
    override val id = "picture"
    override val title = R.string.home_picture
    override val about = R.string.home_picture_about
    override val icon = R.drawable.ic_image
    override val firstSize = TileSize.Large
    override val hue = SystemHues[6]

    override fun state(tile: Tile): WidgetState = when {
        store.isBusy(tile.id) -> WidgetState.Loading
        else -> when (store.problemOf(tile.id)) {
            PictureProblem.TooBig -> WidgetState.Error(text(R.string.home_picture_too_big))
            PictureProblem.Unreadable -> WidgetState.Error(text(R.string.home_picture_unreadable))
            PictureProblem.NoPicker -> WidgetState.Error(text(R.string.home_picture_no_picker))
            null -> if (tile.picture == null) WidgetState.Empty(text(R.string.home_picture_choose)) else WidgetState.Ready
        }
    }

    override fun verb(tile: Tile) = text(if (state(tile) == WidgetState.Ready) R.string.hint_change else R.string.home_choose)
    override fun open(tile: Tile) = choose(tile)

    override fun options(tile: Tile): List<RowItem> =
        if (tile.picture == null) {
            emptyList()
        } else {
            listOf(
                RowItem.Action(
                    "picture", text(R.string.home_change_picture), text(R.string.home_change_picture_about), R.drawable.ic_image,
                ) { choose(tile) },
            )
        }

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        when (val state = state(tile)) {
            is WidgetState.Loading -> Skeleton(Radius.lg, Modifier.fillMaxSize())
            is WidgetState.Empty -> Invitation(
                icon, hue, stringResource(if (box.size == TileSize.Small) R.string.home_picture_short else title), state.invitation.get(), box,
            )
            is WidgetState.Error -> Invitation(
                R.drawable.ic_warning, hue, stringResource(R.string.home_picture_problem_short), state.problem.get(), box,
            )
            is WidgetState.Ready -> {
                val density = LocalDensity.current
                val picture = rememberPicture(
                    store, tile.picture.orEmpty(),
                    with(density) { box.width.roundToPx() }, with(density) { box.height.roundToPx() },
                    fill = true,
                ) { store.report(tile.id, PictureProblem.Unreadable) }
                PictureView(picture, live, Modifier.fillMaxSize().artEdge(Radius.lg))
            }
        }
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        val name = tile.picture ?: return super.Art(tile, size)
        val px = with(LocalDensity.current) { size.roundToPx() }
        PictureView(
            rememberPicture(store, name, px, px, fill = true) { }, playing = false,
            Modifier.size(size).clip(RoundedCornerShape(blockRadius(size))),
        )
    }

    /** Its own picture says more than a wash would. */
    @Composable
    override fun Ground(tile: Tile) = if (state(tile) is WidgetState.Ready) StageWash(hue) else MarkWash(hue, icon)

    /** The picture itself, whole and as large as it can be without going soft. */
    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val name = tile.picture
        val state = state(tile)
        if (name == null || state !is WidgetState.Ready) {
            val line = when (state) {
                is WidgetState.Error -> state.problem.get()
                is WidgetState.Loading -> stringResource(R.string.home_picture_copying)
                else -> stringResource(about)
            }
            return IconPoster(icon, stringResource(title), line, hue)
        }
        StageArea {
            BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = Space.x2), Alignment.Center) {
                val picture = rememberPicture(
                    store, name, constraints.maxWidth, constraints.maxHeight, fill = false,
                ) { store.report(tile.id, PictureProblem.Unreadable) } ?: return@BoxWithConstraints
                val sharp = with(LocalDensity.current) { (picture.widthPx * MOST_ENLARGED).toDp() }
                val width = min(min(maxWidth, maxHeight * picture.aspect), sharp)
                Box(Modifier.size(width, width / picture.aspect).lifted(Radius.md).background(Loft.colors.rim, Shapes.md)) {
                    PictureView(
                        picture, live, Modifier.fillMaxSize().padding(Size.rim).clip(RoundedCornerShape(Radius.md - Size.rim)),
                    )
                }
            }
        }
    }

    private companion object {
        const val MOST_ENLARGED = 1.5f
    }
}
