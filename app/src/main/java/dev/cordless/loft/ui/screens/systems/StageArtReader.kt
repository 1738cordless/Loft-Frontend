package dev.cordless.loft.ui.screens.systems

import android.content.Context
import androidx.compose.ui.unit.IntSize
import coil3.Image
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.data.scrape.MediaCache

/** With [isSolid] nothing behind it can be seen through it. */
internal class LoadedArt(val media: CachedMedia, val image: Image, val isSolid: Boolean) {
    /** The size of the picture as it was stored. */
    val shape: IntSize get() = if (media.width > 0 && media.height > 0) IntSize(media.width, media.height) else IntSize(image.width, image.height)
}

/** Reads one picture at the size it is shown, away from the main thread. Null when the file can't be read. */
internal suspend fun readArt(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize, fill: Boolean): LoadedArt? {
    val result = SingletonImageLoader.get(context).execute(requestFor(context, cache, media, size, fill))
    val image = (result as? SuccessResult)?.image ?: return null
    return LoadedArt(media, image, isSolid = fill && cache.isSolid(media))
}

/** Puts a background in memory, for the case that the player goes there next. */
internal suspend fun warmArt(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize) {
    SingletonImageLoader.get(context).execute(requestFor(context, cache, media, size, fill = true))
}

private fun requestFor(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize, fill: Boolean): ImageRequest {
    val file = cache.fileOf(media)
    // A small panel must not seed a soft hit for the wide panel after a swap.
    val zoom = if (fill) media.framing.zoom.coerceIn(1f, Framing.CLOSEST) else 1f
    val width = (size.width * zoom).toInt().coerceIn(1, 3840)
    val height = (size.height * zoom).toInt().coerceIn(1, 3840)
    val key = "${file.path}:${media.addedAt}:stage:${width}x$height:$fill"
    return ImageRequest.Builder(context).data(file).memoryCacheKey(key)
        .size(width, height)
        .scale(if (fill) Scale.FILL else Scale.FIT).precision(Precision.INEXACT).build()
}
