package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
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
    state: GalleryState, kind: MediaKind, preview: GalleryPreview, title: String, saving: Boolean, alternatives: Int, secondary: () -> Unit,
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
                Modifier.onTap { secondary() }.semantics(mergeDescendants = true) {}.padding(Space.x2),
                Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
            ) {
                Glyph(if (saving) PadButton.B else PadButton.Y)
                LoftText(stringResource(if (saving) R.string.art_cancel else alternatives), Loft.type.label)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(state.columns),
            userScrollEnabled = !saving,
            state = grid,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = Space.x2),
            horizontalArrangement = Arrangement.spacedBy(Size.gap),
            verticalArrangement = Arrangement.spacedBy(Size.gap),
        ) {
            itemsIndexed(items, key = { _, tile -> tile.id }) { position, tile ->
                GalleryBox(
                    tile, kind, if (position == index) preview else null, saving,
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
private fun GalleryBox(tile: ArtTile, kind: MediaKind, preview: GalleryPreview?, saving: Boolean, modifier: Modifier, choose: () -> Unit) {
    val focused = preview != null
    BoxBlock(
        focused, BoxHues.Art, if (saving) null else choose,
        modifier.semantics {
            selected = focused
            if (saving || (preview !is GalleryPreview.Original && tile.file == null)) disabled()
        },
    ) {
        // A marquee is shown whole, because its shape is the picture. Everything else fills its box.
        val whole = kind == MediaKind.Logo
        val inside = if (whole) Modifier.padding(Space.x4) else Modifier.padding(Size.rim).clip(RoundedCornerShape(Radius.md - Size.rim))
        Found(tile, kind, preview, if (whole) ContentScale.Fit else ContentScale.Crop, inside.fillMaxSize(), cell = true)
    }
}

/** What stands in a box until its picture is there, or when it could not be fetched. */
@Composable
private fun BoxScope.Waiting(kind: MediaKind, isLost: Boolean, modifier: Modifier = Modifier) = LoftIcon(
    if (isLost) R.drawable.ic_warning else kind.symbol, modifier.align(Alignment.Center), Size.iconLg,
    if (isLost) Loft.colors.textSecondary else Loft.colors.ringFor(BoxHues.Art),
    stringResource(if (isLost) R.string.loft_gallery_unavailable else R.string.loft_gallery_loading),
)

/** The same neutral mark survives the transfer and the decode. Only this panel's finished pixels fade in. */
@Composable
private fun Found(
    tile: ArtTile?, kind: MediaKind, preview: GalleryPreview?, scale: ContentScale, modifier: Modifier, cell: Boolean = false,
) {
    val model = galleryModel(preview, tile?.file)
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // Leaving focus shouldn't flash the loading mark again. Keep only this visible cell's
        // sized painter, never the download or a painter from the other panel.
        var settled by remember(tile?.id, width, height, scale) { mutableStateOf<Painter?>(null) }
        val previous = settled
        if (preview == null && previous != null) {
            Image(previous, tile?.label, Modifier.fillMaxSize(), contentScale = scale)
            return@BoxWithConstraints
        }
        if (model == null || width == 0 || height == 0) {
            Waiting(kind, if (preview == null) tile?.isLost == true else preview == GalleryPreview.Unavailable)
            return@BoxWithConstraints
        }
        // A late callback owns only its own key. A grid file arriving for this selection changes nothing.
        key(tile?.id, model, width, height, scale) {
            val context = LocalContext.current
            val request = remember(context) {
                ImageRequest.Builder(context).data(model).size(width, height)
                    .scale(if (scale == ContentScale.Crop) Scale.FILL else Scale.FIT)
                    .precision(if (preview == null) Precision.INEXACT else Precision.EXACT).build()
            }
            var ready by remember { mutableStateOf(false) }
            var failed by remember { mutableStateOf(false) }
            val reveal = animateFloatAsState(if (ready) 1f else 0f, Motion.fast(), label = "gallery art")
            val waiting by remember { derivedStateOf { reveal.value < 1f } }
            if (waiting) Waiting(kind, failed, Modifier.graphicsLayer { alpha = 1f - reveal.value })
            if (!failed) AsyncImage(
                request, tile?.label, Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }, contentScale = scale,
                filterQuality = if (preview == null) FilterQuality.Low else FilterQuality.High,
                onSuccess = {
                    if (cell && preview is GalleryPreview.Original) settled = it.painter
                    ready = true
                },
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
internal fun ArtPreview(tile: ArtTile?, kind: MediaKind, target: ArtworkTarget, preview: GalleryPreview) {
    ShelfPaper(target.systemId)
    val picture: @Composable (Modifier) -> Unit = { room ->
        Found(tile, kind, preview, if (kind == MediaKind.Hero) ContentScale.Crop else ContentScale.Fit, room)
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
