package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import dev.cordless.loft.R
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.rememberEntrance
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The pictures that were found, as boxes in the shape of what is being chosen. */
@Composable
internal fun ArtGallery(
    state: GalleryState, kind: MediaKind, original: ByteArray?, title: String, wrongGame: () -> Unit,
    onChoose: (ArtTile) -> Unit, modifier: Modifier = Modifier,
) {
    val items = state.items
    if (items.isEmpty()) {
        Box(modifier.fillMaxSize(), Alignment.Center) { LoftText(stringResource(R.string.loft_gallery_empty), Loft.type.body) }
        return
    }
    val grid = rememberLazyGridState()
    val index = state.index
    val pad = LocalPadInUse.current
    val reduced = Loft.reduceMotion
    val entering = rememberEntrance()
    LaunchedEffect(grid, index, pad) { if (pad) grid.show(index, reduced) }
    val shape = remember(items.size, kind) { cellAspect(kind, items.map { it.aspect }) }
    Column(modifier.fillMaxSize()) {
        // Stay reachable by touch even when the player hides the shell's hints.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
            LoftText(title, Loft.type.body, Modifier.weight(1f).padding(start = Space.x1))
            Row(
                Modifier.onTap { wrongGame() }.semantics(mergeDescendants = true) {}.padding(Space.x2),
                Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
            ) {
                Glyph(PadButton.Y)
                LoftText(stringResource(R.string.find_wrong_game), Loft.type.label)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(state.columns),
            state = grid,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = Space.x2),
            horizontalArrangement = Arrangement.spacedBy(Size.gap),
            verticalArrangement = Arrangement.spacedBy(Size.gap),
        ) {
            itemsIndexed(items, key = { _, tile -> tile.id }) { position, tile ->
                GalleryBox(
                    tile, kind, position == index, if (position == index) original else null,
                    Modifier.fillMaxWidth().aspectRatio(shape).domino(if (entering) position else null),
                ) { onChoose(tile) }
            }
        }
    }
}

/** Glides just far enough to bring a box into sight. A held direction takes over the glide that is running. */
private suspend fun LazyGridState.show(index: Int, reduced: Boolean) {
    val box = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem(index)
    val bottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val way = when {
        box.offset.y < 0 -> box.offset.y
        box.offset.y + box.size.height > bottom -> box.offset.y + box.size.height - bottom
        else -> return
    }.toFloat()
    if (reduced) scrollBy(way) else animateScrollBy(way, Motion.focus())
}

@Composable
private fun GalleryBox(tile: ArtTile, kind: MediaKind, focused: Boolean, original: ByteArray?, modifier: Modifier, choose: () -> Unit) {
    BoxBlock(
        focused, BoxHues.Art, choose,
        modifier.semantics {
            selected = focused
            if (original == null && tile.file == null) disabled()
        },
    ) {
        // A marquee is shown whole, because its shape is the picture. Everything else fills its box.
        val whole = kind == MediaKind.Logo
        val inside = if (whole) Modifier.padding(Space.x4) else Modifier.padding(Size.rim).clip(RoundedCornerShape(Radius.md - Size.rim))
        Found(tile, kind, original, if (whole) ContentScale.Fit else ContentScale.Crop, inside.fillMaxSize())
    }
}

/** What stands in a box until its picture is there, or when it could not be fetched. */
@Composable
private fun BoxScope.Waiting(kind: MediaKind, isLost: Boolean) = LoftIcon(
    if (isLost) R.drawable.ic_warning else kind.symbol, Modifier.align(Alignment.Center), Size.iconLg,
    if (isLost) Loft.colors.textSecondary else Loft.colors.ringFor(BoxHues.Art),
    stringResource(if (isLost) R.string.loft_gallery_unavailable else R.string.loft_gallery_loading),
)

/** Never crossfade another selection or let a late grid file replace its original. */
@Composable
private fun Found(tile: ArtTile?, kind: MediaKind, original: ByteArray?, scale: ContentScale, modifier: Modifier) {
    val model = original ?: tile?.file
    Box(modifier) {
        key(tile?.id, model) {
            var failed by remember { mutableStateOf(false) }
            if (model == null || failed) Waiting(kind, failed || tile?.isLost == true)
            else AsyncImage(
                model, tile?.label, Modifier.fillMaxSize(), contentScale = scale,
                filterQuality = if (original == null) FilterQuality.Low else FilterQuality.High,
                onError = { failed = true },
            )
        }
    }
}

/**
 * The picture under the outline, tried on where it will really be: a background from edge to edge, a
 * marquee on the game's own background, a cover or an icon by itself.
 */
@Composable
internal fun ArtPreview(tile: ArtTile?, kind: MediaKind, target: ArtworkTarget, original: ByteArray?) {
    ShelfPaper(target.systemId)
    val picture: @Composable (Modifier) -> Unit = { room ->
        Found(tile, kind, original, if (kind == MediaKind.Hero) ContentScale.Crop else ContentScale.Fit, room)
    }
    when (kind) {
        MediaKind.Hero -> ArtScene(target.id, target.title, "", background = picture)
        MediaKind.Logo -> ArtScene(target.id, target.title, "", marquee = picture)
        else -> Box(Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(Space.x4), Alignment.Center) {
            val shape = tile?.aspect?.takeIf { it.isFinite() && it > 0f } ?: 1f
            picture(Modifier.aspectRatio(shape, matchHeightConstraintsFirst = shape < 1f).clip(Shapes.md))
        }
    }
}
