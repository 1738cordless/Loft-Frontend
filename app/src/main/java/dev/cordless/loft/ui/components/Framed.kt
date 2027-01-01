package dev.cordless.loft.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import dev.cordless.loft.data.scrape.Framing

/** How a picture with this framing fills its box. */
internal val Framing.alignment: Alignment get() = if (x == 0f && y == 0f) Alignment.Center else BiasAlignment(x, y)
internal val Framing.fill: ContentScale get() = if (zoom == 1f) ContentScale.Crop else Closer(zoom)

private data class Closer(val zoom: Float) : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor = ContentScale.Crop.computeScaleFactor(srcSize, dstSize) * zoom
}
