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
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.isSolidPicture
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A picture ready to be drawn, with what the art index knows about it. */
/** With [isSolid] nothing behind it can be seen through it. */
internal class LoadedArt(val media: CachedMedia, val image: Image, val isSolid: Boolean) {
    /** The size of the picture as it was stored. */
    val shape: IntSize get() = if (media.width > 0 && media.height > 0) IntSize(media.width, media.height) else IntSize(image.width, image.height)
}

/** Reads one picture at the size it is shown, away from the main thread. Null when the file can't be read. */
internal suspend fun readArt(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize, fill: Boolean): LoadedArt? {
    val result = SingletonImageLoader.get(context).execute(requestFor(context, cache, media, size, fill))
    val image = (result as? SuccessResult)?.image ?: return null
    return LoadedArt(media, image, isSolid = fill && withContext(Dispatchers.IO) { isSolid(cache.fileOf(media)) })
}

private fun isSolid(file: File): Boolean = try {
    file.inputStream().use { input -> ByteArray(32).let { it.copyOf(maxOf(0, input.read(it))) } }.let(::isSolidPicture)
} catch (_: IOException) {
    false
}

/** Puts a background in memory, for the case that the player goes there next. */
internal fun warmArt(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize) {
    SingletonImageLoader.get(context).enqueue(requestFor(context, cache, media, size, fill = true))
}

private fun requestFor(context: Context, cache: MediaCache, media: CachedMedia, size: IntSize, fill: Boolean): ImageRequest {
    val file = cache.fileOf(media)
    return ImageRequest.Builder(context).data(file).memoryCacheKey("${file.path}:${media.addedAt}:stage")
        .size(size.width.coerceAtLeast(1), size.height.coerceAtLeast(1))
        .scale(if (fill) Scale.FILL else Scale.FIT).precision(Precision.INEXACT).build()
}
