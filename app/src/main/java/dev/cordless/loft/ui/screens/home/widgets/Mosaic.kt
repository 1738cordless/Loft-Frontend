package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Size

/** A part of a tile, counted in halves of its width and height. */
internal data class MosaicPart(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Divides a tile of [cols] by [rows] cells between [count] pictures so that nothing stays empty. One
 * picture has it all; three on a big tile are one tall one with two beside it.
 */
internal fun mosaic(cols: Int, rows: Int, count: Int): List<MosaicPart> = when (minOf(count, cols * rows)) {
    0 -> emptyList()
    1 -> listOf(MosaicPart(0, 0, 2, 2))
    2 -> if (cols >= 2) listOf(MosaicPart(0, 0, 1, 2), MosaicPart(1, 0, 1, 2)) else listOf(MosaicPart(0, 0, 2, 1), MosaicPart(0, 1, 2, 1))
    3 -> listOf(MosaicPart(0, 0, 1, 2), MosaicPart(1, 0, 1, 1), MosaicPart(1, 1, 1, 1))
    else -> listOf(MosaicPart(0, 0, 1, 1), MosaicPart(1, 0, 1, 1), MosaicPart(0, 1, 1, 1), MosaicPart(1, 1, 1, 1))
}

/** Lays the parts out with one thin seam between them. [part] gets its place in line and its shorter side. */
@Composable
internal fun Mosaic(parts: List<MosaicPart>, part: @Composable (index: Int, side: Dp) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val halfWidth = (maxWidth - Size.rim) / 2
    val halfHeight = (maxHeight - Size.rim) / 2
    parts.forEachIndexed { index, it ->
        val width = if (it.width == 2) maxWidth else halfWidth
        val height = if (it.height == 2) maxHeight else halfHeight
        Box(Modifier.offset((halfWidth + Size.rim) * it.x, (halfHeight + Size.rim) * it.y).size(width, height).clipToBounds()) {
            part(index, minOf(width, height))
        }
    }
}
