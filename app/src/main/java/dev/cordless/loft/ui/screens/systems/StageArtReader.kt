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
import kotlin.math.ceil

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

/** Decode the whole strip needed for Crop, not a Fit-sized thumbnail stretched to panel height. */
internal fun heroDecodeSize(source: IntSize, panel: IntSize, zoom: Float): IntSize {
    val factor = zoom.coerceIn(1f, Framing.CLOSEST).toDouble()
    fun pixels(n: Double) = ceil(n).toInt().coerceIn(1, 3840)
    if (source.width <= 0 || source.height <= 0) return IntSize(pixels(panel.width * factor), pixels(panel.height * factor))
    val crop = maxOf(panel.width.toDouble() / source.width, panel.height.toDouble() / source.height)
    // A 3840 x 1240 strip is shared by both displays. Let the GPU crop the original
    // instead of resampling twice, but keep oversized photographs bounded.
    val native = source.width.toLong() * source.height <= 3840L * 1240
    val scale = minOf(if (native) 1.0 else crop * factor, 1.0, 3840.0 / maxOf(source.width, source.height))
    return IntSize(pixels(source.width * scale), pixels(source.height * scale))
}

private fun requestFor(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize, fill: Boolean): ImageRequest {
    val file = cache.fileOf(media)
    // Share a cache key when both panels need the same pixels, but not when the zoom demands more.
    val requested = if (fill) heroDecodeSize(IntSize(media.width, media.height), size, media.framing.zoom) else size
    val width = requested.width.coerceIn(1, 3840)
    val height = requested.height.coerceIn(1, 3840)
    val key = "${file.path}:${media.addedAt}:stage:${width}x$height:$fill"
    return ImageRequest.Builder(context).data(file).memoryCacheKey(key)
        .size(width, height)
        .scale(if (fill) Scale.FILL else Scale.FIT).precision(Precision.INEXACT).build()
}
