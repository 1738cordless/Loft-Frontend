package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Place in a bounded hands pane under the shell's cursor host. Open uses the same choice as a tap. */
@Composable
internal fun ArtGallery(state: GalleryState, onChoose: (ArtTile) -> Unit, modifier: Modifier = Modifier) {
    val items = state.items
    val current = state.focused
    if (current == null) {
        EmptyGallery(modifier)
        return
    }
    val grid = rememberLazyGridState()
    val index = state.index
    val pad = LocalPadInUse.current
    LaunchedEffect(grid, index, current.id, pad) {
        if (!pad) return@LaunchedEffect
        val layout = grid.layoutInfo
        val cell = layout.visibleItemsInfo.firstOrNull { it.index == index }
        if (cell == null || cell.offset.y < 0 ||
            cell.offset.y + cell.size.height > layout.viewportEndOffset - layout.afterContentPadding
        ) {
            // Snap only when crossing the viewport. Never queue movement behind held repeats.
            grid.scrollToItem(index)
        }
    }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.x4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.x2),
        ) {
            LoftText(current.label, Loft.type.headline, Modifier.weight(1f))
            LoftText(
                stringResource(R.string.loft_gallery_position, index + 1, items.size),
                Loft.type.label, color = Loft.colors.textSecondary,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val gap = Space.x3
            val rowHeight = ((maxHeight - Space.x4 * 2 - gap) / 2).coerceIn(Size.feature, Size.feature * 2)
            LazyVerticalGrid(
                columns = GridCells.Fixed(state.columns),
                state = grid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(Space.x4),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(items, key = { _, tile -> tile.id }) { position, tile ->
                    GalleryCell(tile, position == index, Modifier.fillMaxWidth().height(rowHeight)) {
                        state.focus(tile.id)
                        state.focused?.takeIf { it.id == tile.id && it.file != null }?.let(onChoose)
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryCell(tile: ArtTile, current: Boolean, modifier: Modifier, choose: () -> Unit) {
    var pressed by remember(tile.file) { mutableStateOf(false) }
    val colors = Loft.colors
    LoftTile(
        focused = current,
        onTap = choose,
        radius = Radius.sm,
        focusScale = 1f,
        modifier = modifier.semantics {
            selected = current
            if (tile.file == null) disabled()
        }.pointerInput(tile.file) {
            // Observe without consuming: LoftTile owns taps and the grid owns drags.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = tile.file != null
                try { waitForUpOrCancellation() } finally { pressed = false }
            }
        },
    ) {
        val tint = if (current) colors.surfaceFocused else Color.Transparent
        Box(Modifier.fillMaxSize().background(tint).padding(Space.x2), contentAlignment = Alignment.Center) {
            GalleryImage(tile)
        }
        if (pressed) Box(Modifier.fillMaxSize().background(colors.scrim))
    }
}

/** A quiet, uncropped stage. No second cursor, click handler or separate selection. */
@Composable
internal fun ArtPreview(tile: ArtTile?, modifier: Modifier = Modifier) {
    if (tile == null) {
        EmptyGallery(modifier)
        return
    }
    Column(
        modifier.fillMaxSize().padding(Size.marginStage),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.x3),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { GalleryImage(tile) }
        LoftText(tile.label, Loft.type.title, maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun GalleryImage(tile: ArtTile) = key(tile.id, tile.file) {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val ratio = tile.aspect.takeIf { it.isFinite() && it > 0f }
    val frame = if (ratio == null) Modifier.fillMaxSize() else Modifier.aspectRatio(ratio)
    if (loading) Box(frame.background(Loft.colors.line, Shapes.sm))
    if (tile.file != null) {
        AsyncImage(
            model = tile.file,
            contentDescription = tile.label,
            modifier = frame,
            contentScale = ContentScale.Fit,
            onSuccess = { loading = false; failed = false },
            onError = { loading = false; failed = true },
        )
    }
    if (loading || failed) {
        val message = if (failed) R.string.loft_gallery_unavailable else R.string.loft_gallery_loading
        LoftText(stringResource(message), Loft.type.label, maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun EmptyGallery(modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoftText(stringResource(R.string.loft_gallery_empty), Loft.type.body)
    }
}
